package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppControlExecution;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.domain.VppControlScheme;
import com.ruoyi.system.domain.VppDevice;
import com.ruoyi.system.domain.VppGovDemand;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.domain.VppSettlementItem;
import com.ruoyi.system.mapper.VppDeviceMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.mapper.VppSchemeMapper;
import com.ruoyi.system.mapper.VppSettlementMapper;
import com.ruoyi.system.service.IVppControlService;
import com.ruoyi.system.service.IVppFlexService;
import com.ruoyi.system.service.IVppSchemeService;
import com.ruoyi.system.service.support.VppCarbonFactor;
import com.ruoyi.system.service.support.VppPpoAllocationClient;

/**
 * VPP-电网调控/方案业务。
 * planDemand：优先按当日已提交可调能力申报分摊，无申报时回退户号 max_down；
 * dispatchDemand：对关联草稿计划逐个模拟下发；
 * executeDemand：一键演示（编制→下发→汇总成绩单）；allocationDetail：分摊依据可解释。
 */
@Service
public class VppSchemeServiceImpl implements IVppSchemeService
{
    /** 15 分钟点：MW → MWh */
    private static final BigDecimal QUARTER = new BigDecimal("0.25");
    /** 每棵树年吸收约 18 kg CO2 → 0.018 t */
    private static final BigDecimal TREE_TCO2 = new BigDecimal("0.018");
    /** 分摊结果小于该阈值不生成调控计划（与 planDemand 一致） */
    private static final BigDecimal ALLOC_MIN = new BigDecimal("0.001");
    /** 约束比对的浮点容差：MW/百分比保留 3 位后允许 0.001 的舍入误差 */
    private static final BigDecimal EPS = new BigDecimal("0.001");

    @Autowired
    private VppSchemeMapper schemeMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Autowired
    private VppSettlementMapper settlementMapper;

    @Autowired
    private VppDeviceMapper deviceMapper;

    @Autowired
    private IVppControlService controlService;

    @Autowired
    private IVppFlexService flexService;

    /** 本地 PPO 分摊推理适配器；AI_PPO 模式不可用时由下方规则分摊兜底。 */
    @Autowired
    private VppPpoAllocationClient ppoAllocationClient;

    /**
     * 电网排放因子唯一入口：与碳排页、成绩单共用同一个 Bean，
     * 保证同一份电量在需求卡和碳排页算出的 tCO2 完全一致。
     */
    @Autowired
    private VppCarbonFactor carbonFactor;

    @Override
    public List<VppControlScheme> selectSchemeList(VppControlScheme query)
    {
        return schemeMapper.selectSchemeList(query);
    }

    @Override
    public VppControlScheme selectSchemeById(Long schemeId)
    {
        return schemeMapper.selectSchemeById(schemeId);
    }

    @Override
    public int insertScheme(VppControlScheme scheme)
    {
        if (StringUtils.isEmpty(scheme.getStatus()))
        {
            scheme.setStatus("0");
        }
        if (StringUtils.isEmpty(scheme.getSchemeCode()))
        {
            scheme.setSchemeCode("SC" + new java.text.SimpleDateFormat("yyyyMMddHHmmss").format(new java.util.Date()));
        }
        return schemeMapper.insertScheme(scheme);
    }

    @Override
    public int updateScheme(VppControlScheme scheme)
    {
        return schemeMapper.updateScheme(scheme);
    }

    @Override
    public int deleteSchemeById(Long schemeId)
    {
        if (schemeMapper.selectSchemeById(schemeId) == null)
        {
            return 0;
        }
        int used = schemeMapper.countDemandBySchemeId(schemeId);
        if (used > 0)
        {
            throw new ServiceException("该方案已被 " + used + " 条电网需求引用，无法删除");
        }
        return schemeMapper.deleteSchemeById(schemeId);
    }

    @Override
    public List<VppGovDemand> selectDemandList(VppGovDemand query)
    {
        return schemeMapper.selectDemandList(query);
    }

    @Override
    public VppGovDemand selectDemandById(Long demandId)
    {
        VppGovDemand demand = schemeMapper.selectDemandById(demandId);
        if (demand != null)
        {
            VppControlPlan q = new VppControlPlan();
            q.setDemandId(demandId);
            demand.setPlans(controlService.selectPlanList(q));
        }
        return demand;
    }

    @Override
    public int insertDemand(VppGovDemand demand)
    {
        if (StringUtils.isEmpty(demand.getDemandNo()))
        {
            demand.setDemandNo("GD" + new SimpleDateFormat("yyyyMMddHHmmssSSS").format(new Date()));
        }
        if (StringUtils.isEmpty(demand.getStatus()))
        {
            demand.setStatus("DRAFT");
        }
        if (demand.getStartPoint() == null) demand.setStartPoint(72);
        if (demand.getEndPoint() == null) demand.setEndPoint(83);
        if (demand.getStartPoint() < 0 || demand.getEndPoint() > 95 || demand.getEndPoint() < demand.getStartPoint())
        {
            throw new ServiceException("调控时段点位无效（0-95，且结束点≥起始点）");
        }
        return schemeMapper.insertDemand(demand);
    }

    @Override
    public int updateDemand(VppGovDemand demand)
    {
        return schemeMapper.updateDemand(demand);
    }

    @Override
    @Transactional
    public int deleteDemandById(Long demandId)
    {
        VppGovDemand demand = schemeMapper.selectDemandById(demandId);
        if (demand == null) return 0;
        if ("DISPATCHED".equals(demand.getStatus()) || "DONE".equals(demand.getStatus()))
        {
            throw new ServiceException("已下发需求不可删除");
        }
        VppControlPlan q = new VppControlPlan();
        q.setDemandId(demandId);
        List<VppControlPlan> plans = controlService.selectPlanList(q);
        for (VppControlPlan p : plans)
        {
            controlService.removePlan(p.getPlanId());
        }
        return schemeMapper.deleteDemandById(demandId);
    }

    @Override
    @Transactional
    /** 按方案分摊目标并生成各户号调控计划（状态->PLANNED） */
    public int planDemand(Long demandId, String username)
    {
        // 行级锁防止并发重复编制：第二个事务在此阻塞，提交后读到 DISPATCHED/DONE 并抛异常。
        VppGovDemand demand = schemeMapper.selectDemandByIdForUpdate(demandId);
        if (demand == null) throw new ServiceException("需求不存在");
        if ("DISPATCHED".equals(demand.getStatus()) || "DONE".equals(demand.getStatus()))
        {
            throw new ServiceException("需求已下发，无法重新编制");
        }
        if (demand.getSchemeId() == null) throw new ServiceException("请先选择调控方案");
        if (demand.getTargetDownMw() == null || demand.getTargetDownMw().compareTo(BigDecimal.ZERO) <= 0)
        {
            throw new ServiceException("削峰目标必须大于 0");
        }
        VppControlScheme scheme = schemeMapper.selectSchemeById(demand.getSchemeId());
        if (scheme == null) throw new ServiceException("调控方案不存在");

        // clear previous draft plans for this demand
        VppControlPlan q = new VppControlPlan();
        q.setDemandId(demandId);
        List<VppControlPlan> old = controlService.selectPlanList(q);
        for (VppControlPlan p : old)
        {
            if ("DRAFT".equals(p.getStatus()))
            {
                controlService.removePlan(p.getPlanId());
            }
        }

        Allocation allocation = computeAllocation(demand, scheme);

        int created = 0;
        // sort keys for stable planNo ordering when timestamps collide
        List<Map.Entry<Long, BigDecimal>> entries = new ArrayList<>(allocation.alloc.entrySet());
        entries.sort(Map.Entry.comparingByKey());
        for (Map.Entry<Long, BigDecimal> e : entries)
        {
            if (e.getValue().compareTo(new BigDecimal("0.001")) < 0) continue;
            boolean fromFlex = Boolean.TRUE.equals(allocation.flexSource.get(e.getKey()));
            VppControlPlan plan = new VppControlPlan();
            plan.setMeterId(e.getKey());
            plan.setTradeDate(demand.getTradeDate());
            plan.setStartPoint(allocation.startPoint);
            plan.setEndPoint(allocation.endPoint);
            plan.setTargetDownMw(e.getValue());
            plan.setDemandId(demandId);
            plan.setPlanName(demand.getTitle() + " · 分摊");
            // 分摊模式只做内存传递（vpp_control_plan 无 alloc_mode 列）：
            // 生成逐点目标时要靠它区分 PRICE_WEIGHT（按电价加权）等模式
            plan.setAllocMode(scheme.getAllocMode());
            String remark = "方案：" + scheme.getSchemeName()
                + "；需求：" + demand.getTitle()
                + "（" + demand.getDemandNo() + "）"
                + "；分摊依据：" + (fromFlex ? "已提交可调能力申报" : "户号最大可下调");
            if (allocation.aiPpoUsed)
            {
                remark += "；算法：安全约束 PPO 推理";
            }
            if (remark.length() > 200) remark = remark.substring(0, 200);
            plan.setRemark(remark);
            plan.setCreateBy(username);
            controlService.createPlan(plan);
            created++;
        }

        demand.setStatus("PLANNED");
        demand.setUpdateBy(username);
        schemeMapper.updateDemand(demand);
        return created;
    }

    @Override
    @Transactional
    /** 下发该需求下所有草稿计划（逐个 dispatchSim） */
    public int dispatchDemand(Long demandId, String username)
    {
        VppGovDemand demand = schemeMapper.selectDemandById(demandId);
        if (demand == null) throw new ServiceException("需求不存在");
        if (!"PLANNED".equals(demand.getStatus()) && !"DRAFT".equals(demand.getStatus()))
        {
            throw new ServiceException("仅草稿/已编制状态可下发");
        }
        VppControlPlan q = new VppControlPlan();
        q.setDemandId(demandId);
        List<VppControlPlan> plans = controlService.selectPlanList(q);
        if (plans == null || plans.isEmpty())
        {
            throw new ServiceException("尚无关联计划，请先按方案编制");
        }
        int n = 0;
        for (VppControlPlan p : plans)
        {
            if ("DRAFT".equals(p.getStatus()))
            {
                controlService.dispatchSim(p.getPlanId(), username);
                n++;
            }
        }
        if (n == 0)
        {
            throw new ServiceException("没有可下发的草稿计划，请先按方案编制");
        }
        demand.setStatus("DISPATCHED");
        demand.setUpdateBy(username);
        schemeMapper.updateDemand(demand);
        return n;
    }

    @Override
    @Transactional
    /** 一键执行：按方案编制 → 全量下发 → 汇总「调控成绩单」指标 */
    public Map<String, Object> executeDemand(Long demandId, String username)
    {
        long begin = System.currentTimeMillis();
        // 先取快照：planDemand/dispatchDemand 会推进需求状态，其中削峰目标不变但保留原值最稳妥
        VppGovDemand snapshot = schemeMapper.selectDemandById(demandId);
        if (snapshot == null) throw new ServiceException("需求不存在");
        // 需求级削峰目标：vpp_gov_demand.target_down_mw（vpp_control_plan 表没有该列，不能按计划聚合）
        BigDecimal targetMw = snapshot.getTargetDownMw() != null
            ? snapshot.getTargetDownMw() : BigDecimal.ZERO;

        int planCount;
        int dispatchCount;
        try
        {
            planCount = planDemand(demandId, username);
            dispatchCount = dispatchDemand(demandId, username);
        }
        catch (ServiceException e)
        {
            // 转成带「下一步」的业务提示，避免前端直接暴露底层异常
            throw new ServiceException(friendlyExecuteError(e.getMessage()));
        }
        long durationMs = System.currentTimeMillis() - begin;

        VppControlPlan q = new VppControlPlan();
        q.setDemandId(demandId);
        List<VppControlPlan> plans = controlService.selectPlanList(q);

        BigDecimal sumExecMw = BigDecimal.ZERO;
        BigDecimal execTargetMw = BigDecimal.ZERO;
        BigDecimal rateSum = BigDecimal.ZERO;
        BigDecimal netAmount = BigDecimal.ZERO;
        int rateCount = 0;
        Set<Integer> pointSet = new HashSet<>();
        if (plans != null)
        {
            for (VppControlPlan plan : plans)
            {
                VppControlExecution eq = new VppControlExecution();
                eq.setPlanId(plan.getPlanId());
                List<VppControlExecution> execs = controlService.selectExecutionList(eq);

                BigDecimal execTarget = BigDecimal.ZERO;
                BigDecimal planExec = BigDecimal.ZERO;
                if (execs != null)
                {
                    for (VppControlExecution exec : execs)
                    {
                        execTarget = execTarget.add(nvl(exec.getTargetDownMw()));
                        planExec = planExec.add(nvl(exec.getExecDownMw()));
                        if (exec.getPointIndex() != null)
                        {
                            pointSet.add(exec.getPointIndex());
                        }
                    }
                }
                // 执行口径的逐点累计值，用于算目标达成率
                execTargetMw = execTargetMw.add(execTarget);
                sumExecMw = sumExecMw.add(planExec);
                if (plan.getSuccessRate() != null)
                {
                    rateSum = rateSum.add(plan.getSuccessRate());
                    rateCount++;
                }

                VppSettlementItem sq = new VppSettlementItem();
                sq.setPlanId(plan.getPlanId());
                List<VppSettlementItem> settles = settlementMapper.selectList(sq);
                if (settles != null)
                {
                    for (VppSettlementItem item : settles)
                    {
                        netAmount = netAmount.add(nvl(item.getNetAmount()));
                    }
                }
            }
        }

        BigDecimal successRate = rateCount > 0
            ? rateSum.divide(BigDecimal.valueOf(rateCount), 2, RoundingMode.HALF_UP)
            : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        // 点位跨度：同一时刻会被多个户号分摊，必须按 distinct pointIndex 而非记录条数；
        // 没有执行记录时回退到需求的调控窗口点数
        int pointCount = !pointSet.isEmpty() ? pointSet.size()
            : Math.max(1, (snapshot.getEndPoint() != null ? snapshot.getEndPoint() : 83)
                - (snapshot.getStartPoint() != null ? snapshot.getStartPoint() : 72) + 1);
        // 单点口径：需求页 targetDownMw 是「每点目标」，这里必须折算成同一量纲才可比对
        // （否则需求页 1.25 MW、结果卡 15 MW 会被当场质疑）
        BigDecimal execMw = sumExecMw.divide(BigDecimal.valueOf(pointCount), 3, RoundingMode.HALF_UP);
        // 电量是逐点累计值：Σ(每点 MW) × 0.25h，与结算表、碳排同源。
        // 不要写成 execMw × 0.25 —— 那只算了一个点的电量，会少算 pointCount 倍
        BigDecimal execMwh = sumExecMw.multiply(QUARTER).setScale(3, RoundingMode.HALF_UP);
        // 与碳排页、成绩单共用同一个排放因子取值，避免同一电量算出两个减排量
        BigDecimal factor = carbonFactor.factor();
        BigDecimal reduceTco2 = execMwh.multiply(factor).setScale(3, RoundingMode.HALF_UP);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("demandId", demandId);
        out.put("demandNo", snapshot.getDemandNo());
        out.put("title", snapshot.getTitle());
        out.put("tradeDate", formatDay(snapshot.getTradeDate()));
        out.put("planCount", planCount);
        out.put("dispatchCount", dispatchCount);
        out.put("pointCount", pointCount);
        out.put("targetMw", targetMw.setScale(3, RoundingMode.HALF_UP));
        out.put("execMw", execMw);
        out.put("successRate", successRate);
        out.put("achieveRate", achieveRate(sumExecMw, execTargetMw));
        out.put("execMwh", execMwh);
        out.put("netAmount", netAmount.setScale(2, RoundingMode.HALF_UP));
        out.put("reduceTco2", reduceTco2);
        out.put("treeCount", treeCount(execMwh.multiply(factor)));
        out.put("durationMs", durationMs);
        return out;
    }

    @Override
    /** 分摊依据明细：按方案模式算一次分摊，解释每个户号分到多少、为什么 */
    public Map<String, Object> allocationDetail(Long demandId)
    {
        VppGovDemand demand = schemeMapper.selectDemandById(demandId);
        if (demand == null) throw new ServiceException("需求不存在");
        if (demand.getSchemeId() == null) throw new ServiceException("请先选择调控方案，再查看分摊依据");
        VppControlScheme scheme = schemeMapper.selectSchemeById(demand.getSchemeId());
        if (scheme == null) throw new ServiceException("调控方案不存在");
        if (demand.getTargetDownMw() == null || demand.getTargetDownMw().compareTo(BigDecimal.ZERO) <= 0)
        {
            throw new ServiceException("削峰目标必须大于 0");
        }

        Allocation allocation = computeAllocation(demand, scheme);
        BigDecimal target = demand.getTargetDownMw();

        List<Map<String, Object>> items = new ArrayList<>();
        BigDecimal capacityTotal = BigDecimal.ZERO;
        BigDecimal allocTotal = BigDecimal.ZERO;
        // 约束打勾汇总：total/pass/fail，供建议卡顶部三行打勾直接渲染
        int passCount = 0;
        int failCount = 0;
        for (VppMeter meter : allocation.meters)
        {
            // 与 allocate 的 usable 口径一致：只看可分摊容量 > 0 的户号
            BigDecimal cap = nvl(allocation.capacityByMeter.get(meter.getMeterId()));
            if (cap.compareTo(BigDecimal.ZERO) <= 0) continue;
            capacityTotal = capacityTotal.add(cap);
            BigDecimal got = nvl(allocation.alloc.get(meter.getMeterId()));
            // 与 planDemand 生成计划的 0.001 阈值一致，保证预览条数 == 实际生成计划数
            if (got.compareTo(ALLOC_MIN) < 0) continue;
            allocTotal = allocTotal.add(got);

            boolean fromFlex = Boolean.TRUE.equals(allocation.flexSource.get(meter.getMeterId()));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("meterId", meter.getMeterId());
            row.put("meterNo", meter.getMeterNo());
            row.put("meterName", meter.getMeterName());
            row.put("customerName", meter.getCustomerName());
            row.put("resourceType", meter.getResourceType());
            row.put("capacityMw", cap.setScale(3, RoundingMode.HALF_UP));
            row.put("fromFlex", fromFlex);
            row.put("basis", fromFlex ? "已提交可调能力申报" : "户号最大可下调");
            row.put("weight", share(got, target));
            row.put("allocatedMw", got.setScale(3, RoundingMode.HALF_UP));
            row.put("capped", got.compareTo(cap) >= 0);

            // 三条约束打勾 + 不通过原因（只展示与记录原因，不真的把分配置 0，见 checkConstraints 注释）
            Map<String, Object> constraints = checkConstraints(meter, cap, got);
            // 原因串只在行上暴露一次，constraints 里只留三个布尔量与其说明
            Object rejectReason = constraints.remove("rejectReason");
            boolean blocked = !(Boolean.TRUE.equals(constraints.get("bandOk"))
                && Boolean.TRUE.equals(constraints.get("tempOk"))
                && Boolean.TRUE.equals(constraints.get("socOk")));
            row.put("constraints", constraints);
            row.put("blocked", Boolean.valueOf(blocked));
            row.put("rejectReason", rejectReason);
            if (blocked)
            {
                failCount++;
            }
            else
            {
                passCount++;
            }
            items.add(row);
        }
        // 分得多的排前面，便于解释优先级
        items.sort(Comparator.comparing(
            (Map<String, Object> r) -> (BigDecimal) r.get("allocatedMw")).reversed());

        int startPoint = demand.getStartPoint() != null ? demand.getStartPoint() : allocation.startPoint;
        int endPoint = demand.getEndPoint() != null ? demand.getEndPoint() : allocation.endPoint;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("demandId", demand.getDemandId());
        out.put("demandNo", demand.getDemandNo());
        out.put("title", demand.getTitle());
        out.put("tradeDate", formatDay(demand.getTradeDate()));
        out.put("schemeId", scheme.getSchemeId());
        out.put("schemeName", scheme.getSchemeName());
        out.put("mode", allocation.mode);
        out.put("allocationEngine", allocation.aiPpoUsed ? "PPO" : ("AI_PPO".equals(allocation.mode) ? "RULE_FALLBACK" : "RULE"));
        out.put("aiPpoUsed", Boolean.valueOf(allocation.aiPpoUsed));
        out.put("allocationNote", allocation.aiPpoUsed
            ? "安全约束 PPO 已根据负荷、储能、充电、光伏资源组协同分配"
            : ("AI_PPO".equals(allocation.mode)
                ? "PPO 服务不可用或结果不可行，已回退均衡分摊"
                : "按方案规则分摊"));
        out.put("startPoint", startPoint);
        out.put("endPoint", endPoint);
        out.put("startTime", pointLabel(startPoint));
        out.put("endTime", pointLabel(endPoint));
        out.put("targetMw", target.setScale(3, RoundingMode.HALF_UP));
        out.put("capacityTotalMw", capacityTotal.setScale(3, RoundingMode.HALF_UP));
        out.put("allocTotalMw", allocTotal.setScale(3, RoundingMode.HALF_UP));
        out.put("plannedCount", items.size());
        Map<String, Object> constraintsSummary = new LinkedHashMap<>();
        constraintsSummary.put("total", items.size());
        constraintsSummary.put("pass", passCount);
        constraintsSummary.put("fail", failCount);
        out.put("constraintsSummary", constraintsSummary);
        out.put("items", items);
        return out;
    }

    /**
     * 分摊计算公共段：取户号资源 → 解析可调能力 → 按方案模式分摊。
     * 编制计划（planDemand）与分摊明细预览（allocationDetail）共用，保证口径一致。
     */
    private Allocation computeAllocation(VppGovDemand demand, VppControlScheme scheme)
    {
        int start = demand.getStartPoint() != null ? demand.getStartPoint() : 72;
        int end = demand.getEndPoint() != null ? demand.getEndPoint() : 83;

        VppMeter mq = new VppMeter();
        mq.setStatus("0");
        List<VppMeter> meters = meterMapper.selectVppMeterList(mq);
        if (meters == null || meters.isEmpty())
        {
            throw new ServiceException("暂无可用户号资源，请先初始化演示数据");
        }

        Map<Long, Boolean> flexSource = new HashMap<>();
        Map<Long, BigDecimal> capacityByMeter = resolveCapacities(
            meters, demand.getTradeDate(), start, end, flexSource);
        boolean anyCap = capacityByMeter.values().stream()
            .anyMatch(c -> c != null && c.compareTo(BigDecimal.ZERO) > 0);
        if (!anyCap)
        {
            throw new ServiceException("无可分摊容量：请先在「可调能力申报」提交当日申报，或检查户号最大可下调");
        }

        String mode = StringUtils.isEmpty(scheme.getAllocMode()) ? "BALANCED" : scheme.getAllocMode().trim().toUpperCase();
        boolean aiPpoUsed = false;
        Map<Long, BigDecimal> alloc;
        if ("AI_PPO".equals(mode))
        {
            // PPO 负责资源类型级决策，再按各户号可调能力拆分；推理服务异常时回退均衡规则。
            alloc = ppoAllocationClient.allocate(meters, capacityByMeter,
                demand.getTargetDownMw(), start);
            aiPpoUsed = alloc != null && !alloc.isEmpty();
            if (!aiPpoUsed)
            {
                alloc = allocate(meters, capacityByMeter, demand.getTargetDownMw(), "BALANCED");
            }
        }
        else
        {
            alloc = allocate(meters, capacityByMeter, demand.getTargetDownMw(), mode);
        }
        if (alloc.isEmpty())
        {
            throw new ServiceException("无可分摊容量：请先提交可调能力申报，或检查户号最大可下调能力");
        }

        Allocation result = new Allocation();
        result.alloc = alloc;
        result.capacityByMeter = capacityByMeter;
        result.flexSource = flexSource;
        result.meters = meters;
        result.startPoint = start;
        result.endPoint = end;
        result.mode = mode;
        result.aiPpoUsed = aiPpoUsed;
        return result;
    }

    /** 一键执行失败时的友好提示：给出明确的下一步动作 */
    private String friendlyExecuteError(String message)
    {
        String msg = StringUtils.isEmpty(message) ? "" : message;
        if (msg.contains("无可分摊容量") || msg.contains("暂无可用户号资源"))
        {
            return "暂无可分摊容量：请先在「可调能力申报」提交当日申报，或检查户号最大可下调能力";
        }
        if (msg.contains("请先选择调控方案"))
        {
            return "请先在需求里选择调控方案，再执行一键演示";
        }
        return "一键执行未完成：" + msg;
    }

    private static BigDecimal nvl(BigDecimal v)
    {
        return v == null ? BigDecimal.ZERO : v;
    }

    /** 占比：got/target，保留 4 位；目标为 0 时返回 0 */
    private static BigDecimal share(BigDecimal got, BigDecimal target)
    {
        if (target == null || target.compareTo(BigDecimal.ZERO) <= 0)
        {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return nvl(got).divide(target, 4, RoundingMode.HALF_UP);
    }

    /** 等效植树棵数：tCO2 / 0.018（与碳排页 VppCarbonServiceImpl、成绩单同一舍入口径） */
    private static int treeCount(BigDecimal tco2)
    {
        BigDecimal v = tco2 == null ? BigDecimal.ZERO : tco2;
        if (v.compareTo(BigDecimal.ZERO) <= 0)
        {
            return 0;
        }
        return v.divide(TREE_TCO2, 0, RoundingMode.HALF_UP).intValue();
    }

    /** 目标达成率（电量口径）：ΣexecDownMw / ΣtargetDownMw × 100，保留 1 位；分母为 0 时返回 0 */
    private static BigDecimal achieveRate(BigDecimal execMw, BigDecimal targetMw)
    {
        BigDecimal target = nvl(targetMw);
        if (target.compareTo(BigDecimal.ZERO) <= 0)
        {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return nvl(execMw).multiply(new BigDecimal("100"))
            .divide(target, 1, RoundingMode.HALF_UP);
    }

    /** 96 点转时刻：72→18:00、83→20:45（与前端 pointToLabel 一致） */
    private static String pointLabel(int point)
    {
        int p = point < 0 ? 0 : (point > 95 ? 95 : point);
        return String.format("%02d:%02d", p / 4, (p % 4) * 15);
    }

    private static String formatDay(Date date)
    {
        return date == null ? null : new SimpleDateFormat("yyyy-MM-dd").format(date);
    }

    /** 分摊计算中间结果 */
    private static class Allocation
    {
        Map<Long, BigDecimal> alloc;
        Map<Long, BigDecimal> capacityByMeter;
        Map<Long, Boolean> flexSource;
        List<VppMeter> meters;
        int startPoint;
        int endPoint;
        String mode;
        boolean aiPpoUsed;
    }

    /**
     * 分摊容量：优先用交易日已提交可调申报在调控窗口内的（最大−最小）均值；
     * 无申报时回退户号 max_down / 聚合容量比例。
     * flexSource 记录哪些户号实际用了申报能力。
     */
    private Map<Long, BigDecimal> resolveCapacities(List<VppMeter> meters, Date tradeDate, int start, int end,
        Map<Long, Boolean> flexSource)
    {
        Map<Long, BigDecimal> out = new HashMap<>();
        for (VppMeter meter : meters)
        {
            BigDecimal flexAvg = flexService.selectSubmittedWindowDownAvg(
                meter.getMeterId(), tradeDate, start, end);
            if (flexAvg != null)
            {
                out.put(meter.getMeterId(), flexAvg);
                flexSource.put(meter.getMeterId(), Boolean.TRUE);
            }
            else
            {
                out.put(meter.getMeterId(), meterCapacity(meter));
                flexSource.put(meter.getMeterId(), Boolean.FALSE);
            }
        }
        return out;
    }

    /** 分摊算法：BALANCED 按能力比例；*_FIRST 按资源类型优先填满 */
    private Map<Long, BigDecimal> allocate(List<VppMeter> meters, Map<Long, BigDecimal> capacityByMeter,
        BigDecimal target, String mode)
    {
        String m = mode == null ? "BALANCED" : mode;
        List<VppMeter> usable = new ArrayList<>();
        for (VppMeter meter : meters)
        {
            BigDecimal cap = capacityByMeter.getOrDefault(meter.getMeterId(), BigDecimal.ZERO);
            if (cap.compareTo(BigDecimal.ZERO) > 0)
            {
                usable.add(meter);
            }
        }
        if (usable.isEmpty()) return new HashMap<>();

        Comparator<VppMeter> byCap = Comparator.comparing(
            (VppMeter x) -> capacityByMeter.getOrDefault(x.getMeterId(), BigDecimal.ZERO)).reversed();

        // priority tiers by mode
        Comparator<VppMeter> cmp;
        if ("INDUSTRY_FIRST".equals(m))
        {
            cmp = Comparator.comparingInt((VppMeter x) -> typeRank(x, "LOAD")).thenComparing(byCap);
        }
        else if ("STORAGE_FIRST".equals(m))
        {
            cmp = Comparator.comparingInt((VppMeter x) -> typeRank(x, "STORAGE")).thenComparing(byCap);
        }
        else if ("CHARGE_FIRST".equals(m))
        {
            cmp = Comparator.comparingInt((VppMeter x) -> typeRank(x, "CHARGE")).thenComparing(byCap);
        }
        else if ("CONSUME_FIRST".equals(m))
        {
            // 消纳优先：可调负荷/充电 → 储能 → 其他 → 光伏垫后（见 consumeRank 注释）
            cmp = Comparator.comparingInt((VppMeter x) -> consumeRank(x)).thenComparing(byCap);
        }
        else
        {
            // balanced / PRICE_WEIGHT：户号间按能力比例分摊。
            // PRICE_WEIGHT 的"按电价加权"发生在下一个层级——生成逐点目标时
            // （VppControlServiceImpl.createPlanForMeter），户号间仍是按能力比例。
            return proportional(usable, capacityByMeter, target);
        }

        usable.sort(cmp);
        Map<Long, BigDecimal> out = new HashMap<>();
        BigDecimal remain = target;
        for (VppMeter meter : usable)
        {
            if (remain.compareTo(BigDecimal.ZERO) <= 0) break;
            BigDecimal cap = capacityByMeter.getOrDefault(meter.getMeterId(), BigDecimal.ZERO);
            BigDecimal take = remain.min(cap).setScale(3, RoundingMode.HALF_UP);
            if (take.compareTo(BigDecimal.ZERO) > 0)
            {
                out.put(meter.getMeterId(), take);
                remain = remain.subtract(take);
            }
        }
        return out;
    }

    private Map<Long, BigDecimal> proportional(List<VppMeter> usable, Map<Long, BigDecimal> capacityByMeter,
        BigDecimal target)
    {
        BigDecimal sum = BigDecimal.ZERO;
        for (VppMeter m : usable)
        {
            sum = sum.add(capacityByMeter.getOrDefault(m.getMeterId(), BigDecimal.ZERO));
        }
        Map<Long, BigDecimal> out = new HashMap<>();
        if (sum.compareTo(BigDecimal.ZERO) <= 0) return out;
        BigDecimal assigned = BigDecimal.ZERO;
        for (int i = 0; i < usable.size(); i++)
        {
            VppMeter meter = usable.get(i);
            BigDecimal cap = capacityByMeter.getOrDefault(meter.getMeterId(), BigDecimal.ZERO);
            BigDecimal share;
            if (i == usable.size() - 1)
            {
                share = target.subtract(assigned).min(cap);
                if (share.compareTo(BigDecimal.ZERO) < 0) share = BigDecimal.ZERO;
            }
            else
            {
                share = target.multiply(cap).divide(sum, 3, RoundingMode.HALF_UP);
                share = share.min(cap);
            }
            if (share.compareTo(BigDecimal.ZERO) > 0)
            {
                out.put(meter.getMeterId(), share.setScale(3, RoundingMode.HALF_UP));
                assigned = assigned.add(share);
            }
        }
        return out;
    }

    private BigDecimal meterCapacity(VppMeter meter)
    {
        if (meter.getMaxDownMw() != null && meter.getMaxDownMw().compareTo(BigDecimal.ZERO) > 0)
        {
            return meter.getMaxDownMw();
        }
        if (meter.getAggregateMw() != null)
        {
            return meter.getAggregateMw().multiply(new BigDecimal("0.2")).setScale(3, RoundingMode.HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    /** lower rank = higher priority for preferred type */
    private int typeRank(VppMeter meter, String preferred)
    {
        String t = meter.getResourceType() == null ? "" : meter.getResourceType();
        if (preferred.equals(t)) return 0;
        if ("LOAD".equals(preferred) && "LOAD".equals(t)) return 0;
        // 光伏刻意垫后（rank 3）：削峰时优先动可调负荷/储能/充电，
        // 只有在前面几类资源不够时才限发光伏。若把光伏排在前面，
        // 叙事就变成"为了降负荷把绿电丢掉"，与"源荷储协同、优先消纳绿电"的主线相悖。
        if ("PV".equals(t)) return 3;
        return 1;
    }

    /**
     * CONSUME_FIRST（消纳优先）的分层顺序：数字越小越先被调用。
     * 0 可调负荷 LOAD + 充电设施 CHARGE：需求响应最成熟、对用户生产影响最小，先调；
     * 1 储能 STORAGE：放电响应快，但受 SOC 约束，作为第二梯队补充；
     * 2 其他：未归类资源；
     * 3 光伏 PV：限发是最后手段，只有在前三类不够时才动，避免为降负荷丢弃绿电。
     */
    private static int consumeRank(VppMeter meter)
    {
        String t = meter.getResourceType() == null ? "" : meter.getResourceType();
        if ("LOAD".equals(t) || "CHARGE".equals(t)) return 0;
        if ("STORAGE".equals(t)) return 1;
        if ("PV".equals(t)) return 3;
        return 2;
    }

    /**
     * 三条约束打勾：申报带宽 / 空调温度上限 / 储能 SOC 下限。
     *
     * 重要边界：这一层是「可解释的校验展示」——只给出打勾结果与不满足原因，
     * 不会真的把该户号分配置 0。原因：真正的硬约束已经由
     * VppControlServiceImpl.createPlanForMeter 里的申报带宽截断保证；
     * 若在这里归零，需求总量会分不下去，破坏现有编制/下发主流程。
     */
    private Map<String, Object> checkConstraints(VppMeter meter, BigDecimal cap, BigDecimal got)
    {
        Map<String, Object> c = new LinkedHashMap<>();
        String type = meter.getResourceType() == null ? "" : meter.getResourceType();
        List<VppDevice> devices = deviceMapper.selectByMeterId(meter.getMeterId());

        // ① 申报带宽：分得 MW 不得超过该户号在调控窗口内的可调带宽（capacityMw）
        boolean bandOk = got.compareTo(cap.add(EPS)) <= 0;
        c.put("bandOk", Boolean.valueOf(bandOk));

        // ② 空调温度上限：仅对 LOAD 且含 AC 类设备的户号校验，当前设定温度不得超过台账上限
        boolean acRelated = false;
        BigDecimal tempMax = null;
        BigDecimal tempNow = null;
        if ("LOAD".equals(type))
        {
            String meterSub = meter.getDeviceSubtype() == null ? "" : meter.getDeviceSubtype();
            if (meterSub.contains("AC"))
            {
                acRelated = true;
            }
            if (devices != null)
            {
                for (VppDevice d : devices)
                {
                    String sub = d.getDeviceSubtype() == null ? "" : d.getDeviceSubtype();
                    if (!sub.contains("AC"))
                    {
                        continue;
                    }
                    acRelated = true;
                    // 取最严的上限、最高的当前设定值：只要有一台越界就判不通过
                    if (d.getSetpointMax() != null
                        && (tempMax == null || d.getSetpointMax().compareTo(tempMax) < 0))
                    {
                        tempMax = d.getSetpointMax();
                    }
                    if (d.getSetpointDefault() != null
                        && (tempNow == null || d.getSetpointDefault().compareTo(tempNow) > 0))
                    {
                        tempNow = d.getSetpointDefault();
                    }
                }
            }
            // 设备台账没登记时回退到户号级台账
            if (tempMax == null) tempMax = meter.getSetpointMax();
            if (tempNow == null) tempNow = meter.getSetpointDefault();
        }
        boolean tempOk = true;
        boolean tempSkipped = false;
        String tempNote = null;
        if (!"LOAD".equals(type) || !acRelated)
        {
            tempSkipped = true;
            tempNote = "非空调类负荷，不适用温度上限约束";
        }
        else if (tempMax == null)
        {
            tempSkipped = true;
            tempNote = "台账未登记温度上限";
        }
        else if (tempNow != null && tempNow.compareTo(tempMax.add(EPS)) > 0)
        {
            tempOk = false;
            tempNote = "当前设定温度 " + tempNow.stripTrailingZeros().toPlainString()
                + "℃ 超过上限 " + tempMax.stripTrailingZeros().toPlainString() + "℃";
        }
        c.put("tempOk", Boolean.valueOf(tempOk));
        c.put("tempOkSkipped", Boolean.valueOf(tempSkipped));
        c.put("tempNote", tempNote);

        // ③ 储能 SOC 下限：仅对 STORAGE 校验，当前 SOC 不得低于台账下限
        BigDecimal socMin = null;
        BigDecimal socNow = null;
        if ("STORAGE".equals(type))
        {
            if (devices != null)
            {
                for (VppDevice d : devices)
                {
                    if (d.getSocMinPct() != null
                        && (socMin == null || d.getSocMinPct().compareTo(socMin) > 0))
                    {
                        socMin = d.getSocMinPct();
                    }
                    if (d.getSocPct() != null
                        && (socNow == null || d.getSocPct().compareTo(socNow) < 0))
                    {
                        socNow = d.getSocPct();
                    }
                }
            }
            if (socMin == null) socMin = meter.getSocMinPct();
        }
        boolean socOk = true;
        boolean socSkipped = false;
        String socNote = null;
        if (!"STORAGE".equals(type))
        {
            socSkipped = true;
            socNote = "非储能资源，不适用 SOC 下限约束";
        }
        else if (socMin == null)
        {
            socSkipped = true;
            socNote = "台账未登记 SOC 下限";
        }
        else if (socNow == null)
        {
            socSkipped = true;
            socNote = "台账未登记当前 SOC";
        }
        else if (socNow.compareTo(socMin.subtract(EPS)) < 0)
        {
            socOk = false;
            socNote = "当前 SOC " + socNow.stripTrailingZeros().toPlainString()
                + "% 低于下限 " + socMin.stripTrailingZeros().toPlainString() + "%";
        }
        c.put("socOk", Boolean.valueOf(socOk));
        c.put("socOkSkipped", Boolean.valueOf(socSkipped));
        c.put("socNote", socNote);

        // 不通过原因汇总：一行中文串，通过时为 null
        StringBuilder reason = new StringBuilder();
        if (!bandOk)
        {
            reason.append("超出申报带宽：分得 ").append(got.setScale(3, RoundingMode.HALF_UP))
                .append(" MW > 可调 ").append(cap.setScale(3, RoundingMode.HALF_UP)).append(" MW");
        }
        if (!tempOk && tempNote != null)
        {
            if (reason.length() > 0) reason.append("；");
            reason.append(tempNote);
        }
        if (!socOk && socNote != null)
        {
            if (reason.length() > 0) reason.append("；");
            reason.append(socNote);
        }
        c.put("rejectReason", reason.length() == 0 ? null : reason.toString());
        return c;
    }
}

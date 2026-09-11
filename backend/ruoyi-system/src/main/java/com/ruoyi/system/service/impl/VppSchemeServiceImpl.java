package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.domain.VppControlScheme;
import com.ruoyi.system.domain.VppGovDemand;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.mapper.VppSchemeMapper;
import com.ruoyi.system.service.IVppControlService;
import com.ruoyi.system.service.IVppSchemeService;

/**
 * VPP-电网调控/方案业务。
 * planDemand：按方案 allocMode 分摊目标 MW 并批量创建计划；
 * dispatchDemand：对关联草稿计划逐个模拟下发。
 */
@Service
public class VppSchemeServiceImpl implements IVppSchemeService
{
    @Autowired
    private VppSchemeMapper schemeMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Autowired
    private IVppControlService controlService;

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
        VppGovDemand demand = schemeMapper.selectDemandById(demandId);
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

        VppMeter mq = new VppMeter();
        mq.setStatus("0");
        List<VppMeter> meters = meterMapper.selectVppMeterList(mq);
        if (meters == null || meters.isEmpty())
        {
            throw new ServiceException("暂无可用户号资源，请先初始化演示数据");
        }

        Map<Long, BigDecimal> alloc = allocate(meters, demand.getTargetDownMw(), scheme.getAllocMode());
        if (alloc.isEmpty())
        {
            throw new ServiceException("无可分摊容量，请检查户号最大可下调能力");
        }

        int created = 0;
        // sort keys for stable planNo ordering when timestamps collide
        List<Map.Entry<Long, BigDecimal>> entries = new ArrayList<>(alloc.entrySet());
        entries.sort(Map.Entry.comparingByKey());
        for (Map.Entry<Long, BigDecimal> e : entries)
        {
            if (e.getValue().compareTo(new BigDecimal("0.001")) < 0) continue;
            VppControlPlan plan = new VppControlPlan();
            plan.setMeterId(e.getKey());
            plan.setTradeDate(demand.getTradeDate());
            plan.setStartPoint(demand.getStartPoint());
            plan.setEndPoint(demand.getEndPoint());
            plan.setTargetDownMw(e.getValue());
            plan.setDemandId(demandId);
            plan.setPlanName(demand.getTitle() + " · 分摊");
            plan.setRemark("scheme=" + scheme.getSchemeCode() + ";demand=" + demand.getDemandNo());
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

    /** 分摊算法：BALANCED 按能力比例；*_FIRST 按资源类型优先填满 */
    private Map<Long, BigDecimal> allocate(List<VppMeter> meters, BigDecimal target, String mode)
    {
        String m = mode == null ? "BALANCED" : mode;
        List<VppMeter> usable = new ArrayList<>();
        for (VppMeter meter : meters)
        {
            BigDecimal cap = capacity(meter);
            if (cap.compareTo(BigDecimal.ZERO) > 0)
            {
                usable.add(meter);
            }
        }
        if (usable.isEmpty()) return new HashMap<>();

        // priority tiers by mode
        Comparator<VppMeter> cmp;
        if ("INDUSTRY_FIRST".equals(m))
        {
            cmp = Comparator.comparingInt((VppMeter x) -> typeRank(x, "LOAD")).thenComparing(this::capacity).reversed();
        }
        else if ("STORAGE_FIRST".equals(m))
        {
            cmp = Comparator.comparingInt((VppMeter x) -> typeRank(x, "STORAGE")).thenComparing(this::capacity).reversed();
        }
        else if ("CHARGE_FIRST".equals(m))
        {
            cmp = Comparator.comparingInt((VppMeter x) -> typeRank(x, "CHARGE")).thenComparing(this::capacity).reversed();
        }
        else
        {
            // balanced: proportional
            return proportional(usable, target);
        }

        usable.sort(cmp);
        Map<Long, BigDecimal> out = new HashMap<>();
        BigDecimal remain = target;
        for (VppMeter meter : usable)
        {
            if (remain.compareTo(BigDecimal.ZERO) <= 0) break;
            BigDecimal cap = capacity(meter);
            BigDecimal take = remain.min(cap).setScale(3, RoundingMode.HALF_UP);
            if (take.compareTo(BigDecimal.ZERO) > 0)
            {
                out.put(meter.getMeterId(), take);
                remain = remain.subtract(take);
            }
        }
        return out;
    }

    private Map<Long, BigDecimal> proportional(List<VppMeter> usable, BigDecimal target)
    {
        BigDecimal sum = BigDecimal.ZERO;
        for (VppMeter m : usable) sum = sum.add(capacity(m));
        Map<Long, BigDecimal> out = new HashMap<>();
        if (sum.compareTo(BigDecimal.ZERO) <= 0) return out;
        BigDecimal assigned = BigDecimal.ZERO;
        for (int i = 0; i < usable.size(); i++)
        {
            VppMeter meter = usable.get(i);
            BigDecimal share;
            if (i == usable.size() - 1)
            {
                share = target.subtract(assigned).min(capacity(meter));
                if (share.compareTo(BigDecimal.ZERO) < 0) share = BigDecimal.ZERO;
            }
            else
            {
                share = target.multiply(capacity(meter)).divide(sum, 3, RoundingMode.HALF_UP);
                share = share.min(capacity(meter));
            }
            if (share.compareTo(BigDecimal.ZERO) > 0)
            {
                out.put(meter.getMeterId(), share.setScale(3, RoundingMode.HALF_UP));
                assigned = assigned.add(share);
            }
        }
        return out;
    }

    private BigDecimal capacity(VppMeter meter)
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
        if ("PV".equals(t)) return 3;
        return 1;
    }
}

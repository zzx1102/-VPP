package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppControlExecution;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.domain.VppControlPlanItem;
import com.ruoyi.system.domain.VppControlScheme;
import com.ruoyi.system.domain.VppDevice;
import com.ruoyi.system.domain.VppGovDemand;
import com.ruoyi.system.domain.VppLoadPoint;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.mapper.VppControlMapper;
import com.ruoyi.system.mapper.VppDeviceMapper;
import com.ruoyi.system.mapper.VppLoadPointMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.mapper.VppSchemeMapper;
import com.ruoyi.system.service.IVppControlService;
import com.ruoyi.system.service.IVppFlexService;
import com.ruoyi.system.service.IVppLoadService;
import com.ruoyi.system.service.IVppSettlementService;

/**
 * VPP-调控计划业务。
 * createPlan：按时段点生成明细；dispatchSim：模拟执行率、写回调控后负荷、触发结算。
 */
@Service
public class VppControlServiceImpl implements IVppControlService
{
    @Autowired
    private VppControlMapper controlMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Autowired
    private VppDeviceMapper deviceMapper;

    @Autowired
    private VppSchemeMapper schemeMapper;

    @Autowired
    private VppLoadPointMapper loadPointMapper;

    @Autowired
    private IVppLoadService loadService;

    @Autowired
    private IVppSettlementService settlementService;

    @Autowired
    private IVppFlexService flexService;

    @Override
    public List<VppControlPlan> selectPlanList(VppControlPlan query)
    {
        return controlMapper.selectPlanList(query);
    }

    @Override
    public VppControlPlan selectPlanById(Long planId)
    {
        VppControlPlan plan = controlMapper.selectPlanById(planId);
        if (plan != null)
        {
            plan.setItems(controlMapper.selectPlanItems(planId));
            fillParticipateDevices(plan);
            fillItemDeviceLabels(plan);
            fillBuildNote(plan);
        }
        return plan;
    }

    @Override
    @Transactional
    /** create draft plan(s); with deviceIds may create one plan per meter */
    public int createPlan(VppControlPlan plan)
    {
        if (plan.getTradeDate() == null)
        {
            throw new ServiceException("please set trade date");
        }
        List<Long> deviceIds = plan.getDeviceIds();
        if (deviceIds != null && !deviceIds.isEmpty())
        {
            return createPlansByDevices(plan, deviceIds);
        }
        if (plan.getMeterId() == null)
        {
            throw new ServiceException("please select meter or devices");
        }
        return createPlanForMeter(plan, null, plan.getTargetDownMw());
    }

    private int createPlansByDevices(VppControlPlan base, List<Long> deviceIds)
    {
        Map<Long, List<VppDevice>> byMeter = new HashMap<>();
        for (Long id : deviceIds)
        {
            if (id == null) continue;
            VppDevice d = deviceMapper.selectVppDeviceById(id);
            if (d == null || !"0".equals(StringUtils.nvl(d.getStatus(), "0")))
            {
                throw new ServiceException("device not found: " + id);
            }
            byMeter.computeIfAbsent(d.getMeterId(), k -> new ArrayList<>()).add(d);
        }
        if (byMeter.isEmpty())
        {
            throw new ServiceException("no valid devices");
        }

        BigDecimal totalTarget = base.getTargetDownMw();
        BigDecimal weightAll = BigDecimal.ZERO;
        Map<Long, BigDecimal> meterWeight = new HashMap<>();
        for (Map.Entry<Long, List<VppDevice>> e : byMeter.entrySet())
        {
            BigDecimal w = BigDecimal.ZERO;
            for (VppDevice d : e.getValue())
            {
                BigDecimal part = d.getMaxDownMw() != null && d.getMaxDownMw().compareTo(BigDecimal.ZERO) > 0
                    ? d.getMaxDownMw()
                    : (d.getRatedMw() != null && d.getRatedMw().compareTo(BigDecimal.ZERO) > 0 ? d.getRatedMw() : BigDecimal.ONE);
                w = w.add(part);
            }
            meterWeight.put(e.getKey(), w);
            weightAll = weightAll.add(w);
        }

        int totalItems = 0;
        int idx = 0;
        for (Map.Entry<Long, List<VppDevice>> e : byMeter.entrySet())
        {
            Long meterId = e.getKey();
            List<VppDevice> devices = e.getValue();
            BigDecimal meterTarget;
            if (totalTarget != null && totalTarget.compareTo(BigDecimal.ZERO) > 0 && weightAll.compareTo(BigDecimal.ZERO) > 0)
            {
                meterTarget = totalTarget.multiply(meterWeight.get(meterId)).divide(weightAll, 3, RoundingMode.HALF_UP);
            }
            else
            {
                meterTarget = meterWeight.get(meterId);
            }

            StringBuilder codes = new StringBuilder();
            for (VppDevice d : devices)
            {
                if (codes.length() > 0) codes.append(',');
                codes.append(d.getDeviceCode());
            }
            String remark = "devices:" + codes;
            if (remark.length() > 200) remark = remark.substring(0, 200);

            VppControlPlan plan = new VppControlPlan();
            plan.setTradeDate(base.getTradeDate());
            plan.setStartPoint(base.getStartPoint());
            plan.setEndPoint(base.getEndPoint());
            plan.setDirection(base.getDirection());
            plan.setDemandId(base.getDemandId());
            plan.setCreateBy(base.getCreateBy());
            plan.setMeterId(meterId);
            plan.setTargetDownMw(meterTarget);
            plan.setRemark(remark);
            if (StringUtils.isNotEmpty(base.getPlanName()) && byMeter.size() == 1)
            {
                plan.setPlanName(base.getPlanName());
            }
            else if (StringUtils.isNotEmpty(base.getPlanName()))
            {
                plan.setPlanName(base.getPlanName() + "-" + (++idx));
            }
            else
            {
                idx++;
            }
            String ts = new SimpleDateFormat("yyyyMMddHHmmssSSS").format(new Date());
            plan.setPlanNo("CP" + ts + "M" + meterId + "N" + idx);
            totalItems += createPlanForMeter(plan, devices, meterTarget);
        }
        return totalItems;
    }

    private int createPlanForMeter(VppControlPlan plan, List<VppDevice> devices, BigDecimal targetOverride)
    {
        if (plan.getMeterId() == null || plan.getTradeDate() == null)
        {
            throw new ServiceException("please select meter and trade date");
        }
        VppMeter meter = meterMapper.selectVppMeterById(plan.getMeterId());
        if (meter == null)
        {
            throw new ServiceException("meter not found");
        }
        int start = plan.getStartPoint() != null ? plan.getStartPoint() : 72;
        int end = plan.getEndPoint() != null ? plan.getEndPoint() : 83;
        if (start < 0) start = 0;
        if (end > 95) end = 95;
        if (end < start) throw new ServiceException("invalid time range points");

        BigDecimal target = targetOverride != null ? targetOverride : plan.getTargetDownMw();
        if (target == null || target.compareTo(BigDecimal.ZERO) <= 0)
        {
            target = meter.getMaxDownMw() != null && meter.getMaxDownMw().compareTo(BigDecimal.ZERO) > 0
                ? meter.getMaxDownMw()
                : (meter.getAggregateMw() != null
                    ? meter.getAggregateMw().multiply(new BigDecimal("0.2")).setScale(3, RoundingMode.HALF_UP)
                    : new BigDecimal("0.100"));
        }

        if (StringUtils.isEmpty(plan.getPlanNo()))
        {
            String ts = new SimpleDateFormat("yyyyMMddHHmmssSSS").format(new Date());
            Long mid = plan.getMeterId() != null ? plan.getMeterId() : 0L;
            plan.setPlanNo("CP" + ts + "M" + mid);
        }
        if (StringUtils.isEmpty(plan.getPlanName()))
        {
            String suffix = "";
            if (devices != null && !devices.isEmpty())
            {
                suffix = " x" + devices.size();
            }
            plan.setPlanName(meter.getMeterName() + " peak-shave" + suffix);
        }
        if (StringUtils.isEmpty(plan.getDirection()))
        {
            plan.setDirection("DOWN");
        }
        if (StringUtils.isEmpty(plan.getRemark()) && devices != null && !devices.isEmpty())
        {
            StringBuilder codes = new StringBuilder("devices:");
            for (int i = 0; i < devices.size(); i++)
            {
                if (i > 0) codes.append(',');
                codes.append(devices.get(i).getDeviceCode());
            }
            String remark = codes.toString();
            plan.setRemark(remark.length() > 200 ? remark.substring(0, 200) : remark);
        }
        // 方案分摊创建时未带设备：自动挂上该户号下设备编码，详情可展示真实设备名
        if (devices == null || devices.isEmpty())
        {
            List<VppDevice> meterDevices = deviceMapper.selectByMeterId(plan.getMeterId());
            if (meterDevices != null && !meterDevices.isEmpty())
            {
                StringBuilder codes = new StringBuilder("devices:");
                for (int i = 0; i < meterDevices.size(); i++)
                {
                    if (i > 0) codes.append(',');
                    codes.append(meterDevices.get(i).getDeviceCode());
                }
                String devicePart = codes.toString();
                String old = plan.getRemark();
                if (StringUtils.isEmpty(old))
                {
                    plan.setRemark(devicePart.length() > 200 ? devicePart.substring(0, 200) : devicePart);
                }
                else if (!old.startsWith("devices:"))
                {
                    String merged = devicePart + ";" + old;
                    plan.setRemark(merged.length() > 200 ? merged.substring(0, 200) : merged);
                }
            }
        }
        plan.setStatus("DRAFT");
        controlMapper.insertPlan(plan);

        // 有已提交可调申报时，各点目标不超过该点（最大功率−最小功率）可调空间
        Map<Integer, BigDecimal> flexDown = flexService.selectSubmittedDownByPoint(
            plan.getMeterId(), plan.getTradeDate());

        List<VppControlPlanItem> items = new ArrayList<>();
        for (int i = start; i <= end; i++)
        {
            BigDecimal pointTarget = target;
            if (flexDown != null && !flexDown.isEmpty())
            {
                BigDecimal cap = flexDown.get(i);
                if (cap != null)
                {
                    pointTarget = target.min(cap).max(BigDecimal.ZERO).setScale(3, RoundingMode.HALF_UP);
                }
                else
                {
                    pointTarget = BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
                }
            }
            VppControlPlanItem item = new VppControlPlanItem();
            item.setPlanId(plan.getPlanId());
            item.setMeterId(plan.getMeterId());
            item.setPointIndex(i);
            item.setTargetDownMw(pointTarget);
            items.add(item);
        }
        return controlMapper.batchInsertPlanItems(items);
    }

    @Override
    @Transactional
    public int updatePlanItemTargets(Long planId, List<VppControlPlanItem> items, String username)
    {
        VppControlPlan plan = controlMapper.selectPlanById(planId);
        if (plan == null)
        {
            throw new ServiceException("调控计划不存在");
        }
        if (!"DRAFT".equals(plan.getStatus()))
        {
            throw new ServiceException("仅草稿计划可修改目标下调");
        }
        if (items == null || items.isEmpty())
        {
            throw new ServiceException("明细不能为空");
        }
        int n = 0;
        for (VppControlPlanItem row : items)
        {
            if (row.getItemId() == null)
            {
                continue;
            }
            BigDecimal t = row.getTargetDownMw() != null ? row.getTargetDownMw() : BigDecimal.ZERO;
            if (t.compareTo(BigDecimal.ZERO) < 0)
            {
                t = BigDecimal.ZERO;
            }
            t = t.setScale(3, RoundingMode.HALF_UP);
            VppControlPlanItem upd = new VppControlPlanItem();
            upd.setItemId(row.getItemId());
            upd.setTargetDownMw(t);
            n += controlMapper.updatePlanItemTarget(planId, upd);
        }
        if (n == 0)
        {
            throw new ServiceException("没有可更新的明细行");
        }
        plan.setUpdateBy(username);
        controlMapper.updatePlan(plan);
        return n;
    }

    /** 解析备注中的设备编码，或按计划明细户号加载设备台账，供详情「参与设备」展示 */
    private void fillParticipateDevices(VppControlPlan plan)
    {
        if (plan == null)
        {
            return;
        }
        List<String> labels = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        String remark = plan.getRemark();
        // 仅当备注以 devices: 开头时解析编码；scheme/demand 技术串不当作设备
        if (StringUtils.isNotEmpty(remark) && remark.startsWith("devices:"))
        {
            String part = remark.substring("devices:".length());
            int semi = part.indexOf(';');
            if (semi >= 0)
            {
                part = part.substring(0, semi);
            }
            for (String raw : part.split(","))
            {
                String code = raw != null ? raw.trim() : "";
                if (code.isEmpty() || !seen.add(code))
                {
                    continue;
                }
                VppDevice d = deviceMapper.checkDeviceCodeUnique(code);
                if (d != null)
                {
                    labels.add(formatDeviceLabel(d));
                }
                else
                {
                    labels.add(code);
                }
            }
        }
        // 方案分摊计划或备注无设备：按明细户号拉设备台账
        if (labels.isEmpty())
        {
            Set<Long> meterIds = new LinkedHashSet<>();
            Map<Long, String> meterNames = new HashMap<>();
            if (plan.getItems() != null)
            {
                for (VppControlPlanItem item : plan.getItems())
                {
                    if (item.getMeterId() == null)
                    {
                        continue;
                    }
                    meterIds.add(item.getMeterId());
                    if (StringUtils.isNotEmpty(item.getMeterName()))
                    {
                        meterNames.put(item.getMeterId(), item.getMeterName());
                    }
                }
            }
            for (Long meterId : meterIds)
            {
                List<VppDevice> devices = deviceMapper.selectByMeterId(meterId);
                boolean added = false;
                if (devices != null)
                {
                    for (VppDevice d : devices)
                    {
                        String key = d.getDeviceCode() != null ? d.getDeviceCode() : String.valueOf(d.getDeviceId());
                        if (seen.add(key))
                        {
                            labels.add(formatDeviceLabel(d));
                            added = true;
                        }
                    }
                }
                if (!added)
                {
                    String mn = meterNames.get(meterId);
                    if (StringUtils.isNotEmpty(mn) && seen.add("meter:" + meterId))
                    {
                        labels.add(mn + "\uFF08\u6237\u53f7\u8d44\u6e90\uff0c\u6682\u65e0\u767b\u8bb0\u8bbe\u5907\uFF09");
                    }
                }
            }
        }
        if (!labels.isEmpty())
        {
            plan.setParticipateDevices(String.join("\u3001", labels));
        }
    }

    /**
     * 旧明细无 device_id 时：按备注/户号解析设备，单设备则填到明细行便于详情展示。
     */
    private void fillItemDeviceLabels(VppControlPlan plan)
    {
        if (plan == null || plan.getItems() == null || plan.getItems().isEmpty())
        {
            return;
        }
        boolean need = false;
        for (VppControlPlanItem item : plan.getItems())
        {
            if (item.getDeviceId() == null && StringUtils.isEmpty(item.getDeviceName()))
            {
                need = true;
                break;
            }
        }
        if (!need)
        {
            return;
        }
        Map<Long, List<VppDevice>> byMeter = new HashMap<>();
        String remark = plan.getRemark();
        if (StringUtils.isNotEmpty(remark) && remark.startsWith("devices:"))
        {
            String part = remark.substring("devices:".length());
            int semi = part.indexOf(';');
            if (semi >= 0)
            {
                part = part.substring(0, semi);
            }
            for (String raw : part.split(","))
            {
                String code = raw != null ? raw.trim() : "";
                if (code.isEmpty())
                {
                    continue;
                }
                VppDevice d = deviceMapper.checkDeviceCodeUnique(code);
                if (d != null && d.getMeterId() != null)
                {
                    byMeter.computeIfAbsent(d.getMeterId(), k -> new ArrayList<>()).add(d);
                }
            }
        }
        for (VppControlPlanItem item : plan.getItems())
        {
            if (item.getDeviceId() != null || item.getMeterId() == null)
            {
                continue;
            }
            List<VppDevice> list = byMeter.get(item.getMeterId());
            if (list == null || list.isEmpty())
            {
                list = deviceMapper.selectByMeterId(item.getMeterId());
                if (list != null && !list.isEmpty())
                {
                    byMeter.put(item.getMeterId(), list);
                }
            }
            if (list != null && list.size() == 1)
            {
                VppDevice d = list.get(0);
                item.setDeviceId(d.getDeviceId());
                item.setDeviceCode(d.getDeviceCode());
                item.setDeviceName(d.getDeviceName());
            }
        }
    }

    /** 编制说明：方案名 + 需求标题，替代 scheme=/demand= 技术串 */
    private void fillBuildNote(VppControlPlan plan)
    {
        if (plan == null)
        {
            return;
        }
        StringBuilder note = new StringBuilder();
        String capLabel = null;
        String remark = plan.getRemark();
        if (StringUtils.isNotEmpty(remark))
        {
            if (remark.contains("cap=FLEX"))
            {
                capLabel = "\u5206\u644a\u4f9d\u636e\uff1a\u5df2\u63d0\u4ea4\u53ef\u8c03\u80fd\u529b\u7533\u62a5";
            }
            else if (remark.contains("cap=METER"))
            {
                capLabel = "\u5206\u644a\u4f9d\u636e\uff1a\u6237\u53f7\u6700\u5927\u53ef\u4e0b\u8c03";
            }
        }
        if (plan.getDemandId() != null)
        {
            VppGovDemand demand = schemeMapper.selectDemandById(plan.getDemandId());
            if (demand != null)
            {
                plan.setDemandNo(demand.getDemandNo());
                plan.setDemandTitle(demand.getTitle());
                if (demand.getSchemeId() != null)
                {
                    VppControlScheme scheme = schemeMapper.selectSchemeById(demand.getSchemeId());
                    if (scheme != null)
                    {
                        plan.setSchemeName(scheme.getSchemeName());
                        note.append("\u8c03\u63a7\u65b9\u6848\uff1a").append(scheme.getSchemeName());
                    }
                }
                if (note.length() > 0) note.append("\uff1b");
                note.append("\u7535\u7f51\u9700\u6c42\uff1a")
                    .append(StringUtils.isNotEmpty(demand.getTitle()) ? demand.getTitle() : "")
                    .append(StringUtils.isNotEmpty(demand.getDemandNo()) ? "\uff08" + demand.getDemandNo() + "\uff09" : "");
            }
        }
        if (capLabel != null)
        {
            if (note.length() > 0) note.append("\uff1b");
            note.append(capLabel);
        }
        if (note.length() == 0 && StringUtils.isNotEmpty(remark)
            && !remark.startsWith("devices:")
            && !remark.contains("scheme=")
            && !remark.contains("demand="))
        {
            note.append(remark);
        }
        if (note.length() > 0)
        {
            plan.setBuildNote(note.toString());
        }
    }

    private static String formatDeviceLabel(VppDevice d)
    {
        String name = StringUtils.isNotEmpty(d.getDeviceName()) ? d.getDeviceName() : d.getDeviceCode();
        if (StringUtils.isNotEmpty(d.getDeviceCode()) && !d.getDeviceCode().equals(name))
        {
            return name + "\uFF08" + d.getDeviceCode() + "\uFF09";
        }
        return name;
    }

    @Override
    @Transactional
    public int removePlan(Long planId)
    {
        VppControlPlan plan = controlMapper.selectPlanById(planId);
        if (plan == null)
        {
            return 0;
        }
        if ("DISPATCHED".equals(plan.getStatus()) || "DONE".equals(plan.getStatus()))
        {
            throw new ServiceException("已下发/已完成计划不可删除");
        }
        controlMapper.deleteExecutions(planId);
        controlMapper.deletePlanItems(planId);
        return controlMapper.deletePlan(planId);
    }

    @Override
    @Transactional
    /** 模拟下发：生成执行记录、更新调控后负荷、计算成功率并生成结算 */
    public int dispatchSim(Long planId, String username)
    {
        VppControlPlan plan = controlMapper.selectPlanById(planId);
        if (plan == null)
        {
            throw new ServiceException("调控计划不存在");
        }
        if ("DONE".equals(plan.getStatus()) || "DISPATCHED".equals(plan.getStatus()))
        {
            throw new ServiceException("计划已下发或已完成");
        }
        List<VppControlPlanItem> items = controlMapper.selectPlanItems(planId);
        if (items == null || items.isEmpty())
        {
            throw new ServiceException("计划明细为空");
        }

        // ensure SIM load for every meter in plan, then update after-control curve per meter/point
        Map<Long, Map<Integer, VppLoadPoint>> loadByMeter = new HashMap<>();
        for (VppControlPlanItem item : items)
        {
            Long mid = item.getMeterId();
            if (mid == null || loadByMeter.containsKey(mid))
            {
                continue;
            }
            List<VppLoadPoint> existing = loadPointMapper.selectDaily(mid, plan.getTradeDate());
            if (existing == null || existing.isEmpty())
            {
                loadService.generateSimLoad(mid, plan.getTradeDate());
                existing = loadPointMapper.selectDaily(mid, plan.getTradeDate());
            }
            Map<Integer, VppLoadPoint> pointMap = new HashMap<>();
            if (existing != null)
            {
                for (VppLoadPoint p : existing)
                {
                    if (p.getPointIndex() != null)
                    {
                        pointMap.put(p.getPointIndex(), p);
                    }
                }
            }
            loadByMeter.put(mid, pointMap);
        }

        controlMapper.deleteExecutions(planId);
        Random random = new Random(planId);
        List<VppControlExecution> execs = new ArrayList<>(items.size());
        int ok = 0;
        for (VppControlPlanItem item : items)
        {
            BigDecimal target = item.getTargetDownMw() != null ? item.getTargetDownMw() : BigDecimal.ZERO;
            double ratio = 0.86 + random.nextDouble() * 0.14; // 86%~100%
            BigDecimal execMw = target.multiply(BigDecimal.valueOf(ratio)).setScale(3, RoundingMode.HALF_UP);
            String tag = ratio >= 0.9 ? "SUCCESS" : "PARTIAL";
            if ("SUCCESS".equals(tag)) ok++;

            VppControlExecution exec = new VppControlExecution();
            exec.setPlanItemId(item.getItemId());
            exec.setPlanId(planId);
            exec.setMeterId(item.getMeterId());
            exec.setPointIndex(item.getPointIndex());
            exec.setTargetDownMw(target);
            exec.setExecDownMw(execMw);
            exec.setResultTag(tag);
            execs.add(exec);

            Map<Integer, VppLoadPoint> pointMap = item.getMeterId() != null ? loadByMeter.get(item.getMeterId()) : null;
            VppLoadPoint p = pointMap != null ? pointMap.get(item.getPointIndex()) : null;
            if (p != null)
            {
                BigDecimal actual = p.getActualMw() != null ? p.getActualMw() : BigDecimal.ZERO;
                // stack multiple items on the same point: subtract from current after (defaults to actual)
                BigDecimal currentAfter = p.getActualAfterMw() != null ? p.getActualAfterMw() : actual;
                BigDecimal after = currentAfter.subtract(execMw);
                if (after.compareTo(BigDecimal.ZERO) < 0) after = BigDecimal.ZERO;
                after = after.setScale(3, RoundingMode.HALF_UP);
                p.setActualAfterMw(after);
                VppLoadPoint upd = new VppLoadPoint();
                upd.setMeterId(item.getMeterId());
                upd.setTradeDate(plan.getTradeDate());
                upd.setPointIndex(item.getPointIndex());
                upd.setActualAfterMw(after);
                loadPointMapper.updateAfterMw(upd);
            }
        }
        controlMapper.batchInsertExecutions(execs);

        BigDecimal rate = BigDecimal.valueOf(ok * 100.0 / items.size()).setScale(2, RoundingMode.HALF_UP);
        plan.setStatus("DONE");
        plan.setSuccessRate(rate);
        plan.setUpdateBy(username);
        controlMapper.updatePlan(plan);

        // SIM: reflect dispatch onto linked devices (setpoint / SOC / run power)
        applySimDispatchToDevices(plan, items, username);

        settlementService.generateByPlan(planId);
        return execs.size();
    }

    /**
     * After SIM dispatch: bump AC setpoint, discharge SOC, lower running power, mark CTRL.
     */
    private void applySimDispatchToDevices(VppControlPlan plan, List<VppControlPlanItem> items, String username)
    {
        if (items == null || items.isEmpty())
        {
            return;
        }
        java.util.Set<Long> meterIds = new java.util.LinkedHashSet<>();
        BigDecimal sumTarget = BigDecimal.ZERO;
        int n = 0;
        for (VppControlPlanItem item : items)
        {
            if (item.getMeterId() != null)
            {
                meterIds.add(item.getMeterId());
            }
            if (item.getTargetDownMw() != null)
            {
                sumTarget = sumTarget.add(item.getTargetDownMw());
                n++;
            }
        }
        BigDecimal avgTarget = n > 0
            ? sumTarget.divide(BigDecimal.valueOf(n), 3, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;

        java.util.Set<String> codeFilter = new java.util.HashSet<>();
        String remark = plan.getRemark();
        if (StringUtils.isNotEmpty(remark) && remark.startsWith("devices:"))
        {
            String[] parts = remark.substring("devices:".length()).split(",");
            for (String p : parts)
            {
                if (StringUtils.isNotEmpty(p))
                {
                    codeFilter.add(p.trim());
                }
            }
        }

        String stamp = new SimpleDateFormat("MM-dd HH:mm").format(new Date());
        for (Long meterId : meterIds)
        {
            List<VppDevice> devices = deviceMapper.selectByMeterId(meterId);
            if (devices == null || devices.isEmpty())
            {
                continue;
            }
            for (VppDevice d : devices)
            {
                if (!codeFilter.isEmpty() && (d.getDeviceCode() == null || !codeFilter.contains(d.getDeviceCode())))
                {
                    continue;
                }
                String type = d.getResourceType() != null ? d.getResourceType() : "";
                d.setRunStatus("CTRL");
                d.setUpdateBy(username);

                if ("LOAD".equals(type) || "CHARGE".equals(type))
                {
                    BigDecimal sp = d.getSetpointDefault() != null ? d.getSetpointDefault() : new BigDecimal("26");
                    BigDecimal max = d.getSetpointMax() != null ? d.getSetpointMax() : new BigDecimal("28");
                    BigDecimal next = sp.add(new BigDecimal("1.0"));
                    if (next.compareTo(max) > 0)
                    {
                        next = max;
                    }
                    if ("LOAD".equals(type))
                    {
                        d.setSetpointDefault(next);
                    }
                    BigDecimal rated = d.getRatedMw() != null ? d.getRatedMw() : BigDecimal.ZERO;
                    BigDecimal down = avgTarget.min(d.getMaxDownMw() != null ? d.getMaxDownMw() : avgTarget);
                    BigDecimal power = rated.subtract(down);
                    if (power.compareTo(BigDecimal.ZERO) < 0)
                    {
                        power = BigDecimal.ZERO;
                    }
                    d.setSimPowerMw(power.setScale(3, RoundingMode.HALF_UP));
                    d.setRemark("SIM\u4e0b\u53d1 " + stamp + " \u9650\u529f/\u8c03\u6e29");
                }
                else if ("STORAGE".equals(type))
                {
                    BigDecimal soc = d.getSocPct() != null ? d.getSocPct() : new BigDecimal("70");
                    BigDecimal min = d.getSocMinPct() != null ? d.getSocMinPct() : new BigDecimal("20");
                    BigDecimal next = soc.subtract(new BigDecimal("5"));
                    if (next.compareTo(min) < 0)
                    {
                        next = min;
                    }
                    d.setSocPct(next);
                    BigDecimal discharge = avgTarget.min(d.getMaxDownMw() != null ? d.getMaxDownMw() : avgTarget);
                    d.setSimPowerMw(discharge.setScale(3, RoundingMode.HALF_UP));
                    d.setRemark("SIM\u4e0b\u53d1 " + stamp + " \u653e\u7535 SOC->" + next.stripTrailingZeros().toPlainString() + "%");
                }
                else if ("PV".equals(type))
                {
                    BigDecimal rated = d.getRatedMw() != null ? d.getRatedMw() : BigDecimal.ZERO;
                    BigDecimal curt = avgTarget.min(rated.multiply(new BigDecimal("0.3")));
                    BigDecimal power = rated.subtract(curt);
                    if (power.compareTo(BigDecimal.ZERO) < 0)
                    {
                        power = BigDecimal.ZERO;
                    }
                    d.setSimPowerMw(power.setScale(3, RoundingMode.HALF_UP));
                    d.setRemark("SIM\u4e0b\u53d1 " + stamp + " \u9650\u53d1");
                }
                else
                {
                    d.setRemark("SIM\u4e0b\u53d1 " + stamp);
                }
                deviceMapper.updateVppDevice(d);
            }
        }
    }

    @Override
    public List<VppControlExecution> selectExecutionList(VppControlExecution query)
    {
        return controlMapper.selectExecutionList(query);
    }
}

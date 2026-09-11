package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppControlExecution;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.domain.VppControlPlanItem;
import com.ruoyi.system.domain.VppDevice;
import com.ruoyi.system.domain.VppLoadPoint;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.mapper.VppControlMapper;
import com.ruoyi.system.mapper.VppDeviceMapper;
import com.ruoyi.system.mapper.VppLoadPointMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.service.IVppControlService;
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
    private VppLoadPointMapper loadPointMapper;

    @Autowired
    private IVppLoadService loadService;

    @Autowired
    private IVppSettlementService settlementService;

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
        plan.setStatus("DRAFT");
        controlMapper.insertPlan(plan);

        List<VppControlPlanItem> items = new ArrayList<>();
        for (int i = start; i <= end; i++)
        {
            VppControlPlanItem item = new VppControlPlanItem();
            item.setPlanId(plan.getPlanId());
            item.setMeterId(plan.getMeterId());
            item.setPointIndex(i);
            item.setTargetDownMw(target);
            items.add(item);
        }
        return controlMapper.batchInsertPlanItems(items);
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

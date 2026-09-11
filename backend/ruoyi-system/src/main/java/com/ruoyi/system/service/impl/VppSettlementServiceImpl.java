package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppControlExecution;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.domain.VppSettlementItem;
import com.ruoyi.system.mapper.VppControlMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.mapper.VppSettlementMapper;
import com.ruoyi.system.service.IVppSettlementService;

/**
 * VPP-结算业务：执行电量(MWh)=功率和×0.25h；净额=激励-偏差惩罚。
 * 电价取自 sys_config（vpp.incentive.price / vpp.penalty.price）。
 */
@Service
public class VppSettlementServiceImpl implements IVppSettlementService
{
    @Autowired
    private VppSettlementMapper settlementMapper;

    @Autowired
    private VppControlMapper controlMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Override
    public List<VppSettlementItem> selectList(VppSettlementItem query)
    {
        return settlementMapper.selectList(query);
    }

    @Override
    @Transactional
    public int generateByPlan(Long planId)
    {
        VppControlPlan plan = controlMapper.selectPlanById(planId);
        if (plan == null)
        {
            throw new ServiceException("调控计划不存在");
        }
        VppControlExecution q = new VppControlExecution();
        q.setPlanId(planId);
        List<VppControlExecution> execs = controlMapper.selectExecutionList(q);
        if (execs == null || execs.isEmpty())
        {
            return 0;
        }

        BigDecimal incentivePrice = parsePrice(settlementMapper.selectConfigValue("vpp.incentive.price"), "120");
        BigDecimal penaltyPrice = parsePrice(settlementMapper.selectConfigValue("vpp.penalty.price"), "80");

        // aggregate by meter: each point is 0.25h
        Map<Long, BigDecimal[]> agg = new HashMap<>();
        for (VppControlExecution e : execs)
        {
            BigDecimal[] arr = agg.computeIfAbsent(e.getMeterId(), k -> new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO });
            arr[0] = arr[0].add(nvl(e.getTargetDownMw()));
            arr[1] = arr[1].add(nvl(e.getExecDownMw()));
        }

        settlementMapper.deleteByPlanId(planId);
        int n = 0;
        for (Map.Entry<Long, BigDecimal[]> entry : agg.entrySet())
        {
            Long meterId = entry.getKey();
            VppMeter meter = meterMapper.selectVppMeterById(meterId);
            if (meter == null) continue;

            BigDecimal targetMwSum = entry.getValue()[0];
            BigDecimal execMwSum = entry.getValue()[1];
            // MWh = MW * 0.25h
            BigDecimal targetMwh = targetMwSum.multiply(new BigDecimal("0.25")).setScale(3, RoundingMode.HALF_UP);
            BigDecimal execMwh = execMwSum.multiply(new BigDecimal("0.25")).setScale(3, RoundingMode.HALF_UP);
            BigDecimal gap = targetMwh.subtract(execMwh);
            if (gap.compareTo(BigDecimal.ZERO) < 0) gap = BigDecimal.ZERO;

            BigDecimal incentive = execMwh.multiply(incentivePrice).setScale(2, RoundingMode.HALF_UP);
            BigDecimal penalty = gap.multiply(penaltyPrice).setScale(2, RoundingMode.HALF_UP);
            BigDecimal net = incentive.subtract(penalty).setScale(2, RoundingMode.HALF_UP);

            VppSettlementItem item = new VppSettlementItem();
            item.setTradeDate(plan.getTradeDate());
            item.setCustomerId(meter.getCustomerId());
            item.setMeterId(meterId);
            item.setPlanId(planId);
            item.setTargetMwh(targetMwh);
            item.setExecMwh(execMwh);
            item.setIncentiveAmount(incentive);
            item.setPenaltyAmount(penalty);
            item.setNetAmount(net);
            item.setIncentivePrice(incentivePrice);
            item.setPenaltyPrice(penaltyPrice);
            settlementMapper.insert(item);
            n++;
        }
        return n;
    }

    private BigDecimal parsePrice(String raw, String def)
    {
        try
        {
            if (StringUtils.isEmpty(raw)) return new BigDecimal(def);
            return new BigDecimal(raw);
        }
        catch (Exception e)
        {
            return new BigDecimal(def);
        }
    }

    private BigDecimal nvl(BigDecimal v)
    {
        return v == null ? BigDecimal.ZERO : v;
    }
}

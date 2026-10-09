package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppCustomer;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.mapper.VppCustomerMapper;
import com.ruoyi.system.mapper.VppDeviceMapper;
import com.ruoyi.system.mapper.VppControlMapper;
import com.ruoyi.system.mapper.VppFlexMapper;
import com.ruoyi.system.mapper.VppLoadPointMapper;
import com.ruoyi.system.mapper.VppSettlementMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.service.IVppMeterService;

/**
 * VPP-户号业务：校验户号唯一；维护设备明细与容量；支持 Excel 导入。
 */
@Service
public class VppMeterServiceImpl implements IVppMeterService
{
    @Autowired
    private VppMeterMapper meterMapper;

    @Autowired
    private VppCustomerMapper customerMapper;

    @Autowired
    private VppDeviceMapper deviceMapper;

    @Autowired
    private VppControlMapper controlMapper;

    @Autowired
    private VppFlexMapper flexMapper;

    @Autowired
    private VppLoadPointMapper loadPointMapper;

    @Autowired
    private VppSettlementMapper settlementMapper;

    @Override
    public VppMeter selectVppMeterById(Long meterId)
    {
        return meterMapper.selectVppMeterById(meterId);
    }

    @Override
    public List<VppMeter> selectVppMeterList(VppMeter meter)
    {
        return meterMapper.selectVppMeterList(meter);
    }

    @Override
    public int insertVppMeter(VppMeter meter)
    {
        if (!checkMeterNoUnique(meter))
        {
            throw new ServiceException("户号编号已存在");
        }
        fillDefaults(meter);
        return meterMapper.insertVppMeter(meter);
    }

    @Override
    public int updateVppMeter(VppMeter meter)
    {
        if (!checkMeterNoUnique(meter))
        {
            throw new ServiceException("户号编号已存在");
        }
        return meterMapper.updateVppMeter(meter);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteVppMeterByIds(Long[] meterIds)
    {
        if (meterIds != null && meterIds.length > 0)
        {
            for (Long meterId : meterIds)
            {
                if (meterId == null)
                {
                    continue;
                }
                VppMeter existing = meterMapper.selectVppMeterById(meterId);
                if (existing == null)
                {
                    continue;
                }

                // Remove only this meter's rows. Shared multi-meter plans are retained.
                VppControlPlan planQuery = new VppControlPlan();
                planQuery.setMeterId(meterId);
                List<VppControlPlan> plans = controlMapper.selectPlanList(planQuery);
                settlementMapper.deleteByMeterId(meterId);
                controlMapper.deleteExecutionsByMeterId(meterId);
                controlMapper.deletePlanItemsByMeterId(meterId);
                if (plans != null)
                {
                    for (VppControlPlan plan : plans)
                    {
                        List<?> remainingItems = plan != null && plan.getPlanId() != null
                            ? controlMapper.selectPlanItems(plan.getPlanId()) : null;
                        if (plan != null && plan.getPlanId() != null
                            && (remainingItems == null || remainingItems.isEmpty()))
                        {
                            settlementMapper.deleteByPlanId(plan.getPlanId());
                            controlMapper.deleteExecutions(plan.getPlanId());
                            controlMapper.deletePlan(plan.getPlanId());
                        }
                    }
                }
                flexMapper.deleteByMeterId(meterId);
                flexMapper.deleteDeclarationsByMeterId(meterId);
                loadPointMapper.deleteByMeterId(meterId);
            }
            deviceMapper.deleteByMeterIds(meterIds);
        }
        return meterMapper.deleteVppMeterByIds(meterIds);
    }

    @Override
    public boolean checkMeterNoUnique(VppMeter meter)
    {
        Long id = meter.getMeterId() == null ? -1L : meter.getMeterId();
        VppMeter info = meterMapper.checkMeterNoUnique(meter.getMeterNo());
        return info == null || info.getMeterId().longValue() == id.longValue();
    }

    @Override
    public String importMeter(List<VppMeter> meterList, Boolean updateSupport, String operName)
    {
        if (StringUtils.isNull(meterList) || meterList.isEmpty())
        {
            throw new ServiceException("导入户号数据不能为空");
        }
        int successNum = 0;
        int failureNum = 0;
        StringBuilder successMsg = new StringBuilder();
        StringBuilder failureMsg = new StringBuilder();
        boolean allowUpdate = Boolean.TRUE.equals(updateSupport);

        for (VppMeter row : meterList)
        {
            String meterNo = row == null ? null : row.getMeterNo();
            try
            {
                if (row == null || StringUtils.isEmpty(meterNo))
                {
                    throw new ServiceException("户号编码不能为空");
                }
                if (StringUtils.isEmpty(row.getMeterName()))
                {
                    throw new ServiceException("户号名称不能为空");
                }
                if (StringUtils.isEmpty(row.getResourceType()))
                {
                    throw new ServiceException("资源类型不能为空（LOAD/PV/STORAGE/CHARGE）");
                }
                row.setResourceType(normalizeResourceType(row.getResourceType()));
                resolveCustomer(row);

                VppMeter exist = meterMapper.checkMeterNoUnique(meterNo);
                if (exist == null)
                {
                    row.setCreateBy(operName);
                    fillDefaults(row);
                    meterMapper.insertVppMeter(row);
                    successNum++;
                    successMsg.append("<br/>").append(successNum).append("、户号 ").append(meterNo).append(" 导入成功");
                }
                else if (allowUpdate)
                {
                    row.setMeterId(exist.getMeterId());
                    row.setUpdateBy(operName);
                    fillDefaults(row);
                    meterMapper.updateVppMeter(row);
                    successNum++;
                    successMsg.append("<br/>").append(successNum).append("、户号 ").append(meterNo).append(" 更新成功");
                }
                else
                {
                    failureNum++;
                    failureMsg.append("<br/>").append(failureNum).append("、户号 ").append(meterNo).append(" 已存在");
                }
            }
            catch (Exception e)
            {
                failureNum++;
                String label = StringUtils.isEmpty(meterNo) ? "(空编码)" : meterNo;
                failureMsg.append("<br/>").append(failureNum).append("、户号 ").append(label)
                    .append(" 导入失败：").append(e.getMessage());
            }
        }

        if (failureNum > 0)
        {
            failureMsg.insert(0, "很抱歉，导入失败！共 " + failureNum + " 条数据不正确，错误如下：");
            throw new ServiceException(failureMsg.toString());
        }
        successMsg.insert(0, "恭喜您，数据已全部导入成功！共 " + successNum + " 条，数据如下：");
        return successMsg.toString();
    }

    private void resolveCustomer(VppMeter row)
    {
        if (row.getCustomerId() != null)
        {
            return;
        }
        if (StringUtils.isEmpty(row.getCustomerCode()))
        {
            throw new ServiceException("用户编码不能为空（请先在聚合用户中创建该用户）");
        }
        VppCustomer customer = customerMapper.checkCustomerCodeUnique(row.getCustomerCode().trim());
        if (customer == null || customer.getCustomerId() == null)
        {
            throw new ServiceException("用户编码不存在：" + row.getCustomerCode());
        }
        row.setCustomerId(customer.getCustomerId());
    }

    private String normalizeResourceType(String type)
    {
        String t = type.trim().toUpperCase();
        if ("负荷".equals(type) || "LOAD".equals(t)) return "LOAD";
        if ("光伏".equals(type) || "PV".equals(t) || "分布式光伏".equals(type)) return "PV";
        if ("储能".equals(type) || "STORAGE".equals(t)) return "STORAGE";
        if ("充电".equals(type) || "充电桩".equals(type) || "CHARGE".equals(t)) return "CHARGE";
        if ("LOAD".equals(t) || "PV".equals(t) || "STORAGE".equals(t) || "CHARGE".equals(t)) return t;
        throw new ServiceException("资源类型无效：" + type + "（可用 LOAD/PV/STORAGE/CHARGE）");
    }

    private void fillDefaults(VppMeter meter)
    {
        if (StringUtils.isEmpty(meter.getStatus()))
        {
            meter.setStatus("0");
        }
        if (StringUtils.isEmpty(meter.getResponseLevel()))
        {
            meter.setResponseLevel("DAY_AHEAD");
        }
        if (StringUtils.isEmpty(meter.getControlMode()))
        {
            meter.setControlMode("REMOTE");
        }
        if (meter.getDeviceCount() == null || meter.getDeviceCount() < 1)
        {
            meter.setDeviceCount(1);
        }
        if (meter.getRatedMw() == null)
        {
            meter.setRatedMw(BigDecimal.ZERO);
        }
        if (meter.getAggregateMw() == null)
        {
            meter.setAggregateMw(BigDecimal.ZERO);
        }
        if (meter.getMaxUpMw() == null)
        {
            meter.setMaxUpMw(BigDecimal.ZERO);
        }
        if (meter.getMaxDownMw() == null)
        {
            meter.setMaxDownMw(meter.getAggregateMw());
        }
    }
}

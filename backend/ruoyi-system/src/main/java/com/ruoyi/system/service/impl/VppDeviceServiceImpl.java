package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppDevice;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.mapper.VppDeviceMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.service.IVppDeviceService;

/** VPP device ledger service */
@Service
public class VppDeviceServiceImpl implements IVppDeviceService
{
    @Autowired
    private VppDeviceMapper deviceMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Override
    public VppDevice selectVppDeviceById(Long deviceId)
    {
        return deviceMapper.selectVppDeviceById(deviceId);
    }

    @Override
    public List<VppDevice> selectVppDeviceList(VppDevice device)
    {
        return deviceMapper.selectVppDeviceList(device);
    }

    @Override
    public List<VppDevice> selectByMeterId(Long meterId)
    {
        return deviceMapper.selectByMeterId(meterId);
    }

    @Override
    public int insertVppDevice(VppDevice device)
    {
        if (meterMapper.selectVppMeterById(device.getMeterId()) == null)
        {
            throw new ServiceException("meter not found");
        }
        if (!checkDeviceCodeUnique(device))
        {
            throw new ServiceException("device code already exists");
        }
        fillDefaults(device);
        return deviceMapper.insertVppDevice(device);
    }

    @Override
    public int updateVppDevice(VppDevice device)
    {
        if (device == null || device.getDeviceId() == null)
        {
            throw new ServiceException("device id required");
        }
        if (device.getMeterId() == null || meterMapper.selectVppMeterById(device.getMeterId()) == null)
        {
            throw new ServiceException("meter not found");
        }
        if (StringUtils.isEmpty(device.getDeviceCode()))
        {
            throw new ServiceException("device code required");
        }
        if (StringUtils.isEmpty(device.getResourceType()))
        {
            throw new ServiceException("resource type required");
        }
        device.setDeviceCode(device.getDeviceCode().trim());
        device.setResourceType(normalizeResourceType(device.getResourceType()));
        if (!checkDeviceCodeUnique(device))
        {
            throw new ServiceException("device code already exists");
        }
        fillDefaults(device);
        return deviceMapper.updateVppDevice(device);
    }

    @Override
    public int deleteVppDeviceByIds(Long[] deviceIds)
    {
        return deviceMapper.deleteVppDeviceByIds(deviceIds);
    }

    @Override
    public boolean checkDeviceCodeUnique(VppDevice device)
    {
        Long id = device.getDeviceId() == null ? -1L : device.getDeviceId();
        VppDevice info = deviceMapper.checkDeviceCodeUnique(device.getDeviceCode());
        return info == null || info.getDeviceId().longValue() == id.longValue();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int seedFromMeter(Long meterId, String operName)
    {
        VppMeter meter = meterMapper.selectVppMeterById(meterId);
        if (meter == null)
        {
            throw new ServiceException("meter not found");
        }
        if (deviceMapper.countByMeterId(meterId) > 0)
        {
            return 0;
        }
        VppDevice d = new VppDevice();
        d.setMeterId(meterId);
        d.setDeviceCode(meter.getMeterNo() + "-D01");
        String name = StringUtils.isNotEmpty(meter.getMeterName()) ? meter.getMeterName() + "-main" : "main";
        d.setDeviceName(name);
        d.setResourceType(StringUtils.nvl(meter.getResourceType(), "LOAD"));
        d.setDeviceSubtype(meter.getDeviceSubtype());
        d.setDeviceModel(meter.getDeviceModel());
        d.setDeviceCount(meter.getDeviceCount() != null ? meter.getDeviceCount() : 1);
        d.setControlMode(StringUtils.nvl(meter.getControlMode(), "REMOTE"));
        d.setSetpointDefault(meter.getSetpointDefault());
        d.setSetpointMin(meter.getSetpointMin());
        d.setSetpointMax(meter.getSetpointMax());
        d.setCapacityMwh(meter.getCapacityMwh());
        d.setSocMinPct(meter.getSocMinPct());
        d.setRatedMw(meter.getRatedMw() != null ? meter.getRatedMw() : BigDecimal.ZERO);
        d.setMaxUpMw(meter.getMaxUpMw() != null ? meter.getMaxUpMw() : BigDecimal.ZERO);
        d.setMaxDownMw(meter.getMaxDownMw() != null ? meter.getMaxDownMw() : BigDecimal.ZERO);
        d.setLocationNote(meter.getLocationNote());
        d.setRemark(meter.getDeviceDetail());
        d.setStatus("0");
        d.setCreateBy(operName);
        fillDefaults(d);
        return deviceMapper.insertVppDevice(d);
    }

    @Override
    public String importDevice(List<VppDevice> list, Boolean updateSupport, String operName)
    {
        if (StringUtils.isNull(list) || list.isEmpty())
        {
            throw new ServiceException("导入设备数据不能为空！");
        }
        int successNum = 0;
        int failureNum = 0;
        StringBuilder successMsg = new StringBuilder();
        StringBuilder failureMsg = new StringBuilder();
        boolean allowUpdate = Boolean.TRUE.equals(updateSupport);

        for (VppDevice row : list)
        {
            String code = row == null ? null : row.getDeviceCode();
            try
            {
                if (row == null || StringUtils.isEmpty(code))
                {
                    throw new ServiceException("设备编码不能为空");
                }
                if (StringUtils.isEmpty(row.getDeviceName()))
                {
                    throw new ServiceException("设备名称不能为空");
                }
                if (StringUtils.isEmpty(row.getResourceType()))
                {
                    throw new ServiceException("资源类型不能为空（LOAD/PV/STORAGE/CHARGE）");
                }
                row.setResourceType(normalizeResourceType(row.getResourceType()));
                resolveMeter(row);
                fillDefaults(row);

                VppDevice exist = deviceMapper.checkDeviceCodeUnique(code.trim());
                if (exist == null)
                {
                    row.setCreateBy(operName);
                    deviceMapper.insertVppDevice(row);
                    successNum++;
                    successMsg.append("<br/>").append(successNum).append("、设备 ").append(code).append(" 导入成功");
                }
                else if (allowUpdate)
                {
                    row.setDeviceId(exist.getDeviceId());
                    row.setUpdateBy(operName);
                    deviceMapper.updateVppDevice(row);
                    successNum++;
                    successMsg.append("<br/>").append(successNum).append("、设备 ").append(code).append(" 更新成功");
                }
                else
                {
                    failureNum++;
                    failureMsg.append("<br/>").append(failureNum).append("、设备 ").append(code).append(" 已存在");
                }
            }
            catch (Exception e)
            {
                failureNum++;
                String label = StringUtils.isEmpty(code) ? "空行" : code;
                failureMsg.append("<br/>").append(failureNum).append("、设备 ").append(label)
                    .append(" 导入失败：").append(e.getMessage());
            }
        }

        if (failureNum > 0)
        {
            failureMsg.insert(0, "很抱歉，导入失败！共 " + failureNum + " 条数据格式不正确，错误如下：");
            throw new ServiceException(failureMsg.toString());
        }
        successMsg.insert(0, "恭喜您，数据已全部导入成功！共 " + successNum + " 条，数据如下：");
        return successMsg.toString();
    }

    private void resolveMeter(VppDevice row)
    {
        if (row.getMeterId() != null)
        {
            if (meterMapper.selectVppMeterById(row.getMeterId()) == null)
            {
                throw new ServiceException("所属户号ID不存在");
            }
            return;
        }
        if (StringUtils.isEmpty(row.getMeterNo()))
        {
            throw new ServiceException("户号编码不能为空");
        }
        VppMeter meter = meterMapper.checkMeterNoUnique(row.getMeterNo().trim());
        if (meter == null || meter.getMeterId() == null)
        {
            throw new ServiceException("户号编码不存在：" + row.getMeterNo());
        }
        row.setMeterId(meter.getMeterId());
    }

    private String normalizeResourceType(String type)
    {
        String t = type.trim().toUpperCase();
        if ("LOAD".equals(t) || "PV".equals(t) || "STORAGE".equals(t) || "CHARGE".equals(t)) return t;
        // Chinese aliases
        if ("\u8d1f\u8377".equals(type)) return "LOAD";
        if ("\u5149\u4f0f".equals(type) || "\u5206\u5e03\u5f0f\u5149\u4f0f".equals(type)) return "PV";
        if ("\u50a8\u80fd".equals(type)) return "STORAGE";
        if ("\u5145\u7535".equals(type) || "\u5145\u7535\u6869".equals(type)) return "CHARGE";
        throw new ServiceException("资源类型无效：" + type);
    }

    private void fillDefaults(VppDevice d)
    {
        if (d.getDeviceCount() == null || d.getDeviceCount() < 1)
        {
            d.setDeviceCount(1);
        }
        if (StringUtils.isEmpty(d.getControlMode()))
        {
            d.setControlMode("REMOTE");
        }
        if (StringUtils.isEmpty(d.getStatus()))
        {
            d.setStatus("0");
        }
        if (StringUtils.isEmpty(d.getRunStatus()))
        {
            d.setRunStatus("IDLE");
        }
        if (d.getRatedMw() == null)
        {
            d.setRatedMw(BigDecimal.ZERO);
        }
        if (d.getSimPowerMw() == null && d.getRatedMw() != null)
        {
            d.setSimPowerMw(d.getRatedMw());
        }
        if ("STORAGE".equals(d.getResourceType()) && d.getSocPct() == null)
        {
            d.setSocPct(new BigDecimal("70"));
        }
        if (d.getMaxUpMw() == null)
        {
            d.setMaxUpMw(BigDecimal.ZERO);
        }
        if (d.getMaxDownMw() == null)
        {
            d.setMaxDownMw(BigDecimal.ZERO);
        }
    }
}

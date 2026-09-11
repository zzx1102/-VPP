package com.ruoyi.system.mapper;

import java.util.List;
import com.ruoyi.system.domain.VppDevice;

public interface VppDeviceMapper
{
    VppDevice selectVppDeviceById(Long deviceId);

    List<VppDevice> selectVppDeviceList(VppDevice device);

    List<VppDevice> selectByMeterId(Long meterId);

    int countByMeterId(Long meterId);

    VppDevice checkDeviceCodeUnique(String deviceCode);

    int insertVppDevice(VppDevice device);

    int updateVppDevice(VppDevice device);

    int deleteVppDeviceById(Long deviceId);

    int deleteVppDeviceByIds(Long[] deviceIds);

    int deleteByMeterIds(Long[] meterIds);
}

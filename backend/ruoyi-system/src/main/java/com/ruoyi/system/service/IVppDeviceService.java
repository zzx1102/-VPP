package com.ruoyi.system.service;

import java.util.List;
import com.ruoyi.system.domain.VppDevice;

public interface IVppDeviceService
{
    VppDevice selectVppDeviceById(Long deviceId);

    List<VppDevice> selectVppDeviceList(VppDevice device);

    List<VppDevice> selectByMeterId(Long meterId);

    int insertVppDevice(VppDevice device);

    int updateVppDevice(VppDevice device);

    int deleteVppDeviceByIds(Long[] deviceIds);

    boolean checkDeviceCodeUnique(VppDevice device);

    /** Seed one device from meter fields when empty */
    int seedFromMeter(Long meterId, String operName);

    /** Excel import by meterNo + deviceCode */
    String importDevice(List<VppDevice> list, Boolean updateSupport, String operName);
}

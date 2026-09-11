package com.ruoyi.system.mapper;

import java.util.List;
import com.ruoyi.system.domain.VppMeter;

public interface VppMeterMapper
{
    VppMeter selectVppMeterById(Long meterId);

    List<VppMeter> selectVppMeterList(VppMeter meter);

    int insertVppMeter(VppMeter meter);

    int updateVppMeter(VppMeter meter);

    int deleteVppMeterById(Long meterId);

    int deleteVppMeterByIds(Long[] meterIds);

    VppMeter checkMeterNoUnique(String meterNo);

    int countByCustomerId(Long customerId);
}

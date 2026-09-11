package com.ruoyi.system.service;

import java.util.List;
import com.ruoyi.system.domain.VppMeter;

public interface IVppMeterService
{
    VppMeter selectVppMeterById(Long meterId);

    List<VppMeter> selectVppMeterList(VppMeter meter);

    int insertVppMeter(VppMeter meter);

    int updateVppMeter(VppMeter meter);

    int deleteVppMeterByIds(Long[] meterIds);

    boolean checkMeterNoUnique(VppMeter meter);

    /** Excel 导入户号（按用户编码关联；按户号编码判重，可更新）。 */
    String importMeter(List<VppMeter> meterList, Boolean updateSupport, String operName);
}

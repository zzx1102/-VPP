package com.ruoyi.system.service;

import java.util.Date;
import java.util.List;
import com.ruoyi.system.domain.VppLoadPoint;

public interface IVppLoadService
{
    List<VppLoadPoint> selectDaily(Long meterId, Date tradeDate);

    List<VppLoadPoint> selectCompare(Long meterId, String beginDate, String endDate);

    int generateSimLoad(Long meterId, Date tradeDate);

    /** 无数据时按交易日自动生成 SIM 并入库；已有数据不覆盖 */
    int ensureSimLoad(Long meterId, Date tradeDate);

    /** 日期范围内逐日补全缺失的 SIM 曲线并入库 */
    int ensureSimLoadRange(Long meterId, String beginDate, String endDate);

    /** 为所有正常户号补全当天 SIM（定时任务用） */
    int ensureTodayForAllMeters();
}

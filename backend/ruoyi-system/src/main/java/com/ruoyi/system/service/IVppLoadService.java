package com.ruoyi.system.service;

import java.util.Date;
import java.util.List;
import com.ruoyi.system.domain.VppLoadPoint;

public interface IVppLoadService
{
    List<VppLoadPoint> selectDaily(Long meterId, Date tradeDate);

    int generateSimLoad(Long meterId, Date tradeDate);

    /** 无数据时按交易日自动生成 SIM 并入库；已有数据不覆盖 */
    int ensureSimLoad(Long meterId, Date tradeDate);

    /** 为所有正常户号补全当天 SIM（定时任务用） */
    int ensureTodayForAllMeters();
}

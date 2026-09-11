package com.ruoyi.system.service;

import java.util.Map;

/**
 * VPP 气象与电价影响：山西实况、预报、近一年历史与电价压力指数。
 */
public interface IVppWeatherService
{
    /** 山西 11 地市当前气象 */
    Map<String, Object> current();

    /** 指定城市未来预报（含电价影响） */
    Map<String, Object> forecast(String city, Integer days);

    /** 近一年（或指定区间）日尺度气象 + 电价驱动因子 */
    Map<String, Object> history(String city, String beginDate, String endDate);
}

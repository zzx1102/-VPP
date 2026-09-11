package com.ruoyi.system.service;

import java.util.Map;

/**
 * VPP 碳排放中和：按负荷曲线估算排放、调控减排与绿电抵消。
 */
public interface IVppCarbonService
{
    Map<String, Object> summarize(String beginDate, String endDate, Long customerId, Long meterId);
}

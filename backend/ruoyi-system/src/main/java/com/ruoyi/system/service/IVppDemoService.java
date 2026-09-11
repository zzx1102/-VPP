package com.ruoyi.system.service;

import java.util.Date;
import java.util.Map;

public interface IVppDemoService
{
    /**
     * Ensure demo customers/meters exist and generate SIM load for the trade date.
     */
    Map<String, Object> initDemo(Date tradeDate, String username);
}

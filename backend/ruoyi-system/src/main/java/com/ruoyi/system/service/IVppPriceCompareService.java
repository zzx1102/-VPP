package com.ruoyi.system.service;

import java.time.LocalDate;
import java.util.Map;

/**
 * Nightly forecast + next-day official price compare (24h).
 */
public interface IVppPriceCompareService
{
    /** Pull day-ahead official curve and upsert ACTUAL. */
    int pullOfficial(LocalDate tradeDate);

    /** Build weather-model FORECAST 24h and upsert. */
    int forecastDay(LocalDate tradeDate, String city);

    /** Compute MAE/MAPE for a trade date. */
    Map<String, Object> compareDay(LocalDate tradeDate, String city);

    /** Query page payload: curves + metrics + meta. */
    Map<String, Object> queryDay(String tradeDate, String city);

    /** Manual: pull + forecast + compare for a date. */
    Map<String, Object> refreshDay(String tradeDate, String city);
}

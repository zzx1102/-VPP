package com.ruoyi.system.service;

import java.time.LocalDate;
import java.util.Map;

/**
 * Weather-model forecast vs Shanxi 96-point simulated actual curve.
 */
public interface IVppPriceCompareService
{
    /** Pull Shanxi public day-stat based 96-point ACTUAL curve. */
    int pullOfficial(LocalDate tradeDate);

    /** Build weather-model FORECAST 96 slots and upsert. */
    int forecastDay(LocalDate tradeDate, String city);

    /** Compute MAE/MAPE for a trade date (96 slots). */
    Map<String, Object> compareDay(LocalDate tradeDate, String city);

    /**
     * Nightly 22:00: refresh curves + ask DeepSeek (business-assistant key) to review estimates.
     */
    Map<String, Object> reviewTonight(LocalDate tradeDate, String city);

    /**
     * Multi-turn chat about a day's forecast vs actual (DeepSeek).
     * @param history previous turns [{role, content}, ...] excluding the new user message
     */
    Map<String, Object> chatReview(String tradeDate, String city, String message, java.util.List<?> history);

    /** Save confirmed ai_review to PRICE knowledge base (no DeepSeek required). */
    Map<String, Object> archiveReviewToKb(String tradeDate, String city, String username);

    /** Query page payload: curves + metrics + meta. */
    Map<String, Object> queryDay(String tradeDate, String city);

    /** Manual: pull + forecast + compare for a date. */
    Map<String, Object> refreshDay(String tradeDate, String city);
}

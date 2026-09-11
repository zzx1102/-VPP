package com.ruoyi.system.service.support;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Day-ahead market price provider (adapter). Default: Energy-Charts DE-LU.
 */
public interface IVppMarketPriceProvider
{
    String sourceCode();

    String currency();

    /**
     * 24 hourly average prices for the trade date (bidding-zone local day), source currency.
     */
    List<HourPrice> fetchDayAhead(LocalDate tradeDate);

    final class HourPrice
    {
        private final int hour;
        private final BigDecimal price;

        public HourPrice(int hour, BigDecimal price)
        {
            this.hour = hour;
            this.price = price;
        }

        public int getHour() { return hour; }
        public BigDecimal getPrice() { return price; }
    }
}

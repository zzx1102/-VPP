package com.ruoyi.system.service.support;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Shanxi trading-platform public day metrics (avg/max/min + macro context).
 * Real crawl can later fill this; currently produced by seasonal demo rules.
 */
public class ShanxiDayStat
{
    private LocalDate tradeDate;
    private String season;
    private BigDecimal avgPrice;
    private BigDecimal maxPrice;
    private BigDecimal minPrice;
    /** Renewable output share 0~1 (macro) */
    private double renewableShare;
    private String remark;

    public LocalDate getTradeDate() { return tradeDate; }
    public void setTradeDate(LocalDate tradeDate) { this.tradeDate = tradeDate; }
    public String getSeason() { return season; }
    public void setSeason(String season) { this.season = season; }
    public BigDecimal getAvgPrice() { return avgPrice; }
    public void setAvgPrice(BigDecimal avgPrice) { this.avgPrice = avgPrice; }
    public BigDecimal getMaxPrice() { return maxPrice; }
    public void setMaxPrice(BigDecimal maxPrice) { this.maxPrice = maxPrice; }
    public BigDecimal getMinPrice() { return minPrice; }
    public void setMinPrice(BigDecimal minPrice) { this.minPrice = minPrice; }
    public double getRenewableShare() { return renewableShare; }
    public void setRenewableShare(double renewableShare) { this.renewableShare = renewableShare; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}

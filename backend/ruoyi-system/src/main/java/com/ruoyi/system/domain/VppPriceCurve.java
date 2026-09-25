package com.ruoyi.system.domain;

import java.math.BigDecimal;
import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;

/**
 * VPP 96-point (15min) price curve point (FORECAST / ACTUAL).
 */
public class VppPriceCurve extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long id;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date tradeDate;
    private Integer hourSlot;
    private String roleType;
    private String city;
    private BigDecimal priceCny;
    private BigDecimal priceSrc;
    private String currencySrc;
    private String sourceCode;
    private BigDecimal priceIndex;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Date getTradeDate() { return tradeDate; }
    public void setTradeDate(Date tradeDate) { this.tradeDate = tradeDate; }
    public Integer getHourSlot() { return hourSlot; }
    public void setHourSlot(Integer hourSlot) { this.hourSlot = hourSlot; }
    public String getRoleType() { return roleType; }
    public void setRoleType(String roleType) { this.roleType = roleType; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public BigDecimal getPriceCny() { return priceCny; }
    public void setPriceCny(BigDecimal priceCny) { this.priceCny = priceCny; }
    public BigDecimal getPriceSrc() { return priceSrc; }
    public void setPriceSrc(BigDecimal priceSrc) { this.priceSrc = priceSrc; }
    public String getCurrencySrc() { return currencySrc; }
    public void setCurrencySrc(String currencySrc) { this.currencySrc = currencySrc; }
    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }
    public BigDecimal getPriceIndex() { return priceIndex; }
    public void setPriceIndex(BigDecimal priceIndex) { this.priceIndex = priceIndex; }
}

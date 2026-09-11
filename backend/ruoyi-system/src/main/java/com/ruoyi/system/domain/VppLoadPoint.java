package com.ruoyi.system.domain;

import java.math.BigDecimal;
import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;

public class VppLoadPoint extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long meterId;
    private String meterName;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date tradeDate;
    private Integer pointIndex;
    private BigDecimal baselineMw;
    private BigDecimal actualMw;
    private BigDecimal actualAfterMw;
    private String source;
    private String beginDate;
    private String endDate;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getMeterId() { return meterId; }
    public void setMeterId(Long meterId) { this.meterId = meterId; }
    public String getMeterName() { return meterName; }
    public void setMeterName(String meterName) { this.meterName = meterName; }
    public Date getTradeDate() { return tradeDate; }
    public void setTradeDate(Date tradeDate) { this.tradeDate = tradeDate; }
    public Integer getPointIndex() { return pointIndex; }
    public void setPointIndex(Integer pointIndex) { this.pointIndex = pointIndex; }
    public BigDecimal getBaselineMw() { return baselineMw; }
    public void setBaselineMw(BigDecimal baselineMw) { this.baselineMw = baselineMw; }
    public BigDecimal getActualMw() { return actualMw; }
    public void setActualMw(BigDecimal actualMw) { this.actualMw = actualMw; }
    public BigDecimal getActualAfterMw() { return actualAfterMw; }
    public void setActualAfterMw(BigDecimal actualAfterMw) { this.actualAfterMw = actualAfterMw; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getBeginDate() { return beginDate; }
    public void setBeginDate(String beginDate) { this.beginDate = beginDate; }
    public String getEndDate() { return endDate; }
    public void setEndDate(String endDate) { this.endDate = endDate; }
}

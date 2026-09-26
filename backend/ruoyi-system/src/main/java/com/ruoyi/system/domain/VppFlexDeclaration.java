package com.ruoyi.system.domain;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;

public class VppFlexDeclaration extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long declarationId;
    private Long meterId;
    private String meterName;
    private String customerName;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date tradeDate;
    private String status;
    private BigDecimal maxUpMw;
    private BigDecimal maxDownMw;
    private List<VppFlexItem> items;

    public Long getDeclarationId() { return declarationId; }
    public void setDeclarationId(Long declarationId) { this.declarationId = declarationId; }
    public Long getMeterId() { return meterId; }
    public void setMeterId(Long meterId) { this.meterId = meterId; }
    public String getMeterName() { return meterName; }
    public void setMeterName(String meterName) { this.meterName = meterName; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public Date getTradeDate() { return tradeDate; }
    public void setTradeDate(Date tradeDate) { this.tradeDate = tradeDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getMaxUpMw() { return maxUpMw; }
    public void setMaxUpMw(BigDecimal maxUpMw) { this.maxUpMw = maxUpMw; }
    public BigDecimal getMaxDownMw() { return maxDownMw; }
    public void setMaxDownMw(BigDecimal maxDownMw) { this.maxDownMw = maxDownMw; }
    public List<VppFlexItem> getItems() { return items; }
    public void setItems(List<VppFlexItem> items) { this.items = items; }
}

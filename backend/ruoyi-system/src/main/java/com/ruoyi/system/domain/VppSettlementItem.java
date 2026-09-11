package com.ruoyi.system.domain;

import java.math.BigDecimal;
import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;

public class VppSettlementItem extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long settleId;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date tradeDate;
    private Long customerId;
    private String customerName;
    private Long meterId;
    private String meterName;
    private Long planId;
    private String planName;
    private BigDecimal targetMwh;
    private BigDecimal execMwh;
    private BigDecimal incentiveAmount;
    private BigDecimal penaltyAmount;
    private BigDecimal netAmount;
    private BigDecimal incentivePrice;
    private BigDecimal penaltyPrice;

    public Long getSettleId() { return settleId; }
    public void setSettleId(Long settleId) { this.settleId = settleId; }
    public Date getTradeDate() { return tradeDate; }
    public void setTradeDate(Date tradeDate) { this.tradeDate = tradeDate; }
    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public Long getMeterId() { return meterId; }
    public void setMeterId(Long meterId) { this.meterId = meterId; }
    public String getMeterName() { return meterName; }
    public void setMeterName(String meterName) { this.meterName = meterName; }
    public Long getPlanId() { return planId; }
    public void setPlanId(Long planId) { this.planId = planId; }
    public String getPlanName() { return planName; }
    public void setPlanName(String planName) { this.planName = planName; }
    public BigDecimal getTargetMwh() { return targetMwh; }
    public void setTargetMwh(BigDecimal targetMwh) { this.targetMwh = targetMwh; }
    public BigDecimal getExecMwh() { return execMwh; }
    public void setExecMwh(BigDecimal execMwh) { this.execMwh = execMwh; }
    public BigDecimal getIncentiveAmount() { return incentiveAmount; }
    public void setIncentiveAmount(BigDecimal incentiveAmount) { this.incentiveAmount = incentiveAmount; }
    public BigDecimal getPenaltyAmount() { return penaltyAmount; }
    public void setPenaltyAmount(BigDecimal penaltyAmount) { this.penaltyAmount = penaltyAmount; }
    public BigDecimal getNetAmount() { return netAmount; }
    public void setNetAmount(BigDecimal netAmount) { this.netAmount = netAmount; }
    public BigDecimal getIncentivePrice() { return incentivePrice; }
    public void setIncentivePrice(BigDecimal incentivePrice) { this.incentivePrice = incentivePrice; }
    public BigDecimal getPenaltyPrice() { return penaltyPrice; }
    public void setPenaltyPrice(BigDecimal penaltyPrice) { this.penaltyPrice = penaltyPrice; }
}

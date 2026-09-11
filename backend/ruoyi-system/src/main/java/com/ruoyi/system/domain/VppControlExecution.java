package com.ruoyi.system.domain;

import java.math.BigDecimal;
import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;

public class VppControlExecution
{
    private Long execId;
    private Long planItemId;
    private Long planId;
    private Long meterId;
    private String meterName;
    private Long deviceId;
    private String deviceCode;
    private String deviceName;
    private String planName;
    private Integer pointIndex;
    private BigDecimal targetDownMw;
    private BigDecimal execDownMw;
    private String resultTag;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date tradeDate;

    public Long getExecId() { return execId; }
    public void setExecId(Long execId) { this.execId = execId; }
    public Long getPlanItemId() { return planItemId; }
    public void setPlanItemId(Long planItemId) { this.planItemId = planItemId; }
    public Long getPlanId() { return planId; }
    public void setPlanId(Long planId) { this.planId = planId; }
    public Long getMeterId() { return meterId; }
    public void setMeterId(Long meterId) { this.meterId = meterId; }
    public String getMeterName() { return meterName; }
    public void setMeterName(String meterName) { this.meterName = meterName; }
    public String getPlanName() { return planName; }
    public void setPlanName(String planName) { this.planName = planName; }
    public Integer getPointIndex() { return pointIndex; }
    public void setPointIndex(Integer pointIndex) { this.pointIndex = pointIndex; }
    public BigDecimal getTargetDownMw() { return targetDownMw; }
    public void setTargetDownMw(BigDecimal targetDownMw) { this.targetDownMw = targetDownMw; }
    public BigDecimal getExecDownMw() { return execDownMw; }
    public void setExecDownMw(BigDecimal execDownMw) { this.execDownMw = execDownMw; }
    public String getResultTag() { return resultTag; }
    public void setResultTag(String resultTag) { this.resultTag = resultTag; }
    public Date getCreateTime() { return createTime; }
    public void setCreateTime(Date createTime) { this.createTime = createTime; }
    public Date getTradeDate() { return tradeDate; }
    public void setTradeDate(Date tradeDate) { this.tradeDate = tradeDate; }
}

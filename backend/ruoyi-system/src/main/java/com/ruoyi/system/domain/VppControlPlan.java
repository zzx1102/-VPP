package com.ruoyi.system.domain;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;

public class VppControlPlan extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long planId;
    private String planNo;
    private String planName;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date tradeDate;
    private String direction;
    private String status;
    private BigDecimal successRate;
    private List<VppControlPlanItem> items;
    /** transient: used when creating plan items */
    private Long meterId;
    /** list display: meter name(s) from plan items */
    private String meterName;
    private Integer startPoint;
    private Integer endPoint;
    private BigDecimal targetDownMw;
    /** linked grid demand (nullable for manual plans) */
    private Long demandId;

    /** transient: selected device ids for multi-device create */
    private java.util.List<Long> deviceIds;

    /** transient: display names of participating devices */
    private String participateDevices;

    /** transient: human-readable build note for detail UI */
    private String buildNote;
    private String demandNo;
    private String demandTitle;
    private String schemeName;

    /**
     * 分摊模式：BALANCED / INDUSTRY_FIRST / STORAGE_FIRST / CHARGE_FIRST / PRICE_WEIGHT / CONSUME_FIRST / AI_PPO。
     * 仅内存传递（方案编制时由 VppSchemeServiceImpl 写入，VppControlServiceImpl 生成逐点目标时读取），
     * 不落库：vpp_control_plan 表没有该列，insert 语句也是显式列，不会被带上。
     */
    private String allocMode;

    public Long getPlanId() { return planId; }
    public void setPlanId(Long planId) { this.planId = planId; }
    public String getPlanNo() { return planNo; }
    public void setPlanNo(String planNo) { this.planNo = planNo; }
    public String getPlanName() { return planName; }
    public void setPlanName(String planName) { this.planName = planName; }
    public Date getTradeDate() { return tradeDate; }
    public void setTradeDate(Date tradeDate) { this.tradeDate = tradeDate; }
    public String getDirection() { return direction; }
    public void setDirection(String direction) { this.direction = direction; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getSuccessRate() { return successRate; }
    public void setSuccessRate(BigDecimal successRate) { this.successRate = successRate; }
    public List<VppControlPlanItem> getItems() { return items; }
    public void setItems(List<VppControlPlanItem> items) { this.items = items; }
    public Long getMeterId() { return meterId; }
    public void setMeterId(Long meterId) { this.meterId = meterId; }
    public String getMeterName() { return meterName; }
    public void setMeterName(String meterName) { this.meterName = meterName; }
    public Integer getStartPoint() { return startPoint; }
    public void setStartPoint(Integer startPoint) { this.startPoint = startPoint; }
    public Integer getEndPoint() { return endPoint; }
    public void setEndPoint(Integer endPoint) { this.endPoint = endPoint; }
    public BigDecimal getTargetDownMw() { return targetDownMw; }
    public void setTargetDownMw(BigDecimal targetDownMw) { this.targetDownMw = targetDownMw; }
    public Long getDemandId() { return demandId; }
    public void setDemandId(Long demandId) { this.demandId = demandId; }
    public java.util.List<Long> getDeviceIds() { return deviceIds; }
    public void setDeviceIds(java.util.List<Long> deviceIds) { this.deviceIds = deviceIds; }
    public String getParticipateDevices() { return participateDevices; }
    public void setParticipateDevices(String participateDevices) { this.participateDevices = participateDevices; }
    public String getBuildNote() { return buildNote; }
    public void setBuildNote(String buildNote) { this.buildNote = buildNote; }
    public String getDemandNo() { return demandNo; }
    public void setDemandNo(String demandNo) { this.demandNo = demandNo; }
    public String getDemandTitle() { return demandTitle; }
    public void setDemandTitle(String demandTitle) { this.demandTitle = demandTitle; }
    public String getSchemeName() { return schemeName; }
    public void setSchemeName(String schemeName) { this.schemeName = schemeName; }
    public String getAllocMode() { return allocMode; }
    public void setAllocMode(String allocMode) { this.allocMode = allocMode; }
}

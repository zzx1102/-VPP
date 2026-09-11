package com.ruoyi.system.domain;

import java.math.BigDecimal;

public class VppControlPlanItem
{
    private Long itemId;
    private Long planId;
    private Long meterId;
    private String meterName;
    /** When set, target is addressed to this device under the meter */
    private Long deviceId;
    private String deviceCode;
    private String deviceName;
    private String resourceType;
    private Integer pointIndex;
    private BigDecimal targetDownMw;

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public Long getPlanId() { return planId; }
    public void setPlanId(Long planId) { this.planId = planId; }
    public Long getMeterId() { return meterId; }
    public void setMeterId(Long meterId) { this.meterId = meterId; }
    public String getMeterName() { return meterName; }
    public void setMeterName(String meterName) { this.meterName = meterName; }
    public Long getDeviceId() { return deviceId; }
    public void setDeviceId(Long deviceId) { this.deviceId = deviceId; }
    public String getDeviceCode() { return deviceCode; }
    public void setDeviceCode(String deviceCode) { this.deviceCode = deviceCode; }
    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }
    public Integer getPointIndex() { return pointIndex; }
    public void setPointIndex(Integer pointIndex) { this.pointIndex = pointIndex; }
    public BigDecimal getTargetDownMw() { return targetDownMw; }
    public void setTargetDownMw(BigDecimal targetDownMw) { this.targetDownMw = targetDownMw; }
}

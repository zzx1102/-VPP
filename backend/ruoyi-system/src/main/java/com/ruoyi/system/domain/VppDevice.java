package com.ruoyi.system.domain;

import java.math.BigDecimal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.core.domain.BaseEntity;

/** VPP device under a meter (1:N), Excel import/export supported */
public class VppDevice extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long deviceId;

    @NotNull(message = "meterId required")
    private Long meterId;

    @Excel(name = "户号编码", sort = 1)
    private String meterNo;

    @Excel(name = "户号名称", type = Excel.Type.EXPORT, sort = 2)
    private String meterName;

    @Excel(name = "用户名称", type = Excel.Type.EXPORT, sort = 3)
    private String customerName;

    @Excel(name = "设备编码", sort = 4)
    @NotBlank(message = "deviceCode required")
    private String deviceCode;

    @Excel(name = "设备名称", sort = 5)
    @NotBlank(message = "deviceName required")
    private String deviceName;

    @Excel(name = "资源类型", sort = 6, readConverterExp = "LOAD=负荷,PV=光伏,STORAGE=储能,CHARGE=充电", combo = {"LOAD", "PV", "STORAGE", "CHARGE"})
    @NotBlank(message = "resourceType required")
    private String resourceType;

    @Excel(name = "设备细类", sort = 7, combo = {"AC_CENTRAL", "AC_SPLIT", "LIGHTING", "OTHER_LOAD", "ESS", "EV_PILE", "EV_STATION", "PV_ROOF", "PV_GROUND", "OTHER"})
    private String deviceSubtype;

    @Excel(name = "设备型号", sort = 8)
    private String deviceModel;

    @Excel(name = "设备台数", sort = 9)
    private Integer deviceCount;

    @Excel(name = "控制方式", sort = 10, readConverterExp = "REMOTE=远程,LOCAL=手动,SEMI=半自动", combo = {"REMOTE", "LOCAL", "SEMI"})
    private String controlMode;

    @Excel(name = "当前设定温度", sort = 11)
    private BigDecimal setpointDefault;

    @Excel(name = "可调下限温度", sort = 12)
    private BigDecimal setpointMin;

    @Excel(name = "可调上限温度", sort = 13)
    private BigDecimal setpointMax;

    @Excel(name = "储能容量MWh", sort = 14)
    private BigDecimal capacityMwh;

    @Excel(name = "SOC下限百分比", sort = 15)
    private BigDecimal socMinPct;

    /** Current SOC % (SIM runtime) */
    private BigDecimal socPct;

    @Excel(name = "额定功率MW", sort = 16)
    private BigDecimal ratedMw;

    /** Current operating power MW (SIM runtime) */
    private BigDecimal simPowerMw;

    @Excel(name = "最大可上调MW", sort = 17)
    private BigDecimal maxUpMw;

    @Excel(name = "最大可下调MW", sort = 18)
    private BigDecimal maxDownMw;

    @Excel(name = "安装位置", sort = 19)
    private String locationNote;

    @Excel(name = "补充说明", sort = 20)
    private String remark;

    @Excel(name = "状态", sort = 21, readConverterExp = "0=正常,1=停用", combo = {"0", "1"})
    private String status;

    /** IDLE / CTRL — SIM dispatch runtime flag */
    private String runStatus;

    public Long getDeviceId() { return deviceId; }
    public void setDeviceId(Long deviceId) { this.deviceId = deviceId; }
    public Long getMeterId() { return meterId; }
    public void setMeterId(Long meterId) { this.meterId = meterId; }
    public String getMeterNo() { return meterNo; }
    public void setMeterNo(String meterNo) { this.meterNo = meterNo; }
    public String getMeterName() { return meterName; }
    public void setMeterName(String meterName) { this.meterName = meterName; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public String getDeviceCode() { return deviceCode; }
    public void setDeviceCode(String deviceCode) { this.deviceCode = deviceCode; }
    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }
    public String getDeviceSubtype() { return deviceSubtype; }
    public void setDeviceSubtype(String deviceSubtype) { this.deviceSubtype = deviceSubtype; }
    public String getDeviceModel() { return deviceModel; }
    public void setDeviceModel(String deviceModel) { this.deviceModel = deviceModel; }
    public Integer getDeviceCount() { return deviceCount; }
    public void setDeviceCount(Integer deviceCount) { this.deviceCount = deviceCount; }
    public String getControlMode() { return controlMode; }
    public void setControlMode(String controlMode) { this.controlMode = controlMode; }
    public BigDecimal getSetpointDefault() { return setpointDefault; }
    public void setSetpointDefault(BigDecimal setpointDefault) { this.setpointDefault = setpointDefault; }
    public BigDecimal getSetpointMin() { return setpointMin; }
    public void setSetpointMin(BigDecimal setpointMin) { this.setpointMin = setpointMin; }
    public BigDecimal getSetpointMax() { return setpointMax; }
    public void setSetpointMax(BigDecimal setpointMax) { this.setpointMax = setpointMax; }
    public BigDecimal getCapacityMwh() { return capacityMwh; }
    public void setCapacityMwh(BigDecimal capacityMwh) { this.capacityMwh = capacityMwh; }
    public BigDecimal getSocMinPct() { return socMinPct; }
    public void setSocMinPct(BigDecimal socMinPct) { this.socMinPct = socMinPct; }
    public BigDecimal getSocPct() { return socPct; }
    public void setSocPct(BigDecimal socPct) { this.socPct = socPct; }
    public BigDecimal getRatedMw() { return ratedMw; }
    public void setRatedMw(BigDecimal ratedMw) { this.ratedMw = ratedMw; }
    public BigDecimal getSimPowerMw() { return simPowerMw; }
    public void setSimPowerMw(BigDecimal simPowerMw) { this.simPowerMw = simPowerMw; }
    public BigDecimal getMaxUpMw() { return maxUpMw; }
    public void setMaxUpMw(BigDecimal maxUpMw) { this.maxUpMw = maxUpMw; }
    public BigDecimal getMaxDownMw() { return maxDownMw; }
    public void setMaxDownMw(BigDecimal maxDownMw) { this.maxDownMw = maxDownMw; }
    public String getLocationNote() { return locationNote; }
    public void setLocationNote(String locationNote) { this.locationNote = locationNote; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getRunStatus() { return runStatus; }
    public void setRunStatus(String runStatus) { this.runStatus = runStatus; }
}

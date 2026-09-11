package com.ruoyi.system.domain;

import java.math.BigDecimal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.core.domain.BaseEntity;

/**
 * VPP-户号资源：含设备细类/设定温度/可控方式等，供 AI 调控建议与 Excel 导入使用。
 */
public class VppMeter extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long meterId;
    @NotNull(message = "customerId required")
    private Long customerId;

    /** 导入用：所属用户编码（非表字段） */
    @Excel(name = "用户编码", sort = 1)
    private String customerCode;

    @Excel(name = "用户名称", type = Excel.Type.EXPORT, sort = 2)
    private String customerName;

    @Excel(name = "户号编码", sort = 3)
    private String meterNo;

    @Excel(name = "户号名称", sort = 4)
    private String meterName;

    @Excel(name = "资源类型", sort = 5, readConverterExp = "LOAD=负荷,PV=光伏,STORAGE=储能,CHARGE=充电", combo = {"LOAD", "PV", "STORAGE", "CHARGE"})
    private String resourceType;

    @Excel(name = "设备细类", sort = 6, combo = {"AC_CENTRAL", "AC_SPLIT", "LIGHTING", "OTHER_LOAD", "ESS", "EV_PILE", "EV_STATION", "PV_ROOF", "PV_GROUND", "OTHER"})
    private String deviceSubtype;

    @Excel(name = "设备型号", sort = 7)
    private String deviceModel;

    @Excel(name = "设备台数", sort = 8)
    private Integer deviceCount;

    @Excel(name = "控制方式", sort = 9, readConverterExp = "REMOTE=远程,LOCAL=手动,SEMI=半自动", combo = {"REMOTE", "LOCAL", "SEMI"})
    private String controlMode;

    @Excel(name = "当前设定温度", sort = 10)
    private BigDecimal setpointDefault;

    @Excel(name = "可调下限温度", sort = 11)
    private BigDecimal setpointMin;

    @Excel(name = "可调上限温度", sort = 12)
    private BigDecimal setpointMax;

    @Excel(name = "储能容量MWh", sort = 13)
    private BigDecimal capacityMwh;

    @Excel(name = "SOC下限百分比", sort = 14)
    private BigDecimal socMinPct;

    @Excel(name = "安装位置", sort = 15)
    private String locationNote;

    @Excel(name = "设备补充说明", sort = 16)
    private String deviceDetail;

    @Excel(name = "额定功率MW", sort = 17)
    private BigDecimal ratedMw;

    @Excel(name = "聚合容量MW", sort = 18)
    private BigDecimal aggregateMw;

    @Excel(name = "最大可上调MW", sort = 19)
    private BigDecimal maxUpMw;

    @Excel(name = "最大可下调MW", sort = 20)
    private BigDecimal maxDownMw;

    @Excel(name = "响应级别", sort = 21, readConverterExp = "DAY_AHEAD=日前,INTRA_DAY=日内", combo = {"DAY_AHEAD", "INTRA_DAY"})
    private String responseLevel;

    @Excel(name = "地址", sort = 22)
    private String address;

    @Excel(name = "状态", sort = 23, readConverterExp = "0=正常,1=停用", combo = {"0", "1"})
    private String status;

    public Long getMeterId() { return meterId; }
    public void setMeterId(Long meterId) { this.meterId = meterId; }
    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public String getCustomerCode() { return customerCode; }
    public void setCustomerCode(String customerCode) { this.customerCode = customerCode; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    @NotBlank(message = "meterNo required")
    public String getMeterNo() { return meterNo; }
    public void setMeterNo(String meterNo) { this.meterNo = meterNo; }
    @NotBlank(message = "meterName required")
    public String getMeterName() { return meterName; }
    public void setMeterName(String meterName) { this.meterName = meterName; }
    @NotBlank(message = "resourceType required")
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
    public String getLocationNote() { return locationNote; }
    public void setLocationNote(String locationNote) { this.locationNote = locationNote; }
    public String getDeviceDetail() { return deviceDetail; }
    public void setDeviceDetail(String deviceDetail) { this.deviceDetail = deviceDetail; }
    public BigDecimal getRatedMw() { return ratedMw; }
    public void setRatedMw(BigDecimal ratedMw) { this.ratedMw = ratedMw; }
    public BigDecimal getAggregateMw() { return aggregateMw; }
    public void setAggregateMw(BigDecimal aggregateMw) { this.aggregateMw = aggregateMw; }
    public BigDecimal getMaxUpMw() { return maxUpMw; }
    public void setMaxUpMw(BigDecimal maxUpMw) { this.maxUpMw = maxUpMw; }
    public BigDecimal getMaxDownMw() { return maxDownMw; }
    public void setMaxDownMw(BigDecimal maxDownMw) { this.maxDownMw = maxDownMw; }
    public String getResponseLevel() { return responseLevel; }
    public void setResponseLevel(String responseLevel) { this.responseLevel = responseLevel; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}

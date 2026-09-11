package com.ruoyi.system.domain;

import java.math.BigDecimal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.core.domain.BaseEntity;

/** Aggregate power customer */
public class VppCustomer extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long customerId;

    @Excel(name = "Customer Code")
    private String customerCode;

    @Excel(name = "Customer Name")
    private String customerName;

    @Excel(name = "Contact")
    private String contactName;

    @Excel(name = "Phone")
    private String contactPhone;

    private String orgCode;

    /** 0=normal 1=disabled */
    @Excel(name = "Status", readConverterExp = "0=normal,1=disabled")
    private String status;

    private Integer meterCount;
    private BigDecimal aggregateMw;

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }

    @NotBlank(message = "customerCode required")
    @Size(max = 32, message = "customerCode max 32")
    public String getCustomerCode() { return customerCode; }
    public void setCustomerCode(String customerCode) { this.customerCode = customerCode; }

    @NotBlank(message = "customerName required")
    @Size(max = 50, message = "customerName max 50")
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }

    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }
    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
    public String getOrgCode() { return orgCode; }
    public void setOrgCode(String orgCode) { this.orgCode = orgCode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getMeterCount() { return meterCount; }
    public void setMeterCount(Integer meterCount) { this.meterCount = meterCount; }
    public BigDecimal getAggregateMw() { return aggregateMw; }
    public void setAggregateMw(BigDecimal aggregateMw) { this.aggregateMw = aggregateMw; }
}

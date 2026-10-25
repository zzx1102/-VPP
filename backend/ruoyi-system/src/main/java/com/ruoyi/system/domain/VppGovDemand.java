package com.ruoyi.system.domain;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class VppGovDemand extends BaseEntity
{
    private static final long serialVersionUID = 1L;
    private Long demandId;
    private String demandNo;
    @NotBlank(message = "需求标题不能为空")
    private String title;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date tradeDate;
    private Integer startPoint;
    private Integer endPoint;
    @NotNull(message = "削峰目标不能为空")
    private BigDecimal targetDownMw;
    private Long schemeId;
    private String schemeName;
    private String status;
    private List<VppControlPlan> plans;

    public Long getDemandId() { return demandId; }
    public void setDemandId(Long demandId) { this.demandId = demandId; }
    public String getDemandNo() { return demandNo; }
    public void setDemandNo(String demandNo) { this.demandNo = demandNo; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Date getTradeDate() { return tradeDate; }
    public void setTradeDate(Date tradeDate) { this.tradeDate = tradeDate; }
    public Integer getStartPoint() { return startPoint; }
    public void setStartPoint(Integer startPoint) { this.startPoint = startPoint; }
    public Integer getEndPoint() { return endPoint; }
    public void setEndPoint(Integer endPoint) { this.endPoint = endPoint; }
    public BigDecimal getTargetDownMw() { return targetDownMw; }
    public void setTargetDownMw(BigDecimal targetDownMw) { this.targetDownMw = targetDownMw; }
    public Long getSchemeId() { return schemeId; }
    public void setSchemeId(Long schemeId) { this.schemeId = schemeId; }
    public String getSchemeName() { return schemeName; }
    public void setSchemeName(String schemeName) { this.schemeName = schemeName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public List<VppControlPlan> getPlans() { return plans; }
    public void setPlans(List<VppControlPlan> plans) { this.plans = plans; }
}

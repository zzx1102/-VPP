package com.ruoyi.system.domain;

import java.math.BigDecimal;

/**
 * VPP-AI 调控建议条目（内存 DTO，由知识库+户号分摊动态生成）。
 */
public class VppKbAdviceItem
{
    private Long meterId;
    private String meterName;
    private String resourceType;
    private BigDecimal targetDownMw;
    private String actionCode;
    private String actionTitle;
    private String suggestion;
    private String detail;
    private String paramHint;
    private Long articleId;
    private Integer score;

    public Long getMeterId() { return meterId; }
    public void setMeterId(Long meterId) { this.meterId = meterId; }
    public String getMeterName() { return meterName; }
    public void setMeterName(String meterName) { this.meterName = meterName; }
    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }
    public BigDecimal getTargetDownMw() { return targetDownMw; }
    public void setTargetDownMw(BigDecimal targetDownMw) { this.targetDownMw = targetDownMw; }
    public String getActionCode() { return actionCode; }
    public void setActionCode(String actionCode) { this.actionCode = actionCode; }
    public String getActionTitle() { return actionTitle; }
    public void setActionTitle(String actionTitle) { this.actionTitle = actionTitle; }
    public String getSuggestion() { return suggestion; }
    public void setSuggestion(String suggestion) { this.suggestion = suggestion; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
    public String getParamHint() { return paramHint; }
    public void setParamHint(String paramHint) { this.paramHint = paramHint; }
    public Long getArticleId() { return articleId; }
    public void setArticleId(Long articleId) { this.articleId = articleId; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
}

package com.ruoyi.system.domain;

import com.ruoyi.common.core.domain.BaseEntity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * VPP-调控与电价知识库条目：设备调控经验 + 电价误差复盘。
 */
public class VppKbArticle extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long articleId;
    @NotBlank(message = "标题不能为空")
    @Size(max = 200, message = "标题不能超过200字")
    private String title;
    /** LOAD / STORAGE / PV / CHARGE / PRICE / ALL */
    private String resourceType;
    /** PEAK_DOWN / VALLEY_UP / EMERGENCY */
    private String scenario;
    private String keywords;
    private String summary;
    @NotBlank(message = "内容不能为空")
    private String content;
    private String actionCode;
    private String paramHint;
    private Integer priority;
    private String status;

    public Long getArticleId() { return articleId; }
    public void setArticleId(Long articleId) { this.articleId = articleId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }
    public String getScenario() { return scenario; }
    public void setScenario(String scenario) { this.scenario = scenario; }
    public String getKeywords() { return keywords; }
    public void setKeywords(String keywords) { this.keywords = keywords; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getActionCode() { return actionCode; }
    public void setActionCode(String actionCode) { this.actionCode = actionCode; }
    public String getParamHint() { return paramHint; }
    public void setParamHint(String paramHint) { this.paramHint = paramHint; }
    public Integer getPriority() { return priority; }
    public void setPriority(Integer priority) { this.priority = priority; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}

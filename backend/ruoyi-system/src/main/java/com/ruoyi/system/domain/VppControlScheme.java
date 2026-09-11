package com.ruoyi.system.domain;

import com.ruoyi.common.core.domain.BaseEntity;

public class VppControlScheme extends BaseEntity
{
    private static final long serialVersionUID = 1L;
    private Long schemeId;
    private String schemeCode;
    private String schemeName;
    private String allocMode;
    private String description;
    private String status;

    public Long getSchemeId() { return schemeId; }
    public void setSchemeId(Long schemeId) { this.schemeId = schemeId; }
    public String getSchemeCode() { return schemeCode; }
    public void setSchemeCode(String schemeCode) { this.schemeCode = schemeCode; }
    public String getSchemeName() { return schemeName; }
    public void setSchemeName(String schemeName) { this.schemeName = schemeName; }
    public String getAllocMode() { return allocMode; }
    public void setAllocMode(String allocMode) { this.allocMode = allocMode; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}

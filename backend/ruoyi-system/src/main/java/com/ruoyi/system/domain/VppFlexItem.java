package com.ruoyi.system.domain;

import java.math.BigDecimal;

public class VppFlexItem
{
    private Long itemId;
    private Long declarationId;
    private Integer pointIndex;
    private BigDecimal upMw;
    private BigDecimal downMw;

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public Long getDeclarationId() { return declarationId; }
    public void setDeclarationId(Long declarationId) { this.declarationId = declarationId; }
    public Integer getPointIndex() { return pointIndex; }
    public void setPointIndex(Integer pointIndex) { this.pointIndex = pointIndex; }
    public BigDecimal getUpMw() { return upMw; }
    public void setUpMw(BigDecimal upMw) { this.upMw = upMw; }
    public BigDecimal getDownMw() { return downMw; }
    public void setDownMw(BigDecimal downMw) { this.downMw = downMw; }
}

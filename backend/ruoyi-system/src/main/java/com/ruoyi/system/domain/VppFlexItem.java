package com.ruoyi.system.domain;

import java.math.BigDecimal;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.annotation.Excel.ColumnType;

public class VppFlexItem
{
    private Long itemId;
    private Long declarationId;
    /** 表头文字与前端导入模板逐字绑定，改名会直接破坏 Excel 导入 */
    @Excel(name = "点号", sort = 1, cellType = ColumnType.NUMERIC)
    private Integer pointIndex;
    @Excel(name = "上调MW", sort = 2)
    private BigDecimal upMw;
    @Excel(name = "下调MW", sort = 3)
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

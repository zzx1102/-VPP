package com.ruoyi.system.domain;

import java.math.BigDecimal;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.annotation.Excel.ColumnType;

/**
 * 可调能力明细：按 15 分钟点申报该时段最大功率 / 最小功率（MW）。
 */
public class VppFlexItem
{
    private Long itemId;
    private Long declarationId;
    /** 表头文字与前端导入模板逐字绑定，改名会直接破坏 Excel 导入 */
    @Excel(name = "点号", sort = 1, cellType = ColumnType.NUMERIC)
    private Integer pointIndex;
    @Excel(name = "最大功率MW", sort = 2)
    private BigDecimal maxMw;
    @Excel(name = "最小功率MW", sort = 3)
    private BigDecimal minMw;

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public Long getDeclarationId() { return declarationId; }
    public void setDeclarationId(Long declarationId) { this.declarationId = declarationId; }
    public Integer getPointIndex() { return pointIndex; }
    public void setPointIndex(Integer pointIndex) { this.pointIndex = pointIndex; }
    public BigDecimal getMaxMw() { return maxMw; }
    public void setMaxMw(BigDecimal maxMw) { this.maxMw = maxMw; }
    public BigDecimal getMinMw() { return minMw; }
    public void setMinMw(BigDecimal minMw) { this.minMw = minMw; }
}

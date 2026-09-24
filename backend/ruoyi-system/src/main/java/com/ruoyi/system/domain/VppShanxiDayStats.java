package com.ruoyi.system.domain;

import java.math.BigDecimal;
import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;

/** ɽ������ƽ̨������ͳ�ƣ�����/���/��� + ��ۣ� */
public class VppShanxiDayStats extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long id;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date tradeDate;
    private BigDecimal avgPrice;
    private BigDecimal maxPrice;
    private BigDecimal minPrice;
    private String season;
    /** ����Դ����ռ�� 0~1 */
    private BigDecimal renewableShare;
    private String sourceCode;
    private String remark;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Date getTradeDate() { return tradeDate; }
    public void setTradeDate(Date tradeDate) { this.tradeDate = tradeDate; }
    public BigDecimal getAvgPrice() { return avgPrice; }
    public void setAvgPrice(BigDecimal avgPrice) { this.avgPrice = avgPrice; }
    public BigDecimal getMaxPrice() { return maxPrice; }
    public void setMaxPrice(BigDecimal maxPrice) { this.maxPrice = maxPrice; }
    public BigDecimal getMinPrice() { return minPrice; }
    public void setMinPrice(BigDecimal minPrice) { this.minPrice = minPrice; }
    public String getSeason() { return season; }
    public void setSeason(String season) { this.season = season; }
    public BigDecimal getRenewableShare() { return renewableShare; }
    public void setRenewableShare(BigDecimal renewableShare) { this.renewableShare = renewableShare; }
    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}

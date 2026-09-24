package com.ruoyi.system.domain;

import java.math.BigDecimal;
import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;

/**
 * VPP daily forecast vs actual metrics.
 */
public class VppPriceCompareDay extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    private Long id;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date tradeDate;
    private String city;
    private BigDecimal mae;
    private BigDecimal mape;
    private BigDecimal rmse;
    private BigDecimal peakHourErr;
    private Integer sampleHours;
    private String statusCode;
    private String actualSource;
    private String forecastSource;
    /** DeepSeek nightly review text */
    private String aiReview;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Date getTradeDate() { return tradeDate; }
    public void setTradeDate(Date tradeDate) { this.tradeDate = tradeDate; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public BigDecimal getMae() { return mae; }
    public void setMae(BigDecimal mae) { this.mae = mae; }
    public BigDecimal getMape() { return mape; }
    public void setMape(BigDecimal mape) { this.mape = mape; }
    public BigDecimal getRmse() { return rmse; }
    public void setRmse(BigDecimal rmse) { this.rmse = rmse; }
    public BigDecimal getPeakHourErr() { return peakHourErr; }
    public void setPeakHourErr(BigDecimal peakHourErr) { this.peakHourErr = peakHourErr; }
    public Integer getSampleHours() { return sampleHours; }
    public void setSampleHours(Integer sampleHours) { this.sampleHours = sampleHours; }
    public String getStatusCode() { return statusCode; }
    public void setStatusCode(String statusCode) { this.statusCode = statusCode; }
    public String getActualSource() { return actualSource; }
    public void setActualSource(String actualSource) { this.actualSource = actualSource; }
    public String getForecastSource() { return forecastSource; }
    public void setForecastSource(String forecastSource) { this.forecastSource = forecastSource; }
    public String getAiReview() { return aiReview; }
    public void setAiReview(String aiReview) { this.aiReview = aiReview; }
}

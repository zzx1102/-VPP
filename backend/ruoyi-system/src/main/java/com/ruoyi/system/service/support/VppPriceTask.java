package com.ruoyi.system.service.support;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.ruoyi.system.service.IVppPriceCompareService;

/**
 * Quartz bean: enable jobs in System Monitor.
 * Cron examples (Asia/Shanghai server clock):
 * - pullOfficialTomorrow  0 30 20 * * ?
 * - forecastTomorrow      0 0 23 * * ?
 * - compareYesterday      0 10 1 * * ?
 * - reviewTonight         0 0 22 * * ?   DeepSeek 复盘估测电价
 */
@Component("vppPriceTask")
public class VppPriceTask
{
    private static final Logger log = LoggerFactory.getLogger(VppPriceTask.class);
    private static final ZoneId SH = ZoneId.of("Asia/Shanghai");
    private static final String CITY = "\u592A\u539F";

    @Autowired
    private IVppPriceCompareService priceCompareService;

    public void pullOfficialTomorrow()
    {
        LocalDate d = LocalDate.now(SH).plusDays(1);
        try
        {
            int n = priceCompareService.pullOfficial(d);
            log.info("vppPriceTask.pullOfficialTomorrow {} rows={}", d, n);
        }
        catch (Exception e)
        {
            log.warn("vppPriceTask.pullOfficialTomorrow failed {}: {}", d, e.getMessage());
        }
    }

    public void forecastTomorrow()
    {
        LocalDate d = LocalDate.now(SH).plusDays(1);
        try
        {
            int n = priceCompareService.forecastDay(d, CITY);
            log.info("vppPriceTask.forecastTomorrow {} rows={}", d, n);
        }
        catch (Exception e)
        {
            log.warn("vppPriceTask.forecastTomorrow failed {}: {}", d, e.getMessage());
        }
    }

    public void compareYesterday()
    {
        LocalDate d = LocalDate.now(SH).minusDays(1);
        try
        {
            try
            {
                priceCompareService.pullOfficial(d);
            }
            catch (Exception e)
            {
                log.warn("compareYesterday backfill actual: {}", e.getMessage());
            }
            try
            {
                priceCompareService.forecastDay(d, CITY);
            }
            catch (Exception e)
            {
                log.warn("compareYesterday backfill forecast: {}", e.getMessage());
            }
            Map<String, Object> m = priceCompareService.compareDay(d, CITY);
            log.info("vppPriceTask.compareYesterday {} => {}", d, m);
        }
        catch (Exception e)
        {
            log.warn("vppPriceTask.compareYesterday failed {}: {}", d, e.getMessage());
        }
    }

    /** 每晚 22:00：刷新当日曲线并用业务助手 DeepSeek 密钥复盘估测电价 */
    public void reviewTonight()
    {
        LocalDate d = LocalDate.now(SH);
        try
        {
            Map<String, Object> m = priceCompareService.reviewTonight(d, CITY);
            log.info("vppPriceTask.reviewTonight {} aiSkipped={} reviewLen={}",
                d, m.get("aiSkipped"),
                m.get("aiReview") != null ? String.valueOf(m.get("aiReview")).length() : 0);
        }
        catch (Exception e)
        {
            log.warn("vppPriceTask.reviewTonight failed {}: {}", d, e.getMessage());
        }
    }
}

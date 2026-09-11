package com.ruoyi.system.service.support;

import java.time.LocalDate;
import java.time.ZoneId;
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
 */
@Component("vppPriceTask")
public class VppPriceTask
{
    private static final Logger log = LoggerFactory.getLogger(VppPriceTask.class);
    private static final ZoneId SH = ZoneId.of("Asia/Shanghai");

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
            int n = priceCompareService.forecastDay(d, "\u592A\u539F");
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
            // backfill official if missing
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
                priceCompareService.forecastDay(d, "\u592A\u539F");
            }
            catch (Exception e)
            {
                log.warn("compareYesterday backfill forecast: {}", e.getMessage());
            }
            java.util.Map<String, Object> m = priceCompareService.compareDay(d, "\u592A\u539F");
            log.info("vppPriceTask.compareYesterday {} => {}", d, m);
        }
        catch (Exception e)
        {
            log.warn("vppPriceTask.compareYesterday failed {}: {}", d, e.getMessage());
        }
    }
}

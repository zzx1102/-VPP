package com.ruoyi.system.service.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.service.ISysConfigService;

/**
 * Energy-Charts day-ahead prices (CC BY 4.0), 15-min -> hourly mean.
 */
@Component
public class EnergyChartsPriceProvider implements IVppMarketPriceProvider
{
    private static final Logger log = LoggerFactory.getLogger(EnergyChartsPriceProvider.class);
    private static final ZoneId MARKET_ZONE = ZoneId.of("Europe/Berlin");
    private static final String SOURCE = "ENERGY_CHARTS_DE_LU";

    @Autowired
    private ISysConfigService configService;

    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(25))
        .build();

    @Override
    public String sourceCode()
    {
        return SOURCE;
    }

    @Override
    public String currency()
    {
        return "EUR";
    }

    @Override
    public List<HourPrice> fetchDayAhead(LocalDate tradeDate)
    {
        String zone = zoneCode();
        ZonedDateTime start = tradeDate.atStartOfDay(MARKET_ZONE);
        ZonedDateTime end = tradeDate.plusDays(1).atStartOfDay(MARKET_ZONE);
        String url = "https://api.energy-charts.info/price?bzn=" + zone
            + "&start=" + start.toEpochSecond()
            + "&end=" + end.toEpochSecond();
        try
        {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(45))
                .GET()
                .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300)
            {
                throw new ServiceException("Energy-Charts HTTP " + resp.statusCode());
            }
            JSONObject root = JSON.parseObject(resp.body());
            if (root == null)
            {
                throw new ServiceException("Energy-Charts empty body");
            }
            JSONArray times = root.getJSONArray("unix_seconds");
            JSONArray prices = root.getJSONArray("price");
            if (times == null || prices == null || times.isEmpty())
            {
                throw new ServiceException("Energy-Charts no price points for " + tradeDate);
            }
            Map<Integer, List<Double>> buckets = new HashMap<>();
            for (int i = 0; i < times.size() && i < prices.size(); i++)
            {
                if (prices.get(i) == null)
                {
                    continue;
                }
                long ts = times.getLongValue(i);
                LocalDate d = Instant.ofEpochSecond(ts).atZone(MARKET_ZONE).toLocalDate();
                if (!d.equals(tradeDate))
                {
                    continue;
                }
                int hour = Instant.ofEpochSecond(ts).atZone(MARKET_ZONE).getHour();
                buckets.computeIfAbsent(hour, k -> new ArrayList<>()).add(prices.getDoubleValue(i));
            }
            List<HourPrice> out = new ArrayList<>();
            for (int h = 0; h < 24; h++)
            {
                List<Double> vals = buckets.get(h);
                if (vals == null || vals.isEmpty())
                {
                    continue;
                }
                double sum = 0;
                for (Double v : vals)
                {
                    sum += v;
                }
                BigDecimal avg = BigDecimal.valueOf(sum / vals.size()).setScale(2, RoundingMode.HALF_UP);
                out.add(new HourPrice(h, avg));
            }
            if (out.isEmpty())
            {
                throw new ServiceException("Energy-Charts hourly empty for " + tradeDate);
            }
            log.info("Energy-Charts {} hours={} zone={}", tradeDate, out.size(), zone);
            return out;
        }
        catch (ServiceException e)
        {
            throw e;
        }
        catch (Exception e)
        {
            log.warn("Energy-Charts fetch failed: {}", e.getMessage());
            throw new ServiceException("Energy-Charts fetch failed: " + e.getMessage());
        }
    }

    private String zoneCode()
    {
        try
        {
            String v = configService.selectConfigByKey("vpp.price.zone");
            if (StringUtils.isNotEmpty(v))
            {
                return v.trim();
            }
        }
        catch (Exception ignored)
        {
        }
        return "DE-LU";
    }
}

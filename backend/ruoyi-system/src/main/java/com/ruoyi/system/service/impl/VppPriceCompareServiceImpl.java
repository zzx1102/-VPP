package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppPriceCompareDay;
import com.ruoyi.system.domain.VppPriceCurve;
import com.ruoyi.system.mapper.VppPriceCompareMapper;
import com.ruoyi.system.service.ISysConfigService;
import com.ruoyi.system.service.IVppPriceCompareService;
import com.ruoyi.system.service.support.IVppMarketPriceProvider;
import com.ruoyi.system.service.support.IVppMarketPriceProvider.HourPrice;

@Service
public class VppPriceCompareServiceImpl implements IVppPriceCompareService
{
    private static final Logger log = LoggerFactory.getLogger(VppPriceCompareServiceImpl.class);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final ZoneId SH = ZoneId.of("Asia/Shanghai");
    private static final String CITY_DEFAULT = "\u592A\u539F";
    private static final String ROLE_FORECAST = "FORECAST";
    private static final String ROLE_ACTUAL = "ACTUAL";
    private static final String SRC_WEATHER = "WEATHER_MODEL";
    private static final double HDD_BASE = 18.0;
    private static final double CDD_BASE = 26.0;

    private static final double[][] CITY_COORDS = {
        { 37.87, 112.55 } // Taiyuan
    };

    @Autowired
    private VppPriceCompareMapper priceMapper;

    @Autowired
    private IVppMarketPriceProvider marketPriceProvider;

    @Autowired
    private ISysConfigService configService;

    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(12))
        .build();

    @Override
    public int pullOfficial(LocalDate tradeDate)
    {
        List<HourPrice> hours = marketPriceProvider.fetchDayAhead(tradeDate);
        double fx = eurCny();
        Date day = toDate(tradeDate);
        String city = CITY_DEFAULT;
        int n = 0;
        for (HourPrice hp : hours)
        {
            VppPriceCurve row = new VppPriceCurve();
            row.setTradeDate(day);
            row.setHourSlot(hp.getHour());
            row.setRoleType(ROLE_ACTUAL);
            row.setCity(city);
            row.setPriceSrc(hp.getPrice());
            row.setCurrencySrc(marketPriceProvider.currency());
            BigDecimal cny = hp.getPrice().multiply(BigDecimal.valueOf(fx)).setScale(2, RoundingMode.HALF_UP);
            row.setPriceCny(cny);
            row.setSourceCode(marketPriceProvider.sourceCode());
            priceMapper.upsertCurve(row);
            n++;
        }
        log.info("pullOfficial {} rows={}", tradeDate, n);
        return n;
    }

    @Override
    public int forecastDay(LocalDate tradeDate, String city)
    {
        String c = normalizeCity(city);
        double[] latlon = CITY_COORDS[0];
        String url = "https://api.open-meteo.com/v1/forecast?latitude=" + latlon[0]
            + "&longitude=" + latlon[1]
            + "&hourly=temperature_2m,shortwave_radiation,wind_speed_10m,precipitation"
            + "&start_date=" + tradeDate.format(DAY)
            + "&end_date=" + tradeDate.format(DAY)
            + "&timezone=Asia%2FShanghai";
        JSONObject root = fetchJson(url);
        JSONObject hourly = root == null ? null : root.getJSONObject("hourly");
        if (hourly == null)
        {
            throw new ServiceException("Open-Meteo hourly empty");
        }
        JSONArray times = hourly.getJSONArray("time");
        JSONArray temp = hourly.getJSONArray("temperature_2m");
        JSONArray rad = hourly.getJSONArray("shortwave_radiation");
        JSONArray wind = hourly.getJSONArray("wind_speed_10m");
        JSONArray precip = hourly.getJSONArray("precipitation");
        if (times == null || times.isEmpty())
        {
            throw new ServiceException("Open-Meteo no hourly times");
        }
        double base = basePrice();
        Date day = toDate(tradeDate);
        int n = 0;
        for (int i = 0; i < times.size() && i < 24; i++)
        {
            double t = num(temp, i);
            double r = num(rad, i);
            double w = num(wind, i);
            double p = num(precip, i);
            Map<String, Double> impact = hourlyImpact(t, r, w, p, base);
            VppPriceCurve row = new VppPriceCurve();
            row.setTradeDate(day);
            row.setHourSlot(i);
            row.setRoleType(ROLE_FORECAST);
            row.setCity(c);
            row.setPriceCny(BigDecimal.valueOf(impact.get("estPrice")).setScale(2, RoundingMode.HALF_UP));
            row.setPriceSrc(row.getPriceCny());
            row.setCurrencySrc("CNY");
            row.setSourceCode(SRC_WEATHER);
            row.setPriceIndex(BigDecimal.valueOf(impact.get("priceIndex")).setScale(2, RoundingMode.HALF_UP));
            priceMapper.upsertCurve(row);
            n++;
        }
        log.info("forecastDay {} city={} rows={}", tradeDate, c, n);
        return n;
    }

    @Override
    public Map<String, Object> compareDay(LocalDate tradeDate, String city)
    {
        String c = normalizeCity(city);
        Date day = toDate(tradeDate);
        List<VppPriceCurve> fc = priceMapper.selectCurveByRole(day, ROLE_FORECAST, c);
        List<VppPriceCurve> ac = priceMapper.selectCurveByRole(day, ROLE_ACTUAL, c);
        Map<Integer, Double> fMap = new LinkedHashMap<>();
        Map<Integer, Double> aMap = new LinkedHashMap<>();
        String fSrc = SRC_WEATHER;
        String aSrc = marketPriceProvider.sourceCode();
        for (VppPriceCurve r : fc)
        {
            if (r.getPriceCny() != null)
            {
                fMap.put(r.getHourSlot(), r.getPriceCny().doubleValue());
            }
            if (StringUtils.isNotEmpty(r.getSourceCode()))
            {
                fSrc = r.getSourceCode();
            }
        }
        for (VppPriceCurve r : ac)
        {
            if (r.getPriceCny() != null)
            {
                aMap.put(r.getHourSlot(), r.getPriceCny().doubleValue());
            }
            if (StringUtils.isNotEmpty(r.getSourceCode()))
            {
                aSrc = r.getSourceCode();
            }
        }
        double sumAbs = 0;
        double sumSq = 0;
        double sumApe = 0;
        int n = 0;
        double peakA = Double.NEGATIVE_INFINITY;
        double peakF = 0;
        int peakH = -1;
        for (int h = 0; h < 24; h++)
        {
            if (!fMap.containsKey(h) || !aMap.containsKey(h))
            {
                continue;
            }
            double fv = fMap.get(h);
            double av = aMap.get(h);
            double err = fv - av;
            sumAbs += Math.abs(err);
            sumSq += err * err;
            if (Math.abs(av) > 1e-6)
            {
                sumApe += Math.abs(err / av) * 100.0;
            }
            n++;
            if (av > peakA)
            {
                peakA = av;
                peakF = fv;
                peakH = h;
            }
        }
        VppPriceCompareDay row = new VppPriceCompareDay();
        row.setTradeDate(day);
        row.setCity(c);
        row.setSampleHours(n);
        row.setActualSource(aSrc);
        row.setForecastSource(fSrc);
        if (n == 0)
        {
            row.setStatusCode("MISSING");
            row.setMae(null);
            row.setMape(null);
            row.setRmse(null);
            row.setPeakHourErr(null);
        }
        else
        {
            row.setStatusCode(n >= 20 ? "OK" : "PARTIAL");
            row.setMae(BigDecimal.valueOf(sumAbs / n).setScale(4, RoundingMode.HALF_UP));
            row.setMape(BigDecimal.valueOf(sumApe / n).setScale(4, RoundingMode.HALF_UP));
            row.setRmse(BigDecimal.valueOf(Math.sqrt(sumSq / n)).setScale(4, RoundingMode.HALF_UP));
            if (peakH >= 0)
            {
                row.setPeakHourErr(BigDecimal.valueOf(peakF - peakA).setScale(4, RoundingMode.HALF_UP));
            }
        }
        priceMapper.upsertCompare(row);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tradeDate", tradeDate.format(DAY));
        out.put("city", c);
        out.put("mae", row.getMae());
        out.put("mape", row.getMape());
        out.put("rmse", row.getRmse());
        out.put("peakHourErr", row.getPeakHourErr());
        out.put("sampleHours", n);
        out.put("status", row.getStatusCode());
        out.put("actualSource", aSrc);
        out.put("forecastSource", fSrc);
        return out;
    }

    @Override
    public Map<String, Object> queryDay(String tradeDate, String city)
    {
        LocalDate d = parseDay(tradeDate, LocalDate.now(SH));
        String c = normalizeCity(city);
        Date day = toDate(d);
        List<VppPriceCurve> all = priceMapper.selectCurve(day, c);
        List<Map<String, Object>> forecast = new ArrayList<>();
        List<Map<String, Object>> actual = new ArrayList<>();
        for (VppPriceCurve r : all)
        {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("hour", r.getHourSlot());
            m.put("priceCny", r.getPriceCny());
            m.put("priceSrc", r.getPriceSrc());
            m.put("currencySrc", r.getCurrencySrc());
            m.put("source", r.getSourceCode());
            m.put("priceIndex", r.getPriceIndex());
            if (ROLE_FORECAST.equals(r.getRoleType()))
            {
                forecast.add(m);
            }
            else if (ROLE_ACTUAL.equals(r.getRoleType()))
            {
                actual.add(m);
            }
        }
        VppPriceCompareDay cmp = priceMapper.selectCompare(day, c);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tradeDate", d.format(DAY));
        out.put("city", c);
        out.put("forecast", forecast);
        out.put("actual", actual);
        out.put("compare", cmp);
        out.put("zone", zoneCode());
        out.put("fxEurCny", eurCny());
        out.put("basePrice", basePrice());
        out.put("marketLabel", "Energy-Charts DE-LU day-ahead (CC BY 4.0), not Shanxi spot");
        out.put("disclaimer",
            "\u53C2\u8003\u5E02\u573A\uFF1A\u5FB7\u56FD\u2013\u5362\u68EE\u5821\u65E5\u524D\u73B0\u8D27\uFF08Energy-Charts\uFF09\uFF0C\u975E\u5C71\u897F\u51FA\u6E05\u4EF7\u3002");
        List<VppPriceCompareDay> recent = priceMapper.selectCompareRecent(c, 14);
        out.put("recent", recent);
        return out;
    }

    @Override
    public Map<String, Object> refreshDay(String tradeDate, String city)
    {
        LocalDate d = parseDay(tradeDate, LocalDate.now(SH));
        String c = normalizeCity(city);
        Map<String, Object> out = new LinkedHashMap<>();
        try
        {
            out.put("actualRows", pullOfficial(d));
        }
        catch (Exception e)
        {
            log.warn("refresh pullOfficial: {}", e.getMessage());
            out.put("actualError", e.getMessage());
            out.put("actualRows", 0);
        }
        try
        {
            out.put("forecastRows", forecastDay(d, c));
        }
        catch (Exception e)
        {
            log.warn("refresh forecast: {}", e.getMessage());
            out.put("forecastError", e.getMessage());
            out.put("forecastRows", 0);
        }
        out.put("compare", compareDay(d, c));
        out.putAll(queryDay(d.format(DAY), c));
        return out;
    }

    private Map<String, Double> hourlyImpact(double tempC, double radWm2, double windKmh, double precipMm,
        double base)
    {
        double hdd = Math.max(0, HDD_BASE - tempC);
        double cdd = Math.max(0, tempC - CDD_BASE);
        double demand = Math.min(40, hdd * 1.8 + cdd * 2.2);
        // hourly W/m2 -> relief scale (peak sun ~800)
        double solarRelief = Math.min(22, Math.max(0, radWm2) / 40.0);
        double windRelief = Math.min(12, Math.max(0, windKmh - 4) * 0.35);
        double rainPenalty = precipMm > 2 ? Math.min(8, (precipMm - 2) * 1.5) : 0;
        double extreme = 0;
        if (tempC >= 35 || tempC <= -12)
        {
            extreme = 15;
        }
        else if (tempC >= 32 || tempC <= -8 || cdd >= 4 || hdd >= 10)
        {
            extreme = 6;
        }
        double index = 100 + demand - solarRelief - windRelief + rainPenalty + extreme;
        index = Math.max(70, Math.min(160, index));
        double est = base * index / 100.0;
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("priceIndex", round1(index));
        m.put("estPrice", round1(est));
        return m;
    }

    private JSONObject fetchJson(String url)
    {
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
                throw new ServiceException("Open-Meteo HTTP " + resp.statusCode());
            }
            return JSON.parseObject(resp.body());
        }
        catch (ServiceException e)
        {
            throw e;
        }
        catch (Exception e)
        {
            throw new ServiceException("Open-Meteo failed: " + e.getMessage());
        }
    }

    private static double num(JSONArray arr, int i)
    {
        if (arr == null || i >= arr.size() || arr.get(i) == null)
        {
            return 0;
        }
        return arr.getDoubleValue(i);
    }

    private static double round1(double v)
    {
        return Math.round(v * 10.0) / 10.0;
    }

    private double basePrice()
    {
        try
        {
            String v = configService.selectConfigByKey("vpp.base.price");
            if (StringUtils.isNotEmpty(v))
            {
                return Double.parseDouble(v.trim());
            }
        }
        catch (Exception ignored)
        {
        }
        return 400.0;
    }

    private double eurCny()
    {
        try
        {
            String v = configService.selectConfigByKey("vpp.fx.eur.cny");
            if (StringUtils.isNotEmpty(v))
            {
                return Double.parseDouble(v.trim());
            }
        }
        catch (Exception ignored)
        {
        }
        return 7.8;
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

    private String normalizeCity(String city)
    {
        if (StringUtils.isEmpty(city))
        {
            return CITY_DEFAULT;
        }
        String c = city.trim().replace("\u5E02", "");
        // 乱码/问号（前端编码损坏时常变成 ??）一律回退太原，避免预测与实际分城入库对不上
        if (c.isEmpty() || !c.matches(".*[\\u4e00-\\u9fa5].*"))
        {
            return CITY_DEFAULT;
        }
        return c;
    }

    private LocalDate parseDay(String s, LocalDate fallback)
    {
        if (StringUtils.isEmpty(s))
        {
            return fallback;
        }
        try
        {
            return LocalDate.parse(s.substring(0, 10), DAY);
        }
        catch (Exception e)
        {
            return fallback;
        }
    }

    private static Date toDate(LocalDate d)
    {
        return java.sql.Date.valueOf(d);
    }
}

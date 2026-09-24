package com.ruoyi.system.service.impl;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.service.ISysConfigService;
import com.ruoyi.system.service.IVppWeatherService;

/**
 * 气象数据来自 Open-Meteo（实况/预报/归档），并按温控负荷与风光出力估算电价压力。
 */
@Service
public class VppWeatherServiceImpl implements IVppWeatherService
{
    private static final Logger log = LoggerFactory.getLogger(VppWeatherServiceImpl.class);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final double HDD_BASE = 18.0;
    private static final double CDD_BASE = 26.0;

    private static final String[][] CITIES = {
        { "\u592A\u539F", "37.87", "112.55" },
        { "\u5927\u540C", "40.09", "113.30" },
        { "\u9633\u6CC9", "37.86", "113.58" },
        { "\u957F\u6CBB", "36.20", "113.12" },
        { "\u664B\u57CE", "35.50", "112.85" },
        { "\u6714\u5DDE", "39.33", "112.43" },
        { "\u664B\u4E2D", "37.69", "112.74" },
        { "\u8FD0\u57CE", "35.03", "111.00" },
        { "\u5FFB\u5DDE", "38.42", "112.73" },
        { "\u4E34\u6C7E", "36.09", "111.52" },
        { "\u5415\u6881", "37.52", "111.13" }
    };

    @Autowired
    private ISysConfigService configService;

    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(25))
        .build();

    /** 近一年归档缓存，避免每次打开页面都打外网超时 */
    private static final long HISTORY_CACHE_TTL_MS = 2 * 60 * 60 * 1000L;
    private final ConcurrentHashMap<String, CacheEntry> historyCache = new ConcurrentHashMap<>();

    private static final class CacheEntry
    {
        final long expireAt;
        final Map<String, Object> data;

        CacheEntry(Map<String, Object> data, long ttlMs)
        {
            this.data = data;
            this.expireAt = System.currentTimeMillis() + ttlMs;
        }

        boolean alive()
        {
            return System.currentTimeMillis() < expireAt;
        }
    }

    @Override
    public Map<String, Object> current()
    {
        StringBuilder lat = new StringBuilder();
        StringBuilder lon = new StringBuilder();
        for (int i = 0; i < CITIES.length; i++)
        {
            if (i > 0)
            {
                lat.append(',');
                lon.append(',');
            }
            lat.append(CITIES[i][1]);
            lon.append(CITIES[i][2]);
        }
        String url = "https://api.open-meteo.com/v1/forecast?latitude=" + lat
            + "&longitude=" + lon
            + "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m,shortwave_radiation"
            + "&timezone=Asia%2FShanghai";
        JSONArray rows = fetchArrayOrObject(url);
        List<Map<String, Object>> cities = new ArrayList<>();
        for (int i = 0; i < CITIES.length; i++)
        {
            JSONObject root = rows.getJSONObject(i);
            JSONObject cur = root == null ? null : root.getJSONObject("current");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", CITIES[i][0]);
            row.put("lat", Double.parseDouble(CITIES[i][1]));
            row.put("lon", Double.parseDouble(CITIES[i][2]));
            if (cur != null)
            {
                double temp = cur.getDoubleValue("temperature_2m");
                double hum = cur.getDoubleValue("relative_humidity_2m");
                double wind = cur.getDoubleValue("wind_speed_10m");
                double rad = cur.getDoubleValue("shortwave_radiation");
                int code = cur.getIntValue("weather_code");
                Map<String, Object> impact = priceImpact(temp, temp, rad, wind, 0);
                row.put("temp", round1(temp));
                row.put("humidity", Math.round(hum));
                row.put("wind", round1(wind));
                row.put("radiation", round1(rad));
                row.put("code", code);
                row.put("sky", skyText(code));
                row.putAll(impact);
            }
            cities.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("source", "Open-Meteo");
        out.put("basePrice", basePrice());
        out.put("cities", cities);
        out.put("hint", "\u9AD8\u6E29\u5236\u51B7/\u4F4E\u6E29\u91C7\u6696\u62AC\u5347\u8D1F\u8377\u7535\u4EF7\u538B\u529B\uFF1B\u5F3A\u65E5\u7167\u4E0E\u5927\u98CE\u5229\u4E8E\u98CE\u5149\u51FA\u529B\u3001\u7F13\u89E3\u7535\u4EF7\u538B\u529B\u3002");
        return out;
    }

    @Override
    public Map<String, Object> forecast(String city, Integer days)
    {
        String[] loc = findCity(city);
        int d = days == null ? 7 : Math.max(1, Math.min(16, days));
        String url = "https://api.open-meteo.com/v1/forecast?latitude=" + loc[1]
            + "&longitude=" + loc[2]
            + "&daily=temperature_2m_max,temperature_2m_min,temperature_2m_mean,shortwave_radiation_sum,windspeed_10m_max,precipitation_sum,weather_code"
            + "&forecast_days=" + d
            + "&timezone=Asia%2FShanghai";
        JSONObject root = fetchObject(url);
        List<Map<String, Object>> daysOut = buildDailySeries(root);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("city", loc[0]);
        out.put("lat", Double.parseDouble(loc[1]));
        out.put("lon", Double.parseDouble(loc[2]));
        out.put("source", "Open-Meteo Forecast");
        out.put("basePrice", basePrice());
        out.put("days", daysOut);
        out.put("summary", summarize(daysOut));
        return out;
    }

    @Override
    public Map<String, Object> history(String city, String beginDate, String endDate)
    {
        String[] loc = findCity(city);
        LocalDate end = parseDay(endDate, LocalDate.now().minusDays(1));
        LocalDate begin = parseDay(beginDate, end.minusDays(364));
        if (begin.isAfter(end))
        {
            LocalDate tmp = begin;
            begin = end;
            end = tmp;
        }
        // 归档接口最多约一年量级请求；过长则截断
        if (begin.isBefore(end.minusDays(400)))
        {
            begin = end.minusDays(364);
        }
        String cacheKey = loc[0] + "|" + begin.format(DAY) + "|" + end.format(DAY);
        CacheEntry cached = historyCache.get(cacheKey);
        if (cached != null && cached.alive())
        {
            return cached.data;
        }
        // wind_speed_10m_max 为现行字段；兼容旧名 windspeed_10m_max
        String url = "https://archive-api.open-meteo.com/v1/archive?latitude=" + loc[1]
            + "&longitude=" + loc[2]
            + "&start_date=" + begin.format(DAY)
            + "&end_date=" + end.format(DAY)
            + "&daily=temperature_2m_max,temperature_2m_min,temperature_2m_mean,shortwave_radiation_sum,wind_speed_10m_max,precipitation_sum"
            + "&timezone=Asia%2FShanghai";
        JSONObject root = fetchObject(url);
        List<Map<String, Object>> daysOut = buildDailySeries(root);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("city", loc[0]);
        out.put("beginDate", begin.format(DAY));
        out.put("endDate", end.format(DAY));
        out.put("source", "Open-Meteo Archive");
        out.put("basePrice", basePrice());
        out.put("days", daysOut);
        out.put("summary", summarize(daysOut));
        out.put("drivers", driverExplain());
        historyCache.put(cacheKey, new CacheEntry(out, HISTORY_CACHE_TTL_MS));
        return out;
    }

    private List<Map<String, Object>> buildDailySeries(JSONObject root)
    {
        List<Map<String, Object>> list = new ArrayList<>();
        if (root == null)
        {
            return list;
        }
        JSONObject daily = root.getJSONObject("daily");
        if (daily == null)
        {
            return list;
        }
        JSONArray times = daily.getJSONArray("time");
        if (times == null)
        {
            return list;
        }
        JSONArray tmax = daily.getJSONArray("temperature_2m_max");
        JSONArray tmin = daily.getJSONArray("temperature_2m_min");
        JSONArray tmean = daily.getJSONArray("temperature_2m_mean");
        JSONArray rad = daily.getJSONArray("shortwave_radiation_sum");
        JSONArray wind = daily.getJSONArray("wind_speed_10m_max");
        if (wind == null)
        {
            wind = daily.getJSONArray("windspeed_10m_max");
        }
        JSONArray rain = daily.getJSONArray("precipitation_sum");
        JSONArray code = daily.getJSONArray("weather_code");
        for (int i = 0; i < times.size(); i++)
        {
            double max = num(tmax, i);
            double min = num(tmin, i);
            double mean = tmean != null ? num(tmean, i) : (max + min) / 2.0;
            double radiation = num(rad, i);
            double windMax = num(wind, i);
            double precip = num(rain, i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", times.getString(i));
            row.put("tempMax", round1(max));
            row.put("tempMin", round1(min));
            row.put("tempMean", round1(mean));
            row.put("radiation", round1(radiation));
            row.put("windMax", round1(windMax));
            row.put("precip", round1(precip));
            if (code != null && i < code.size() && code.get(i) != null)
            {
                int c = code.getIntValue(i);
                row.put("code", c);
                row.put("sky", skyText(c));
            }
            row.put("hdd", round1(Math.max(0, HDD_BASE - mean)));
            row.put("cdd", round1(Math.max(0, mean - CDD_BASE)));
            row.putAll(priceImpact(max, min, radiation, windMax, precip));
            list.add(row);
        }
        return list;
    }

    /**
     * 电价压力指数：以基准电价为 100。
     * 需求侧：采暖度日 HDD、制冷度日 CDD；供给侧：日照与风速缓解；极端天气加价。
     */
    private Map<String, Object> priceImpact(double tempMax, double tempMin, double radiationMj,
        double windKmh, double precipMm)
    {
        double mean = (tempMax + tempMin) / 2.0;
        double hdd = Math.max(0, HDD_BASE - mean);
        double cdd = Math.max(0, mean - CDD_BASE);
        double demand = Math.min(40, hdd * 1.8 + cdd * 2.2);
        // 短波辐射日累计 MJ/m2：夏季晴天约 20+；映射为缓解 0~22
        double solarRelief = Math.min(22, Math.max(0, radiationMj) / 1.2);
        // 风速：山西大风日利于风电
        double windRelief = Math.min(12, Math.max(0, windKmh - 4) * 0.35);
        double rainPenalty = precipMm > 15 ? Math.min(8, (precipMm - 15) * 0.25) : 0;
        double extreme = 0;
        String level = "\u5E73\u7A33";
        if (tempMax >= 35 || tempMin <= -12)
        {
            extreme = 15;
            level = "\u6781\u7AEF";
        }
        else if (tempMax >= 32 || tempMin <= -8 || cdd >= 4 || hdd >= 10)
        {
            extreme = 6;
            level = "\u504F\u7D27";
        }
        else if (solarRelief > 14 && demand < 8)
        {
            level = "\u5BBD\u677E";
        }
        double index = 100 + demand - solarRelief - windRelief + rainPenalty + extreme;
        index = Math.max(70, Math.min(160, index));
        double base = basePrice();
        double est = base * index / 100.0;

        StringBuilder reason = new StringBuilder();
        if (cdd > 0.5)
        {
            reason.append("\u5236\u51B7\u8D1F\u8377\u2191 ");
        }
        if (hdd > 0.5)
        {
            reason.append("\u91C7\u6696\u8D1F\u8377\u2191 ");
        }
        if (solarRelief > 8)
        {
            reason.append("\u5149\u4F0F\u51FA\u529B\u2191 ");
        }
        if (windRelief > 4)
        {
            reason.append("\u98CE\u7535\u52A9\u529B ");
        }
        if (extreme >= 15)
        {
            reason.append("\u6781\u7AEF\u5929\u6C14\u6EA2\u4EF7 ");
        }
        if (reason.length() == 0)
        {
            reason.append("\u4F9B\u9700\u76F8\u5BF9\u5747\u8861");
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("demandPressure", round1(demand));
        m.put("solarRelief", round1(solarRelief));
        m.put("windRelief", round1(windRelief));
        m.put("priceIndex", round1(index));
        m.put("estPrice", round1(est));
        m.put("priceLevel", level);
        m.put("reason", reason.toString().trim());
        return m;
    }

    private Map<String, Object> summarize(List<Map<String, Object>> days)
    {
        Map<String, Object> s = new LinkedHashMap<>();
        if (days == null || days.isEmpty())
        {
            s.put("dayCount", 0);
            return s;
        }
        double sumIndex = 0;
        double sumPrice = 0;
        double sumHdd = 0;
        double sumCdd = 0;
        double sumRad = 0;
        int hot = 0;
        int cold = 0;
        int tight = 0;
        Map<String, Object> maxDay = days.get(0);
        Map<String, Object> minDay = days.get(0);
        for (Map<String, Object> d : days)
        {
            double idx = toD(d.get("priceIndex"));
            sumIndex += idx;
            sumPrice += toD(d.get("estPrice"));
            sumHdd += toD(d.get("hdd"));
            sumCdd += toD(d.get("cdd"));
            sumRad += toD(d.get("radiation"));
            if (toD(d.get("tempMax")) >= 32)
            {
                hot++;
            }
            if (toD(d.get("tempMin")) <= -8)
            {
                cold++;
            }
            if ("\u504F\u7D27".equals(d.get("priceLevel")) || "\u6781\u7AEF".equals(d.get("priceLevel")))
            {
                tight++;
            }
            if (idx > toD(maxDay.get("priceIndex")))
            {
                maxDay = d;
            }
            if (idx < toD(minDay.get("priceIndex")))
            {
                minDay = d;
            }
        }
        int n = days.size();
        s.put("dayCount", n);
        s.put("avgPriceIndex", round1(sumIndex / n));
        s.put("avgEstPrice", round1(sumPrice / n));
        s.put("avgHdd", round1(sumHdd / n));
        s.put("avgCdd", round1(sumCdd / n));
        s.put("avgRadiation", round1(sumRad / n));
        s.put("hotDays", hot);
        s.put("coldDays", cold);
        s.put("tightDays", tight);
        s.put("peakPriceDate", maxDay.get("date"));
        s.put("peakPrice", maxDay.get("estPrice"));
        s.put("peakReason", maxDay.get("reason"));
        s.put("lowPriceDate", minDay.get("date"));
        s.put("lowPrice", minDay.get("estPrice"));
        s.put("lowReason", minDay.get("reason"));
        return s;
    }

    private Map<String, Object> driverExplain()
    {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("hdd", "\u91C7\u6696\u5EA6\u65E5\uFF1A\u65E5\u5747\u6C14\u6E29\u4F4E\u4E8E 18\u2103 \u65F6\uFF0C\u91C7\u6696\u8D1F\u8377\u62AC\u5347\u7535\u4EF7\u538B\u529B");
        m.put("cdd", "\u5236\u51B7\u5EA6\u65E5\uFF1A\u65E5\u5747\u6C14\u6E29\u9AD8\u4E8E 26\u2103 \u65F6\uFF0C\u7A7A\u8C03\u8D1F\u8377\u62AC\u5347\u7535\u4EF7\u538B\u529B");
        m.put("radiation", "\u77ED\u6CE2\u8F90\u5C04\uFF1A\u65E5\u7167\u5F3A \u2192 \u5149\u4F0F\u51FA\u529B\u589E \u2192 \u7535\u4EF7\u538B\u529B\u4E0B\u964D");
        m.put("wind", "\u98CE\u901F\uFF1A\u5927\u98CE\u5229\u4E8E\u98CE\u7535\u51FA\u529B\uFF0C\u7F13\u89E3\u7535\u4EF7\u538B\u529B");
        m.put("extreme", "\u6781\u7AEF\u9AD8\u6E29(\u226535\u2103)/\u4E25\u5BD2(\u2264-12\u2103)\u53E0\u52A0\u5929\u6C14\u6EA2\u4EF7");
        m.put("index", "\u7535\u4EF7\u6307\u6570 100=\u57FA\u51C6\u7535\u4EF7\uFF1B>100 \u504F\u7D27\uFF0C<100 \u5BBD\u677E");
        return m;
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
        catch (Exception e)
        {
            // ignore
        }
        return 400.0;
    }

    private String[] findCity(String city)
    {
        String key = StringUtils.isEmpty(city) ? "\u592A\u539F" : city.trim().replace("\u5E02", "");
        for (String[] c : CITIES)
        {
            if (c[0].equals(key) || key.contains(c[0]) || c[0].contains(key))
            {
                return c;
            }
        }
        return CITIES[0];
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

    private JSONObject fetchObject(String url)
    {
        Exception last = null;
        for (int attempt = 1; attempt <= 3; attempt++)
        {
            try
            {
                HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(60))
                    .GET()
                    .build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() < 200 || resp.statusCode() >= 300)
                {
                    throw new ServiceException("\u6C14\u8C61\u63A5\u53E3\u5931\u8D25 HTTP " + resp.statusCode());
                }
                return JSON.parseObject(resp.body());
            }
            catch (ServiceException e)
            {
                throw e;
            }
            catch (Exception e)
            {
                last = e;
                log.warn("weather fetch attempt {}/3 failed: {}", attempt, e.getMessage());
                try
                {
                    Thread.sleep(400L * attempt);
                }
                catch (InterruptedException ie)
                {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        log.warn("weather fetch failed: {}", last != null ? last.getMessage() : "unknown");
        throw new ServiceException("\u65E0\u6CD5\u83B7\u53D6\u6C14\u8C61\u6570\u636E\uFF0C\u8BF7\u68C0\u67E5\u670D\u52A1\u5668\u5916\u7F51\u6216\u7A0D\u540E\u91CD\u8BD5");
    }

    private JSONArray fetchArrayOrObject(String url)
    {
        JSONObject one = null;
        Exception last = null;
        for (int attempt = 1; attempt <= 3; attempt++)
        {
            try
            {
                HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(60))
                    .GET()
                    .build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() < 200 || resp.statusCode() >= 300)
                {
                    throw new ServiceException("\u6C14\u8C61\u63A5\u53E3\u5931\u8D25 HTTP " + resp.statusCode());
                }
                String body = resp.body();
                if (body != null && body.trim().startsWith("["))
                {
                    return JSON.parseArray(body);
                }
                one = JSON.parseObject(body);
                last = null;
                break;
            }
            catch (ServiceException e)
            {
                throw e;
            }
            catch (Exception e)
            {
                last = e;
                log.warn("weather multi fetch attempt {}/3 failed: {}", attempt, e.getMessage());
                try
                {
                    Thread.sleep(400L * attempt);
                }
                catch (InterruptedException ie)
                {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        if (last != null)
        {
            log.warn("weather multi fetch failed: {}", last.getMessage());
            throw new ServiceException("\u65E0\u6CD5\u83B7\u53D6\u6C14\u8C61\u6570\u636E\uFF0C\u8BF7\u68C0\u67E5\u670D\u52A1\u5668\u5916\u7F51\u6216\u7A0D\u540E\u91CD\u8BD5");
        }
        JSONArray arr = new JSONArray();
        // 多坐标失败时退化为逐城请求
        if (one != null && one.getJSONObject("current") != null && CITIES.length == 1)
        {
            arr.add(one);
            return arr;
        }
        for (String[] c : CITIES)
        {
            String u = "https://api.open-meteo.com/v1/forecast?latitude=" + c[1]
                + "&longitude=" + c[2]
                + "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m,shortwave_radiation"
                + "&timezone=Asia%2FShanghai";
            arr.add(fetchObject(u));
        }
        return arr;
    }

    private static double num(JSONArray arr, int i)
    {
        if (arr == null || i >= arr.size() || arr.get(i) == null)
        {
            return 0;
        }
        return arr.getDoubleValue(i);
    }

    private static double toD(Object o)
    {
        if (o == null)
        {
            return 0;
        }
        if (o instanceof Number)
        {
            return ((Number) o).doubleValue();
        }
        try
        {
            return Double.parseDouble(String.valueOf(o));
        }
        catch (Exception e)
        {
            return 0;
        }
    }

    private static double round1(double v)
    {
        return Math.round(v * 10.0) / 10.0;
    }

    private static String skyText(int code)
    {
        switch (code)
        {
            case 0: return "\u6674";
            case 1: return "\u6674\u95F4\u591A\u4E91";
            case 2: return "\u591A\u4E91";
            case 3: return "\u9634";
            case 45: case 48: return "\u96FE";
            case 51: case 53: case 55: return "\u6BDB\u6BDB\u96E8";
            case 61: case 63: case 65: return "\u96E8";
            case 71: case 73: case 75: return "\u96EA";
            case 80: case 81: case 82: return "\u9635\u96E8";
            case 95: case 96: case 99: return "\u96F7\u66B4";
            default: return "\u2014";
        }
    }
}

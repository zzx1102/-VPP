package com.ruoyi.system.service.impl;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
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
import com.ruoyi.system.service.support.VppQWeatherClient;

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

    /** 国内数据源：和风天气；未配置 KEY 时自动回退 Open-Meteo */
    @Autowired
    private VppQWeatherClient qweather;

    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(2))
        .build();

    /** 外网不通时快速失败，避免页面卡在连接超时 */
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(3);
    private static final int FETCH_ATTEMPTS = 1;
    /** 连续失败后冷却期内不再打外网，直接演示/缓存 */
    private static final long REMOTE_COOLDOWN_MS = 10 * 60 * 1000L;
    private volatile long remoteDisabledUntil = 0L;

    private static final long HISTORY_CACHE_TTL_MS = 2 * 60 * 60 * 1000L;
    private static final long FORECAST_CACHE_TTL_MS = 30 * 60 * 1000L;
    private static final long CURRENT_CACHE_TTL_MS = 10 * 60 * 1000L;
    private final ConcurrentHashMap<String, CacheEntry> historyCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CacheEntry> forecastCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CacheEntry> currentCache = new ConcurrentHashMap<>();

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

    private boolean remoteOpen()
    {
        return System.currentTimeMillis() >= remoteDisabledUntil;
    }

    private void markRemoteDown()
    {
        remoteDisabledUntil = System.currentTimeMillis() + REMOTE_COOLDOWN_MS;
        log.warn("weather remote cooled down {} min", REMOTE_COOLDOWN_MS / 60000);
    }

    private Map<String, Object> fromCache(ConcurrentHashMap<String, CacheEntry> cache, String key)
    {
        CacheEntry cached = cache.get(key);
        if (cached != null && cached.alive())
        {
            return cached.data;
        }
        return null;
    }

    private void putCache(ConcurrentHashMap<String, CacheEntry> cache, String key, Map<String, Object> data, long ttlMs)
    {
        cache.put(key, new CacheEntry(data, ttlMs));
    }

    @Override
    public Map<String, Object> current()
    {
        Map<String, Object> cached = fromCache(currentCache, "ALL");
        if (cached != null)
        {
            return cached;
        }
        if (!remoteOpen())
        {
            Map<String, Object> demo = demoCurrent();
            putCache(currentCache, "ALL", demo, CURRENT_CACHE_TTL_MS);
            return demo;
        }
        // 优先走国内和风天气；全部城市失败才回退原 Open-Meteo 路径
        if (qweather.enabled())
        {
            Map<String, Object> out = currentByQWeather();
            if (out != null)
            {
                putCache(currentCache, "ALL", out, CURRENT_CACHE_TTL_MS);
                return out;
            }
        }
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
        Map<String, Object> out;
        if (rows == null || rows.isEmpty())
        {
            out = demoCurrent();
        }
        else
        {
            List<Map<String, Object>> cities = new ArrayList<>();
            for (int i = 0; i < CITIES.length; i++)
            {
                JSONObject root = i < rows.size() ? rows.getJSONObject(i) : null;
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
            out = new LinkedHashMap<>();
            out.put("source", "Open-Meteo");
            out.put("offline", false);
            out.put("basePrice", basePrice());
            out.put("cities", cities);
            out.put("hint", "\u9AD8\u6E29\u5236\u51B7/\u4F4E\u6E29\u91C7\u6696\u62AC\u5347\u8D1F\u8377\u7535\u4EF7\u538B\u529B\uFF1B\u5F3A\u65E5\u7167\u4E0E\u5927\u98CE\u5229\u4E8E\u98CE\u5149\u51FA\u529B\u3001\u7F13\u89E3\u7535\u4EF7\u538B\u529B\u3002");
        }
        putCache(currentCache, "ALL", out, CURRENT_CACHE_TTL_MS);
        return out;
    }

    /**
     * 和风天气实况：逐城调用 v7/weather/now（CITIES 中 [1]=纬度 [2]=经度，和风参数经度在前）。
     * 单城失败跳过不中断；全部失败返回 null 以便回退 Open-Meteo。
     */
    private Map<String, Object> currentByQWeather()
    {
        List<Map<String, Object>> cities = new ArrayList<>();
        int hour = LocalTime.now().getHour();
        for (String[] c : CITIES)
        {
            double lat = Double.parseDouble(c[1]);
            double lon = Double.parseDouble(c[2]);
            JSONObject now = qweather.now(lon, lat);
            if (now == null)
            {
                continue;
            }
            double temp = now.getDoubleValue("temp");
            double hum = now.getDoubleValue("humidity");
            double wind = now.getDoubleValue("windSpeed");
            // 和风免费版无辐射字段，用云量估算（无 cloud 字段时按 50% 处理）
            double cloud = now.containsKey("cloud") ? now.getDoubleValue("cloud") : 50;
            double rad = VppQWeatherClient.estimateHourlyRadiation(cloud, hour);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", c[0]);
            row.put("lat", lat);
            row.put("lon", lon);
            row.put("temp", round1(temp));
            row.put("humidity", Math.round(hum));
            row.put("wind", round1(wind));
            row.put("radiation", round1(rad));
            row.put("code", 0);
            row.put("sky", now.getString("text"));
            row.putAll(priceImpact(temp, temp, rad, wind, 0));
            cities.add(row);
        }
        if (cities.isEmpty())
        {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("source", "和风天气 QWeather");
        out.put("offline", false);
        out.put("basePrice", basePrice());
        out.put("cities", cities);
        out.put("hint", "高温制冷/低温采暖抬升负荷电价压力；强日照与大风利于风光出力、缓解电价压力。（辐射为云量估算值）");
        return out;
    }

    @Override
    public Map<String, Object> forecast(String city, Integer days)
    {
        String[] loc = findCity(city);
        int d = days == null ? 7 : Math.max(1, Math.min(16, days));
        String cacheKey = loc[0] + "|fc|" + d;
        Map<String, Object> cached = fromCache(forecastCache, cacheKey);
        if (cached != null)
        {
            return cached;
        }
        if (!remoteOpen())
        {
            Map<String, Object> demo = demoForecast(loc, d);
            putCache(forecastCache, cacheKey, demo, FORECAST_CACHE_TTL_MS);
            return demo;
        }
        // 优先走和风天气 7 日预报；失败才回退原 Open-Meteo 路径
        if (qweather.enabled())
        {
            Map<String, Object> out = forecastByQWeather(loc, d);
            if (out != null)
            {
                putCache(forecastCache, cacheKey, out, FORECAST_CACHE_TTL_MS);
                return out;
            }
        }
        String url = "https://api.open-meteo.com/v1/forecast?latitude=" + loc[1]
            + "&longitude=" + loc[2]
            + "&daily=temperature_2m_max,temperature_2m_min,temperature_2m_mean,shortwave_radiation_sum,windspeed_10m_max,precipitation_sum,weather_code"
            + "&forecast_days=" + d
            + "&timezone=Asia%2FShanghai";
        JSONObject root = fetchObject(url);
        Map<String, Object> out;
        if (root == null)
        {
            out = demoForecast(loc, d);
        }
        else
        {
            List<Map<String, Object>> daysOut = buildDailySeries(root);
            out = new LinkedHashMap<>();
            out.put("city", loc[0]);
            out.put("lat", Double.parseDouble(loc[1]));
            out.put("lon", Double.parseDouble(loc[2]));
            out.put("source", "Open-Meteo Forecast");
            out.put("offline", false);
            out.put("basePrice", basePrice());
            out.put("days", daysOut);
            out.put("summary", summarize(daysOut));
        }
        putCache(forecastCache, cacheKey, out, FORECAST_CACHE_TTL_MS);
        return out;
    }

    /**
     * 和风天气逐日预报：v7/weather/7d，行结构与 buildDailySeries 输出保持一致。
     * 免费版最多 7 天；days>7 只给前 7 天。失败返回 null 以便回退 Open-Meteo。
     */
    private Map<String, Object> forecastByQWeather(String[] loc, int days)
    {
        JSONArray daily = qweather.daily7(Double.parseDouble(loc[2]), Double.parseDouble(loc[1]));
        if (daily == null || daily.isEmpty())
        {
            return null;
        }
        List<Map<String, Object>> daysOut = new ArrayList<>();
        int n = Math.min(days, daily.size());
        for (int i = 0; i < n; i++)
        {
            JSONObject d = daily.getJSONObject(i);
            double max = d.getDoubleValue("tempMax");
            double min = d.getDoubleValue("tempMin");
            double mean = (max + min) / 2.0;
            String textDay = d.getString("textDay");
            String fxDate = d.getString("fxDate");
            int doy = parseDay(fxDate, LocalDate.now()).getDayOfYear();
            // 和风免费版无辐射字段，按天气现象与季节估算（MJ/m²）
            double radiation = VppQWeatherClient.estimateDailyRadiationMj(textDay, doy);
            double windMax = d.getDoubleValue("windSpeedDay");
            double precip = d.getDoubleValue("precip");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", fxDate);
            row.put("tempMax", round1(max));
            row.put("tempMin", round1(min));
            row.put("tempMean", round1(mean));
            row.put("radiation", round1(radiation));
            row.put("windMax", round1(windMax));
            row.put("precip", round1(precip));
            row.put("code", 0);
            row.put("sky", textDay);
            row.put("hdd", round1(Math.max(0, HDD_BASE - mean)));
            row.put("cdd", round1(Math.max(0, mean - CDD_BASE)));
            row.putAll(priceImpact(max, min, radiation, windMax, precip));
            daysOut.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("city", loc[0]);
        out.put("lat", Double.parseDouble(loc[1]));
        out.put("lon", Double.parseDouble(loc[2]));
        out.put("source", "和风天气 QWeather");
        out.put("offline", false);
        out.put("basePrice", basePrice());
        out.put("days", daysOut);
        out.put("summary", summarize(daysOut));
        return out;
    }

    /** 国内 key 只接管实况/预报，历史归档仍走 Open-Meteo（和风免费版无历史接口） */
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
        if (begin.isBefore(end.minusDays(400)))
        {
            begin = end.minusDays(364);
        }
        String cacheKey = loc[0] + "|" + begin.format(DAY) + "|" + end.format(DAY);
        Map<String, Object> cached = fromCache(historyCache, cacheKey);
        if (cached != null)
        {
            return cached;
        }
        if (!remoteOpen())
        {
            Map<String, Object> demo = demoHistory(loc, begin, end);
            putCache(historyCache, cacheKey, demo, HISTORY_CACHE_TTL_MS);
            return demo;
        }
        String url = "https://archive-api.open-meteo.com/v1/archive?latitude=" + loc[1]
            + "&longitude=" + loc[2]
            + "&start_date=" + begin.format(DAY)
            + "&end_date=" + end.format(DAY)
            + "&daily=temperature_2m_max,temperature_2m_min,temperature_2m_mean,shortwave_radiation_sum,wind_speed_10m_max,precipitation_sum"
            + "&timezone=Asia%2FShanghai";
        JSONObject root = fetchObject(url);
        Map<String, Object> out;
        if (root == null)
        {
            out = demoHistory(loc, begin, end);
        }
        else
        {
            List<Map<String, Object>> daysOut = buildDailySeries(root);
            out = new LinkedHashMap<>();
            out.put("city", loc[0]);
            out.put("beginDate", begin.format(DAY));
            out.put("endDate", end.format(DAY));
            out.put("source", "Open-Meteo Archive");
            out.put("offline", false);
            out.put("basePrice", basePrice());
            out.put("days", daysOut);
            out.put("summary", summarize(daysOut));
            out.put("drivers", driverExplain());
        }
        putCache(historyCache, cacheKey, out, HISTORY_CACHE_TTL_MS);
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
        for (int attempt = 1; attempt <= FETCH_ATTEMPTS; attempt++)
        {
            try
            {
                HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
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
                last = e;
                log.warn("weather fetch attempt {}/{} failed: {}", attempt, FETCH_ATTEMPTS, e.getMessage());
            }
            catch (Exception e)
            {
                last = e;
                log.warn("weather fetch attempt {}/{} failed: {}", attempt, FETCH_ATTEMPTS, e.getMessage());
            }
        }
        log.warn("weather fetch failed, use demo data: {}", last != null ? last.getMessage() : "unknown");
        markRemoteDown();
        return null;
    }

    private JSONArray fetchArrayOrObject(String url)
    {
        JSONObject one = null;
        Exception last = null;
        for (int attempt = 1; attempt <= FETCH_ATTEMPTS; attempt++)
        {
            try
            {
                HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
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
                last = e;
                log.warn("weather multi fetch attempt {}/{} failed: {}", attempt, FETCH_ATTEMPTS, e.getMessage());
            }
            catch (Exception e)
            {
                last = e;
                log.warn("weather multi fetch attempt {}/{} failed: {}", attempt, FETCH_ATTEMPTS, e.getMessage());
            }
        }
        if (last != null)
        {
            log.warn("weather multi fetch failed, use demo data: {}", last.getMessage());
            markRemoteDown();
            return null;
        }
        JSONArray arr = new JSONArray();
        if (one != null && one.getJSONObject("current") != null && CITIES.length == 1)
        {
            arr.add(one);
            return arr;
        }
        if (one != null)
        {
            arr.add(one);
            return arr;
        }
        markRemoteDown();
        return null;
    }

    /** 外网不可达时的山西气象演示数据，保证页面可演示 */
    private Map<String, Object> demoCurrent()
    {
        List<Map<String, Object>> cities = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (int i = 0; i < CITIES.length; i++)
        {
            String[] c = CITIES[i];
            double base = seasonalMean(today) + (i % 3) * 0.6 - 0.6;
            double wind = 4.5 + (i % 4);
            double rad = Math.max(0, seasonalRadiation(today) * 0.045);
            int code = today.getMonthValue() >= 6 && today.getMonthValue() <= 8 ? 1 : 2;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", c[0]);
            row.put("lat", Double.parseDouble(c[1]));
            row.put("lon", Double.parseDouble(c[2]));
            row.put("temp", round1(base));
            row.put("humidity", 45 + (i % 5) * 3);
            row.put("wind", round1(wind));
            row.put("radiation", round1(rad));
            row.put("code", code);
            row.put("sky", skyText(code));
            row.putAll(priceImpact(base + 3, base - 3, seasonalRadiation(today), wind, 0));
            cities.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("source", "\u6F14\u793A\u6570\u636E\uFF08Open-Meteo \u4E0D\u53EF\u8FBE\uFF09");
        out.put("offline", true);
        out.put("basePrice", basePrice());
        out.put("cities", cities);
        out.put("hint", "\u5F53\u524D\u670D\u52A1\u5668\u65E0\u6CD5\u8BBF\u95EE\u5916\u7F51\u6C14\u8C61\u63A5\u53E3\uFF0C\u5DF2\u5207\u6362\u4E3A\u5C71\u897F\u5B63\u8282\u6F14\u793A\u6570\u636E\u3002");
        return out;
    }

    private Map<String, Object> demoForecast(String[] loc, int days)
    {
        List<Map<String, Object>> daysOut = demoDailySeries(LocalDate.now(), days);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("city", loc[0]);
        out.put("lat", Double.parseDouble(loc[1]));
        out.put("lon", Double.parseDouble(loc[2]));
        out.put("source", "\u6F14\u793A\u6570\u636E\uFF08Open-Meteo \u4E0D\u53EF\u8FBE\uFF09");
        out.put("offline", true);
        out.put("basePrice", basePrice());
        out.put("days", daysOut);
        out.put("summary", summarize(daysOut));
        out.put("hint", "\u5916\u7F51\u8D85\u65F6\uFF0C\u9884\u62A5\u4E3A\u5B63\u8282\u6F14\u793A\u66F2\u7EBF\u3002");
        return out;
    }

    private Map<String, Object> demoHistory(String[] loc, LocalDate begin, LocalDate end)
    {
        long n = Math.max(1, end.toEpochDay() - begin.toEpochDay() + 1);
        List<Map<String, Object>> daysOut = demoDailySeries(begin, (int) Math.min(n, 400));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("city", loc[0]);
        out.put("beginDate", begin.format(DAY));
        out.put("endDate", end.format(DAY));
        out.put("source", "\u6F14\u793A\u6570\u636E\uFF08Open-Meteo \u4E0D\u53EF\u8FBE\uFF09");
        out.put("offline", true);
        out.put("basePrice", basePrice());
        out.put("days", daysOut);
        out.put("summary", summarize(daysOut));
        out.put("drivers", driverExplain());
        out.put("hint", "\u5916\u7F51\u8D85\u65F6\uFF0C\u5386\u53F2\u4E3A\u5C71\u897F\u5B63\u8282\u6F14\u793A\u6570\u636E\u3002");
        return out;
    }

    private List<Map<String, Object>> demoDailySeries(LocalDate begin, int dayCount)
    {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < dayCount; i++)
        {
            LocalDate day = begin.plusDays(i);
            double mean = seasonalMean(day) + 2.2 * Math.sin(i / 5.5) + 0.8 * Math.sin(i / 17.0);
            double max = mean + 4.5 + (i % 3) * 0.4;
            double min = mean - 4.0 - (i % 2) * 0.3;
            double radiation = Math.max(2, seasonalRadiation(day) + 3 * Math.sin(i / 4.0));
            double wind = 5 + 3 * Math.abs(Math.sin(i / 3.0));
            double precip = (i % 11 == 0) ? 8 + (i % 5) : ((i % 7 == 0) ? 2.5 : 0);
            int code = precip > 5 ? 61 : (radiation > 18 ? 0 : 2);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", day.format(DAY));
            row.put("tempMax", round1(max));
            row.put("tempMin", round1(min));
            row.put("tempMean", round1(mean));
            row.put("radiation", round1(radiation));
            row.put("windMax", round1(wind));
            row.put("precip", round1(precip));
            row.put("code", code);
            row.put("sky", skyText(code));
            row.put("hdd", round1(Math.max(0, HDD_BASE - mean)));
            row.put("cdd", round1(Math.max(0, mean - CDD_BASE)));
            row.putAll(priceImpact(max, min, radiation, wind, precip));
            list.add(row);
        }
        return list;
    }

    /** 山西大致月均气温（演示用） */
    private static double seasonalMean(LocalDate day)
    {
        double[] monthMean = { -5, -2, 5, 13, 19, 24, 26, 24, 19, 12, 4, -3 };
        int m = day.getMonthValue();
        return monthMean[m - 1];
    }

    /** 短波辐射日累计 MJ/m2 粗估 */
    private static double seasonalRadiation(LocalDate day)
    {
        double[] monthRad = { 8, 11, 15, 18, 21, 23, 22, 20, 16, 12, 9, 7 };
        return monthRad[day.getMonthValue() - 1];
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

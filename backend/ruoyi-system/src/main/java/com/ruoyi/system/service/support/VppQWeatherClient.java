package com.ruoyi.system.service.support;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.utils.StringUtils;

/**
 * 和风天气（国内数据源）免费版客户端。
 * 覆盖：实时天气（v7/weather/now）、未来 24 小时（v7/weather/24h）、未来 7 天逐日（v7/weather/7d）。
 * 免费版无历史归档与太阳辐射字段：历史仍走 Open-Meteo；辐射由云量估算（仅用于电价压力指数的教学测算）。
 * 任何异常一律返回 null + warn，不抛出，由服务层回退 Open-Meteo / 演示数据。
 */
@Component
public class VppQWeatherClient
{
    private static final Logger log = LoggerFactory.getLogger(VppQWeatherClient.class);

    /** 和风天气 KEY（32 位），为空则不启用国内数据源 */
    @Value("${vpp.weather.qweather.key:}")
    private String key;

    /** 免费版 devapi.qweather.com；付费版 api.qweather.com */
    @Value("${vpp.weather.qweather.host:devapi.qweather.com}")
    private String host;

    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(4))
        .build();

    /** 是否启用：KEY 非空且为和风 32 位格式 */
    public boolean enabled()
    {
        return StringUtils.isNotEmpty(key) && key.trim().length() >= 32;
    }

    /** 实时天气：返回 now 对象（temp/feelsLike/text/windSpeed/humidity/precip/cloud 等），失败返回 null */
    public JSONObject now(double lon, double lat)
    {
        JSONObject root = get("/v7/weather/now", lon, lat);
        return root == null ? null : root.getJSONObject("now");
    }

    /** 未来 24 小时逐小时预报：返回 hourly 数组（fxTime/temp/text/windSpeed/cloud/precip），失败返回 null */
    public JSONArray hourly24(double lon, double lat)
    {
        JSONObject root = get("/v7/weather/24h", lon, lat);
        return root == null ? null : root.getJSONArray("hourly");
    }

    /** 未来 7 天逐日预报：返回 daily 数组（fxDate/tempMax/tempMin/textDay/windSpeedDay/precip/uvIndex），失败返回 null */
    public JSONArray daily7(double lon, double lat)
    {
        JSONObject root = get("/v7/weather/7d", lon, lat);
        return root == null ? null : root.getJSONArray("daily");
    }

    /** 统一 GET 请求；和风顶层 code=="200" 为成功，401/403/429 等一律返回 null */
    private JSONObject get(String path, double lon, double lat)
    {
        if (!enabled())
        {
            return null;
        }
        try
        {
            // 注意：和风 location 参数为「经度,纬度」，顺序与 Open-Meteo 相反
            String url = "https://" + host + path + "?location=" + lon + "," + lat + "&key=" + key.trim();
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(4))
                .GET()
                .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200)
            {
                log.warn("qweather {} HTTP {}", path, resp.statusCode());
                return null;
            }
            JSONObject root = JSON.parseObject(resp.body());
            if (root == null || !"200".equals(root.getString("code")))
            {
                log.warn("qweather {} code={}", path, root == null ? "null" : root.getString("code"));
                return null;
            }
            return root;
        }
        catch (Exception e)
        {
            log.warn("qweather {} failed: {}", path, e.getMessage());
            return null;
        }
    }

    /**
     * 逐小时短波辐射估算（和风免费版无辐射字段）——估算值，只用于电价压力指数的教学测算。
     * 晴空正弦模型：6 点日出、18 点日落，G_clear = 1000 * max(0, sin(π*(hour-6)/12)) W/m²；
     * 再乘云衰减 (1 - 0.75 * (cloud/100)^3.4)。
     */
    public static double estimateHourlyRadiation(double cloudPct, int hour)
    {
        double clear = 1000.0 * Math.max(0, Math.sin(Math.PI * (hour - 6) / 12.0));
        double cloud = Math.max(0, Math.min(100, cloudPct));
        return clear * (1 - 0.75 * Math.pow(cloud / 100.0, 3.4));
    }

    /**
     * 逐日短波辐射累计估算（MJ/m²，估算值，只用于电价压力指数的教学测算）。
     * 季节基线：山西夏季晴日约 24 MJ/m²、冬季约 10，用年内日序余弦插值；
     * 再乘天气因子：晴 0.75 / 多云间晴·少云 0.55 / 多云 0.40 / 阴 0.25 / 雨雪 0.15。
     */
    public static double estimateDailyRadiationMj(String textDay, int dayOfYear)
    {
        double baseline = 17.0 + 7.0 * Math.cos(2 * Math.PI * (dayOfYear - 172) / 365.0);
        return baseline * skyFactor(textDay);
    }

    /** 按天气现象文本给衰减因子 */
    private static double skyFactor(String text)
    {
        if (StringUtils.isEmpty(text))
        {
            return 0.55;
        }
        String t = text;
        if (t.contains("雨") || t.contains("雪") || t.contains("雷") || t.contains("冰雹"))
        {
            return 0.15;
        }
        if (t.contains("阴"))
        {
            return 0.25;
        }
        if (t.contains("多云"))
        {
            // 多云间晴、少云等偏晴表述
            if (t.contains("晴"))
            {
                return 0.55;
            }
            return 0.40;
        }
        if (t.contains("晴"))
        {
            return 0.75;
        }
        return 0.55;
    }
}

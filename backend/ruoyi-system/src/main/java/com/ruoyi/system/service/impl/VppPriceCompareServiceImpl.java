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
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppKbArticle;
import com.ruoyi.system.domain.VppPriceCompareDay;
import com.ruoyi.system.domain.VppPriceCurve;
import com.ruoyi.system.mapper.VppKbMapper;
import com.ruoyi.system.mapper.VppPriceCompareMapper;
import com.ruoyi.system.service.ISysConfigService;
import com.ruoyi.system.service.IVppKbService;
import com.ruoyi.system.service.IVppPriceCompareService;
import com.ruoyi.system.service.support.ShanxiDayStat;
import com.ruoyi.system.service.support.ShanxiPublicStatProvider;
import com.ruoyi.system.service.support.ShanxiSpotCurveSimulator;
import com.ruoyi.system.service.support.VppDeepSeekClient;
import com.ruoyi.system.service.support.VppQWeatherClient;
import com.ruoyi.system.service.support.VppTcnPricePredictor;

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
    private static final String SRC_TCN = "TCN_RESIDUAL_MODEL_SIM";
    private static final String SRC_WEATHER_FALLBACK = "WEATHER_RULE_FALLBACK";
    private static final String SRC_SHANXI = "SHANXI_SPOT_SIM";
    private static final int SLOTS = ShanxiSpotCurveSimulator.SLOTS;
    private static final double HDD_BASE = 18.0;
    private static final double CDD_BASE = 26.0;

    /** 山西 11 地市（与气象模块坐标一致） */
    private static final String[][] CITY_TABLE = {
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
    private VppPriceCompareMapper priceMapper;

    @Autowired
    private ShanxiPublicStatProvider shanxiStatProvider;

    @Autowired
    private VppDeepSeekClient deepSeekClient;

    @Autowired
    private ISysConfigService configService;

    @Autowired
    private IVppKbService kbService;

    @Autowired
    private VppKbMapper kbMapper;

    /** 国内数据源：和风天气；未配置 KEY 时自动回退 Open-Meteo */
    @Autowired
    private VppQWeatherClient qweather;

    @Autowired
    private VppTcnPricePredictor tcnPredictor;

    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(4))
        .build();

    @Override
    public int pullOfficial(LocalDate tradeDate)
    {
        return pullOfficialForCity(tradeDate, CITY_DEFAULT);
    }

    /** 按城市写入山西公开日统计模拟的 ACTUAL 96 点（全省日统计相同，按城存储便于分市对比）。 */
    private int pullOfficialForCity(LocalDate tradeDate, String city)
    {
        String c = normalizeCity(city);
        ShanxiDayStat stat = shanxiStatProvider.dayStat(tradeDate);
        List<BigDecimal> curve = ShanxiSpotCurveSimulator.simulate(stat);
        Date day = toDate(tradeDate);
        priceMapper.deleteCurveByDayRole(day, ROLE_ACTUAL, c);
        String remark = String.format("avg=%s max=%s min=%s season=%s renew=%.0f%%",
            stat.getAvgPrice(), stat.getMaxPrice(), stat.getMinPrice(),
            stat.getSeason(), stat.getRenewableShare() * 100);
        List<VppPriceCurve> rows = new ArrayList<>(curve.size());
        for (int i = 0; i < curve.size(); i++)
        {
            VppPriceCurve row = new VppPriceCurve();
            row.setTradeDate(day);
            row.setHourSlot(i);
            row.setRoleType(ROLE_ACTUAL);
            row.setCity(c);
            row.setPriceCny(curve.get(i));
            row.setPriceSrc(curve.get(i));
            row.setCurrencySrc("CNY");
            row.setSourceCode(SRC_SHANXI);
            row.setRemark(i == 0 ? remark : null);
            rows.add(row);
        }
        if (!rows.isEmpty())
        {
            priceMapper.batchUpsertCurve(rows);
        }
        int n = rows.size();
        log.info("pullOfficial shanxi {} city={} rows={} avg={} max={} min={}",
            tradeDate, c, n, stat.getAvgPrice(), stat.getMaxPrice(), stat.getMinPrice());
        return n;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int forecastDay(LocalDate tradeDate, String city)
    {
        return forecastDay(tradeDate, city, true);
    }

    /**
     * @param fetchWeather true=拉 Open-Meteo；false=中性指数（查询自动补点，避免外网拖垮接口）
     */
    private int forecastDay(LocalDate tradeDate, String city, boolean fetchWeather)
    {
        String c = normalizeCity(city);
        Date day = toDate(tradeDate);
        WeatherFeatures weather = fetchWeather ? loadWeatherFeatures(tradeDate, c) : neutralWeatherFeatures();
        double[] hourIndex = weather.priceIndex;

        double indexSum = 0;
        for (double v : hourIndex) indexSum += v;
        double indexMean = indexSum / 24.0;

        ShanxiDayStat dayStat = shanxiStatProvider.dayStat(tradeDate);
        double avg = dayStat.getAvgPrice().doubleValue();
        double max = dayStat.getMaxPrice().doubleValue();
        double min = dayStat.getMinPrice().doubleValue();
        double bias = (indexMean - 100.0) / 100.0;
        bias = Math.max(-0.08, Math.min(0.08, bias * 0.25));
        double fcAvg = avg * (1.0 + bias);
        double fcMax = max * (1.0 + bias * 0.5) * 0.96;
        double fcMin = min * (1.0 - bias * 0.3) * 1.04;
        if (fcMax <= fcAvg + 5) fcMax = fcAvg + (max - avg) * 0.85;
        if (fcMin >= fcAvg - 5) fcMin = fcAvg - (avg - min) * 0.85;
        fcMin = Math.max(10, fcMin);

        List<BigDecimal> curve;
        String forecastSource = SRC_WEATHER;
        try
        {
            curve = tcnCurve(tradeDate, c, weather, fcMin, fcMax);
            forecastSource = SRC_TCN;
        }
        catch (Exception e)
        {
            forecastSource = SRC_WEATHER_FALLBACK;
            curve = weatherRuleCurve(tradeDate, hourIndex, fcAvg, fcMax, fcMin);
            log.warn("TCN forecast unavailable for {} city={}, use weather rule fallback: {}",
                tradeDate, c, e.getMessage());
        }

        priceMapper.deleteCurveByDayRole(day, ROLE_FORECAST, c);
        List<VppPriceCurve> rows = new ArrayList<>(SLOTS);
        for (int slot = 0; slot < SLOTS; slot++)
        {
            int h = slot / 4;
            VppPriceCurve row = new VppPriceCurve();
            row.setTradeDate(day);
            row.setHourSlot(slot);
            row.setRoleType(ROLE_FORECAST);
            row.setCity(c);
            row.setPriceCny(curve.get(slot));
            row.setPriceSrc(row.getPriceCny());
            row.setCurrencySrc("CNY");
            row.setSourceCode(forecastSource);
            row.setPriceIndex(BigDecimal.valueOf(hourIndex[h]).setScale(2, RoundingMode.HALF_UP));
            rows.add(row);
        }
        if (!rows.isEmpty())
        {
            priceMapper.batchUpsertCurve(rows);
        }
        int n = rows.size();
        log.info("forecastDay {} city={} rows={} fetchWeather={} source={} fcAvg={}..{}",
            tradeDate, c, n, fetchWeather, forecastSource, fcMin, fcMax);
        return n;
    }

    private List<BigDecimal> weatherRuleCurve(LocalDate tradeDate, double[] hourIndex,
        double fcAvg, double fcMax, double fcMin)
    {
        Random rnd = new Random(tradeDate.toEpochDay() * 31L + 7);
        double[] shape = new double[SLOTS];
        for (int slot = 0; slot < SLOTS; slot++)
        {
            int h = slot / 4;
            double hour = slot / 4.0;
            double prior = 0.40
                + 0.45 * Math.exp(-0.5 * Math.pow((hour - 19.0) / 1.8, 2))
                + 0.32 * Math.exp(-0.5 * Math.pow((hour - 9.5) / 1.6, 2))
                + 0.14 * Math.exp(-0.5 * Math.pow((hour - 13.0) / 2.2, 2))
                - 0.18 * Math.exp(-0.5 * Math.pow((hour - 3.5) / 2.0, 2));
            shape[slot] = 0.55 * prior + 0.45 * hourIndex[h] / 100.0
                + (rnd.nextDouble() - 0.5) * 0.04;
        }
        return ShanxiSpotCurveSimulator.fitShapeToStats(shape, fcAvg, fcMax, fcMin);
    }

    private List<BigDecimal> tcnCurve(LocalDate tradeDate, String city, WeatherFeatures weather,
        double min, double max)
    {
        if (!tcnPredictor.isReady() || !weather.available)
        {
            throw new IllegalStateException("TCN model or complete weather features are unavailable");
        }
        double[][] history = loadHistoryPrices(tradeDate, city);
        double[][] features = new double[SLOTS][15];
        boolean weekend = tradeDate.getDayOfWeek().getValue() >= 6;
        double dayMeanLag1 = mean(history[6]);
        double weekDayMean = 0.0;
        for (double[] row : history) weekDayMean += mean(row);
        weekDayMean /= history.length;
        for (int slot = 0; slot < SLOTS; slot++)
        {
            int h = slot / 4;
            double hour = slot / 4.0;
            double temp = weather.temperature[h];
            double radiation = weather.radiation[h];
            double wind = weather.wind[h];
            double load = estimatedLoad(temp, hour, weekend);
            double renewable = Math.max(0.0, radiation / 210.0 + 0.12 * wind);
            double angle = 2.0 * Math.PI * slot / SLOTS;
            double weekAngle = 2.0 * Math.PI * (tradeDate.getDayOfWeek().getValue() - 1) / 7.0;
            features[slot] = new double[] {
                history[6][slot], history[5][slot], meanSlot(history, slot), dayMeanLag1,
                weekDayMean, temp, radiation, wind, load, renewable, weekend ? 1.0 : 0.0,
                Math.sin(angle), Math.cos(angle), Math.sin(weekAngle), Math.cos(weekAngle)
            };
        }
        double[] predicted = tcnPredictor.predict(features, historyBySlot(history));
        List<BigDecimal> curve = new ArrayList<>(SLOTS);
        for (double value : predicted)
        {
            double bounded = Math.max(min * 0.50, Math.min(max * 1.20, value));
            curve.add(BigDecimal.valueOf(bounded).setScale(2, RoundingMode.HALF_UP));
        }
        return curve;
    }

    private double[][] historyBySlot(double[][] byDay)
    {
        double[][] bySlot = new double[SLOTS][7];
        for (int day = 0; day < 7; day++)
        {
            for (int slot = 0; slot < SLOTS; slot++) bySlot[slot][day] = byDay[day][slot];
        }
        return bySlot;
    }

    private double[][] loadHistoryPrices(LocalDate tradeDate, String city)
    {
        LocalDate from = tradeDate.minusDays(7);
        List<VppPriceCurve> rows = priceMapper.selectPriceHistory(toDate(from), toDate(tradeDate.minusDays(1)),
            ROLE_ACTUAL, city);
        Map<LocalDate, double[]> byDay = new LinkedHashMap<>();
        Map<LocalDate, boolean[]> seenSlots = new LinkedHashMap<>();
        for (int i = 1; i <= 7; i++)
        {
            LocalDate d = tradeDate.minusDays(i);
            // Empty history days mirror this system's deterministic SIM actual-curve generator.
            List<BigDecimal> simulated = ShanxiSpotCurveSimulator.simulate(shanxiStatProvider.dayStat(d));
            double[] values = new double[SLOTS];
            for (int slot = 0; slot < SLOTS; slot++) values[slot] = simulated.get(slot).doubleValue();
            byDay.put(d, values);
            seenSlots.put(d, new boolean[SLOTS]);
        }
        for (VppPriceCurve row : rows)
        {
            if (!SRC_SHANXI.equals(row.getSourceCode()) || row.getTradeDate() == null
                || row.getHourSlot() == null || row.getPriceCny() == null)
            {
                throw new IllegalStateException("historical price source does not match SIM model data");
            }
            LocalDate d = new Date(row.getTradeDate().getTime()).toInstant().atZone(SH).toLocalDate();
            double[] values = byDay.get(d);
            boolean[] seen = seenSlots.get(d);
            if (values == null || row.getHourSlot() < 0 || row.getHourSlot() >= SLOTS
                || seen[row.getHourSlot()])
            {
                throw new IllegalStateException("historical price curve contains invalid or duplicate slots");
            }
            values[row.getHourSlot()] = row.getPriceCny().doubleValue();
            seen[row.getHourSlot()] = true;
        }
        for (boolean[] seen : seenSlots.values())
        {
            boolean hasRows = false;
            boolean full = true;
            for (boolean slotSeen : seen)
            {
                hasRows |= slotSeen;
                full &= slotSeen;
            }
            if (hasRows && !full) throw new IllegalStateException("historical day is incomplete");
        }
        double[][] history = new double[7][SLOTS];
        for (int day = 0; day < 7; day++) history[day] = byDay.get(tradeDate.minusDays(7 - day)).clone();
        return history;
    }

    private static double mean(double[] values)
    {
        double sum = 0.0;
        for (double value : values) sum += value;
        return sum / values.length;
    }

    private static double meanSlot(double[][] values, int slot)
    {
        double sum = 0.0;
        for (double[] row : values) sum += row[slot];
        return sum / values.length;
    }

    private static double estimatedLoad(double temperature, double hour, boolean weekend)
    {
        double morning = Math.exp(-0.5 * Math.pow((hour - 9.0) / 2.0, 2));
        double evening = Math.exp(-0.5 * Math.pow((hour - 19.0) / 2.5, 2));
        double load = 7.2 + 1.3 * morning + 2.0 * evening + 0.12 * Math.max(temperature - 26.0, 0.0);
        return load * (weekend ? 0.84 : 1.0);
    }

    /**
     * Load 24h weather price-index for city; on Open-Meteo timeout/failure fall back to neutral 100
     * so refresh/compare never hangs on external weather.
     */
    private WeatherFeatures loadWeatherFeatures(LocalDate tradeDate, String city)
    {
        WeatherFeatures out = neutralWeatherFeatures();
        try
        {
            double[] latlon = cityLatLon(city);
            // 和风 24h 预报只覆盖当前起未来 24 小时，因此仅接管「当天」的逐小时指数
            if (qweather.enabled() && tradeDate.equals(LocalDate.now()))
            {
                JSONArray qwHourly = qweather.hourly24(latlon[1], latlon[0]);
                if (qwHourly != null && !qwHourly.isEmpty())
                {
                    double base = basePrice();
                    int availableHours = 0;
                    for (int i = 0; i < qwHourly.size(); i++)
                    {
                        JSONObject h = qwHourly.getJSONObject(i);
                        // fxTime 形如 2026-10-24T10:00+08:00，取 T 后两位为小时
                        String fxTime = h.getString("fxTime");
                        int hour;
                        try
                        {
                            hour = Integer.parseInt(fxTime.substring(11, 13));
                        }
                        catch (Exception ex)
                        {
                            continue;
                        }
                        if (hour < 0 || hour > 23)
                        {
                            continue;
                        }
                        double cloud = h.containsKey("cloud") ? h.getDoubleValue("cloud") : 50;
                        // 和风免费版无辐射字段，用云量+时刻估算（W/m²）
                        double rad = VppQWeatherClient.estimateHourlyRadiation(cloud, hour);
                        double temp = h.getDoubleValue("temp");
                        double wind = h.getDoubleValue("windSpeed");
                        out.temperature[hour] = temp;
                        out.radiation[hour] = rad;
                        out.wind[hour] = wind;
                        out.priceIndex[hour] = hourlyImpact(temp, rad, wind,
                            h.getDoubleValue("precip"), base).get("priceIndex");
                        availableHours++;
                    }
                    if (availableHours >= 24) {
                        out.available = true;
                        return out;
                    }
                    out = neutralWeatherFeatures();
                }
                log.warn("qweather hourly24 empty city={}, fall back Open-Meteo", city);
            }
            String url = "https://api.open-meteo.com/v1/forecast?latitude=" + latlon[0]
                + "&longitude=" + latlon[1]
                + "&hourly=temperature_2m,shortwave_radiation,wind_speed_10m,precipitation"
                + "&wind_speed_unit=ms"
                + "&start_date=" + tradeDate.format(DAY)
                + "&end_date=" + tradeDate.format(DAY)
                + "&timezone=Asia%2FShanghai";
            JSONObject root = fetchJson(url, 4);
            JSONObject hourly = root == null ? null : root.getJSONObject("hourly");
            if (hourly == null)
            {
                log.warn("Open-Meteo hourly empty city={}, use neutral index", city);
                return out;
            }
            JSONArray times = hourly.getJSONArray("time");
            JSONArray temp = hourly.getJSONArray("temperature_2m");
            JSONArray rad = hourly.getJSONArray("shortwave_radiation");
            JSONArray wind = hourly.getJSONArray("wind_speed_10m");
            JSONArray precip = hourly.getJSONArray("precipitation");
            if (times == null || times.isEmpty())
            {
                log.warn("Open-Meteo no times, use neutral index");
                return out;
            }
            double base = basePrice();
            for (int i = 0; i < 24; i++)
            {
                int idx = Math.min(i, times.size() - 1);
                out.temperature[i] = num(temp, idx);
                out.radiation[i] = num(rad, idx);
                out.wind[i] = num(wind, idx);
                out.priceIndex[i] = hourlyImpact(out.temperature[i], out.radiation[i],
                    out.wind[i], num(precip, idx), base).get("priceIndex");
            }
            out.available = times.size() >= 24 && temp != null && temp.size() >= 24
                && rad != null && rad.size() >= 24 && wind != null && wind.size() >= 24;
        }
        catch (Exception e)
        {
            log.warn("Open-Meteo unavailable, use neutral weather index: {}", e.getMessage());
        }
        return out;
    }

    private WeatherFeatures neutralWeatherFeatures()
    {
        WeatherFeatures out = new WeatherFeatures();
        Arrays.fill(out.priceIndex, 100.0);
        Arrays.fill(out.temperature, 22.0);
        Arrays.fill(out.radiation, 0.0);
        Arrays.fill(out.wind, 4.5);
        return out;
    }

    private static final class WeatherFeatures
    {
        private final double[] priceIndex = new double[24];
        private final double[] temperature = new double[24];
        private final double[] radiation = new double[24];
        private final double[] wind = new double[24];
        private boolean available;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> compareDay(LocalDate tradeDate, String city)
    {
        String c = normalizeCity(city);
        Date day = toDate(tradeDate);
        List<VppPriceCurve> fc = priceMapper.selectCurveByRole(day, ROLE_FORECAST, c);
        List<VppPriceCurve> ac = priceMapper.selectCurveByRole(day, ROLE_ACTUAL, c);
        Map<Integer, Double> fMap = new LinkedHashMap<>();
        Map<Integer, Double> aMap = new LinkedHashMap<>();
        String fSrc = SRC_WEATHER;
        String aSrc = SRC_SHANXI;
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
        for (int h = 0; h < SLOTS; h++)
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
        VppPriceCompareDay existing = priceMapper.selectCompare(day, c);
        VppPriceCompareDay row = new VppPriceCompareDay();
        row.setTradeDate(day);
        row.setCity(c);
        row.setSampleHours(n);
        row.setActualSource(aSrc);
        row.setForecastSource(fSrc);
        if (existing != null && StringUtils.isNotEmpty(existing.getAiReview()))
        {
            row.setAiReview(existing.getAiReview());
        }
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
            row.setStatusCode(n >= 80 ? "OK" : "PARTIAL");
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
        out.put("aiReview", row.getAiReview());
        return out;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> reviewTonight(LocalDate tradeDate, String city)
    {
        LocalDate d = tradeDate != null ? tradeDate : latestActualDay();
        String c = normalizeCity(city);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tradeDate", d.format(DAY));
        out.put("city", c);
        boolean forecastOnly = isForecastOnly(d);
        out.put("forecastOnly", forecastOnly);

        if (!forecastOnly)
        {
            try
            {
                out.put("actualRows", pullOfficialForCity(d, c));
            }
            catch (Exception e)
            {
                log.warn("reviewTonight pullOfficial: {}", e.getMessage());
                out.put("actualError", e.getMessage());
            }
        }
        else
        {
            out.put("actualRows", 0);
        }
        try
        {
            out.put("forecastRows", forecastDay(d, c));
        }
        catch (Exception e)
        {
            log.warn("reviewTonight forecast: {}", e.getMessage());
            out.put("forecastError", e.getMessage());
        }
        ShanxiDayStat stat = shanxiStatProvider.dayStat(d);
        out.put("dayStat", dayStatMap(stat));
        if (!forecastOnly)
        {
            Map<String, Object> cmp = compareDay(d, c);
            out.put("compare", cmp);
            Map<String, Object> judgment = generateAndPersistErrorJudgment(d, c, stat, cmp);
            out.putAll(judgment);
            log.info("reviewTonight {} city={} reviewLen={}", d, c,
                judgment.get("aiReview") != null ? String.valueOf(judgment.get("aiReview")).length() : 0);
        }
        else
        {
            out.put("aiSkipped", true);
            out.put("aiReview", "交易日为今天或未来，尚无实际电价闭环，仅展示预测曲线，跳过调优误差复盘。");
        }
        // 带回完整曲线，避免前端 applyPayload 把 forecast/actual 清空导致「预测=-」时间对不上
        out.putAll(queryDay(d.format(DAY), c));
        return out;
    }

    @Override
    public Map<String, Object> archiveReviewToKb(String tradeDate, String city, String username)
    {
        LocalDate d = parseDay(tradeDate, latestActualDay());
        String c = normalizeCity(city);
        if (isForecastOnly(d))
        {
            throw new ServiceException("该交易日为今天或未来，尚无实际电价，无法入库。请改选 D-1 及更早日期。");
        }
        Date day = toDate(d);
        VppPriceCompareDay cmpRow = ensureCompareRowHasAiReview(d, c);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tradeDate", d.format(DAY));
        out.put("city", c);
        out.putAll(saveAiReviewToKb(d, c, cmpRow, "误差调优，写入知识库", null, username));
        return out;
    }

    /**
     * 入库前确保 compare 表已有 ai_review；缺失时按当日对比指标自动生成并落库。
     */
    private VppPriceCompareDay ensureCompareRowHasAiReview(LocalDate d, String city)
    {
        Date day = toDate(d);
        VppPriceCompareDay cmpRow = priceMapper.selectCompare(day, city);
        if (cmpRow != null && StringUtils.isNotEmpty(cmpRow.getAiReview()))
        {
            return cmpRow;
        }
        Map<String, Object> cmp = compareDay(d, city);
        ShanxiDayStat stat = shanxiStatProvider.dayStat(d);
        generateAndPersistErrorJudgment(d, city, stat, cmp);
        return priceMapper.selectCompare(day, city);
    }

    @Override
    public Map<String, Object> chatReview(String tradeDate, String city, String message, List<?> history)
    {
        LocalDate d = parseDay(tradeDate, latestActualDay());
        String c = normalizeCity(city);
        if (StringUtils.isEmpty(message) || message.trim().isEmpty())
        {
            throw new ServiceException("\u8bf7\u8f93\u5165\u8981\u8ba8\u8bba\u7684\u5185\u5bb9");
        }
        if (isForecastOnly(d))
        {
            Map<String, Object> blocked = new LinkedHashMap<>();
            blocked.put("tradeDate", d.format(DAY));
            blocked.put("city", c);
            blocked.put("forecastOnly", true);
            blocked.put("reply", "该交易日为今天或未来，尚无实际电价，无法做调优误差讨论与入库。请改选 D-1 及更早日期。");
            blocked.put("role", "assistant");
            blocked.put("kbSaved", false);
            return blocked;
        }

        Date day = toDate(d);
        VppPriceCompareDay cmpRow = priceMapper.selectCompare(day, c);

        // 确认入库不依赖 DeepSeek，直接写入知识库
        if (looksLikeConfirmAnalysisOk(message.trim()))
        {
            cmpRow = ensureCompareRowHasAiReview(d, c);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("tradeDate", d.format(DAY));
            out.put("city", c);
            out.put("role", "assistant");
            Map<String, Object> kbResult = saveAiReviewToKb(d, c, cmpRow, message.trim(), null, null);
            out.putAll(kbResult);
            if (Boolean.TRUE.equals(kbResult.get("kbSaved")))
            {
                out.put("reply", Boolean.TRUE.equals(kbResult.get("kbAlreadyExists"))
                    ? "该日调优误差判断已在知识库中，无需重复入库。"
                    : "已确认并将当日调优误差判断写入调控与电价知识库。");
            }
            else
            {
                out.put("reply", String.valueOf(kbResult.getOrDefault("kbError", "入库失败")));
            }
            return out;
        }

        if (!deepSeekClient.isReady())
        {
            throw new ServiceException("DeepSeek \u672a\u914d\u7f6e\uff1a\u8bf7\u586b\u5199 vpp.deepseek.api-key");
        }

        ShanxiDayStat stat = shanxiStatProvider.dayStat(d);
        Map<String, Object> cmp = new LinkedHashMap<>();
        if (cmpRow != null)
        {
            cmp.put("mae", cmpRow.getMae());
            cmp.put("mape", cmpRow.getMape());
            cmp.put("rmse", cmpRow.getRmse());
            cmp.put("peakHourErr", cmpRow.getPeakHourErr());
            cmp.put("sampleHours", cmpRow.getSampleHours());
            cmp.put("status", cmpRow.getStatusCode());
        }

        StringBuilder sys = new StringBuilder();
        sys.append("你是虚拟电厂业务助手，熟悉山西电力现货与气象-电价对比。");
        sys.append("用简洁中文回答，基于下方已给数据讨论，不要编造未提供的精确数值。");
        sys.append("若用户给出调优误差原因或询问既有调优误差判断是否正确，请明确评价对错并给出修正要点。");
        sys.append("若用户表示「误差调优/分析没问题/可以入库」，请简短确认已记录，并说明将写入调控与电价知识库的电价类条目。\n");
        sys.append(buildReviewPrompt(d, c, stat, cmp));
        if (cmpRow != null && StringUtils.isNotEmpty(cmpRow.getAiReview()))
        {
            sys.append("\n已有调优误差判断/复盘摘要：\n").append(cmpRow.getAiReview());
        }

        List<Map<String, String>> turns = new ArrayList<>();
        if (history != null)
        {
            for (Object item : history)
            {
                if (!(item instanceof Map)) continue;
                Map<?, ?> h = (Map<?, ?>) item;
                Object roleObj = h.get("role");
                Object contentObj = h.get("content");
                if (roleObj == null || contentObj == null) continue;
                String role = String.valueOf(roleObj);
                String content = String.valueOf(contentObj);
                if (StringUtils.isEmpty(role) || StringUtils.isEmpty(content)) continue;
                Map<String, String> t = new LinkedHashMap<>();
                t.put("role", role);
                t.put("content", content);
                turns.add(t);
            }
        }
        Map<String, String> userTurn = new LinkedHashMap<>();
        userTurn.put("role", "user");
        userTurn.put("content", message.trim());
        turns.add(userTurn);

        String reply = deepSeekClient.chatMessages(sys.toString(), turns);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tradeDate", d.format(DAY));
        out.put("city", c);
        out.put("reply", reply);
        out.put("role", "assistant");

        if (looksLikeErrorJudgmentTalk(message.trim()))
        {
            Map<String, Object> kbResult = trySaveErrorJudgmentToKb(d, c, stat, cmpRow, message.trim(), reply);
            out.putAll(kbResult);
        }
        else
        {
            out.put("kbSaved", false);
        }
        return out;
    }

    @Override
    public Map<String, Object> queryDay(String tradeDate, String city)
    {
        LocalDate d = parseDay(tradeDate, latestActualDay());
        String c = normalizeCity(city);
        boolean forecastOnly = isForecastOnly(d);
        // 旧库可能是 24 小时点；前端按 96 点（15 分钟）铺轴，不足则自动重生成铺满
        ensureFull96Curves(d, c, forecastOnly);
        Date day = toDate(d);
        List<VppPriceCurve> all = priceMapper.selectCurve(day, c);
        List<Map<String, Object>> forecast = new ArrayList<>();
        List<Map<String, Object>> actual = new ArrayList<>();
        String forecastSource = SRC_WEATHER_FALLBACK;
        for (VppPriceCurve r : all)
        {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("hour", r.getHourSlot());
            m.put("slot", r.getHourSlot());
            m.put("label", slotLabel(r.getHourSlot()));
            m.put("priceCny", r.getPriceCny());
            m.put("priceSrc", r.getPriceSrc());
            m.put("currencySrc", r.getCurrencySrc());
            m.put("source", r.getSourceCode());
            m.put("priceIndex", r.getPriceIndex());
            if (ROLE_FORECAST.equals(r.getRoleType()))
            {
                forecast.add(m);
                if (StringUtils.isNotEmpty(r.getSourceCode())) forecastSource = r.getSourceCode();
            }
            else if (ROLE_ACTUAL.equals(r.getRoleType()) && !forecastOnly)
            {
                actual.add(m);
            }
        }
        VppPriceCompareDay cmp = forecastOnly ? null : priceMapper.selectCompare(day, c);
        ShanxiDayStat stat = shanxiStatProvider.dayStat(d);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tradeDate", d.format(DAY));
        out.put("city", c);
        out.put("slots", SLOTS);
        out.put("forecastOnly", forecastOnly);
        out.put("forecast", forecast);
        out.put("actual", actual);
        out.put("forecastSource", forecastSource);
        out.put("modelType", forecastSource.startsWith("TCN") ? "TCN residual + weather features" : "weather rule fallback");
        out.put("dataLabel", forecastSource.startsWith("TCN") ? tcnPredictor.getDataLabel() : "SIM");
        out.put("predictionNote", forecastSource.startsWith("TCN")
            ? "TCN 残差模型；训练数据和本页历史/现货曲线均为 SIM；负荷与新能源特征采用估算值。"
            : "气象规则回退；TCN 权重、天气或历史输入条件不足。当前现货曲线为 SIM。");
        out.put("compare", cmp);
        out.put("dayStat", dayStatMap(stat));
        out.put("zone", "SX-SPOT");
        out.put("basePrice", basePrice());
        out.put("marketLabel", forecastOnly ? "仅预测（今日及以后尚无实际）" : "山西现货公开日统计 + 96点模拟曲线");
        out.put("disclaimer",
            "实际曲线最多取到今天的 D-1；今天及以后只展示预测。"
                + "实际基于山西交易平台公开日度指标（日均价/最高/最低 + 季节/新能源出力宏观）生成96点模拟现货；"
                + "预测为气象规则模型；D-1 及更早日「拉取并对比」会生成调优误差判断；"
                + "对话中点「误差调优」或说「分析没问题」确认后，会写入调控与电价知识库（电价类）。");
        String review = cmp != null ? cmp.getAiReview() : null;
        // 密钥配上之前拉过对比的日期，库里还留着「未配置」占位句。打开页面时补一次真实判断。
        if (!forecastOnly && deepSeekClient.isReady() && isStaleUnconfiguredReview(review))
        {
            Map<String, Object> cmpMap = new LinkedHashMap<>();
            if (cmp != null)
            {
                cmpMap.put("mae", cmp.getMae());
                cmpMap.put("mape", cmp.getMape());
                cmpMap.put("rmse", cmp.getRmse());
                cmpMap.put("peakHourErr", cmp.getPeakHourErr());
                cmpMap.put("sampleHours", cmp.getSampleHours());
                cmpMap.put("status", cmp.getStatusCode());
            }
            Map<String, Object> judgment = generateAndPersistErrorJudgment(d, c, stat, cmpMap);
            Object fresh = judgment.get("aiReview");
            if (fresh != null)
            {
                review = String.valueOf(fresh);
            }
        }
        out.put("aiReview", review != null ? review : (forecastOnly
            ? "交易日为今天或未来，尚无实际电价，仅展示预测曲线。" : null));
        List<VppPriceCompareDay> recent = priceMapper.selectCompareRecent(c, 14);
        out.put("recent", recent);
        return out;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> refreshDay(String tradeDate, String city)
    {
        LocalDate d = parseDay(tradeDate, latestActualDay());
        String c = normalizeCity(city);
        boolean forecastOnly = isForecastOnly(d);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("forecastOnly", forecastOnly);
        if (!forecastOnly)
        {
            try
            {
                out.put("actualRows", pullOfficialForCity(d, c));
            }
            catch (Exception e)
            {
                log.warn("refresh pullOfficial: {}", e.getMessage());
                out.put("actualError", e.getMessage());
                out.put("actualRows", 0);
            }
        }
        else
        {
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
        if (!forecastOnly)
        {
            Map<String, Object> cmp = compareDay(d, c);
            out.put("compare", cmp);
            ShanxiDayStat stat = shanxiStatProvider.dayStat(d);
            Map<String, Object> judgment = generateAndPersistErrorJudgment(d, c, stat, cmp);
            out.putAll(judgment);
        }
        else
        {
            out.put("aiSkipped", true);
            out.put("aiReview", "交易日为今天或未来，尚无实际电价闭环，仅刷新预测曲线。");
        }
        out.putAll(queryDay(d.format(DAY), c));
        return out;
    }

    private boolean isStaleUnconfiguredReview(String review)
    {
        return review != null && review.startsWith("DeepSeek 未配置");
    }

    /**
     * 生成并落库调优误差判断（写入 vpp_price_compare_day.ai_review）。
     * DeepSeek 未配置时写入占位说明，不阻断拉取对比。
     */
    private Map<String, Object> generateAndPersistErrorJudgment(LocalDate d, String c,
        ShanxiDayStat stat, Map<String, Object> cmp)
    {
        Map<String, Object> out = new LinkedHashMap<>();
        String review;
        if (!deepSeekClient.isReady())
        {
            review = "DeepSeek 未配置（vpp.deepseek.api-key），跳过调优误差判断。日统计：均价 "
                + stat.getAvgPrice() + " / 最高 " + stat.getMaxPrice() + " / 最低 " + stat.getMinPrice()
                + "，季节 " + stat.getSeason() + "，新能源出力占比 "
                + String.format("%.0f%%", stat.getRenewableShare() * 100)
                + "；对比 MAE=" + cmp.get("mae") + "，MAPE=" + cmp.get("mape")
                + "，峰时调优误差=" + cmp.get("peakHourErr") + "。";
            out.put("aiSkipped", true);
        }
        else
        {
            try
            {
                String system = "你是虚拟电厂业务助手，熟悉山西电力现货市场。"
                    + "请用简洁中文给出当日「调优误差判断」：气象规则模型估测电价 vs 山西公开日统计生成的96点模拟实际曲线。"
                    + "必须包含：1) 主要调优误差时段与幅度特征；2) 可能成因（气象/负荷/新能源/模型偏差等）；"
                    + "3) 对调度的关注点。不要编造未给出的精确数值。"
                    + "输出纯文本，禁止使用 Markdown（不要出现 **、__、# 标题、代码块）。";
                String user = buildReviewPrompt(d, c, stat, cmp);
                review = deepSeekClient.chat(system, user);
                out.put("aiSkipped", false);
            }
            catch (Exception e)
            {
                log.warn("generate error judgment failed: {}", e.getMessage());
                review = "调优误差判断生成失败：" + e.getMessage()
                    + "。对比指标 MAE=" + cmp.get("mae") + "，MAPE=" + cmp.get("mape")
                    + "，峰时调优误差=" + cmp.get("peakHourErr") + "。";
                out.put("aiSkipped", true);
                out.put("aiError", e.getMessage());
            }
        }

        Date day = toDate(d);
        VppPriceCompareDay row = priceMapper.selectCompare(day, c);
        if (row == null)
        {
            row = new VppPriceCompareDay();
            row.setTradeDate(day);
            row.setCity(c);
            row.setStatusCode("PARTIAL");
            row.setSampleHours(0);
        }
        row.setAiReview(VppDeepSeekClient.stripMarkdownNoise(review));
        priceMapper.upsertCompare(row);
        out.put("aiReview", row.getAiReview());
        return out;
    }

    /** 用户是否确认「分析没问题 / 可以入库」 */
    private static boolean looksLikeConfirmAnalysisOk(String message)
    {
        if (StringUtils.isEmpty(message))
        {
            return false;
        }
        String m = message.trim();
        String[] keys = {
            "误差调优", "没问题", "没有问题", "分析没问题", "分析正确", "可以存", "可以入库", "写入知识库",
            "存入知识库", "同意", "确认正确", "判断正确", "说得对", "说的对", "没毛病",
            "ok", "OK", "可以了", "就这样"
        };
        for (String k : keys)
        {
            if (m.contains(k))
            {
                return true;
            }
        }
        return false;
    }

    /** 用户是否在讨论调优误差原因 / 判断对错 */
    private static boolean looksLikeErrorJudgmentTalk(String message)
    {
        if (StringUtils.isEmpty(message))
        {
            return false;
        }
        String m = message.toLowerCase();
        String[] keys = {
            "误差", "调优误差", "偏差", "原因", "判断", "正确", "不对", "错误", "为何", "为什么",
            "因为", "复盘", "偏高", "偏低", "高峰", "低谷", "成因", "对不对", "是否正确"
        };
        for (String k : keys)
        {
            if (m.contains(k))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * 用户确认分析没问题：直接把当日调优误差判断写入「电价」类知识条目。
     */
    private Map<String, Object> saveAiReviewToKb(LocalDate d, String city, VppPriceCompareDay cmpRow,
        String userMessage, String assistantReply, String username)
    {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kbSaved", false);
        try
        {
            String review = cmpRow != null ? cmpRow.getAiReview() : null;
            if (StringUtils.isEmpty(review))
            {
                out.put("kbSkipped", true);
                out.put("kbError", "尚无调优误差判断，请先「拉取并对比」或「AI 复盘」");
                return out;
            }
            String paramHint = "tradeDate=" + d.format(DAY) + ",city=" + city;
            VppKbArticle existing = kbMapper.selectByParamHint("PRICE", "PRICE_ERR", paramHint);
            if (existing != null)
            {
                out.put("kbSaved", true);
                out.put("kbAlreadyExists", true);
                out.put("kbArticleId", existing.getArticleId());
                out.put("kbTitle", existing.getTitle());
                return out;
            }
            String title = "电价调优误差判断 · " + d.format(DAY) + " · " + city;
            if (title.length() > 100) title = title.substring(0, 100);
            String summary = "用户确认当日调优误差判断无误，沉淀为电价知识";
            if (cmpRow.getMae() != null)
            {
                summary = "MAE=" + cmpRow.getMae() + "，MAPE=" + cmpRow.getMape()
                    + "，峰时调优误差=" + cmpRow.getPeakHourErr() + "（用户确认分析无误）";
            }
            if (summary.length() > 255) summary = summary.substring(0, 255);

            StringBuilder body = new StringBuilder();
            body.append("【来源】预测对比 · 用户确认分析无误 · ").append(d.format(DAY)).append(' ').append(city).append('\n');
            body.append("【用户】").append(userMessage).append('\n');
            if (StringUtils.isNotEmpty(assistantReply))
            {
                body.append("【助手】").append(assistantReply).append('\n');
            }
            body.append("【调优误差判断】\n").append(review);

            String operator = StringUtils.isNotEmpty(username) ? username : SecurityUtils.getUsername();
            VppKbArticle article = buildPriceKbArticle(title, summary, body.toString(), d, city, "PEAK_DOWN", operator);
            kbService.insert(article);
            out.put("kbSaved", true);
            out.put("kbArticleId", article.getArticleId());
            out.put("kbTitle", article.getTitle());
            out.put("judgmentCorrect", true);
            log.info("confirmed ai_review saved to PRICE KB id={} title={}", article.getArticleId(), title);
        }
        catch (Exception e)
        {
            log.warn("save confirmed ai_review to KB failed: {}", e.getMessage());
            out.put("kbError", e.getMessage());
        }
        return out;
    }

    /**
     * 从对话提炼调优误差原因判断，写入电价知识。失败时仅记录日志，不打断对话。
     */
    private Map<String, Object> trySaveErrorJudgmentToKb(LocalDate d, String city, ShanxiDayStat stat,
        VppPriceCompareDay cmpRow, String userMessage, String assistantReply)
    {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("kbSaved", false);
        try
        {
            String extractSys = "你是虚拟电厂知识库整理助手。根据用户对电价预测调优误差原因/判断对错的陈述，"
                + "以及助手评价，提炼一条可入库的电价知识。只输出一个 JSON 对象，不要其它文字。"
                + "字段：save(boolean，确有可沉淀经验则为 true)、correct(boolean|null，用户判断是否正确)、"
                + "title(string≤40字)、summary(string≤80字)、content(string，含原因、对错结论、调度建议)、"
                + "scenario(PEAK_DOWN|VALLEY_UP|EMERGENCY)、keywords(逗号分隔)。"
                + "若只是闲聊无关调优误差则 save=false。";
            StringBuilder extractUser = new StringBuilder();
            extractUser.append("交易日=").append(d.format(DAY)).append(" 城市=").append(city).append('\n');
            if (stat != null)
            {
                extractUser.append("季节=").append(stat.getSeason())
                    .append(" 新能源占比=")
                    .append(String.format("%.0f%%", stat.getRenewableShare() * 100)).append('\n');
            }
            if (cmpRow != null)
            {
                extractUser.append("MAE=").append(cmpRow.getMae())
                    .append(" MAPE=").append(cmpRow.getMape())
                    .append(" 峰时调优误差=").append(cmpRow.getPeakHourErr()).append('\n');
                if (StringUtils.isNotEmpty(cmpRow.getAiReview()))
                {
                    extractUser.append("既有调优误差判断：\n").append(cmpRow.getAiReview()).append('\n');
                }
            }
            extractUser.append("用户：").append(userMessage).append('\n');
            extractUser.append("助手：").append(assistantReply);

            String raw = deepSeekClient.chat(extractSys, extractUser.toString());
            Map<String, Object> parsed = deepSeekClient.parseJsonObject(raw);
            Object saveFlag = parsed.get("save");
            boolean save = saveFlag instanceof Boolean ? (Boolean) saveFlag
                : saveFlag != null && !"false".equalsIgnoreCase(String.valueOf(saveFlag));
            if (!save)
            {
                out.put("kbSkipped", true);
                return out;
            }

            String title = strVal(parsed.get("title"));
            String summary = strVal(parsed.get("summary"));
            String content = strVal(parsed.get("content"));
            if (StringUtils.isEmpty(title) || StringUtils.isEmpty(content))
            {
                out.put("kbSkipped", true);
                return out;
            }
            if (title.length() > 100) title = title.substring(0, 100);
            if (summary.length() > 255) summary = summary.substring(0, 255);

            String scenario = strVal(parsed.get("scenario"));
            if (!"VALLEY_UP".equals(scenario) && !"EMERGENCY".equals(scenario))
            {
                scenario = "PEAK_DOWN";
            }
            String keywords = strVal(parsed.get("keywords"));
            if (StringUtils.isEmpty(keywords))
            {
                keywords = "电价,调优误差,预测对比," + city;
            }
            else if (!keywords.contains("电价"))
            {
                keywords = "电价,调优误差," + keywords;
            }

            Boolean correct = null;
            Object correctObj = parsed.get("correct");
            if (correctObj instanceof Boolean)
            {
                correct = (Boolean) correctObj;
            }
            else if (correctObj != null && StringUtils.isNotEmpty(String.valueOf(correctObj))
                && !"null".equalsIgnoreCase(String.valueOf(correctObj)))
            {
                correct = Boolean.parseBoolean(String.valueOf(correctObj));
            }

            StringBuilder body = new StringBuilder();
            body.append("【来源】预测对比 DeepSeek 对话 · ").append(d.format(DAY)).append(' ').append(city).append('\n');
            if (correct != null)
            {
                body.append("【用户判断】").append(correct ? "正确" : "不正确/需修正").append('\n');
            }
            body.append(content);

            VppKbArticle article = buildPriceKbArticle(title, summary, body.toString(), d, city, scenario,
                SecurityUtils.getUsername());
            article.setKeywords(keywords.length() > 200 ? keywords.substring(0, 200) : keywords);
            kbService.insert(article);
            out.put("kbSaved", true);
            out.put("kbArticleId", article.getArticleId());
            out.put("kbTitle", article.getTitle());
            out.put("judgmentCorrect", correct);
            log.info("error judgment saved to PRICE KB id={} title={}", article.getArticleId(), title);
        }
        catch (Exception e)
        {
            log.warn("save error judgment to KB failed: {}", e.getMessage());
            out.put("kbError", e.getMessage());
        }
        return out;
    }

    private VppKbArticle buildPriceKbArticle(String title, String summary, String content,
        LocalDate d, String city, String scenario, String username)
    {
        VppKbArticle article = new VppKbArticle();
        article.setTitle(title);
        article.setResourceType("PRICE");
        article.setScenario(StringUtils.isEmpty(scenario) ? "PEAK_DOWN" : scenario);
        article.setKeywords("电价,调优误差,预测对比," + city);
        article.setSummary(StringUtils.isEmpty(summary) ? title : summary);
        article.setContent(content);
        article.setActionCode("PRICE_ERR");
        article.setParamHint("tradeDate=" + d.format(DAY) + ",city=" + city);
        article.setPriority(40);
        article.setStatus("0");
        article.setCreateBy(StringUtils.isNotEmpty(username) ? username : "system");
        article.setRemark("电价知识·预测对比调优误差判断");
        return article;
    }

    private static String strVal(Object o)
    {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private String buildReviewPrompt(LocalDate d, String city, ShanxiDayStat stat, Map<String, Object> cmp)
    {
        StringBuilder sb = new StringBuilder();
        sb.append("交易日：").append(d.format(DAY)).append("，城市：").append(city).append('\n');
        sb.append("季节：").append(stat.getSeason())
            .append("，新能源出力宏观占比：")
            .append(String.format("%.0f%%", stat.getRenewableShare() * 100)).append('\n');
        sb.append("山西公开日统计：均价 ").append(stat.getAvgPrice())
            .append("，最高 ").append(stat.getMaxPrice())
            .append("，最低 ").append(stat.getMinPrice()).append(" 元/MWh\n");
        sb.append("对比指标：MAE=").append(cmp.get("mae"))
            .append("，MAPE=").append(cmp.get("mape"))
            .append("，RMSE=").append(cmp.get("rmse"))
            .append("，峰时调优误差=").append(cmp.get("peakHourErr"))
            .append("，有效样本=").append(cmp.get("sampleHours")).append("/96\n");

        Date day = toDate(d);
        List<VppPriceCurve> fc = priceMapper.selectCurveByRole(day, ROLE_FORECAST, city);
        List<VppPriceCurve> ac = priceMapper.selectCurveByRole(day, ROLE_ACTUAL, city);
        sb.append("抽样时点（预测 vs 模拟实际，元/MWh）：\n");
        int[] sampleSlots = { 0, 24, 36, 48, 68, 76, 88 };
        Map<Integer, Double> fMap = new LinkedHashMap<>();
        Map<Integer, Double> aMap = new LinkedHashMap<>();
        for (VppPriceCurve r : fc)
        {
            if (r.getPriceCny() != null) fMap.put(r.getHourSlot(), r.getPriceCny().doubleValue());
        }
        for (VppPriceCurve r : ac)
        {
            if (r.getPriceCny() != null) aMap.put(r.getHourSlot(), r.getPriceCny().doubleValue());
        }
        for (int s : sampleSlots)
        {
            sb.append("  ").append(slotLabel(s))
                .append(" 预测=").append(fMap.get(s))
                .append(" 实际=").append(aMap.get(s)).append('\n');
        }
        sb.append("请给出 200~400 字调优误差判断。");
        return sb.toString();
    }

    private static Map<String, Object> dayStatMap(ShanxiDayStat stat)
    {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tradeDate", stat.getTradeDate() != null ? stat.getTradeDate().format(DAY) : null);
        m.put("season", stat.getSeason());
        m.put("avgPrice", stat.getAvgPrice());
        m.put("maxPrice", stat.getMaxPrice());
        m.put("minPrice", stat.getMinPrice());
        m.put("renewableShare", BigDecimal.valueOf(stat.getRenewableShare()).setScale(4, RoundingMode.HALF_UP));
        m.put("remark", stat.getRemark());
        return m;
    }

    private static String slotLabel(Integer slot)
    {
        if (slot == null) return "-";
        int h = slot / 4;
        int m = (slot % 4) * 15;
        return String.format("%02d:%02d", h, m);
    }

    private Map<String, Double> hourlyImpact(double tempC, double radWm2, double windKmh, double precipMm,
        double base)
    {
        double hdd = Math.max(0, HDD_BASE - tempC);
        double cdd = Math.max(0, tempC - CDD_BASE);
        double demand = Math.min(40, hdd * 1.8 + cdd * 2.2);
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
        return fetchJson(url, 45);
    }

    private JSONObject fetchJson(String url, int timeoutSec)
    {
        try
        {
            int sec = Math.max(3, timeoutSec);
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(sec))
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

    private String normalizeCity(String city)
    {
        if (StringUtils.isEmpty(city))
        {
            return CITY_DEFAULT;
        }
        String c = city.trim().replace("\u5E02", "");
        for (String[] row : CITY_TABLE)
        {
            if (row[0].equals(c))
            {
                return c;
            }
        }
        return CITY_DEFAULT;
    }

    private double[] cityLatLon(String city)
    {
        String c = normalizeCity(city);
        for (String[] row : CITY_TABLE)
        {
            if (row[0].equals(c))
            {
                return new double[] { Double.parseDouble(row[1]), Double.parseDouble(row[2]) };
            }
        }
        return new double[] { Double.parseDouble(CITY_TABLE[0][1]), Double.parseDouble(CITY_TABLE[0][2]) };
    }

    /** 实际电价最新可取日：今天的 D-1（当日尚未闭环）。 */
    private LocalDate latestActualDay()
    {
        return LocalDate.now(SH).minusDays(1);
    }

    /** 今天及以后：尚无实际闭环，仅展示预测。 */
    private boolean isForecastOnly(LocalDate tradeDate)
    {
        return tradeDate != null && tradeDate.isAfter(latestActualDay());
    }

    /**
     * 曲线不足 96 点（常见于旧版 24 小时入库）时重生成，避免前端 96 轴只铺到约 06:00。
     */
    private void ensureFull96Curves(LocalDate d, String city, boolean forecastOnly)
    {
        Date day = toDate(d);
        boolean healed = false;
        List<VppPriceCurve> fc = priceMapper.selectCurveByRole(day, ROLE_FORECAST, city);
        if (!isFull96(fc))
        {
            try
            {
                // 查询补点不走外网，避免 Open-Meteo 拖过前端默认超时
                forecastDay(d, city, false);
                healed = true;
            }
            catch (Exception e)
            {
                log.warn("ensureFull96 forecast {}: {}", d, e.getMessage());
            }
        }
        if (!forecastOnly)
        {
            List<VppPriceCurve> ac = priceMapper.selectCurveByRole(day, ROLE_ACTUAL, city);
            if (!isFull96(ac))
            {
                try
                {
                    pullOfficialForCity(d, city);
                    healed = true;
                }
                catch (Exception e)
                {
                    log.warn("ensureFull96 actual {}: {}", d, e.getMessage());
                }
            }
            if (healed)
            {
                try
                {
                    compareDay(d, city);
                }
                catch (Exception e)
                {
                    log.warn("ensureFull96 compare {}: {}", d, e.getMessage());
                }
            }
        }
    }

    private boolean isFull96(List<VppPriceCurve> rows)
    {
        if (rows == null || rows.size() < SLOTS)
        {
            return false;
        }
        boolean[] seen = new boolean[SLOTS];
        int n = 0;
        for (VppPriceCurve r : rows)
        {
            Integer slot = r.getHourSlot();
            if (slot == null || slot < 0 || slot >= SLOTS || seen[slot])
            {
                continue;
            }
            seen[slot] = true;
            n++;
        }
        return n >= SLOTS;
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

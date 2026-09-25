package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Random;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.system.domain.VppLoadPoint;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.mapper.VppLoadPointMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.service.IVppLoadService;
import com.ruoyi.system.service.support.VppLoadTimeMask;

/**
 * VPP-负荷业务：查询时按时间自动补全 SIM 入库；当天实测按当前时刻截断展示。
 */
@Service
public class VppLoadServiceImpl implements IVppLoadService
{
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final int MAX_AUTO_DAYS = 31;

    @Autowired
    private VppLoadPointMapper loadPointMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Override
    public List<VppLoadPoint> selectDaily(Long meterId, Date tradeDate)
    {
        ensureSimLoad(meterId, tradeDate);
        List<VppLoadPoint> list = loadPointMapper.selectDaily(meterId, tradeDate);
        VppLoadTimeMask.maskUnrealizedActual(list, tradeDate);
        return list;
    }

    @Override
    public List<VppLoadPoint> selectCompare(Long meterId, String beginDate, String endDate)
    {
        ensureSimLoadRange(meterId, beginDate, endDate);
        List<VppLoadPoint> list = loadPointMapper.selectCompare(meterId, beginDate, endDate);
        VppLoadTimeMask.maskUnrealizedActual(list);
        return list;
    }

    @Override
    @Transactional
    public int generateSimLoad(Long meterId, Date tradeDate)
    {
        VppMeter meter = meterMapper.selectVppMeterById(meterId);
        if (meter == null)
        {
            throw new ServiceException("户号不存在");
        }
        // 统一为 DATE，避免时区导致 count/delete/insert 对不上同一天
        Date day = toSqlDate(tradeDate);
        BigDecimal base = meter.getAggregateMw() != null && meter.getAggregateMw().compareTo(BigDecimal.ZERO) > 0
            ? meter.getAggregateMw()
            : (meter.getRatedMw() != null ? meter.getRatedMw() : new BigDecimal("0.8"));
        if (base.compareTo(BigDecimal.ZERO) <= 0)
        {
            base = new BigDecimal("0.80");
        }
        String type = normalizeResourceType(meter.getResourceType());
        String source = "SIM_" + type;

        loadPointMapper.deleteByMeterDate(meterId, day);
        Random random = new Random(meterId * 31L + (day != null ? day.getTime() / 86400000L : 0) + type.hashCode());
        List<VppLoadPoint> list = new ArrayList<>(96);
        for (int i = 0; i < 96; i++)
        {
            double hour = i / 4.0;
            double shape = shapeByResourceType(type, hour);
            double noise = 0.92 + random.nextDouble() * 0.16;
            BigDecimal actual = base.multiply(BigDecimal.valueOf(Math.max(0.02, shape) * noise))
                .setScale(3, RoundingMode.HALF_UP);
            // 基线略高于实际（预测偏保守）；电源略低于实际，体现预报偏差
            BigDecimal baselineFactor = "PV".equals(type) ? new BigDecimal("0.95") : new BigDecimal("1.05");
            BigDecimal baseline = actual.multiply(baselineFactor).setScale(3, RoundingMode.HALF_UP);

            VppLoadPoint p = new VppLoadPoint();
            p.setMeterId(meterId);
            p.setTradeDate(day);
            p.setPointIndex(i);
            p.setBaselineMw(baseline);
            p.setActualMw(actual);
            p.setActualAfterMw(actual);
            p.setSource(source);
            list.add(p);
        }
        return loadPointMapper.batchInsert(list);
    }

    @Override
    @Transactional
    public int ensureSimLoad(Long meterId, Date tradeDate)
    {
        if (meterId == null || tradeDate == null)
        {
            return 0;
        }
        Date day = toSqlDate(tradeDate);
        VppMeter meter = meterMapper.selectVppMeterById(meterId);
        if (meter == null)
        {
            return 0;
        }
        String expected = "SIM_" + normalizeResourceType(meter.getResourceType());
        int cnt = loadPointMapper.countByMeterDate(meterId, day);
        if (cnt >= 96)
        {
            List<VppLoadPoint> existing = loadPointMapper.selectDaily(meterId, day);
            if (existing != null && !existing.isEmpty())
            {
                String src = existing.get(0).getSource();
                if (expected.equals(src))
                {
                    return 0;
                }
            }
        }
        return generateSimLoad(meterId, day);
    }

    /** 按资源类型生成日内形状：负荷晚峰、光伏午峰、储能充放、聚合晚峰充电。 */
    private static double shapeByResourceType(String type, double hour)
    {
        if ("PV".equals(type))
        {
            // 电源：日照曲线，夜间接近 0，午间高峰
            double sun = Math.exp(-Math.pow((hour - 12.5) / 3.4, 2));
            return hour < 5.5 || hour > 19.5 ? 0.03 : Math.max(0.05, sun);
        }
        if ("STORAGE".equals(type))
        {
            // 储能：午间充电功率偏低谷、晚高峰放电出力（正功率表示外送/放电）
            double charge = 0.35 * Math.exp(-Math.pow((hour - 11.0) / 2.2, 2));
            double discharge = 0.85 * Math.exp(-Math.pow((hour - 19.5) / 2.0, 2));
            double idle = 0.12;
            return idle + discharge + charge * 0.25;
        }
        if ("CHARGE".equals(type))
        {
            // 聚合/充电：傍晚充电高峰 + 白天平台
            return 0.28
                + 0.12 * Math.sin((hour - 8) / 24.0 * Math.PI * 2)
                + 0.55 * Math.exp(-Math.pow((hour - 20.0) / 2.8, 2))
                + 0.18 * Math.exp(-Math.pow((hour - 12.5) / 3.0, 2));
        }
        // LOAD 默认：早晚双峰负荷
        return 0.55
            + 0.18 * Math.sin((hour - 6) / 24.0 * Math.PI * 2)
            + 0.22 * Math.exp(-Math.pow((hour - 19.5) / 3.2, 2))
            + 0.10 * Math.exp(-Math.pow((hour - 11.0) / 2.5, 2));
    }

    private static String normalizeResourceType(String resourceType)
    {
        if (resourceType == null || resourceType.isEmpty())
        {
            return "LOAD";
        }
        String t = resourceType.trim().toUpperCase();
        if ("PV".equals(t) || "STORAGE".equals(t) || "CHARGE".equals(t) || "LOAD".equals(t))
        {
            return t;
        }
        return "LOAD";
    }

    /** 归一化为本地日历日的 java.sql.Date，避免 Timestamp/时区偏移 */
    private static Date toSqlDate(Date tradeDate)
    {
        if (tradeDate == null)
        {
            return null;
        }
        if (tradeDate instanceof java.sql.Date)
        {
            return tradeDate;
        }
        return java.sql.Date.valueOf(
            tradeDate.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate());
    }

    @Override
    @Transactional
    public int ensureSimLoadRange(Long meterId, String beginDate, String endDate)
    {
        if (meterId == null || beginDate == null || endDate == null)
        {
            return 0;
        }
        LocalDate begin = LocalDate.parse(beginDate.substring(0, 10), DAY_FMT);
        LocalDate end = LocalDate.parse(endDate.substring(0, 10), DAY_FMT);
        if (end.isBefore(begin))
        {
            throw new ServiceException("结束日期不能早于开始日期");
        }
        long days = ChronoUnit.DAYS.between(begin, end) + 1;
        if (days > MAX_AUTO_DAYS)
        {
            throw new ServiceException("自动补数最多支持 " + MAX_AUTO_DAYS + " 天，请缩小日期范围");
        }
        int inserted = 0;
        for (LocalDate d = begin; !d.isAfter(end); d = d.plusDays(1))
        {
            Date tradeDate = java.sql.Date.valueOf(d);
            inserted += ensureSimLoad(meterId, tradeDate);
        }
        return inserted;
    }

    @Override
    @Transactional
    public int ensureTodayForAllMeters()
    {
        Date today = java.sql.Date.valueOf(LocalDate.now());
        VppMeter query = new VppMeter();
        query.setStatus("0");
        List<VppMeter> meters = meterMapper.selectVppMeterList(query);
        int inserted = 0;
        if (meters == null)
        {
            return 0;
        }
        for (VppMeter m : meters)
        {
            if (m.getMeterId() != null)
            {
                inserted += ensureSimLoad(m.getMeterId(), today);
            }
        }
        return inserted;
    }
}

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

        loadPointMapper.deleteByMeterDate(meterId, day);
        Random random = new Random(meterId * 31L + (day != null ? day.getTime() / 86400000L : 0));
        List<VppLoadPoint> list = new ArrayList<>(96);
        for (int i = 0; i < 96; i++)
        {
            double hour = i / 4.0;
            double shape = 0.55
                + 0.18 * Math.sin((hour - 6) / 24.0 * Math.PI * 2)
                + 0.22 * Math.exp(-Math.pow((hour - 19.5) / 3.2, 2))
                + 0.10 * Math.exp(-Math.pow((hour - 11.0) / 2.5, 2));
            double noise = 0.92 + random.nextDouble() * 0.16;
            BigDecimal actual = base.multiply(BigDecimal.valueOf(shape * noise)).setScale(3, RoundingMode.HALF_UP);
            BigDecimal baseline = actual.multiply(new BigDecimal("1.05")).setScale(3, RoundingMode.HALF_UP);

            VppLoadPoint p = new VppLoadPoint();
            p.setMeterId(meterId);
            p.setTradeDate(day);
            p.setPointIndex(i);
            p.setBaselineMw(baseline);
            p.setActualMw(actual);
            p.setActualAfterMw(actual);
            p.setSource("SIM");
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
        int cnt = loadPointMapper.countByMeterDate(meterId, day);
        if (cnt > 0)
        {
            return 0;
        }
        return generateSimLoad(meterId, day);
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

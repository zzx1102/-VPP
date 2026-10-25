package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.mapper.VppLoadPointMapper;
import com.ruoyi.system.service.IVppCarbonService;
import com.ruoyi.system.service.support.VppCarbonFactor;

/**
 * 碳排放中和测算（SIM）：
 * 15 分钟点电量 MWh = MW × 0.25；
 * 排放/减排/绿电抵消 = 电量 × 电网排放因子（默认 0.5703 tCO2/MWh）。
 */
@Service
public class VppCarbonServiceImpl implements IVppCarbonService
{
    /** 每棵树年吸收约 18 kg CO2 → 0.018 t */
    private static final BigDecimal TREE_TCO2 = new BigDecimal("0.018");
    private static final BigDecimal QUARTER = new BigDecimal("0.25");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static LocalDate parseDate(String text)
    {
        try
        {
            return LocalDate.parse(text);
        }
        catch (Exception e)
        {
            throw new ServiceException("日期格式不正确，应为 yyyy-MM-dd");
        }
    }

    @Autowired
    private VppLoadPointMapper loadPointMapper;

    /**
     * 排放因子取全系统唯一入口（sys_config vpp.carbon.factor，缺省 0.5703）：
     * 与调控成绩单共用同一个 Bean，保证碳排页和成绩单的 tCO2 完全对得上。
     */
    @Autowired
    private VppCarbonFactor carbonFactor;

    @Override
    public Map<String, Object> summarize(String beginDate, String endDate, Long customerId, Long meterId)
    {
        LocalDate end = StringUtils.isNotEmpty(endDate) ? parseDate(endDate) : LocalDate.now();
        LocalDate begin = StringUtils.isNotEmpty(beginDate) ? parseDate(beginDate) : end.minusDays(6);
        if (begin.isAfter(end))
        {
            LocalDate tmp = begin;
            begin = end;
            end = tmp;
        }
        String b = begin.format(DAY);
        String e = end.format(DAY);
        BigDecimal factor = carbonFactor.factor();

        List<Map<String, Object>> rawMeters = loadPointMapper.selectCarbonByMeter(b, e, customerId, meterId);
        List<Map<String, Object>> rawDays = loadPointMapper.selectCarbonByDay(b, e, customerId, meterId);

        BigDecimal emitMwh = BigDecimal.ZERO;
        BigDecimal reduceMwh = BigDecimal.ZERO;
        BigDecimal greenMwh = BigDecimal.ZERO;
        List<Map<String, Object>> byMeter = new ArrayList<>();

        if (rawMeters != null)
        {
            for (Map<String, Object> row : rawMeters)
            {
                BigDecimal sumActual = toBd(row.get("sumActualMw"));
                BigDecimal sumAfter = toBd(row.get("sumAfterMw"));
                String type = String.valueOf(row.getOrDefault("resourceType", "LOAD"));

                BigDecimal actualMwh = sumActual.multiply(QUARTER);
                BigDecimal afterMwh = sumAfter.multiply(QUARTER);
                BigDecimal cutMwh = actualMwh.subtract(afterMwh);
                if (cutMwh.compareTo(BigDecimal.ZERO) < 0)
                {
                    cutMwh = BigDecimal.ZERO;
                }

                // 负荷类：调控后电量计入排放；削减计入减排
                // 光伏：发电量计入绿电抵消（不计入负荷排放）
                BigDecimal emit = BigDecimal.ZERO;
                BigDecimal green = BigDecimal.ZERO;
                if ("PV".equalsIgnoreCase(type))
                {
                    green = actualMwh;
                    greenMwh = greenMwh.add(green);
                }
                else
                {
                    emit = afterMwh;
                    emitMwh = emitMwh.add(emit);
                    reduceMwh = reduceMwh.add(cutMwh);
                }

                Map<String, Object> item = new LinkedHashMap<>();
                item.put("meterId", row.get("meterId"));
                item.put("meterName", row.get("meterName"));
                item.put("meterNo", row.get("meterNo"));
                item.put("customerId", row.get("customerId"));
                item.put("customerName", row.get("customerName"));
                item.put("resourceType", type);
                item.put("actualMwh", scale(actualMwh));
                item.put("afterMwh", scale(afterMwh));
                item.put("cutMwh", scale(cutMwh));
                item.put("emitTco2", scale(emit.multiply(factor)));
                item.put("reduceTco2", scale(cutMwh.multiply(factor)));
                item.put("greenOffsetTco2", scale(green.multiply(factor)));
                byMeter.add(item);
            }
        }

        List<Map<String, Object>> byDay = new ArrayList<>();
        if (rawDays != null)
        {
            for (Map<String, Object> row : rawDays)
            {
                // 与 byMeter 一致：非光伏调控后电量→排放；非光伏削减→减排；光伏实际→绿电
                BigDecimal loadAfter = toBd(row.get("sumLoadAfterMw"));
                BigDecimal loadCut = toBd(row.get("sumLoadCutMw"));
                BigDecimal sumPv = toBd(row.get("sumPvMw"));
                BigDecimal emit = loadAfter.multiply(QUARTER).multiply(factor);
                BigDecimal reduce = loadCut.multiply(QUARTER).multiply(factor);
                BigDecimal green = sumPv.multiply(QUARTER).multiply(factor);

                Map<String, Object> d = new LinkedHashMap<>();
                d.put("tradeDate", row.get("tradeDate"));
                d.put("emitTco2", scale(emit));
                d.put("reduceTco2", scale(reduce));
                d.put("greenOffsetTco2", scale(green));
                d.put("netTco2", scale(emit.subtract(reduce).subtract(green)));
                byDay.add(d);
            }
        }

        BigDecimal emitTco2 = emitMwh.multiply(factor);
        BigDecimal reduceTco2 = reduceMwh.multiply(factor);
        BigDecimal greenTco2 = greenMwh.multiply(factor);
        BigDecimal offsetTotal = reduceTco2.add(greenTco2);
        BigDecimal netTco2 = emitTco2.subtract(offsetTotal);
        BigDecimal neutralityPct = BigDecimal.ZERO;
        if (emitTco2.compareTo(BigDecimal.ZERO) > 0)
        {
            neutralityPct = offsetTotal.multiply(new BigDecimal("100"))
                .divide(emitTco2, 1, RoundingMode.HALF_UP);
        }
        BigDecimal trees = BigDecimal.ZERO;
        if (TREE_TCO2.compareTo(BigDecimal.ZERO) > 0)
        {
            trees = offsetTotal.divide(TREE_TCO2, 0, RoundingMode.HALF_UP);
        }

        String level;
        String levelCode;
        double pct = neutralityPct.doubleValue();
        if (pct >= 100)
        {
            level = "已达成中和";
            levelCode = "DONE";
        }
        else if (pct >= 60)
        {
            level = "接近中和";
            levelCode = "NEAR";
        }
        else if (pct >= 30)
        {
            level = "减排推进中";
            levelCode = "PUSH";
        }
        else
        {
            level = "需加强调控/绿电";
            levelCode = "NEED";
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("beginDate", b);
        out.put("endDate", e);
        out.put("factor", factor);
        out.put("factorUnit", "tCO2/MWh");
        out.put("emitTco2", scale(emitTco2));
        out.put("reduceTco2", scale(reduceTco2));
        out.put("greenOffsetTco2", scale(greenTco2));
        out.put("offsetTotalTco2", scale(offsetTotal));
        out.put("netTco2", scale(netTco2));
        out.put("neutralityPct", neutralityPct);
        out.put("level", level);
        out.put("levelCode", levelCode);
        out.put("treesEquiv", trees);
        out.put("emitMwh", scale(emitMwh));
        out.put("reduceMwh", scale(reduceMwh));
        out.put("greenMwh", scale(greenMwh));
        out.put("byMeter", byMeter);
        out.put("byDay", byDay);
        out.put("note", "基于负荷 96 点 SIM 数据：调控后电量×排放因子=排放；实际与调控后差值=减排；光伏发电量=绿电抵消。模拟下发后减排量会上升。");
        return out;
    }

    private static BigDecimal toBd(Object v)
    {
        if (v == null)
        {
            return BigDecimal.ZERO;
        }
        if (v instanceof BigDecimal)
        {
            return (BigDecimal) v;
        }
        if (v instanceof Number)
        {
            return BigDecimal.valueOf(((Number) v).doubleValue());
        }
        try
        {
            return new BigDecimal(String.valueOf(v));
        }
        catch (Exception e)
        {
            return BigDecimal.ZERO;
        }
    }

    private static BigDecimal scale(BigDecimal v)
    {
        return v.setScale(3, RoundingMode.HALF_UP);
    }
}

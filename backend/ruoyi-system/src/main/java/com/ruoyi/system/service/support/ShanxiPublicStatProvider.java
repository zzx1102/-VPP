package com.ruoyi.system.service.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.util.Random;
import org.springframework.stereotype.Component;

/**
 * Shanxi public day-stat provider.
 * Without an official open API, builds demo stats by season / weekday / renewable macro share.
 * Replace with DB-backed real avg/max/min when crawl data is available.
 */
@Component
public class ShanxiPublicStatProvider
{
    private static final String WINTER = "\u51AC";
    private static final String SPRING = "\u6625";
    private static final String SUMMER = "\u590F";
    private static final String AUTUMN = "\u79CB";

    public ShanxiDayStat dayStat(LocalDate tradeDate)
    {
        LocalDate d = tradeDate != null ? tradeDate : LocalDate.now();
        String season = seasonOf(d);
        boolean weekend = d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
        double renew = renewableShare(d, season);
        Random rnd = new Random(d.toEpochDay() * 97L + 13);

        // Shanxi spot order of magnitude (CNY/MWh)
        double avgBase;
        double spread;
        if (WINTER.equals(season))
        {
            avgBase = weekend ? 320 : 380;
            spread = 420;
        }
        else if (SUMMER.equals(season))
        {
            avgBase = weekend ? 340 : 410;
            spread = 480;
        }
        else if (SPRING.equals(season))
        {
            avgBase = weekend ? 260 : 300;
            spread = 280;
        }
        else
        {
            avgBase = weekend ? 280 : 330;
            spread = 320;
        }
        avgBase *= (1.0 - 0.18 * renew);
        avgBase += (rnd.nextDouble() - 0.5) * 40;

        double avg = avgBase;
        double max = avg + spread * (0.55 + 0.25 * rnd.nextDouble()) * (weekend ? 0.85 : 1.0);
        double min = Math.max(20, avg - spread * (0.35 + 0.2 * rnd.nextDouble()) - renew * 80);
        if (max <= avg + 5) max = avg + 80;
        if (min >= avg - 5) min = Math.max(10, avg - 60);

        ShanxiDayStat st = new ShanxiDayStat();
        st.setTradeDate(d);
        st.setSeason(season);
        st.setAvgPrice(bd(avg));
        st.setMaxPrice(bd(max));
        st.setMinPrice(bd(min));
        st.setRenewableShare(renew);
        st.setRemark("Shanxi public day-stat demo: avg/max/min + season + renewable share");
        return st;
    }

    private static String seasonOf(LocalDate d)
    {
        Month m = d.getMonth();
        int n = m.getValue();
        if (n == 12 || n <= 2) return WINTER;
        if (n <= 5) return SPRING;
        if (n <= 8) return SUMMER;
        return AUTUMN;
    }

    private static double renewableShare(LocalDate d, String season)
    {
        double base;
        if (SPRING.equals(season)) base = 0.42;
        else if (SUMMER.equals(season)) base = 0.38;
        else if (AUTUMN.equals(season)) base = 0.30;
        else base = 0.22;
        Random rnd = new Random(d.toEpochDay() * 17L);
        return Math.max(0.08, Math.min(0.65, base + (rnd.nextDouble() - 0.5) * 0.12));
    }

    private static BigDecimal bd(double v)
    {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }
}

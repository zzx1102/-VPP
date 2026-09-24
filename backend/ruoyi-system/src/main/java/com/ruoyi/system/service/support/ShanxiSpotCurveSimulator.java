package com.ruoyi.system.service.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Build a 96-point Shanxi-style spot curve from public day stats (avg/max/min).
 * Peak daytime / valley night; weekday vs weekend; small random noise;
 * values stay inside [min, max] and mean matches avg.
 */
public final class ShanxiSpotCurveSimulator
{
    public static final int SLOTS = 96;

    private ShanxiSpotCurveSimulator()
    {
    }

    /** Default Shanxi peak/valley shape. */
    public static List<BigDecimal> simulate(ShanxiDayStat stat)
    {
        LocalDate d = stat.getTradeDate() != null ? stat.getTradeDate() : LocalDate.now();
        boolean weekend = d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
        double renew = Math.max(0, Math.min(1, stat.getRenewableShare()));
        long seed = d.toEpochDay() * 1315423911L
            + Math.round(stat.getAvgPrice().doubleValue() * 100);
        Random rnd = new Random(seed);

        double[] shape = new double[SLOTS];
        for (int i = 0; i < SLOTS; i++)
        {
            double hour = i / 4.0;
            double morning = gaussian(hour, 9.5, 1.6);
            double evening = gaussian(hour, 19.0, 1.8);
            double noon = gaussian(hour, 13.0, 2.2);
            double nightValley = gaussian(hour, 3.5, 2.0);
            double base = 0.42 + 0.48 * evening + 0.36 * morning + 0.16 * noon - 0.22 * nightValley;
            if (weekend)
            {
                base = 0.38 + 0.38 * evening + 0.26 * morning + 0.20 * noon - 0.16 * nightValley;
            }
            base -= renew * 0.16 * noon;
            base += rnd.nextGaussian() * 0.035;
            shape[i] = Math.max(0.05, base);
        }
        return fitShapeToStats(shape, stat.getAvgPrice().doubleValue(),
            stat.getMaxPrice().doubleValue(), stat.getMinPrice().doubleValue());
    }

    /**
     * Fit an arbitrary relative shape (e.g. weather index) into day avg/max/min.
     * Used by forecast so it shares the same price band as actual.
     */
    public static List<BigDecimal> fitShapeToStats(double[] shape, double avg, double max, double min)
    {
        if (shape == null || shape.length != SLOTS)
        {
            throw new IllegalArgumentException("shape length must be " + SLOTS);
        }
        max = Math.max(max, avg);
        min = Math.min(min, avg);
        if (max < min + 1e-6)
        {
            max = min + 1.0;
        }
        avg = Math.max(min, Math.min(max, avg));

        double sMin = shape[0];
        double sMax = shape[0];
        for (double v : shape)
        {
            sMin = Math.min(sMin, v);
            sMax = Math.max(sMax, v);
        }
        double span = Math.max(1e-9, sMax - sMin);
        double[] p = new double[SLOTS];
        for (int i = 0; i < SLOTS; i++)
        {
            p[i] = min + (shape[i] - sMin) / span * (max - min);
        }

        int iMin = 0;
        int iMax = 0;
        for (int i = 1; i < SLOTS; i++)
        {
            if (p[i] < p[iMin]) iMin = i;
            if (p[i] > p[iMax]) iMax = i;
        }
        p[iMin] = min;
        p[iMax] = max;

        // Pull mean to avg by uniform shift on interior points (clamped)
        for (int round = 0; round < 60; round++)
        {
            double sum = 0;
            for (double v : p) sum += v;
            double gap = avg - sum / SLOTS;
            if (Math.abs(gap) < 1e-4)
            {
                break;
            }
            for (int i = 0; i < SLOTS; i++)
            {
                if (i == iMin || i == iMax) continue;
                p[i] = clamp(p[i] + gap, min + 0.01, max - 0.01);
            }
            p[iMin] = min;
            p[iMax] = max;
        }

        List<BigDecimal> out = new ArrayList<>(SLOTS);
        for (double v : p)
        {
            out.add(BigDecimal.valueOf(clamp(v, min, max)).setScale(2, RoundingMode.HALF_UP));
        }
        // Fine-tune mean with 0.01 steps; never dump residual on one point
        nudgeMean(out, avg, min, max, iMin, iMax);
        out.set(iMin, BigDecimal.valueOf(min).setScale(2, RoundingMode.HALF_UP));
        out.set(iMax, BigDecimal.valueOf(max).setScale(2, RoundingMode.HALF_UP));
        return out;
    }

    private static void nudgeMean(List<BigDecimal> prices, double avg, double min, double max,
        int iMin, int iMax)
    {
        BigDecimal targetSum = BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(SLOTS)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal step = new BigDecimal("0.01");
        BigDecimal lo = BigDecimal.valueOf(min).add(step);
        BigDecimal hi = BigDecimal.valueOf(max).subtract(step);

        for (int guard = 0; guard < 5000; guard++)
        {
            BigDecimal sum = BigDecimal.ZERO;
            for (BigDecimal b : prices) sum = sum.add(b);
            BigDecimal gap = targetSum.subtract(sum);
            if (gap.compareTo(BigDecimal.ZERO) == 0)
            {
                return;
            }
            boolean up = gap.compareTo(BigDecimal.ZERO) > 0;
            boolean moved = false;
            for (int i = 0; i < prices.size(); i++)
            {
                if (i == iMin || i == iMax) continue;
                BigDecimal cur = prices.get(i);
                if (up)
                {
                    if (cur.compareTo(hi) >= 0) continue;
                    prices.set(i, cur.add(step));
                }
                else
                {
                    if (cur.compareTo(lo) <= 0) continue;
                    prices.set(i, cur.subtract(step));
                }
                moved = true;
                break;
            }
            if (!moved)
            {
                return;
            }
        }
    }

    private static double clamp(double v, double lo, double hi)
    {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double gaussian(double x, double mu, double sigma)
    {
        double z = (x - mu) / sigma;
        return Math.exp(-0.5 * z * z);
    }
}

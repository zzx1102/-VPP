package com.ruoyi.system.service.support;

import java.util.Calendar;
import java.util.Date;
import java.util.List;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.system.domain.VppLoadPoint;

/**
 * Load 96-point time mask: hide unrealized actual/after for "now".
 * Today: keep points up to current 15-min slot; future trade day: hide all actual;
 * past trade day: no mask.
 */
public final class VppLoadTimeMask
{
    private VppLoadTimeMask() {}

    /** Mask by each row's tradeDate. */
    public static void maskUnrealizedActual(List<VppLoadPoint> list)
    {
        if (list == null || list.isEmpty())
        {
            return;
        }
        String today = DateUtils.getDate();
        int todayMaxIdx = currentPointIndex();
        for (VppLoadPoint p : list)
        {
            if (p.getTradeDate() == null || p.getPointIndex() == null)
            {
                continue;
            }
            String day = DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD, p.getTradeDate());
            int maxIdx;
            if (day.compareTo(today) < 0)
            {
                continue;
            }
            if (day.compareTo(today) > 0)
            {
                maxIdx = -1;
            }
            else
            {
                maxIdx = todayMaxIdx;
            }
            if (p.getPointIndex() > maxIdx)
            {
                p.setActualMw(null);
                p.setActualAfterMw(null);
            }
        }
    }

    /** Fill missing tradeDate then mask. */
    public static void maskUnrealizedActual(List<VppLoadPoint> list, Date tradeDate)
    {
        if (list == null || list.isEmpty())
        {
            return;
        }
        if (tradeDate != null)
        {
            for (VppLoadPoint p : list)
            {
                if (p.getTradeDate() == null)
                {
                    p.setTradeDate(tradeDate);
                }
            }
        }
        maskUnrealizedActual(list);
    }

    /** e.g. 15:55 -> index 63 (slot 15:45). */
    public static int currentPointIndex()
    {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) * 4 + c.get(Calendar.MINUTE) / 15;
    }
}
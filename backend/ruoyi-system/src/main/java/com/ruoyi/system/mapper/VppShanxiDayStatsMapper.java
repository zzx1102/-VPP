package com.ruoyi.system.mapper;

import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.system.domain.VppShanxiDayStats;

public interface VppShanxiDayStatsMapper
{
    VppShanxiDayStats selectByDate(@Param("tradeDate") Date tradeDate);

    int upsert(VppShanxiDayStats row);

    List<VppShanxiDayStats> selectRecent(@Param("limit") int limit);
}

package com.ruoyi.system.mapper;

import java.util.Date;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.system.domain.VppLoadPoint;

public interface VppLoadPointMapper
{
    List<VppLoadPoint> selectDaily(@Param("meterId") Long meterId, @Param("tradeDate") Date tradeDate);

    List<VppLoadPoint> selectCompare(@Param("meterId") Long meterId, @Param("beginDate") String beginDate, @Param("endDate") String endDate);

    int deleteByMeterDate(@Param("meterId") Long meterId, @Param("tradeDate") Date tradeDate);

    int batchInsert(@Param("list") List<VppLoadPoint> list);

    int updateAfterMw(VppLoadPoint point);

    List<VppLoadPoint> selectAggTodayLoad(@Param("tradeDate") Date tradeDate);

    int countByMeterDate(@Param("meterId") Long meterId, @Param("tradeDate") Date tradeDate);

    /** Carbon: energy aggregates by meter in date range (MW·15min → sum of MW) */
    List<Map<String, Object>> selectCarbonByMeter(@Param("beginDate") String beginDate,
        @Param("endDate") String endDate,
        @Param("customerId") Long customerId,
        @Param("meterId") Long meterId);

    /** Carbon: daily aggregates across meters */
    List<Map<String, Object>> selectCarbonByDay(@Param("beginDate") String beginDate,
        @Param("endDate") String endDate,
        @Param("customerId") Long customerId,
        @Param("meterId") Long meterId);
}

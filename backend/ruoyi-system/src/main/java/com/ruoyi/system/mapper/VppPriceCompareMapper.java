package com.ruoyi.system.mapper;

import java.util.Date;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.system.domain.VppPriceCompareDay;
import com.ruoyi.system.domain.VppPriceCurve;

public interface VppPriceCompareMapper
{
    int upsertCurve(VppPriceCurve row);

    int batchUpsertCurve(@Param("list") List<VppPriceCurve> list);

    int deleteCurveByDayRole(@Param("tradeDate") Date tradeDate, @Param("roleType") String roleType,
        @Param("city") String city);

    List<VppPriceCurve> selectCurve(@Param("tradeDate") Date tradeDate, @Param("city") String city);

    List<VppPriceCurve> selectCurveByRole(@Param("tradeDate") Date tradeDate, @Param("roleType") String roleType,
        @Param("city") String city);

    List<VppPriceCurve> selectPriceHistory(@Param("fromDate") Date fromDate, @Param("toDate") Date toDate,
        @Param("roleType") String roleType, @Param("city") String city);

    int upsertCompare(VppPriceCompareDay row);

    VppPriceCompareDay selectCompare(@Param("tradeDate") Date tradeDate, @Param("city") String city);

    List<VppPriceCompareDay> selectCompareRecent(@Param("city") String city, @Param("limit") int limit);
}

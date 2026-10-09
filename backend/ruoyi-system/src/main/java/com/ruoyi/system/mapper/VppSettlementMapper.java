package com.ruoyi.system.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.system.domain.VppSettlementItem;

public interface VppSettlementMapper
{
    List<VppSettlementItem> selectList(VppSettlementItem query);

    int deleteByPlanId(Long planId);

    int deleteByMeterId(Long meterId);

    int insert(VppSettlementItem item);

    List<Map<String, Object>> selectRevenueTrend();

    String selectConfigValue(@Param("configKey") String configKey);
}

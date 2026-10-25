package com.ruoyi.system.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.system.domain.VppControlExecution;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.domain.VppControlPlanItem;

public interface VppControlMapper
{
    List<VppControlPlan> selectPlanList(VppControlPlan query);

    VppControlPlan selectPlanById(Long planId);

    VppControlPlan selectPlanByIdForUpdate(Long planId);

    List<VppControlPlanItem> selectPlanItems(Long planId);

    int insertPlan(VppControlPlan plan);

    int updatePlan(VppControlPlan plan);

    int deletePlan(Long planId);

    int deletePlanItems(Long planId);

    int batchInsertPlanItems(@Param("list") List<VppControlPlanItem> list);

    int updatePlanItemTarget(@Param("planId") Long planId, @Param("item") VppControlPlanItem item);

    int deleteExecutions(Long planId);

    int deleteExecutionsByMeterId(Long meterId);

    int deletePlanItemsByMeterId(Long meterId);

    int countPlansByMeterId(Long meterId);

    int batchInsertExecutions(@Param("list") List<VppControlExecution> list);

    List<VppControlExecution> selectExecutionList(VppControlExecution query);

    List<Map<String, Object>> selectControlTrend();

    List<Map<String, Object>> selectControlByType();
}

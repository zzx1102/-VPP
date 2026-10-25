package com.ruoyi.system.service;

import java.util.List;
import java.util.Map;
import com.ruoyi.system.domain.VppControlExecution;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.domain.VppControlPlanItem;

public interface IVppControlService
{
    List<VppControlPlan> selectPlanList(VppControlPlan query);

    VppControlPlan selectPlanById(Long planId);

    int createPlan(VppControlPlan plan);

    /**
     * 草稿计划：批量更新明细目标下调 MW（可按设备逐点改）。
     */
    int updatePlanItemTargets(Long planId, List<VppControlPlanItem> items, String username);

    int removePlan(Long planId);

    int dispatchSim(Long planId, String username);

    List<VppControlExecution> selectExecutionList(VppControlExecution query);

    /** 调控成绩单：计划概览 + 逐点执行 + 汇总 + 结算 + 碳减排 */
    Map<String, Object> selectPlanReport(Long planId);

    /** 同一电网需求下的策略对照，复用成绩单口径，不改变计划状态。 */
    Map<String, Object> selectPlanComparison(Long planId);
}

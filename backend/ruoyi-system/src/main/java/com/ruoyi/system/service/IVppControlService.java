package com.ruoyi.system.service;

import java.util.List;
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
}

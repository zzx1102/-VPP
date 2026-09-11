package com.ruoyi.system.service;

import java.util.List;
import com.ruoyi.system.domain.VppControlExecution;
import com.ruoyi.system.domain.VppControlPlan;

public interface IVppControlService
{
    List<VppControlPlan> selectPlanList(VppControlPlan query);

    VppControlPlan selectPlanById(Long planId);

    int createPlan(VppControlPlan plan);

    int removePlan(Long planId);

    int dispatchSim(Long planId, String username);

    List<VppControlExecution> selectExecutionList(VppControlExecution query);
}

package com.ruoyi.web.controller.vpp;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.system.domain.VppControlExecution;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.domain.VppControlPlanItem;
import com.ruoyi.system.service.IVppControlService;

/**
 * VPP-调控计划：创建削峰计划、模拟下发、查执行明细。
 * 下发后会更新负荷曲线并触发结算生成。
 * 前端：调控管理/调控计划、执行监测；路径：/vpp/control
 */
@RestController
@RequestMapping("/vpp/control")
public class VppControlController extends BaseController
{
    @Autowired
    private IVppControlService controlService;

    @PreAuthorize("@ss.hasPermi('vpp:plan:list')")
    @GetMapping("/plan/list")
    public TableDataInfo planList(VppControlPlan query)
    {
        startPage();
        return getDataTable(controlService.selectPlanList(query));
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:query')")
    @GetMapping("/plan/{planId}")
    public AjaxResult getPlan(@PathVariable Long planId)
    {
        return success(controlService.selectPlanById(planId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:add')")
    @Log(title = "VPP Control Plan", businessType = BusinessType.INSERT)
    @PostMapping("/plan")
    public AjaxResult addPlan(@RequestBody VppControlPlan plan)
    {
        plan.setCreateBy(getUsername());
        return toAjax(controlService.createPlan(plan));
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:edit')")
    @Log(title = "VPP Control Plan Items", businessType = BusinessType.UPDATE)
    @PutMapping("/plan/{planId}/items")
    public AjaxResult updatePlanItems(@PathVariable Long planId, @RequestBody List<VppControlPlanItem> items)
    {
        return toAjax(controlService.updatePlanItemTargets(planId, items, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:dispatch')")
    @Log(title = "VPP Control Dispatch", businessType = BusinessType.UPDATE)
    @PutMapping("/plan/dispatch/{planId}")
    public AjaxResult dispatch(@PathVariable Long planId)
    {
        return toAjax(controlService.dispatchSim(planId, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:remove')")
    @Log(title = "VPP Control Plan", businessType = BusinessType.DELETE)
    @DeleteMapping("/plan/{planId}")
    public AjaxResult remove(@PathVariable Long planId)
    {
        return toAjax(controlService.removePlan(planId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:execution:list')")
    @GetMapping("/execution/list")
    public TableDataInfo executionList(VppControlExecution query)
    {
        startPage();
        List<VppControlExecution> list = controlService.selectExecutionList(query);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:query')")
    @GetMapping("/plan/{planId}/report")
    public AjaxResult planReport(@PathVariable Long planId)
    {
        return success(controlService.selectPlanReport(planId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:query')")
    @GetMapping("/plan/{planId}/comparison")
    public AjaxResult planComparison(@PathVariable Long planId)
    {
        return success(controlService.selectPlanComparison(planId));
    }
}

package com.ruoyi.web.controller.vpp;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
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
import com.ruoyi.system.domain.VppControlScheme;
import com.ruoyi.system.domain.VppGovDemand;
import com.ruoyi.system.service.IVppSchemeService;

/**
 * VPP-电网调控：方案库 + 电网需求（编制分摊、一键下发）。
 * 编制时按方案模式把目标 MW 分摊到各户号并生成调控计划。
 * 前端：电网调控需求、调控方案库；路径：/vpp/gov
 */
@Validated
@RestController
@RequestMapping("/vpp/gov")
public class VppGovController extends BaseController
{
    @Autowired
    private IVppSchemeService schemeService;

    @PreAuthorize("@ss.hasPermi('vpp:scheme:list')")
    @GetMapping("/scheme/list")
    public TableDataInfo schemeList(VppControlScheme query)
    {
        startPage();
        List<VppControlScheme> list = schemeService.selectSchemeList(query);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('vpp:scheme:query')")
    @GetMapping("/scheme/{schemeId}")
    public AjaxResult getScheme(@PathVariable Long schemeId)
    {
        return success(schemeService.selectSchemeById(schemeId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:scheme:add')")
    @Log(title = "调控方案", businessType = BusinessType.INSERT)
    @PostMapping("/scheme")
    public AjaxResult addScheme(@RequestBody VppControlScheme scheme)
    {
        scheme.setCreateBy(getUsername());
        return toAjax(schemeService.insertScheme(scheme));
    }

    @PreAuthorize("@ss.hasPermi('vpp:scheme:edit')")
    @Log(title = "调控方案", businessType = BusinessType.UPDATE)
    @PutMapping("/scheme")
    public AjaxResult updateScheme(@RequestBody VppControlScheme scheme)
    {
        scheme.setUpdateBy(getUsername());
        return toAjax(schemeService.updateScheme(scheme));
    }

    @PreAuthorize("@ss.hasPermi('vpp:scheme:remove')")
    @Log(title = "调控方案", businessType = BusinessType.DELETE)
    @DeleteMapping("/scheme/{schemeId}")
    public AjaxResult removeScheme(@PathVariable Long schemeId)
    {
        return toAjax(schemeService.deleteSchemeById(schemeId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:demand:list')")
    @GetMapping("/demand/list")
    public TableDataInfo demandList(VppGovDemand query)
    {
        startPage();
        return getDataTable(schemeService.selectDemandList(query));
    }

    @PreAuthorize("@ss.hasPermi('vpp:demand:query')")
    @GetMapping("/demand/{demandId}")
    public AjaxResult getDemand(@PathVariable Long demandId)
    {
        return success(schemeService.selectDemandById(demandId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:demand:add')")
    @Log(title = "电网调控需求", businessType = BusinessType.INSERT)
    @PostMapping("/demand")
    public AjaxResult addDemand(@Valid @RequestBody VppGovDemand demand)
    {
        demand.setCreateBy(getUsername());
        return toAjax(schemeService.insertDemand(demand));
    }

    @PreAuthorize("@ss.hasPermi('vpp:demand:edit')")
    @Log(title = "电网调控需求", businessType = BusinessType.UPDATE)
    @PutMapping("/demand")
    public AjaxResult editDemand(@Valid @RequestBody VppGovDemand demand)
    {
        demand.setUpdateBy(getUsername());
        return toAjax(schemeService.updateDemand(demand));
    }

    @PreAuthorize("@ss.hasPermi('vpp:demand:remove')")
    @Log(title = "电网调控需求", businessType = BusinessType.DELETE)
    @DeleteMapping("/demand/{demandId}")
    public AjaxResult removeDemand(@PathVariable Long demandId)
    {
        return toAjax(schemeService.deleteDemandById(demandId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:demand:plan')")
    @Log(title = "按方案编制计划", businessType = BusinessType.UPDATE)
    @PutMapping("/demand/plan/{demandId}")
    public AjaxResult planDemand(@PathVariable Long demandId)
    {
        int n = schemeService.planDemand(demandId, getUsername());
        return success("已生成 " + n + " 条调控计划");
    }

    @PreAuthorize("@ss.hasPermi('vpp:demand:dispatch')")
    @Log(title = "电网需求下发", businessType = BusinessType.UPDATE)
    @PutMapping("/demand/dispatch/{demandId}")
    public AjaxResult dispatchDemand(@PathVariable Long demandId)
    {
        int n = schemeService.dispatchDemand(demandId, getUsername());
        return success("已下发 " + n + " 条计划");
    }

    @PreAuthorize("@ss.hasPermi('vpp:demand:dispatch')")
    @Log(title = "电网需求一键执行", businessType = BusinessType.UPDATE)
    @PutMapping("/demand/execute/{demandId}")
    public AjaxResult executeDemand(@PathVariable Long demandId)
    {
        return success(schemeService.executeDemand(demandId, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('vpp:demand:query')")
    @GetMapping("/demand/alloc/{demandId}")
    public AjaxResult allocationDetail(@PathVariable Long demandId)
    {
        return success(schemeService.allocationDetail(demandId));
    }
}

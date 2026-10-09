package com.ruoyi.web.controller.vpp;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.system.domain.VppSettlementItem;
import com.ruoyi.system.service.IVppSettlementService;

/**
 * VPP-收益测算：按调控计划汇总激励/惩罚/净收益。
 * 模拟下发后会自动生成；也可手动按计划重算。
 * 前端：收益测算；路径：/vpp/settle
 */
@RestController
@RequestMapping("/vpp/settle")
public class VppSettleController extends BaseController
{
    @Autowired
    private IVppSettlementService settlementService;

    @PreAuthorize("@ss.hasPermi('vpp:settle:list')")
    @GetMapping("/list")
    public TableDataInfo list(VppSettlementItem query)
    {
        startPage();
        return getDataTable(settlementService.selectList(query));
    }

    @PreAuthorize("@ss.hasPermi('vpp:settle:generate')")
    @Log(title = "VPP Settle", businessType = BusinessType.INSERT)
    @PostMapping("/generate/{planId}")
    public AjaxResult generate(@PathVariable Long planId)
    {
        return toAjax(settlementService.generateByPlan(planId));
    }
}

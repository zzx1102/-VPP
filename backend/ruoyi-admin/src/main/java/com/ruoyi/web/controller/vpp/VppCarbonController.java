package com.ruoyi.web.controller.vpp;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.service.IVppCarbonService;

/**
 * VPP-碳排放中和：排放 / 调控减排 / 绿电抵消与中和进度。
 * 前端：碳排放中和；路径：/vpp/carbon
 */
@RestController
@RequestMapping("/vpp/carbon")
public class VppCarbonController extends BaseController
{
    @Autowired
    private IVppCarbonService carbonService;

    @PreAuthorize("@ss.hasPermi('vpp:carbon:view') or @ss.hasPermi('vpp:carbon:calc') or @ss.hasPermi('vpp:carbon:record')")
    @GetMapping("/summary")
    public AjaxResult summary(
        @RequestParam(required = false) String beginDate,
        @RequestParam(required = false) String endDate,
        @RequestParam(required = false) Long customerId,
        @RequestParam(required = false) Long meterId)
    {
        return success(carbonService.summarize(beginDate, endDate, customerId, meterId));
    }
}

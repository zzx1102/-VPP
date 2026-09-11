package com.ruoyi.web.controller.vpp;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.service.IVppPriceCompareService;

/**
 * VPP price forecast vs Energy-Charts official day-ahead (24h).
 */
@RestController
@RequestMapping("/vpp/price")
public class VppPriceController extends BaseController
{
    @Autowired
    private IVppPriceCompareService priceCompareService;

    @PreAuthorize("@ss.hasPermi('vpp:weather:view')")
    @GetMapping("/curve")
    public AjaxResult curve(
        @RequestParam(required = false) String tradeDate,
        @RequestParam(required = false, defaultValue = "\u592A\u539F") String city)
    {
        return success(priceCompareService.queryDay(tradeDate, city));
    }

    @PreAuthorize("@ss.hasPermi('vpp:weather:view')")
    @GetMapping("/compare")
    public AjaxResult compare(
        @RequestParam(required = false) String tradeDate,
        @RequestParam(required = false, defaultValue = "\u592A\u539F") String city)
    {
        return success(priceCompareService.queryDay(tradeDate, city));
    }

    @PreAuthorize("@ss.hasPermi('vpp:weather:view')")
    @PostMapping("/refresh")
    public AjaxResult refresh(
        @RequestParam(required = false) String tradeDate,
        @RequestParam(required = false, defaultValue = "\u592A\u539F") String city)
    {
        return success(priceCompareService.refreshDay(tradeDate, city));
    }
}

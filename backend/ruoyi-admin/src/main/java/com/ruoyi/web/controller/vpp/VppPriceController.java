package com.ruoyi.web.controller.vpp;

import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.service.IVppPriceCompareService;

/**
 * VPP price forecast vs Shanxi 96-point simulated spot actual.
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

    @PreAuthorize("@ss.hasPermi('vpp:weather:view')")
    @PostMapping("/review")
    public AjaxResult review(
        @RequestParam(required = false) String tradeDate,
        @RequestParam(required = false, defaultValue = "\u592A\u539F") String city)
    {
        java.time.LocalDate d = null;
        if (tradeDate != null && tradeDate.length() >= 10)
        {
            d = java.time.LocalDate.parse(tradeDate.substring(0, 10));
        }
        return success(priceCompareService.reviewTonight(d, city));
    }

    @PreAuthorize("@ss.hasPermi('vpp:weather:view')")
    @PostMapping("/chat")
    public AjaxResult chat(@RequestBody Map<String, Object> body)
    {
        String tradeDate = body.get("tradeDate") != null ? String.valueOf(body.get("tradeDate")) : null;
        String city = body.get("city") != null ? String.valueOf(body.get("city")) : "\u592A\u539F";
        String message = body.get("message") != null ? String.valueOf(body.get("message")) : "";
        Object hist = body.get("history");
        java.util.List<?> history = hist instanceof java.util.List ? (java.util.List<?>) hist : null;
        return success(priceCompareService.chatReview(tradeDate, city, message, history));
    }
}

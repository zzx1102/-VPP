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
import com.ruoyi.common.annotation.RateLimiter;
import com.ruoyi.common.exception.ServiceException;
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

    @PreAuthorize("@ss.hasPermi('vpp:weather:refresh')")
    @PostMapping("/refresh")
    public AjaxResult refresh(
        @RequestParam(required = false) String tradeDate,
        @RequestParam(required = false, defaultValue = "\u592A\u539F") String city)
    {
        return success(priceCompareService.refreshDay(tradeDate, city));
    }

    @PreAuthorize("@ss.hasPermi('vpp:weather:review')")
    @PostMapping("/review")
    public AjaxResult review(
        @RequestParam(required = false) String tradeDate,
        @RequestParam(required = false, defaultValue = "\u592A\u539F") String city)
    {
        java.time.LocalDate d = null;
        if (tradeDate != null && tradeDate.length() >= 10)
        {
            try
            {
                d = java.time.LocalDate.parse(tradeDate.substring(0, 10));
            }
            catch (Exception e)
            {
                return AjaxResult.error(400, "日期格式不正确，应为 yyyy-MM-dd");
            }
        }
        return success(priceCompareService.reviewTonight(d, city));
    }

    @PreAuthorize("@ss.hasAnyPermi('vpp:weather:archive,vpp:weather:review,vpp:weather:chat,vpp:weather:view')")
    @PostMapping("/archive-kb")
    public AjaxResult archiveKb(
        @RequestParam(required = false) String tradeDate,
        @RequestParam(required = false, defaultValue = "\u592A\u539F") String city)
    {
        return success(priceCompareService.archiveReviewToKb(tradeDate, city, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('vpp:weather:chat')")
    @RateLimiter(time = 60, count = 20)
    @PostMapping("/chat")
    public AjaxResult chat(@RequestBody Map<String, Object> body)
    {
        if (body == null)
        {
            throw new ServiceException("请求体不能为空");
        }
        String tradeDate = body.get("tradeDate") != null ? String.valueOf(body.get("tradeDate")) : null;
        String city = body.get("city") != null ? String.valueOf(body.get("city")) : "\u592A\u539F";
        String message = body.get("message") != null ? String.valueOf(body.get("message")) : "";
        if (message.trim().isEmpty() || message.length() > 4000)
        {
            throw new ServiceException("对话内容不能为空且不能超过 4000 字");
        }
        Object hist = body.get("history");
        java.util.List<?> history = hist instanceof java.util.List ? (java.util.List<?>) hist : null;
        return success(priceCompareService.chatReview(tradeDate, city, message, history));
    }
}

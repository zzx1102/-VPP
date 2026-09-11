package com.ruoyi.web.controller.vpp;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.service.IVppWeatherService;

/**
 * VPP-气象电价：山西实况地图、天气预报与近一年电价影响分析。
 * 前端：气象电价；路径：/vpp/weather
 */
@RestController
@RequestMapping("/vpp/weather")
public class VppWeatherController extends BaseController
{
    @Autowired
    private IVppWeatherService weatherService;

    @PreAuthorize("@ss.hasPermi('vpp:weather:view')")
    @GetMapping("/current")
    public AjaxResult current()
    {
        return success(weatherService.current());
    }

    @PreAuthorize("@ss.hasPermi('vpp:weather:view')")
    @GetMapping("/forecast")
    public AjaxResult forecast(
        @RequestParam(required = false, defaultValue = "\u592A\u539F") String city,
        @RequestParam(required = false, defaultValue = "7") Integer days)
    {
        return success(weatherService.forecast(city, days));
    }

    @PreAuthorize("@ss.hasPermi('vpp:weather:view')")
    @GetMapping("/history")
    public AjaxResult history(
        @RequestParam(required = false, defaultValue = "\u592A\u539F") String city,
        @RequestParam(required = false) String beginDate,
        @RequestParam(required = false) String endDate)
    {
        return success(weatherService.history(city, beginDate, endDate));
    }
}

package com.ruoyi.web.controller.vpp;

import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.system.domain.VppLoadPoint;
import com.ruoyi.system.service.IVppLoadService;

/**
 * VPP-负荷曲线：查 96 点日曲线、多日对比；可生成 SIM 模拟数据。
 * 前端：负荷分析；路径：/vpp/load
 */
@RestController
@RequestMapping("/vpp/load")
public class VppLoadController extends BaseController
{
    @Autowired
    private IVppLoadService loadService;

    @PreAuthorize("@ss.hasPermi('vpp:load:list')")
    @GetMapping("/daily")
    public AjaxResult daily(@RequestParam Long meterId,
        @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") Date tradeDate)
    {
        List<VppLoadPoint> list = loadService.selectDaily(meterId, tradeDate);
        return success(list);
    }

    @PreAuthorize("@ss.hasPermi('vpp:load:list')")
    @GetMapping("/compare")
    public AjaxResult compare(@RequestParam Long meterId,
        @RequestParam String beginDate,
        @RequestParam String endDate)
    {
        // 缺日自动生成 SIM 入库后再查
        return success(loadService.selectCompare(meterId, beginDate, endDate));
    }

    @PreAuthorize("@ss.hasPermi('vpp:load:list')")
    @Log(title = "VPP Load SIM", businessType = BusinessType.INSERT)
    @PostMapping("/generate")
    public AjaxResult generate(@RequestParam Long meterId,
        @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") Date tradeDate)
    {
        return toAjax(loadService.generateSimLoad(meterId, tradeDate));
    }
}

package com.ruoyi.web.controller.vpp;

import java.util.Date;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.system.service.IVppDemoService;

/**
 * VPP-演示数据初始化：写入示例用户/户号并生成当日 SIM 负荷。
 * 前端：单日负荷页「初始化演示数据」；路径：/vpp/demo
 */
@RestController
@RequestMapping("/vpp/demo")
public class VppDemoController extends BaseController
{
    @Autowired
    private IVppDemoService demoService;

    /**
     * Initialize Shanxi demo customers/meters and generate SIM daily load curves.
     */
    @PreAuthorize("@ss.hasPermi('vpp:load:list')")
    @Log(title = "VPP Demo Init", businessType = BusinessType.INSERT)
    @PostMapping("/init")
    public AjaxResult init(
        @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") Date tradeDate)
    {
        Map<String, Object> data = demoService.initDemo(tradeDate, getUsername());
        return success(data);
    }
}

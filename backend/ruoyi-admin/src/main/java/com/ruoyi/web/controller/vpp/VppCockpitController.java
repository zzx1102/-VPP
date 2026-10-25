package com.ruoyi.web.controller.vpp;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.domain.VppLoadPoint;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.mapper.VppControlMapper;
import com.ruoyi.system.mapper.VppLoadPointMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.mapper.VppSettlementMapper;
import com.ruoyi.system.service.IVppCustomerService;
import com.ruoyi.system.service.support.VppLoadTimeMask;

/**
 * VPP-运营驾驶舱汇总数据（KPI、负荷、调控趋势、收益等）。
 * 前端：运营驾驶舱；路径：/vpp/cockpit
 */
@RestController
@RequestMapping("/vpp/cockpit")
public class VppCockpitController extends BaseController
{
    private static final Logger log = LoggerFactory.getLogger(VppCockpitController.class);

    @Autowired
    private IVppCustomerService customerService;

    @Autowired
    private VppLoadPointMapper loadPointMapper;

    @Autowired
    private VppControlMapper controlMapper;

    @Autowired
    private VppSettlementMapper settlementMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @PreAuthorize("@ss.hasPermi('vpp:cockpit:view')")
    @GetMapping("/summary")
    public AjaxResult summary()
    {
        Map<String, Object> stats = customerService.selectDashboardStats();
        List<Map<String, Object>> resourceTypes = customerService.selectResourceTypeStats();
        List<VppLoadPoint> todayLoad = loadPointMapper.selectAggTodayLoad(new Date());
        try
        {
            VppLoadTimeMask.maskUnrealizedActual(todayLoad, new Date());
        }
        catch (Exception ignored)
        {
            // keep raw todayLoad if mask fails
            log.warn("VPP cockpit: maskUnrealizedActual failed, falling back to raw todayLoad", ignored);
        }
        List<Map<String, Object>> controlTrend = controlMapper.selectControlTrend();
        List<Map<String, Object>> revenueTrend = settlementMapper.selectRevenueTrend();
        List<Map<String, Object>> controlByType = controlMapper.selectControlByType();

        VppMeter query = new VppMeter();
        query.setStatus("0");
        List<VppMeter> meters = meterMapper.selectVppMeterList(query);

        Map<String, Object> data = new HashMap<>();
        data.put("stats", stats);
        data.put("resourceTypes", resourceTypes);
        data.put("todayLoad", todayLoad);
        data.put("controlTrend", controlTrend);
        data.put("revenueTrend", revenueTrend);
        data.put("controlByType", controlByType);
        data.put("meters", meters);
        return success(data);
    }
}

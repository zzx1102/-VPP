package com.ruoyi.web.controller.vpp;

import java.util.List;
import jakarta.servlet.http.HttpServletResponse;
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
import org.springframework.web.multipart.MultipartFile;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.service.IVppMeterService;

/**
 * VPP-户号资源：可调资源 CRUD + Excel 导入导出。
 * 前端：资源管理 / 户号资源；路径：/vpp/meter
 */
@RestController
@RequestMapping("/vpp/meter")
public class VppMeterController extends BaseController
{
    @Autowired
    private IVppMeterService meterService;

    @PreAuthorize("@ss.hasPermi('vpp:meter:list')")
    @GetMapping("/list")
    public TableDataInfo list(VppMeter meter)
    {
        startPage();
        List<VppMeter> list = meterService.selectVppMeterList(meter);
        return getDataTable(list);
    }

    /** 下拉选项（轻量，避免与 /{id} 冲突） */
    @PreAuthorize("@ss.hasPermi('vpp:meter:list')")
    @GetMapping("/options")
    public AjaxResult options(VppMeter meter)
    {
        meter.setStatus("0");
        return success(meterService.selectVppMeterList(meter));
    }

    @PreAuthorize("@ss.hasPermi('vpp:meter:query')")
    @GetMapping("/{meterId:\\d+}")
    public AjaxResult getInfo(@PathVariable Long meterId)
    {
        return success(meterService.selectVppMeterById(meterId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:meter:add')")
    @Log(title = "户号资源", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody VppMeter meter)
    {
        meter.setCreateBy(getUsername());
        return toAjax(meterService.insertVppMeter(meter));
    }

    @PreAuthorize("@ss.hasPermi('vpp:meter:edit')")
    @Log(title = "户号资源", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody VppMeter meter)
    {
        meter.setUpdateBy(getUsername());
        return toAjax(meterService.updateVppMeter(meter));
    }

    @PreAuthorize("@ss.hasPermi('vpp:meter:remove')")
    @Log(title = "户号资源", businessType = BusinessType.DELETE)
    @DeleteMapping("/{meterIds}")
    public AjaxResult remove(@PathVariable Long[] meterIds)
    {
        return toAjax(meterService.deleteVppMeterByIds(meterIds));
    }

    @PreAuthorize("@ss.hasPermi('vpp:meter:list')")
    @Log(title = "户号资源", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, VppMeter meter)
    {
        List<VppMeter> list = meterService.selectVppMeterList(meter);
        ExcelUtil<VppMeter> util = new ExcelUtil<VppMeter>(VppMeter.class);
        util.exportExcel(response, list, "户号资源");
    }

    @Log(title = "户号资源", businessType = BusinessType.IMPORT)
    @PreAuthorize("@ss.hasPermi('vpp:meter:add')")
    @PostMapping("/importData")
    public AjaxResult importData(MultipartFile file, boolean updateSupport) throws Exception
    {
        ExcelUtil<VppMeter> util = new ExcelUtil<VppMeter>(VppMeter.class);
        List<VppMeter> list = util.importExcel(file.getInputStream());
        String message = meterService.importMeter(list, updateSupport, getUsername());
        return success(message);
    }

    @PreAuthorize("@ss.hasPermi('vpp:meter:import')")
    @PostMapping("/importTemplate")
    public void importTemplate(HttpServletResponse response)
    {
        ExcelUtil<VppMeter> util = new ExcelUtil<VppMeter>(VppMeter.class);
        util.importTemplateExcel(response, "户号资源");
    }
}

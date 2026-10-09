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
import com.ruoyi.system.domain.VppDevice;
import com.ruoyi.system.service.IVppDeviceService;

/**
 * VPP device ledger: meter 1:N device CRUD + Excel import/export.
 * Frontend: resource / device; API: /vpp/device
 */
@RestController
@RequestMapping("/vpp/device")
public class VppDeviceController extends BaseController
{
    @Autowired
    private IVppDeviceService deviceService;

    @PreAuthorize("@ss.hasPermi('vpp:device:list')")
    @GetMapping("/list")
    public TableDataInfo list(VppDevice device)
    {
        startPage();
        List<VppDevice> list = deviceService.selectVppDeviceList(device);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('vpp:device:query')")
    @GetMapping("/{deviceId:\\d+}")
    public AjaxResult getInfo(@PathVariable Long deviceId)
    {
        return success(deviceService.selectVppDeviceById(deviceId));
    }

    /** List active devices by meter */
    @PreAuthorize("@ss.hasPermi('vpp:device:query')")
    @GetMapping("/byMeter/{meterId:\\d+}")
    public AjaxResult byMeter(@PathVariable Long meterId)
    {
        return success(deviceService.selectByMeterId(meterId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:device:add')")
    @Log(title = "VPP Device", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody VppDevice device)
    {
        device.setCreateBy(getUsername());
        return toAjax(deviceService.insertVppDevice(device));
    }

    @PreAuthorize("@ss.hasPermi('vpp:device:edit')")
    @Log(title = "VPP Device", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody VppDevice device)
    {
        device.setUpdateBy(getUsername());
        return toAjax(deviceService.updateVppDevice(device));
    }

    @PreAuthorize("@ss.hasPermi('vpp:device:remove')")
    @Log(title = "VPP Device", businessType = BusinessType.DELETE)
    @DeleteMapping("/{deviceIds}")
    public AjaxResult remove(@PathVariable Long[] deviceIds)
    {
        return toAjax(deviceService.deleteVppDeviceByIds(deviceIds));
    }

    @PreAuthorize("@ss.hasPermi('vpp:device:list')")
    @Log(title = "VPP Device", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, VppDevice device)
    {
        List<VppDevice> list = deviceService.selectVppDeviceList(device);
        ExcelUtil<VppDevice> util = new ExcelUtil<VppDevice>(VppDevice.class);
        util.exportExcel(response, list, "device");
    }

    @Log(title = "VPP Device", businessType = BusinessType.IMPORT)
    @PreAuthorize("@ss.hasPermi('vpp:device:add')")
    @PostMapping("/importData")
    public AjaxResult importData(MultipartFile file, boolean updateSupport) throws Exception
    {
        ExcelUtil<VppDevice> util = new ExcelUtil<VppDevice>(VppDevice.class);
        List<VppDevice> list = util.importExcel(file.getInputStream());
        String message = deviceService.importDevice(list, updateSupport, getUsername());
        return success(message);
    }

    @PreAuthorize("@ss.hasPermi('vpp:device:import')")
    @PostMapping("/importTemplate")
    public void importTemplate(HttpServletResponse response)
    {
        ExcelUtil<VppDevice> util = new ExcelUtil<VppDevice>(VppDevice.class);
        util.importTemplateExcel(response, "device");
    }

    /** Seed first device from meter summary fields when empty */
    @PreAuthorize("@ss.hasPermi('vpp:device:add')")
    @Log(title = "VPP Device Seed", businessType = BusinessType.INSERT)
    @PostMapping("/seed/{meterId}")
    public AjaxResult seed(@PathVariable Long meterId)
    {
        int n = deviceService.seedFromMeter(meterId, getUsername());
        return n > 0 ? success("seeded 1 device from meter") : success("meter already has devices");
    }
}

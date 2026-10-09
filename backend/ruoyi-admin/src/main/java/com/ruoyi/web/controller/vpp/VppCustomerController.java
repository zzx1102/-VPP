package com.ruoyi.web.controller.vpp;

import java.util.List;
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
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.system.domain.VppCustomer;
import com.ruoyi.system.service.IVppCustomerService;

/**
 * VPP-聚合用户：用户档案 CRUD（虚拟电厂参与方）。
 * 前端：资源管理 / 聚合用户；路径：/vpp/customer
 */
@RestController
@RequestMapping("/vpp/customer")
public class VppCustomerController extends BaseController
{
    @Autowired
    private IVppCustomerService customerService;

    @PreAuthorize("@ss.hasPermi('vpp:customer:list')")
    @GetMapping("/list")
    public TableDataInfo list(VppCustomer customer)
    {
        startPage();
        List<VppCustomer> list = customerService.selectVppCustomerList(customer);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('vpp:customer:query')")
    @GetMapping(value = "/{customerId}")
    public AjaxResult getInfo(@PathVariable Long customerId)
    {
        return success(customerService.selectVppCustomerById(customerId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:customer:add')")
    @Log(title = "VPP Customer", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Validated @RequestBody VppCustomer customer)
    {
        customer.setCreateBy(getUsername());
        return toAjax(customerService.insertVppCustomer(customer));
    }

    @PreAuthorize("@ss.hasPermi('vpp:customer:edit')")
    @Log(title = "VPP Customer", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Validated @RequestBody VppCustomer customer)
    {
        customer.setUpdateBy(getUsername());
        return toAjax(customerService.updateVppCustomer(customer));
    }

    @PreAuthorize("@ss.hasPermi('vpp:customer:remove')")
    @Log(title = "VPP Customer", businessType = BusinessType.DELETE)
    @DeleteMapping("/{customerIds}")
    public AjaxResult remove(@PathVariable Long[] customerIds)
    {
        return toAjax(customerService.deleteVppCustomerByIds(customerIds));
    }

    @PreAuthorize("@ss.hasPermi('vpp:customer:list')")
    @GetMapping("/options")
    public AjaxResult options()
    {
        VppCustomer query = new VppCustomer();
        query.setStatus("0");
        return success(customerService.selectVppCustomerList(query));
    }
}

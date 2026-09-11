package com.ruoyi.web.controller.vpp;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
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
import com.ruoyi.system.domain.VppFlexDeclaration;
import com.ruoyi.system.service.IVppFlexService;

/**
 * VPP-可调能力申报：草稿/提交 96 点上下调能力。
 * 前端：可调能力；路径：/vpp/flex
 */
@RestController
@RequestMapping("/vpp/flex")
public class VppFlexController extends BaseController
{
    @Autowired
    private IVppFlexService flexService;

    @PreAuthorize("@ss.hasPermi('vpp:flex:list')")
    @GetMapping("/list")
    public TableDataInfo list(VppFlexDeclaration query)
    {
        startPage();
        List<VppFlexDeclaration> list = flexService.selectList(query);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('vpp:flex:list')")
    @GetMapping("/{declarationId:\\d+}")
    public AjaxResult getInfo(@PathVariable Long declarationId)
    {
        return success(flexService.selectById(declarationId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:flex:list')")
    @Log(title = "VPP Flex", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody VppFlexDeclaration decl)
    {
        decl.setCreateBy(getUsername());
        return toAjax(flexService.saveDraft(decl));
    }

    @PreAuthorize("@ss.hasPermi('vpp:flex:list')")
    @Log(title = "VPP Flex Submit", businessType = BusinessType.UPDATE)
    @PutMapping("/submit/{declarationId}")
    public AjaxResult submit(@PathVariable Long declarationId)
    {
        return toAjax(flexService.submit(declarationId, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('vpp:flex:list')")
    @Log(title = "VPP Flex", businessType = BusinessType.DELETE)
    @DeleteMapping("/{declarationId}")
    public AjaxResult remove(@PathVariable Long declarationId)
    {
        return toAjax(flexService.remove(declarationId));
    }
}

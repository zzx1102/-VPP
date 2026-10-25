package com.ruoyi.web.controller.vpp;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.system.domain.VppFlexDeclaration;
import com.ruoyi.system.domain.VppFlexItem;
import com.ruoyi.system.service.IVppFlexService;

/**
 * VPP-可调能力申报：按 15 分钟点申报最大功率 / 最小功率。
 * 前端：可调能力；路径：/vpp/flex
 */
@RestController
@RequestMapping("/vpp/flex")
public class VppFlexController extends BaseController
{
    /** 一天 96 个 15 分钟时段 */
    private static final int POINT_COUNT = 96;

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

    /**
     * 单日曲线叠加用：仅返回该户号该交易日「已提交」的 96 点最大/最小功率；草稿/已撤回返回空。
     */
    @PreAuthorize("@ss.hasPermi('vpp:flex:list')")
    @GetMapping("/submittedCurve")
    public AjaxResult submittedCurve(@RequestParam Long meterId,
        @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") Date tradeDate)
    {
        return success(flexService.selectSubmittedItems(meterId, tradeDate));
    }

    @PreAuthorize("@ss.hasPermi('vpp:flex:query')")
    @GetMapping("/{declarationId:\\d+}")
    public AjaxResult getInfo(@PathVariable Long declarationId)
    {
        return success(flexService.selectById(declarationId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:flex:add')")
    @Log(title = "VPP Flex", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody VppFlexDeclaration decl)
    {
        if (decl == null)
        {
            throw new ServiceException("申报内容不能为空");
        }
        decl.setCreateBy(getUsername());
        return toAjax(flexService.saveDraft(decl));
    }

    @PreAuthorize("@ss.hasPermi('vpp:flex:submit')")
    @Log(title = "VPP Flex Submit", businessType = BusinessType.UPDATE)
    @PutMapping("/submit/{declarationId}")
    public AjaxResult submit(@PathVariable Long declarationId)
    {
        return toAjax(flexService.submit(declarationId, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('vpp:flex:submit')")
    @Log(title = "VPP Flex Withdraw", businessType = BusinessType.UPDATE)
    @PutMapping("/withdraw/{declarationId}")
    public AjaxResult withdraw(@PathVariable Long declarationId)
    {
        return toAjax(flexService.withdraw(declarationId, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('vpp:flex:remove')")
    @Log(title = "VPP Flex", businessType = BusinessType.DELETE)
    @DeleteMapping("/{declarationId:\\d+}")
    public AjaxResult remove(@PathVariable Long declarationId)
    {
        return toAjax(flexService.remove(declarationId));
    }

    /**
     * 解析导入的 96 点曲线：只校验与归一化，不落库。
     */
    @PreAuthorize("@ss.hasPermi('vpp:flex:import')")
    @PostMapping("/parsePoints")
    public AjaxResult parsePoints(MultipartFile file) throws Exception
    {
        if (file == null || file.isEmpty())
        {
            return error("请选择要导入的 Excel 文件");
        }

        List<VppFlexItem> parsed;
        try
        {
            ExcelUtil<VppFlexItem> util = new ExcelUtil<>(VppFlexItem.class);
            parsed = util.importExcel(file.getInputStream());
        }
        catch (Exception e)
        {
            throw new ServiceException("Excel 解析失败，请使用页面提供的模板：" + e.getMessage());
        }

        List<VppFlexItem> items = new ArrayList<>(POINT_COUNT);
        if (parsed != null)
        {
            for (VppFlexItem row : parsed)
            {
                if (row != null)
                {
                    items.add(row);
                }
            }
        }
        if (items.size() != POINT_COUNT)
        {
            return error("模板需包含 " + POINT_COUNT + " 行数据，当前解析到 " + items.size()
                    + " 行。请核对表头是否为「点号 / 最大功率MW / 最小功率MW」");
        }

        boolean anyIndexed = items.stream().anyMatch(i -> i.getPointIndex() != null);
        boolean allIndexed = items.stream().allMatch(i -> i.getPointIndex() != null);
        if (anyIndexed && !allIndexed)
        {
            return error("「点号」列存在空缺，请补全后再导入；或整列清空，由行序自动编号");
        }

        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < items.size(); i++)
        {
            VppFlexItem item = items.get(i);
            int excelRow = i + 2;
            if (allIndexed)
            {
                int idx = item.getPointIndex();
                if (idx < 0 || idx >= POINT_COUNT)
                {
                    return error("第 " + excelRow + " 行点号 " + idx + " 超出 0-" + (POINT_COUNT - 1) + " 范围");
                }
                if (!seen.add(idx))
                {
                    return error("第 " + excelRow + " 行点号 " + idx + " 重复");
                }
            }
            else
            {
                item.setPointIndex(i);
            }
            if (isNegative(item.getMaxMw()) || isNegative(item.getMinMw()))
            {
                return error("第 " + excelRow + " 行最大/最小功率 MW 为负数");
            }
        }

        int blankCount = 0;
        for (VppFlexItem item : items)
        {
            if (item.getMaxMw() == null)
            {
                item.setMaxMw(BigDecimal.ZERO);
                blankCount++;
            }
            if (item.getMinMw() == null)
            {
                item.setMinMw(BigDecimal.ZERO);
                blankCount++;
            }
            if (item.getMinMw().compareTo(item.getMaxMw()) > 0)
            {
                return error("第 " + (item.getPointIndex() + 2) + " 行最小功率不能大于最大功率");
            }
        }
        items.sort(Comparator.comparing(VppFlexItem::getPointIndex));

        AjaxResult ajax = success(items);
        ajax.put("blankCount", blankCount);
        return ajax;
    }

    private static boolean isNegative(BigDecimal value)
    {
        return value != null && value.signum() < 0;
    }

    /**
     * 导入模板：预填 96 行点号，最大/最小功率留空待填。
     */
    @PreAuthorize("@ss.hasPermi('vpp:flex:import')")
    @PostMapping("/importTemplate")
    public void importTemplate(HttpServletResponse response)
    {
        List<VppFlexItem> rows = new ArrayList<>(POINT_COUNT);
        for (int i = 0; i < POINT_COUNT; i++)
        {
            VppFlexItem item = new VppFlexItem();
            item.setPointIndex(i);
            rows.add(item);
        }
        ExcelUtil<VppFlexItem> util = new ExcelUtil<>(VppFlexItem.class);
        util.exportExcel(response, rows, "可调能力申报");
    }
}

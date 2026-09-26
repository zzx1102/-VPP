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
 * VPP-可调能力申报：草稿/提交 96 点上下调能力。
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
     * 单日曲线叠加用：仅返回该户号该交易日「已提交」的 96 点上下调；草稿/已撤回返回空。
     */
    @PreAuthorize("@ss.hasPermi('vpp:flex:list')")
    @GetMapping("/submittedCurve")
    public AjaxResult submittedCurve(@RequestParam Long meterId,
        @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") Date tradeDate)
    {
        return success(flexService.selectSubmittedItems(meterId, tradeDate));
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
    @Log(title = "VPP Flex Withdraw", businessType = BusinessType.UPDATE)
    @PutMapping("/withdraw/{declarationId}")
    public AjaxResult withdraw(@PathVariable Long declarationId)
    {
        return toAjax(flexService.withdraw(declarationId, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('vpp:flex:list')")
    @Log(title = "VPP Flex", businessType = BusinessType.DELETE)
    @DeleteMapping("/{declarationId:\\d+}")
    public AjaxResult remove(@PathVariable Long declarationId)
    {
        return toAjax(flexService.remove(declarationId));
    }

    /**
     * 解析导入的 96 点曲线：只校验与归一化，不落库。
     * 页面要用户看过图再点「保存草稿」，直接落库等于顺手创建/覆盖了申报单。
     */
    @PreAuthorize("@ss.hasPermi('vpp:flex:list')")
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
            // ExcelUtil 抛的是 UtilException，GlobalExceptionHandler 不处理它，包成 ServiceException 才有可读提示
            throw new ServiceException("Excel 解析失败，请使用页面提供的模板：" + e.getMessage());
        }

        // 表头与模板对不上时 ExcelUtil 会往列表里塞 null 元素，不剔除后面取值会 NPE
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
        // ExcelUtil 不检查行数，多一行少一行都静默通过
        if (items.size() != POINT_COUNT)
        {
            return error("模板需包含 " + POINT_COUNT + " 行数据，当前解析到 " + items.size()
                    + " 行。请核对表头是否为「点号 / 上调MW / 下调MW」");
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
            int excelRow = i + 2; // 第 1 行是表头，报行号方便用户回表里定位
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
            if (isNegative(item.getUpMw()) || isNegative(item.getDownMw()))
            {
                return error("第 " + excelRow + " 行上下调 MW 为负数");
            }
        }

        // 数值列解析失败会被 ExcelUtil 静默置为 null，事后无法与空单元格区分，统一按 0 处理并回报条数
        int blankCount = 0;
        for (VppFlexItem item : items)
        {
            if (item.getUpMw() == null)
            {
                item.setUpMw(BigDecimal.ZERO);
                blankCount++;
            }
            if (item.getDownMw() == null)
            {
                item.setDownMw(BigDecimal.ZERO);
                blankCount++;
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
     * 导入模板：预填 96 行点号，MW 两列留空待填。
     * ExcelUtil.importTemplateExcel 只能写表头，所以这里走 exportExcel 输出预填行。
     */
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

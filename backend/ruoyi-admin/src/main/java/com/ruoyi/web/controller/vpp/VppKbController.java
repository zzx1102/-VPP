package com.ruoyi.web.controller.vpp;

import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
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
import com.ruoyi.common.annotation.RateLimiter;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.system.domain.VppKbArticle;
import com.ruoyi.system.service.IVppKbService;

/**
 * VPP-调控知识库、服务助手问答、规则建议接口。
 * 前端：智能调控 / 调控与电价知识库、服务助手、调控规则建议；路径：/vpp/kb
 */
@Validated
@RestController
@RequestMapping("/vpp/kb")
public class VppKbController extends BaseController
{
    @Autowired
    private IVppKbService kbService;

    @PreAuthorize("@ss.hasPermi('vpp:kb:list')")
    @GetMapping("/list")
    public TableDataInfo list(VppKbArticle query)
    {
        startPage();
        List<VppKbArticle> list = kbService.selectList(query);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('vpp:kb:query')")
    @GetMapping("/{articleId}")
    public AjaxResult getInfo(@PathVariable Long articleId)
    {
        return success(kbService.selectById(articleId));
    }

    @PreAuthorize("@ss.hasPermi('vpp:kb:add')")
    @Log(title = "调控与电价知识库", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Valid @RequestBody VppKbArticle article)
    {
        article.setCreateBy(getUsername());
        return toAjax(kbService.insert(article));
    }

    @PreAuthorize("@ss.hasPermi('vpp:kb:edit')")
    @Log(title = "调控与电价知识库", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Valid @RequestBody VppKbArticle article)
    {
        article.setUpdateBy(getUsername());
        return toAjax(kbService.update(article));
    }

    @PreAuthorize("@ss.hasPermi('vpp:kb:remove')")
    @Log(title = "调控与电价知识库", businessType = BusinessType.DELETE)
    @DeleteMapping("/{articleId}")
    public AjaxResult remove(@PathVariable Long articleId)
    {
        return toAjax(kbService.deleteById(articleId));
    }

    /** 规则建议：根据电网需求与知识库模板生成设备侧参数建议（非大模型） */
    @PreAuthorize("@ss.hasPermi('vpp:kb:advice')")
    @GetMapping("/advise/{demandId}")
    public AjaxResult advise(@PathVariable Long demandId)
    {
        Map<String, Object> data = kbService.adviseByDemand(demandId);
        return success(data);
    }

    /** 服务助手：DeepSeek 按问题回答，可沉淀到调控知识库 */
    @PreAuthorize("@ss.hasPermi('vpp:kb:advice')")
    @Log(title = "服务助手问答", businessType = BusinessType.OTHER)
    @RateLimiter(time = 60, count = 20)
    @PostMapping("/chat")
    public AjaxResult chat(@RequestBody Map<String, String> body)
    {
        String message = body == null ? null : body.get("message");
        validateMessage(message);
        return success(kbService.chat(message, getUsername()));
    }

    /** DeepSeek：根据场景描述起草调控方案草稿（不落库） */
    @PreAuthorize("@ss.hasPermi('vpp:kb:advice')")
    @Log(title = "AI起草调控方案", businessType = BusinessType.OTHER)
    @RateLimiter(time = 60, count = 10)
    @PostMapping("/scheme/draft")
    public AjaxResult draftScheme(@RequestBody Map<String, String> body)
    {
        String message = body == null ? null : body.get("message");
        validateMessage(message);
        return success(kbService.draftScheme(message));
    }

    /** 确认将 AI 草稿写入调控方案库 */
    @PreAuthorize("@ss.hasPermi('vpp:kb:advice')")
    @Log(title = "AI方案入库", businessType = BusinessType.INSERT)
    @PostMapping("/scheme/confirm")
    public AjaxResult confirmScheme(@RequestBody Map<String, Object> draft)
    {
        return success(kbService.confirmScheme(draft, getUsername()));
    }

    private void validateMessage(String message)
    {
        if (message == null || message.trim().isEmpty())
        {
            throw new ServiceException("请输入内容");
        }
        if (message.length() > 4000)
        {
            throw new ServiceException("输入内容不能超过 4000 字");
        }
    }
}

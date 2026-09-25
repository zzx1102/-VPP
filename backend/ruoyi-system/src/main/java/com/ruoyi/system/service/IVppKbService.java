package com.ruoyi.system.service;

import java.util.List;
import java.util.Map;
import com.ruoyi.system.domain.VppKbArticle;

public interface IVppKbService
{
    List<VppKbArticle> selectList(VppKbArticle query);

    VppKbArticle selectById(Long articleId);

    int insert(VppKbArticle article);

    int update(VppKbArticle article);

    int deleteById(Long articleId);

    /** 规则建议：按电网需求 + 知识库模板生成参数建议（KB-Rule）。 */
    Map<String, Object> adviseByDemand(Long demandId);

    /** 服务助手：按问题调用 DeepSeek 回答，并可沉淀到调控知识库。 */
    Map<String, Object> chat(String message, String username);

    /** DeepSeek：根据用户描述起草调控方案（不落库）。 */
    Map<String, Object> draftScheme(String message);

    /** 确认将草稿写入调控方案库。 */
    Map<String, Object> confirmScheme(Map<String, Object> draft, String username);
}

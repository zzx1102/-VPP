package com.ruoyi.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.system.domain.VppKbArticle;

public interface VppKbMapper
{
    List<VppKbArticle> selectList(VppKbArticle query);

    VppKbArticle selectById(Long articleId);

    List<VppKbArticle> selectForAdvice(@Param("resourceType") String resourceType,
        @Param("scenario") String scenario);

    int insert(VppKbArticle article);

    VppKbArticle selectByParamHint(@Param("resourceType") String resourceType,
        @Param("actionCode") String actionCode, @Param("paramHint") String paramHint);

    int update(VppKbArticle article);

    int deleteById(Long articleId);
}

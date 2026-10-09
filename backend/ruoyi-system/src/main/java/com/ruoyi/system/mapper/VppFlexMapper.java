package com.ruoyi.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.system.domain.VppFlexDeclaration;
import com.ruoyi.system.domain.VppFlexItem;

public interface VppFlexMapper
{
    List<VppFlexDeclaration> selectList(VppFlexDeclaration query);

    VppFlexDeclaration selectById(Long declarationId);

    VppFlexDeclaration selectByMeterDate(@Param("meterId") Long meterId, @Param("tradeDate") String tradeDate);

    /** 已提交申报的 96 点明细（无提交则空） */
    List<VppFlexItem> selectSubmittedItemsByMeterDate(@Param("meterId") Long meterId, @Param("tradeDate") String tradeDate);

    List<VppFlexItem> selectItems(Long declarationId);

    int insertDeclaration(VppFlexDeclaration decl);

    int updateDeclaration(VppFlexDeclaration decl);

    int deleteItems(Long declarationId);

    int batchInsertItems(@Param("list") List<VppFlexItem> list);

    int deleteDeclaration(Long declarationId);

    int deleteByMeterId(Long meterId);

    int deleteDeclarationsByMeterId(Long meterId);
}

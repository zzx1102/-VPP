package com.ruoyi.system.service;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Map;
import com.ruoyi.system.domain.VppFlexDeclaration;

public interface IVppFlexService
{
    List<VppFlexDeclaration> selectList(VppFlexDeclaration query);

    VppFlexDeclaration selectById(Long declarationId);

    int saveDraft(VppFlexDeclaration decl);

    int submit(Long declarationId, String username);

    int remove(Long declarationId);

    /**
     * 已提交申报各点下调能力；无提交返回空 Map。
     */
    Map<Integer, BigDecimal> selectSubmittedDownByPoint(Long meterId, Date tradeDate);

    /**
     * 调控窗口内已提交下调能力均值；无提交返回 null（调用方回退户号 max_down）。
     */
    BigDecimal selectSubmittedWindowDownAvg(Long meterId, Date tradeDate, int startPoint, int endPoint);
}

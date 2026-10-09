package com.ruoyi.system.service;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Map;
import com.ruoyi.system.domain.VppFlexDeclaration;
import com.ruoyi.system.domain.VppFlexItem;

public interface IVppFlexService
{
    List<VppFlexDeclaration> selectList(VppFlexDeclaration query);

    VppFlexDeclaration selectById(Long declarationId);

    int saveDraft(VppFlexDeclaration decl);

    int submit(Long declarationId, String username);

    /**
     * 已提交申报撤回为草稿：仅交易日 D-1 及更早（今天 &lt; 交易日）允许。
     */
    int withdraw(Long declarationId, String username);

    int remove(Long declarationId);

    /**
     * 已提交申报 96 点最大/最小功率明细；无提交或已撤回返回空列表。
     */
    List<VppFlexItem> selectSubmittedItems(Long meterId, Date tradeDate);

    /**
     * 已提交申报各点可下调空间（最大功率 − 最小功率）；无提交返回空 Map。
     */
    Map<Integer, BigDecimal> selectSubmittedDownByPoint(Long meterId, Date tradeDate);

    /**
     * 调控窗口内已提交可调空间均值；无提交返回 null（调用方回退户号 max_down）。
     */
    BigDecimal selectSubmittedWindowDownAvg(Long meterId, Date tradeDate, int startPoint, int endPoint);
}

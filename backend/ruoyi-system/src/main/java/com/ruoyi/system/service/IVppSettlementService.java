package com.ruoyi.system.service;

import java.util.List;
import com.ruoyi.system.domain.VppSettlementItem;

public interface IVppSettlementService
{
    List<VppSettlementItem> selectList(VppSettlementItem query);

    int generateByPlan(Long planId);
}

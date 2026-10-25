package com.ruoyi.system.service;

import java.util.List;
import java.util.Map;
import com.ruoyi.system.domain.VppControlScheme;
import com.ruoyi.system.domain.VppGovDemand;

public interface IVppSchemeService
{
    List<VppControlScheme> selectSchemeList(VppControlScheme query);

    VppControlScheme selectSchemeById(Long schemeId);

    int insertScheme(VppControlScheme scheme);

    int updateScheme(VppControlScheme scheme);

    int deleteSchemeById(Long schemeId);

    List<VppGovDemand> selectDemandList(VppGovDemand query);

    VppGovDemand selectDemandById(Long demandId);

    int insertDemand(VppGovDemand demand);

    int updateDemand(VppGovDemand demand);

    int deleteDemandById(Long demandId);

    /** Allocate meters by scheme and create draft control plans */
    int planDemand(Long demandId, String username);

    /** Dispatch all DRAFT plans linked to this demand */
    int dispatchDemand(Long demandId, String username);

    /** One-click demo: allocate -> dispatch -> summarize KPI for the demand */
    Map<String, Object> executeDemand(Long demandId, String username);

    /** Allocation breakdown per meter, explaining weights and capacity source */
    Map<String, Object> allocationDetail(Long demandId);
}

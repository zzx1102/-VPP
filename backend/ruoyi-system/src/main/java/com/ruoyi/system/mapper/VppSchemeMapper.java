package com.ruoyi.system.mapper;

import java.util.List;
import com.ruoyi.system.domain.VppControlScheme;
import com.ruoyi.system.domain.VppGovDemand;

public interface VppSchemeMapper
{
    List<VppControlScheme> selectSchemeList(VppControlScheme query);
    VppControlScheme selectSchemeById(Long schemeId);
    int insertScheme(VppControlScheme scheme);
    int updateScheme(VppControlScheme scheme);
    int deleteSchemeById(Long schemeId);

    int countDemandBySchemeId(Long schemeId);

    List<VppGovDemand> selectDemandList(VppGovDemand query);
    VppGovDemand selectDemandById(Long demandId);
    VppGovDemand selectDemandByIdForUpdate(Long demandId);
    int insertDemand(VppGovDemand demand);
    int updateDemand(VppGovDemand demand);
    int deleteDemandById(Long demandId);
}

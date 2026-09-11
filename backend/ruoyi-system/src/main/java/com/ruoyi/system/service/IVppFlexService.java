package com.ruoyi.system.service;

import java.util.List;
import com.ruoyi.system.domain.VppFlexDeclaration;

public interface IVppFlexService
{
    List<VppFlexDeclaration> selectList(VppFlexDeclaration query);

    VppFlexDeclaration selectById(Long declarationId);

    int saveDraft(VppFlexDeclaration decl);

    int submit(Long declarationId, String username);

    int remove(Long declarationId);
}

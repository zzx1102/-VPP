package com.ruoyi.system.service;

import java.util.List;
import java.util.Map;
import com.ruoyi.system.domain.VppCustomer;

public interface IVppCustomerService
{
    VppCustomer selectVppCustomerById(Long customerId);

    List<VppCustomer> selectVppCustomerList(VppCustomer customer);

    int insertVppCustomer(VppCustomer customer);

    int updateVppCustomer(VppCustomer customer);

    int deleteVppCustomerByIds(Long[] customerIds);

    boolean checkCustomerCodeUnique(VppCustomer customer);

    boolean checkContactPhoneUnique(VppCustomer customer);

    Map<String, Object> selectDashboardStats();

    List<Map<String, Object>> selectResourceTypeStats();
}

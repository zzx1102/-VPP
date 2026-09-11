package com.ruoyi.system.mapper;

import java.util.List;
import java.util.Map;
import com.ruoyi.system.domain.VppCustomer;

public interface VppCustomerMapper
{
    VppCustomer selectVppCustomerById(Long customerId);

    List<VppCustomer> selectVppCustomerList(VppCustomer customer);

    int insertVppCustomer(VppCustomer customer);

    int updateVppCustomer(VppCustomer customer);

    int deleteVppCustomerById(Long customerId);

    int deleteVppCustomerByIds(Long[] customerIds);

    VppCustomer checkCustomerCodeUnique(String customerCode);

    VppCustomer checkContactPhoneUnique(String contactPhone);

    Map<String, Object> selectDashboardStats();

    List<Map<String, Object>> selectResourceTypeStats();
}

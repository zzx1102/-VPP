package com.ruoyi.system.service.impl;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppCustomer;
import com.ruoyi.system.mapper.VppCustomerMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.service.IVppCustomerService;

/**
 * VPP-聚合用户业务：校验编码/手机唯一；有户号时禁止删除。
 */
@Service
public class VppCustomerServiceImpl implements IVppCustomerService
{
    @Autowired
    private VppCustomerMapper customerMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Override
    public VppCustomer selectVppCustomerById(Long customerId)
    {
        return customerMapper.selectVppCustomerById(customerId);
    }

    @Override
    public List<VppCustomer> selectVppCustomerList(VppCustomer customer)
    {
        return customerMapper.selectVppCustomerList(customer);
    }

    @Override
    public int insertVppCustomer(VppCustomer customer)
    {
        if (!checkCustomerCodeUnique(customer))
        {
            throw new ServiceException("用户编码已存在");
        }
        if (StringUtils.isNotEmpty(customer.getContactPhone()) && !checkContactPhoneUnique(customer))
        {
            throw new ServiceException("联系电话已存在");
        }
        if (StringUtils.isEmpty(customer.getStatus()))
        {
            customer.setStatus("0");
        }
        // empty phone -> null to avoid unique '' conflict
        if (StringUtils.isEmpty(customer.getContactPhone()))
        {
            customer.setContactPhone(null);
        }
        return customerMapper.insertVppCustomer(customer);
    }

    @Override
    public int updateVppCustomer(VppCustomer customer)
    {
        if (!checkCustomerCodeUnique(customer))
        {
            throw new ServiceException("用户编码已存在");
        }
        if (StringUtils.isNotEmpty(customer.getContactPhone()) && !checkContactPhoneUnique(customer))
        {
            throw new ServiceException("联系电话已存在");
        }
        if (StringUtils.isEmpty(customer.getContactPhone()))
        {
            customer.setContactPhone(null);
        }
        return customerMapper.updateVppCustomer(customer);
    }

    @Override
    public int deleteVppCustomerByIds(Long[] customerIds)
    {
        for (Long id : customerIds)
        {
            if (meterMapper.countByCustomerId(id) > 0)
            {
                throw new ServiceException("该用户下仍有户号，无法删除");
            }
        }
        return customerMapper.deleteVppCustomerByIds(customerIds);
    }

    @Override
    public boolean checkCustomerCodeUnique(VppCustomer customer)
    {
        Long id = customer.getCustomerId() == null ? -1L : customer.getCustomerId();
        VppCustomer info = customerMapper.checkCustomerCodeUnique(customer.getCustomerCode());
        return info == null || info.getCustomerId().longValue() == id.longValue();
    }

    @Override
    public boolean checkContactPhoneUnique(VppCustomer customer)
    {
        Long id = customer.getCustomerId() == null ? -1L : customer.getCustomerId();
        VppCustomer info = customerMapper.checkContactPhoneUnique(customer.getContactPhone());
        return info == null || info.getCustomerId().longValue() == id.longValue();
    }

    @Override
    public Map<String, Object> selectDashboardStats()
    {
        return customerMapper.selectDashboardStats();
    }

    @Override
    public List<Map<String, Object>> selectResourceTypeStats()
    {
        return customerMapper.selectResourceTypeStats();
    }
}

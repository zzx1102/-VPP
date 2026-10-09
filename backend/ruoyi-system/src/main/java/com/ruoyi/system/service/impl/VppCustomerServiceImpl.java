package com.ruoyi.system.service.impl;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppCustomer;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.mapper.VppCustomerMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.service.IVppCustomerService;
import com.ruoyi.system.service.IVppMeterService;

/**
 * VPP-聚合用户业务：校验编码/手机唯一；删除时级联清理所属户号及历史数据。
 */
@Service
public class VppCustomerServiceImpl implements IVppCustomerService
{
    @Autowired
    private VppCustomerMapper customerMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Autowired
    private IVppMeterService meterService;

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
    @Transactional(rollbackFor = Exception.class)
    public int deleteVppCustomerByIds(Long[] customerIds)
    {
        if (customerIds == null || customerIds.length == 0)
        {
            return 0;
        }
        for (Long customerId : customerIds)
        {
            if (customerId == null)
            {
                continue;
            }
            VppMeter query = new VppMeter();
            query.setCustomerId(customerId);
            List<VppMeter> meters = meterMapper.selectVppMeterList(query);
            if (meters == null || meters.isEmpty())
            {
                continue;
            }
            Long[] meterIds = meters.stream()
                .map(VppMeter::getMeterId)
                .filter(id -> id != null)
                .toArray(Long[]::new);
            if (meterIds.length > 0)
            {
                meterService.deleteVppMeterByIds(meterIds);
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

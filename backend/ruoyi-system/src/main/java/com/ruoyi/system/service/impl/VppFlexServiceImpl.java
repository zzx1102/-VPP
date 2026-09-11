package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppFlexDeclaration;
import com.ruoyi.system.domain.VppFlexItem;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.mapper.VppFlexMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.service.IVppFlexService;

/**
 * VPP-可调申报业务：同户号同日草稿覆盖；已提交不可删；无明细时按户号能力生成默认 96 点。
 */
@Service
public class VppFlexServiceImpl implements IVppFlexService
{
    @Autowired
    private VppFlexMapper flexMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Override
    public List<VppFlexDeclaration> selectList(VppFlexDeclaration query)
    {
        return flexMapper.selectList(query);
    }

    @Override
    public VppFlexDeclaration selectById(Long declarationId)
    {
        VppFlexDeclaration decl = flexMapper.selectById(declarationId);
        if (decl != null)
        {
            decl.setItems(flexMapper.selectItems(declarationId));
        }
        return decl;
    }

    @Override
    @Transactional
    public int saveDraft(VppFlexDeclaration decl)
    {
        if (decl.getMeterId() == null || decl.getTradeDate() == null)
        {
            throw new ServiceException("请选择户号并填写交易日");
        }
        assertTradeDateEditable(decl.getTradeDate());
        VppMeter meter = meterMapper.selectVppMeterById(decl.getMeterId());
        if (meter == null)
        {
            throw new ServiceException("户号不存在");
        }

        List<VppFlexItem> items = decl.getItems();
        if (items == null || items.isEmpty())
        {
            items = buildDefaultItems(meter);
        }

        String dateStr = new SimpleDateFormat("yyyy-MM-dd").format(decl.getTradeDate());
        VppFlexDeclaration exists = flexMapper.selectByMeterDate(decl.getMeterId(), dateStr);
        if (exists != null)
        {
            if ("SUBMITTED".equals(exists.getStatus()) && !"SUBMITTED".equals(decl.getStatus()))
            {
                // allow overwrite to draft only when explicitly saving draft again after reopen - keep simple: block
                throw new ServiceException("该户号当日申报已提交");
            }
            decl.setDeclarationId(exists.getDeclarationId());
            decl.setStatus(StringUtils.isNotEmpty(decl.getStatus()) ? decl.getStatus() : "DRAFT");
            flexMapper.updateDeclaration(decl);
            flexMapper.deleteItems(exists.getDeclarationId());
            for (VppFlexItem item : items)
            {
                item.setDeclarationId(exists.getDeclarationId());
            }
            return flexMapper.batchInsertItems(items);
        }

        decl.setStatus(StringUtils.isNotEmpty(decl.getStatus()) ? decl.getStatus() : "DRAFT");
        flexMapper.insertDeclaration(decl);
        for (VppFlexItem item : items)
        {
            item.setDeclarationId(decl.getDeclarationId());
        }
        return flexMapper.batchInsertItems(items);
    }

    @Override
    @Transactional
    public int submit(Long declarationId, String username)
    {
        VppFlexDeclaration decl = flexMapper.selectById(declarationId);
        if (decl == null)
        {
            throw new ServiceException("申报不存在");
        }
        assertTradeDateEditable(decl.getTradeDate());
        List<VppFlexItem> items = flexMapper.selectItems(declarationId);
        if (items == null || items.isEmpty())
        {
            throw new ServiceException("申报明细为空");
        }
        decl.setStatus("SUBMITTED");
        decl.setUpdateBy(username);
        return flexMapper.updateDeclaration(decl);
    }

    @Override
    @Transactional
    public int remove(Long declarationId)
    {
        VppFlexDeclaration decl = flexMapper.selectById(declarationId);
        if (decl == null)
        {
            return 0;
        }
        if ("SUBMITTED".equals(decl.getStatus()))
        {
            throw new ServiceException("已提交申报不可删除");
        }
        assertTradeDateEditable(decl.getTradeDate());
        flexMapper.deleteItems(declarationId);
        return flexMapper.deleteDeclaration(declarationId);
    }


    private void assertTradeDateEditable(Date tradeDate)
    {
        if (tradeDate == null)
        {
            throw new ServiceException("交易日不能为空");
        }
        String day = DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD, tradeDate);
        if (day.compareTo(DateUtils.getDate()) < 0)
        {
            throw new ServiceException("今日之前的交易日不可修改或提交");
        }
    }

    private List<VppFlexItem> buildDefaultItems(VppMeter meter)
    {
        BigDecimal up = meter.getMaxUpMw() != null ? meter.getMaxUpMw() : BigDecimal.ZERO;
        BigDecimal down = meter.getMaxDownMw() != null ? meter.getMaxDownMw() : BigDecimal.ZERO;
        if (up.compareTo(BigDecimal.ZERO) <= 0 && meter.getAggregateMw() != null)
        {
            up = meter.getAggregateMw().multiply(new BigDecimal("0.15")).setScale(3, RoundingMode.HALF_UP);
        }
        if (down.compareTo(BigDecimal.ZERO) <= 0 && meter.getAggregateMw() != null)
        {
            down = meter.getAggregateMw().multiply(new BigDecimal("0.25")).setScale(3, RoundingMode.HALF_UP);
        }
        List<VppFlexItem> items = new ArrayList<>(96);
        for (int i = 0; i < 96; i++)
        {
            double hour = i / 4.0;
            // peak window 18:00-21:00 stronger down capability
            BigDecimal factor = (hour >= 18 && hour < 21)
                ? new BigDecimal("1.00")
                : ((hour >= 9 && hour < 12) ? new BigDecimal("0.70") : new BigDecimal("0.35"));
            VppFlexItem item = new VppFlexItem();
            item.setPointIndex(i);
            item.setUpMw(up.multiply(factor).setScale(3, RoundingMode.HALF_UP));
            item.setDownMw(down.multiply(factor).setScale(3, RoundingMode.HALF_UP));
            items.add(item);
        }
        return items;
    }
}

package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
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

        String dateStr = tradeDay(decl.getTradeDate());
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
    public int withdraw(Long declarationId, String username)
    {
        VppFlexDeclaration decl = flexMapper.selectById(declarationId);
        if (decl == null)
        {
            throw new ServiceException("申报不存在");
        }
        if (!"SUBMITTED".equals(decl.getStatus()))
        {
            throw new ServiceException("仅已提交的申报可以撤回");
        }
        assertWithdrawable(decl.getTradeDate());
        decl.setStatus("DRAFT");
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

    @Override
    public List<VppFlexItem> selectSubmittedItems(Long meterId, Date tradeDate)
    {
        if (meterId == null || tradeDate == null)
        {
            return Collections.emptyList();
        }
        List<VppFlexItem> items = flexMapper.selectSubmittedItemsByMeterDate(meterId, tradeDay(tradeDate));
        return items != null ? items : Collections.emptyList();
    }

    @Override
    public Map<Integer, BigDecimal> selectSubmittedDownByPoint(Long meterId, Date tradeDate)
    {
        Map<Integer, BigDecimal> out = new HashMap<>();
        List<VppFlexItem> items = selectSubmittedItems(meterId, tradeDate);
        for (VppFlexItem item : items)
        {
            if (item.getPointIndex() == null)
            {
                continue;
            }
            out.put(item.getPointIndex(), item.getDownMw() != null ? item.getDownMw() : BigDecimal.ZERO);
        }
        return out;
    }

    @Override
    public BigDecimal selectSubmittedWindowDownAvg(Long meterId, Date tradeDate, int startPoint, int endPoint)
    {
        Map<Integer, BigDecimal> byPoint = selectSubmittedDownByPoint(meterId, tradeDate);
        if (byPoint.isEmpty())
        {
            return null;
        }
        int start = Math.max(0, startPoint);
        int end = Math.min(95, endPoint);
        if (end < start)
        {
            return null;
        }
        BigDecimal sum = BigDecimal.ZERO;
        int n = 0;
        for (int i = start; i <= end; i++)
        {
            BigDecimal d = byPoint.get(i);
            if (d != null && d.compareTo(BigDecimal.ZERO) > 0)
            {
                sum = sum.add(d);
                n++;
            }
        }
        if (n == 0)
        {
            return BigDecimal.ZERO;
        }
        return sum.divide(BigDecimal.valueOf(n), 3, RoundingMode.HALF_UP);
    }

    private void assertTradeDateEditable(Date tradeDate)
    {
        if (tradeDate == null)
        {
            throw new ServiceException("交易日不能为空");
        }
        String day = tradeDay(tradeDate);
        String today = LocalDate.now(ZoneId.of("Asia/Shanghai")).toString();
        if (day.compareTo(today) < 0)
        {
            throw new ServiceException("今日之前的交易日不可修改或提交");
        }
    }

    /**
     * D-1 日内可撤回：今天必须严格早于交易日（交易日当天及之后不可撤）。
     */
    private void assertWithdrawable(Date tradeDate)
    {
        if (tradeDate == null)
        {
            throw new ServiceException("交易日不能为空");
        }
        String day = tradeDay(tradeDate);
        String today = LocalDate.now(ZoneId.of("Asia/Shanghai")).toString();
        if (day.compareTo(today) <= 0)
        {
            throw new ServiceException("仅交易日 D-1 及更早可撤回已提交申报（交易日当天及之后不可撤）");
        }
    }

    /** 按北京时间取交易日，避免云主机 UTC 把日期格式化成前一天导致查重失败。 */
    private static String tradeDay(Date tradeDate)
    {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd");
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        return fmt.format(tradeDate);
    }

    private List<VppFlexItem> buildDefaultItems(VppMeter meter)
    {
        BigDecimal up = meter.getMaxUpMw() != null ? meter.getMaxUpMw() : BigDecimal.ZERO;
        BigDecimal down = meter.getMaxDownMw() != null ? meter.getMaxDownMw() : BigDecimal.ZERO;
        if (up.compareTo(BigDecimal.ZERO) <= 0 && meter.getAggregateMw() != null)
        {
            up = meter.getAggregateMw().multiply(new BigDecimal("0.25")).setScale(3, RoundingMode.HALF_UP);
        }
        if (down.compareTo(BigDecimal.ZERO) <= 0 && meter.getAggregateMw() != null)
        {
            down = meter.getAggregateMw().multiply(new BigDecimal("0.15")).setScale(3, RoundingMode.HALF_UP);
        }
        // 默认上调高于下调
        if (down.compareTo(up) >= 0 && up.compareTo(BigDecimal.ZERO) > 0)
        {
            down = up.multiply(new BigDecimal("0.80")).setScale(3, RoundingMode.HALF_UP);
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

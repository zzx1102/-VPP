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
import java.util.HashSet;
import java.util.Set;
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
 * VPP-可调申报：按 15 分钟点申报最大功率 / 最小功率；同户号同日草稿覆盖。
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
        if (decl == null)
        {
            throw new ServiceException("申报内容不能为空");
        }
        if (decl.getMeterId() == null || decl.getTradeDate() == null)
        {
            throw new ServiceException("请选择户号并填写交易日");
        }
        if (StringUtils.isNotEmpty(decl.getStatus()) && !"DRAFT".equalsIgnoreCase(decl.getStatus()))
        {
            throw new ServiceException("只能通过提交接口变更为已提交状态");
        }
        decl.setStatus("DRAFT");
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
        validateItems(items);
        normalizeItems(items, meter);

        String dateStr = tradeDay(decl.getTradeDate());
        VppFlexDeclaration exists = flexMapper.selectByMeterDate(decl.getMeterId(), dateStr);
        if (exists != null)
        {
            // 已提交（SUBMITTED）的申报不允许被草稿/再次提交静默覆盖，必须显式撤回后才能修改
            if ("SUBMITTED".equals(exists.getStatus()))
            {
                throw new ServiceException("该户号当日申报已提交，请先撤回后再修改");
            }
            decl.setDeclarationId(exists.getDeclarationId());
            flexMapper.updateDeclaration(decl);
            flexMapper.deleteItems(exists.getDeclarationId());
            for (VppFlexItem item : items)
            {
                item.setDeclarationId(exists.getDeclarationId());
            }
            return flexMapper.batchInsertItems(items);
        }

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

    /**
     * 各点可下调空间 = max(0, 最大功率 − 最小功率)，供削峰计划封顶。
     */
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
            BigDecimal max = item.getMaxMw() != null ? item.getMaxMw() : BigDecimal.ZERO;
            BigDecimal min = item.getMinMw() != null ? item.getMinMw() : BigDecimal.ZERO;
            BigDecimal band = max.subtract(min).max(BigDecimal.ZERO).setScale(3, RoundingMode.HALF_UP);
            out.put(item.getPointIndex(), band);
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

    private void assertWithdrawable(Date tradeDate)
    {
        if (tradeDate == null)
        {
            throw new ServiceException("交易日不能为空");
        }
        String day = tradeDay(tradeDate);
        String today = LocalDate.now(ZoneId.of("Asia/Shanghai")).toString();
        if (day.compareTo(today) >= 0)
        {
            throw new ServiceException("仅交易日 D-1 及更早可撤回已提交申报（交易日当天及之后不可撤）");
        }
    }

    private static String tradeDay(Date tradeDate)
    {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd");
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        return fmt.format(tradeDate);
    }

    /** 户号额定/聚合功率作为最大功率参考上限 */
    private static BigDecimal meterPowerCap(VppMeter meter)
    {
        if (meter.getRatedMw() != null && meter.getRatedMw().compareTo(BigDecimal.ZERO) > 0)
        {
            return meter.getRatedMw();
        }
        if (meter.getAggregateMw() != null && meter.getAggregateMw().compareTo(BigDecimal.ZERO) > 0)
        {
            return meter.getAggregateMw();
        }
        BigDecimal up = meter.getMaxUpMw() != null ? meter.getMaxUpMw() : BigDecimal.ZERO;
        BigDecimal down = meter.getMaxDownMw() != null ? meter.getMaxDownMw() : BigDecimal.ZERO;
        BigDecimal sum = up.add(down);
        return sum.compareTo(BigDecimal.ZERO) > 0 ? sum : new BigDecimal("1.000");
    }

    private void normalizeItems(List<VppFlexItem> items, VppMeter meter)
    {
        BigDecimal cap = meterPowerCap(meter);
        for (VppFlexItem item : items)
        {
            BigDecimal max = item.getMaxMw() != null ? item.getMaxMw() : BigDecimal.ZERO;
            BigDecimal min = item.getMinMw() != null ? item.getMinMw() : BigDecimal.ZERO;
            if (max.compareTo(BigDecimal.ZERO) < 0) max = BigDecimal.ZERO;
            if (min.compareTo(BigDecimal.ZERO) < 0) min = BigDecimal.ZERO;
            if (cap.compareTo(BigDecimal.ZERO) > 0 && max.compareTo(cap) > 0)
            {
                max = cap;
            }
            if (min.compareTo(max) > 0)
            {
                min = max;
            }
            item.setMaxMw(max.setScale(3, RoundingMode.HALF_UP));
            item.setMinMw(min.setScale(3, RoundingMode.HALF_UP));
        }
    }

    private void validateItems(List<VppFlexItem> items)
    {
        if (items.size() != 96)
        {
            throw new ServiceException("可调能力申报必须包含 96 个 15 分钟点位");
        }
        Set<Integer> seen = new HashSet<>();
        for (VppFlexItem item : items)
        {
            if (item == null || item.getPointIndex() == null || item.getPointIndex() < 0
                || item.getPointIndex() > 95 || !seen.add(item.getPointIndex()))
            {
                throw new ServiceException("点位必须为 0-95 且不能重复");
            }
            if ((item.getMaxMw() != null && item.getMaxMw().signum() < 0)
                || (item.getMinMw() != null && item.getMinMw().signum() < 0))
            {
                throw new ServiceException("最大/最小功率不能为负数");
            }
            if (item.getMaxMw() != null && item.getMinMw() != null
                && item.getMinMw().compareTo(item.getMaxMw()) > 0)
            {
                throw new ServiceException("最小功率不能大于最大功率");
            }
        }
    }

    private List<VppFlexItem> buildDefaultItems(VppMeter meter)
    {
        BigDecimal maxBase = meterPowerCap(meter);
        BigDecimal minBase = maxBase.multiply(new BigDecimal("0.40")).setScale(3, RoundingMode.HALF_UP);
        if (meter.getMaxDownMw() != null && meter.getMaxDownMw().compareTo(BigDecimal.ZERO) > 0)
        {
            BigDecimal byDown = maxBase.subtract(meter.getMaxDownMw()).max(BigDecimal.ZERO);
            if (byDown.compareTo(minBase) > 0)
            {
                minBase = byDown.setScale(3, RoundingMode.HALF_UP);
            }
        }
        List<VppFlexItem> items = new ArrayList<>(96);
        for (int i = 0; i < 96; i++)
        {
            double hour = i / 4.0;
            // 晚高峰可压得更低（最小功率更小）；平段接近额定
            BigDecimal maxFactor = (hour >= 18 && hour < 21)
                ? new BigDecimal("0.95")
                : ((hour >= 9 && hour < 12) ? new BigDecimal("0.90") : new BigDecimal("0.80"));
            BigDecimal minFactor = (hour >= 18 && hour < 21)
                ? new BigDecimal("0.55")
                : ((hour >= 9 && hour < 12) ? new BigDecimal("0.70") : new BigDecimal("0.85"));
            BigDecimal max = maxBase.multiply(maxFactor).setScale(3, RoundingMode.HALF_UP);
            BigDecimal min = minBase.multiply(minFactor).min(max).setScale(3, RoundingMode.HALF_UP);
            VppFlexItem item = new VppFlexItem();
            item.setPointIndex(i);
            item.setMaxMw(max);
            item.setMinMw(min);
            items.add(item);
        }
        return items;
    }
}

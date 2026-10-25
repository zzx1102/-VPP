package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.VppControlExecution;
import com.ruoyi.system.domain.VppControlPlan;
import com.ruoyi.system.domain.VppControlPlanItem;
import com.ruoyi.system.domain.VppControlScheme;
import com.ruoyi.system.domain.VppDevice;
import com.ruoyi.system.domain.VppGovDemand;
import com.ruoyi.system.domain.VppLoadPoint;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.domain.VppPriceCurve;
import com.ruoyi.system.domain.VppSettlementItem;
import com.ruoyi.system.mapper.VppControlMapper;
import com.ruoyi.system.mapper.VppDeviceMapper;
import com.ruoyi.system.mapper.VppLoadPointMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.mapper.VppPriceCompareMapper;
import com.ruoyi.system.mapper.VppSchemeMapper;
import com.ruoyi.system.mapper.VppSettlementMapper;
import com.ruoyi.system.service.IVppControlService;
import com.ruoyi.system.service.IVppFlexService;
import com.ruoyi.system.service.IVppLoadService;
import com.ruoyi.system.service.IVppSettlementService;
import com.ruoyi.system.service.support.VppCarbonFactor;

/**
 * VPP-调控计划业务。
 * createPlan：按时段点生成明细；dispatchSim：模拟执行率、写回调控后负荷、触发结算。
 */
@Service
public class VppControlServiceImpl implements IVppControlService
{
    /** 15 分钟点：MW → MWh */
    private static final BigDecimal QUARTER = new BigDecimal("0.25");
    /** 每棵树年吸收约 18 kg CO2 → 0.018 t */
    private static final BigDecimal TREE_TCO2 = new BigDecimal("0.018");
    /** 电价加权默认城市：与前端电价对比页默认城市一致 */
    private static final String DEFAULT_PRICE_CITY = "太原";
    /** 月度外推工作日数：按每月 22 个工作日把"这一次"的减排/收益外推成月度 */
    private static final BigDecimal WORKDAYS_PER_MONTH = new BigDecimal("22");

    @Autowired
    private VppControlMapper controlMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Autowired
    private VppDeviceMapper deviceMapper;

    @Autowired
    private VppSchemeMapper schemeMapper;

    @Autowired
    private VppLoadPointMapper loadPointMapper;

    @Autowired
    private IVppLoadService loadService;

    @Autowired
    private IVppSettlementService settlementService;

    @Autowired
    private IVppFlexService flexService;

    @Autowired
    private VppPriceCompareMapper priceMapper;

    @Autowired
    private VppSettlementMapper settlementMapper;

    /**
     * 电网排放因子唯一入口：与碳排页、需求执行卡共用，保证同一电量只算出一个 tCO2。
     */
    @Autowired
    private VppCarbonFactor carbonFactor;

    @Override
    public List<VppControlPlan> selectPlanList(VppControlPlan query)
    {
        return controlMapper.selectPlanList(query);
    }

    @Override
    public VppControlPlan selectPlanById(Long planId)
    {
        VppControlPlan plan = controlMapper.selectPlanById(planId);
        if (plan != null)
        {
            plan.setItems(controlMapper.selectPlanItems(planId));
            fillParticipateDevices(plan);
            fillItemDeviceLabels(plan);
            fillBuildNote(plan);
        }
        return plan;
    }

    @Override
    @Transactional
    /** create draft plan(s); with deviceIds may create one plan per meter */
    public int createPlan(VppControlPlan plan)
    {
        if (plan.getTradeDate() == null)
        {
            throw new ServiceException("please set trade date");
        }
        List<Long> deviceIds = plan.getDeviceIds();
        if (deviceIds != null && !deviceIds.isEmpty())
        {
            return createPlansByDevices(plan, deviceIds);
        }
        if (plan.getMeterId() == null)
        {
            throw new ServiceException("please select meter or devices");
        }
        return createPlanForMeter(plan, null, plan.getTargetDownMw());
    }

    private int createPlansByDevices(VppControlPlan base, List<Long> deviceIds)
    {
        Map<Long, List<VppDevice>> byMeter = new HashMap<>();
        for (Long id : deviceIds)
        {
            if (id == null) continue;
            VppDevice d = deviceMapper.selectVppDeviceById(id);
            if (d == null || !"0".equals(StringUtils.nvl(d.getStatus(), "0")))
            {
                throw new ServiceException("device not found: " + id);
            }
            byMeter.computeIfAbsent(d.getMeterId(), k -> new ArrayList<>()).add(d);
        }
        if (byMeter.isEmpty())
        {
            throw new ServiceException("no valid devices");
        }

        BigDecimal totalTarget = base.getTargetDownMw();
        BigDecimal weightAll = BigDecimal.ZERO;
        Map<Long, BigDecimal> meterWeight = new HashMap<>();
        for (Map.Entry<Long, List<VppDevice>> e : byMeter.entrySet())
        {
            BigDecimal w = BigDecimal.ZERO;
            for (VppDevice d : e.getValue())
            {
                BigDecimal part = d.getMaxDownMw() != null && d.getMaxDownMw().compareTo(BigDecimal.ZERO) > 0
                    ? d.getMaxDownMw()
                    : (d.getRatedMw() != null && d.getRatedMw().compareTo(BigDecimal.ZERO) > 0 ? d.getRatedMw() : BigDecimal.ONE);
                w = w.add(part);
            }
            meterWeight.put(e.getKey(), w);
            weightAll = weightAll.add(w);
        }

        int totalItems = 0;
        int idx = 0;
        for (Map.Entry<Long, List<VppDevice>> e : byMeter.entrySet())
        {
            Long meterId = e.getKey();
            List<VppDevice> devices = e.getValue();
            BigDecimal meterTarget;
            if (totalTarget != null && totalTarget.compareTo(BigDecimal.ZERO) > 0 && weightAll.compareTo(BigDecimal.ZERO) > 0)
            {
                meterTarget = totalTarget.multiply(meterWeight.get(meterId)).divide(weightAll, 3, RoundingMode.HALF_UP);
            }
            else
            {
                meterTarget = meterWeight.get(meterId);
            }

            StringBuilder codes = new StringBuilder();
            for (VppDevice d : devices)
            {
                if (codes.length() > 0) codes.append(',');
                codes.append(d.getDeviceCode());
            }
            String remark = "devices:" + codes;
            if (remark.length() > 200) remark = remark.substring(0, 200);

            VppControlPlan plan = new VppControlPlan();
            plan.setTradeDate(base.getTradeDate());
            plan.setStartPoint(base.getStartPoint());
            plan.setEndPoint(base.getEndPoint());
            plan.setDirection(base.getDirection());
            plan.setDemandId(base.getDemandId());
            plan.setCreateBy(base.getCreateBy());
            plan.setMeterId(meterId);
            plan.setTargetDownMw(meterTarget);
            plan.setRemark(remark);
            if (StringUtils.isNotEmpty(base.getPlanName()) && byMeter.size() == 1)
            {
                plan.setPlanName(base.getPlanName());
            }
            else if (StringUtils.isNotEmpty(base.getPlanName()))
            {
                plan.setPlanName(base.getPlanName() + "-" + (++idx));
            }
            else
            {
                idx++;
            }
            String ts = new SimpleDateFormat("yyyyMMddHHmmssSSS").format(new Date());
            plan.setPlanNo("CP" + ts + "M" + meterId + "N" + idx);
            totalItems += createPlanForMeter(plan, devices, meterTarget);
        }
        return totalItems;
    }

    private int createPlanForMeter(VppControlPlan plan, List<VppDevice> devices, BigDecimal targetOverride)
    {
        if (plan.getMeterId() == null || plan.getTradeDate() == null)
        {
            throw new ServiceException("please select meter and trade date");
        }
        VppMeter meter = meterMapper.selectVppMeterById(plan.getMeterId());
        if (meter == null)
        {
            throw new ServiceException("meter not found");
        }
        int start = plan.getStartPoint() != null ? plan.getStartPoint() : 72;
        int end = plan.getEndPoint() != null ? plan.getEndPoint() : 83;
        if (start < 0) start = 0;
        if (end > 95) end = 95;
        if (end < start) throw new ServiceException("invalid time range points");

        BigDecimal target = targetOverride != null ? targetOverride : plan.getTargetDownMw();
        if (target == null || target.compareTo(BigDecimal.ZERO) <= 0)
        {
            target = meter.getMaxDownMw() != null && meter.getMaxDownMw().compareTo(BigDecimal.ZERO) > 0
                ? meter.getMaxDownMw()
                : (meter.getAggregateMw() != null
                    ? meter.getAggregateMw().multiply(new BigDecimal("0.2")).setScale(3, RoundingMode.HALF_UP)
                    : new BigDecimal("0.100"));
        }

        if (StringUtils.isEmpty(plan.getPlanNo()))
        {
            String ts = new SimpleDateFormat("yyyyMMddHHmmssSSS").format(new Date());
            Long mid = plan.getMeterId() != null ? plan.getMeterId() : 0L;
            plan.setPlanNo("CP" + ts + "M" + mid);
        }
        if (StringUtils.isEmpty(plan.getPlanName()))
        {
            String suffix = "";
            if (devices != null && !devices.isEmpty())
            {
                suffix = " x" + devices.size();
            }
            plan.setPlanName(meter.getMeterName() + " peak-shave" + suffix);
        }
        if (StringUtils.isEmpty(plan.getDirection()))
        {
            plan.setDirection("DOWN");
        }
        if (StringUtils.isEmpty(plan.getRemark()) && devices != null && !devices.isEmpty())
        {
            StringBuilder codes = new StringBuilder("devices:");
            for (int i = 0; i < devices.size(); i++)
            {
                if (i > 0) codes.append(',');
                codes.append(devices.get(i).getDeviceCode());
            }
            String remark = codes.toString();
            plan.setRemark(remark.length() > 200 ? remark.substring(0, 200) : remark);
        }
        // 方案分摊创建时未带设备：自动挂上该户号下设备编码，详情可展示真实设备名
        if (devices == null || devices.isEmpty())
        {
            List<VppDevice> meterDevices = deviceMapper.selectByMeterId(plan.getMeterId());
            if (meterDevices != null && !meterDevices.isEmpty())
            {
                StringBuilder codes = new StringBuilder("devices:");
                for (int i = 0; i < meterDevices.size(); i++)
                {
                    if (i > 0) codes.append(',');
                    codes.append(meterDevices.get(i).getDeviceCode());
                }
                String devicePart = codes.toString();
                String old = plan.getRemark();
                if (StringUtils.isEmpty(old))
                {
                    plan.setRemark(devicePart.length() > 200 ? devicePart.substring(0, 200) : devicePart);
                }
                else if (!old.startsWith("devices:"))
                {
                    String merged = devicePart + ";" + old;
                    plan.setRemark(merged.length() > 200 ? merged.substring(0, 200) : merged);
                }
            }
        }
        // PRICE_WEIGHT：先算出窗口内各点的电价权重，落库前解析好，
        // 取不到曲线时回退等权（w=1）并在备注登记 priceWeight:none
        Map<Integer, BigDecimal> priceWeight = null;
        if ("PRICE_WEIGHT".equals(plan.getAllocMode()))
        {
            priceWeight = resolvePriceWeight(plan.getTradeDate(), start, end);
            if (priceWeight == null)
            {
                appendRemark(plan, "priceWeight:none");
            }
        }

        plan.setStatus("DRAFT");
        controlMapper.insertPlan(plan);

        // 有已提交可调申报时，各点目标不超过该点（最大功率−最小功率）可调空间
        Map<Integer, BigDecimal> flexDown = flexService.selectSubmittedDownByPoint(
            plan.getMeterId(), plan.getTradeDate());

        List<VppControlPlanItem> items = new ArrayList<>();
        for (int i = start; i <= end; i++)
        {
            BigDecimal pointTarget = target;
            // ① 电价加权：高价时段多削、低价时段少削
            if (priceWeight != null)
            {
                BigDecimal w = priceWeight.get(Integer.valueOf(i));
                if (w == null) w = BigDecimal.ONE;
                pointTarget = target.multiply(w).setScale(3, RoundingMode.HALF_UP);
            }
            // ② 申报带宽截断是硬约束：必须先加权、再截断，
            //    否则加权会把高价点的目标顶穿该点真实可调能力
            if (flexDown != null && !flexDown.isEmpty())
            {
                BigDecimal cap = flexDown.get(i);
                if (cap != null)
                {
                    pointTarget = target.min(cap).max(BigDecimal.ZERO).setScale(3, RoundingMode.HALF_UP);
                }
                else
                {
                    pointTarget = BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
                }
            }
            VppControlPlanItem item = new VppControlPlanItem();
            item.setPlanId(plan.getPlanId());
            item.setMeterId(plan.getMeterId());
            item.setPointIndex(i);
            item.setTargetDownMw(pointTarget);
            items.add(item);
        }
        return controlMapper.batchInsertPlanItems(items);
    }

    /**
     * PRICE_WEIGHT 的电价权重：w_i = price_i / avg（窗口内均价）。
     *
     * 关键点：Σw_i = Σprice_i / avg = n（点数），所以 Σ(target × w_i) = target × n，
     * 与均衡分摊下「每点都是 target」的总量完全持平 ——
     * 也就是说总削减电量不变，只是把削减量挪到电价高的时段，削同样的电量、省更多的钱。
     *
     * 编制是日前行为，优先用 FORECAST 预测价；没有预测价再退到 ACTUAL 实际价；
     * 都没有（或价格非正）返回 null，由调用方回退等权 w_i = 1，不抛异常。
     */
    private Map<Integer, BigDecimal> resolvePriceWeight(Date tradeDate, int start, int end)
    {
        if (tradeDate == null)
        {
            return null;
        }
        List<VppPriceCurve> curve = priceMapper.selectCurve(tradeDate, DEFAULT_PRICE_CITY);
        if (curve == null || curve.isEmpty())
        {
            return null;
        }
        Map<Integer, BigDecimal> forecast = new HashMap<>();
        Map<Integer, BigDecimal> actual = new HashMap<>();
        for (VppPriceCurve p : curve)
        {
            if (p.getHourSlot() == null || p.getPriceCny() == null)
            {
                continue;
            }
            int slot = p.getHourSlot();
            if (slot < start || slot > end)
            {
                continue;
            }
            if (p.getPriceCny().compareTo(BigDecimal.ZERO) <= 0)
            {
                continue;
            }
            if ("FORECAST".equals(p.getRoleType()))
            {
                forecast.put(Integer.valueOf(slot), p.getPriceCny());
            }
            else if ("ACTUAL".equals(p.getRoleType()))
            {
                actual.put(Integer.valueOf(slot), p.getPriceCny());
            }
        }
        Map<Integer, BigDecimal> price = forecast.isEmpty() ? actual : forecast;
        if (price.isEmpty())
        {
            return null;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal v : price.values())
        {
            sum = sum.add(v);
        }
        if (sum.compareTo(BigDecimal.ZERO) <= 0)
        {
            return null;
        }
        BigDecimal avg = sum.divide(BigDecimal.valueOf(price.size()), 6, RoundingMode.HALF_UP);
        Map<Integer, BigDecimal> weight = new HashMap<>();
        for (Map.Entry<Integer, BigDecimal> e : price.entrySet())
        {
            weight.put(e.getKey(), e.getValue().divide(avg, 6, RoundingMode.HALF_UP));
        }
        return weight;
    }

    /** 备注追加：分号分隔，超过 200 字符截断（vpp_control_plan.remark 长度限制） */
    private static void appendRemark(VppControlPlan plan, String suffix)
    {
        String old = plan.getRemark();
        String merged = StringUtils.isEmpty(old) ? suffix : old + ";" + suffix;
        plan.setRemark(merged.length() > 200 ? merged.substring(0, 200) : merged);
    }

    @Override
    @Transactional
    public int updatePlanItemTargets(Long planId, List<VppControlPlanItem> items, String username)
    {
        VppControlPlan plan = controlMapper.selectPlanById(planId);
        if (plan == null)
        {
            throw new ServiceException("调控计划不存在");
        }
        if (!"DRAFT".equals(plan.getStatus()))
        {
            throw new ServiceException("仅草稿计划可修改目标下调");
        }
        if (items == null || items.isEmpty())
        {
            throw new ServiceException("明细不能为空");
        }
        int n = 0;
        for (VppControlPlanItem row : items)
        {
            if (row.getItemId() == null)
            {
                continue;
            }
            BigDecimal t = row.getTargetDownMw() != null ? row.getTargetDownMw() : BigDecimal.ZERO;
            if (t.compareTo(BigDecimal.ZERO) < 0)
            {
                t = BigDecimal.ZERO;
            }
            t = t.setScale(3, RoundingMode.HALF_UP);
            VppControlPlanItem upd = new VppControlPlanItem();
            upd.setItemId(row.getItemId());
            upd.setTargetDownMw(t);
            n += controlMapper.updatePlanItemTarget(planId, upd);
        }
        if (n == 0)
        {
            throw new ServiceException("没有可更新的明细行");
        }
        plan.setUpdateBy(username);
        controlMapper.updatePlan(plan);
        return n;
    }

    /** 解析备注中的设备编码，或按计划明细户号加载设备台账，供详情「参与设备」展示 */
    private void fillParticipateDevices(VppControlPlan plan)
    {
        if (plan == null)
        {
            return;
        }
        List<String> labels = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        // 仅当备注以 devices: 开头时解析编码；分号后为方案/需求说明，不当作设备
        for (String code : parseDeviceCodesFromRemark(plan.getRemark()))
        {
            if (!seen.add(code))
            {
                continue;
            }
            VppDevice d = deviceMapper.checkDeviceCodeUnique(code);
            if (d != null)
            {
                labels.add(formatDeviceLabel(d));
            }
            else
            {
                labels.add(code);
            }
        }
        // 方案分摊计划或备注无设备：按明细户号拉设备台账
        if (labels.isEmpty())
        {
            Set<Long> meterIds = new LinkedHashSet<>();
            Map<Long, String> meterNames = new HashMap<>();
            if (plan.getItems() != null)
            {
                for (VppControlPlanItem item : plan.getItems())
                {
                    if (item.getMeterId() == null)
                    {
                        continue;
                    }
                    meterIds.add(item.getMeterId());
                    if (StringUtils.isNotEmpty(item.getMeterName()))
                    {
                        meterNames.put(item.getMeterId(), item.getMeterName());
                    }
                }
            }
            for (Long meterId : meterIds)
            {
                List<VppDevice> devices = deviceMapper.selectByMeterId(meterId);
                boolean added = false;
                if (devices != null)
                {
                    for (VppDevice d : devices)
                    {
                        String key = d.getDeviceCode() != null ? d.getDeviceCode() : String.valueOf(d.getDeviceId());
                        if (seen.add(key))
                        {
                            labels.add(formatDeviceLabel(d));
                            added = true;
                        }
                    }
                }
                if (!added)
                {
                    String mn = meterNames.get(meterId);
                    if (StringUtils.isNotEmpty(mn) && seen.add("meter:" + meterId))
                    {
                        labels.add(mn + "\uFF08\u6237\u53f7\u8d44\u6e90\uff0c\u6682\u65e0\u767b\u8bb0\u8bbe\u5907\uFF09");
                    }
                }
            }
        }
        if (!labels.isEmpty())
        {
            plan.setParticipateDevices(String.join("\u3001", labels));
        }
    }

    /**
     * 旧明细无 device_id 时：按备注/户号解析设备，单设备则填到明细行便于详情展示。
     */
    private void fillItemDeviceLabels(VppControlPlan plan)
    {
        if (plan == null || plan.getItems() == null || plan.getItems().isEmpty())
        {
            return;
        }
        boolean need = false;
        for (VppControlPlanItem item : plan.getItems())
        {
            if (item.getDeviceId() == null && StringUtils.isEmpty(item.getDeviceName()))
            {
                need = true;
                break;
            }
        }
        if (!need)
        {
            return;
        }
        Map<Long, List<VppDevice>> byMeter = new HashMap<>();
        String remark = plan.getRemark();
        if (StringUtils.isNotEmpty(remark) && remark.startsWith("devices:"))
        {
            String part = remark.substring("devices:".length());
            int semi = part.indexOf(';');
            if (semi >= 0)
            {
                part = part.substring(0, semi);
            }
            for (String raw : part.split(","))
            {
                String code = raw != null ? raw.trim() : "";
                if (code.isEmpty())
                {
                    continue;
                }
                VppDevice d = deviceMapper.checkDeviceCodeUnique(code);
                if (d != null && d.getMeterId() != null)
                {
                    byMeter.computeIfAbsent(d.getMeterId(), k -> new ArrayList<>()).add(d);
                }
            }
        }
        for (VppControlPlanItem item : plan.getItems())
        {
            if (item.getDeviceId() != null || item.getMeterId() == null)
            {
                continue;
            }
            List<VppDevice> list = byMeter.get(item.getMeterId());
            if (list == null || list.isEmpty())
            {
                list = deviceMapper.selectByMeterId(item.getMeterId());
                if (list != null && !list.isEmpty())
                {
                    byMeter.put(item.getMeterId(), list);
                }
            }
            if (list != null && list.size() == 1)
            {
                VppDevice d = list.get(0);
                item.setDeviceId(d.getDeviceId());
                item.setDeviceCode(d.getDeviceCode());
                item.setDeviceName(d.getDeviceName());
            }
        }
    }

    /** 编制说明：方案名 + 需求标题，替代 scheme=/demand= 技术串 */
    private void fillBuildNote(VppControlPlan plan)
    {
        if (plan == null)
        {
            return;
        }
        StringBuilder note = new StringBuilder();
        String capLabel = null;
        String remark = plan.getRemark();
        if (StringUtils.isNotEmpty(remark))
        {
            if (remark.contains("cap=FLEX"))
            {
                capLabel = "\u5206\u644a\u4f9d\u636e\uff1a\u5df2\u63d0\u4ea4\u53ef\u8c03\u80fd\u529b\u7533\u62a5";
            }
            else if (remark.contains("cap=METER"))
            {
                capLabel = "\u5206\u644a\u4f9d\u636e\uff1a\u6237\u53f7\u6700\u5927\u53ef\u4e0b\u8c03";
            }
        }
        if (plan.getDemandId() != null)
        {
            VppGovDemand demand = schemeMapper.selectDemandById(plan.getDemandId());
            if (demand != null)
            {
                plan.setDemandNo(demand.getDemandNo());
                plan.setDemandTitle(demand.getTitle());
                if (demand.getSchemeId() != null)
                {
                    VppControlScheme scheme = schemeMapper.selectSchemeById(demand.getSchemeId());
                    if (scheme != null)
                    {
                        plan.setSchemeName(scheme.getSchemeName());
                        note.append("\u8c03\u63a7\u65b9\u6848\uff1a").append(scheme.getSchemeName());
                    }
                }
                if (note.length() > 0) note.append("\uff1b");
                note.append("\u7535\u7f51\u9700\u6c42\uff1a")
                    .append(StringUtils.isNotEmpty(demand.getTitle()) ? demand.getTitle() : "")
                    .append(StringUtils.isNotEmpty(demand.getDemandNo()) ? "\uff08" + demand.getDemandNo() + "\uff09" : "");
            }
        }
        if (capLabel != null)
        {
            if (note.length() > 0) note.append("\uff1b");
            note.append(capLabel);
        }
        if (note.length() == 0 && StringUtils.isNotEmpty(remark)
            && !remark.startsWith("devices:")
            && !remark.contains("scheme=")
            && !remark.contains("demand="))
        {
            note.append(remark);
        }
        if (note.length() > 0)
        {
            plan.setBuildNote(note.toString());
        }
    }

    private static String formatDeviceLabel(VppDevice d)
    {
        String name = StringUtils.isNotEmpty(d.getDeviceName()) ? d.getDeviceName() : d.getDeviceCode();
        if (StringUtils.isNotEmpty(d.getDeviceCode()) && !d.getDeviceCode().equals(name))
        {
            return name + "\uFF08" + d.getDeviceCode() + "\uFF09";
        }
        return name;
    }

    /**
     * 解析备注中的设备编码。
     * 格式：devices:CODE1,CODE2 或 devices:CODE1,CODE2;方案：…（分号后为说明，忽略）
     */
    private static List<String> parseDeviceCodesFromRemark(String remark)
    {
        List<String> codes = new ArrayList<>();
        if (StringUtils.isEmpty(remark) || !remark.startsWith("devices:"))
        {
            return codes;
        }
        String part = remark.substring("devices:".length());
        int semi = part.indexOf(';');
        if (semi >= 0)
        {
            part = part.substring(0, semi);
        }
        for (String raw : part.split(","))
        {
            String code = raw != null ? raw.trim() : "";
            if (StringUtils.isNotEmpty(code))
            {
                codes.add(code);
            }
        }
        return codes;
    }

    @Override
    @Transactional
    public int removePlan(Long planId)
    {
        VppControlPlan plan = controlMapper.selectPlanById(planId);
        if (plan == null)
        {
            return 0;
        }
        if ("DISPATCHED".equals(plan.getStatus()) || "DONE".equals(plan.getStatus()))
        {
            throw new ServiceException("已下发/已完成计划不可删除");
        }
        controlMapper.deleteExecutions(planId);
        controlMapper.deletePlanItems(planId);
        return controlMapper.deletePlan(planId);
    }

    @Override
    @Transactional
    /** 模拟下发：生成执行记录、更新调控后负荷、计算成功率并生成结算 */
    public int dispatchSim(Long planId, String username)
    {
        // 行级锁（SELECT ... FOR UPDATE）防止并发重复下发：第二个事务会在此阻塞，
        // 待第一个事务提交后读到 DONE/DISPATCHED 状态并抛异常。
        VppControlPlan plan = controlMapper.selectPlanByIdForUpdate(planId);
        if (plan == null)
        {
            throw new ServiceException("调控计划不存在");
        }
        if ("DONE".equals(plan.getStatus()) || "DISPATCHED".equals(plan.getStatus()))
        {
            throw new ServiceException("计划已下发或已完成");
        }
        List<VppControlPlanItem> items = controlMapper.selectPlanItems(planId);
        if (items == null || items.isEmpty())
        {
            throw new ServiceException("计划明细为空");
        }

        // ensure SIM load for every meter in plan, then update after-control curve per meter/point
        Map<Long, Map<Integer, VppLoadPoint>> loadByMeter = new HashMap<>();
        for (VppControlPlanItem item : items)
        {
            Long mid = item.getMeterId();
            if (mid == null || loadByMeter.containsKey(mid))
            {
                continue;
            }
            List<VppLoadPoint> existing = loadPointMapper.selectDaily(mid, plan.getTradeDate());
            if (existing == null || existing.isEmpty())
            {
                loadService.generateSimLoad(mid, plan.getTradeDate());
                existing = loadPointMapper.selectDaily(mid, plan.getTradeDate());
            }
            Map<Integer, VppLoadPoint> pointMap = new HashMap<>();
            if (existing != null)
            {
                for (VppLoadPoint p : existing)
                {
                    if (p.getPointIndex() != null)
                    {
                        pointMap.put(p.getPointIndex(), p);
                    }
                }
            }
            loadByMeter.put(mid, pointMap);
        }

        controlMapper.deleteExecutions(planId);
        Random random = new Random(planId);
        List<VppControlExecution> execs = new ArrayList<>(items.size());
        int ok = 0;
        for (VppControlPlanItem item : items)
        {
            BigDecimal target = item.getTargetDownMw() != null ? item.getTargetDownMw() : BigDecimal.ZERO;
            double ratio = 0.86 + random.nextDouble() * 0.14; // 86%~100%
            BigDecimal execMw = target.multiply(BigDecimal.valueOf(ratio)).setScale(3, RoundingMode.HALF_UP);
            String tag = ratio >= 0.9 ? "SUCCESS" : "PARTIAL";
            if ("SUCCESS".equals(tag)) ok++;

            VppControlExecution exec = new VppControlExecution();
            exec.setPlanItemId(item.getItemId());
            exec.setPlanId(planId);
            exec.setMeterId(item.getMeterId());
            exec.setPointIndex(item.getPointIndex());
            exec.setTargetDownMw(target);
            exec.setExecDownMw(execMw);
            exec.setResultTag(tag);
            execs.add(exec);

            Map<Integer, VppLoadPoint> pointMap = item.getMeterId() != null ? loadByMeter.get(item.getMeterId()) : null;
            VppLoadPoint p = pointMap != null ? pointMap.get(item.getPointIndex()) : null;
            if (p != null)
            {
                BigDecimal actual = p.getActualMw() != null ? p.getActualMw() : BigDecimal.ZERO;
                // stack multiple items on the same point: subtract from current after (defaults to actual)
                BigDecimal currentAfter = p.getActualAfterMw() != null ? p.getActualAfterMw() : actual;
                BigDecimal after = currentAfter.subtract(execMw);
                if (after.compareTo(BigDecimal.ZERO) < 0) after = BigDecimal.ZERO;
                after = after.setScale(3, RoundingMode.HALF_UP);
                p.setActualAfterMw(after);
                VppLoadPoint upd = new VppLoadPoint();
                upd.setMeterId(item.getMeterId());
                upd.setTradeDate(plan.getTradeDate());
                upd.setPointIndex(item.getPointIndex());
                upd.setActualAfterMw(after);
                loadPointMapper.updateAfterMw(upd);
            }
        }
        controlMapper.batchInsertExecutions(execs);

        BigDecimal rate = BigDecimal.valueOf(ok * 100.0 / items.size()).setScale(2, RoundingMode.HALF_UP);
        plan.setStatus("DONE");
        plan.setSuccessRate(rate);
        plan.setUpdateBy(username);
        controlMapper.updatePlan(plan);

        // SIM: reflect dispatch onto linked devices (setpoint / SOC / run power)
        applySimDispatchToDevices(plan, items, username);

        settlementService.generateByPlan(planId);
        return execs.size();
    }

    /**
     * After SIM dispatch: bump AC setpoint, discharge SOC, lower running power, mark CTRL.
     */
    private void applySimDispatchToDevices(VppControlPlan plan, List<VppControlPlanItem> items, String username)
    {
        if (items == null || items.isEmpty())
        {
            return;
        }
        java.util.Set<Long> meterIds = new java.util.LinkedHashSet<>();
        BigDecimal sumTarget = BigDecimal.ZERO;
        int n = 0;
        for (VppControlPlanItem item : items)
        {
            if (item.getMeterId() != null)
            {
                meterIds.add(item.getMeterId());
            }
            if (item.getTargetDownMw() != null)
            {
                sumTarget = sumTarget.add(item.getTargetDownMw());
                n++;
            }
        }
        BigDecimal avgTarget = n > 0
            ? sumTarget.divide(BigDecimal.valueOf(n), 3, RoundingMode.HALF_UP)
            : BigDecimal.ZERO;

        // 与详情「参与设备」一致：devices:CODE1,CODE2;方案说明… → 只取分号前的编码
        Set<String> codeFilter = new LinkedHashSet<>(parseDeviceCodesFromRemark(plan.getRemark()));

        String stamp = new SimpleDateFormat("MM-dd HH:mm").format(new Date());
        for (Long meterId : meterIds)
        {
            List<VppDevice> devices = deviceMapper.selectByMeterId(meterId);
            if (devices == null || devices.isEmpty())
            {
                continue;
            }
            for (VppDevice d : devices)
            {
                if (!codeFilter.isEmpty() && (d.getDeviceCode() == null || !codeFilter.contains(d.getDeviceCode())))
                {
                    continue;
                }
                String type = d.getResourceType() != null ? d.getResourceType() : "";
                d.setRunStatus("CTRL");
                d.setUpdateBy(username);

                if ("LOAD".equals(type) || "CHARGE".equals(type))
                {
                    BigDecimal sp = d.getSetpointDefault() != null ? d.getSetpointDefault() : new BigDecimal("26");
                    BigDecimal max = d.getSetpointMax() != null ? d.getSetpointMax() : new BigDecimal("28");
                    BigDecimal next = sp.add(new BigDecimal("1.0"));
                    if (next.compareTo(max) > 0)
                    {
                        next = max;
                    }
                    if ("LOAD".equals(type))
                    {
                        d.setSetpointDefault(next);
                    }
                    BigDecimal rated = d.getRatedMw() != null ? d.getRatedMw() : BigDecimal.ZERO;
                    BigDecimal down = avgTarget.min(d.getMaxDownMw() != null ? d.getMaxDownMw() : avgTarget);
                    BigDecimal power = rated.subtract(down);
                    if (power.compareTo(BigDecimal.ZERO) < 0)
                    {
                        power = BigDecimal.ZERO;
                    }
                    d.setSimPowerMw(power.setScale(3, RoundingMode.HALF_UP));
                    d.setRemark("SIM\u4e0b\u53d1 " + stamp + " \u9650\u529f/\u8c03\u6e29");
                }
                else if ("STORAGE".equals(type))
                {
                    BigDecimal soc = d.getSocPct() != null ? d.getSocPct() : new BigDecimal("70");
                    BigDecimal min = d.getSocMinPct() != null ? d.getSocMinPct() : new BigDecimal("20");
                    BigDecimal next = soc.subtract(new BigDecimal("5"));
                    if (next.compareTo(min) < 0)
                    {
                        next = min;
                    }
                    d.setSocPct(next);
                    BigDecimal discharge = avgTarget.min(d.getMaxDownMw() != null ? d.getMaxDownMw() : avgTarget);
                    d.setSimPowerMw(discharge.setScale(3, RoundingMode.HALF_UP));
                    d.setRemark("SIM\u4e0b\u53d1 " + stamp + " \u653e\u7535 SOC->" + next.stripTrailingZeros().toPlainString() + "%");
                }
                else if ("PV".equals(type))
                {
                    BigDecimal rated = d.getRatedMw() != null ? d.getRatedMw() : BigDecimal.ZERO;
                    BigDecimal curt = avgTarget.min(rated.multiply(new BigDecimal("0.3")));
                    BigDecimal power = rated.subtract(curt);
                    if (power.compareTo(BigDecimal.ZERO) < 0)
                    {
                        power = BigDecimal.ZERO;
                    }
                    d.setSimPowerMw(power.setScale(3, RoundingMode.HALF_UP));
                    d.setRemark("SIM\u4e0b\u53d1 " + stamp + " \u9650\u53d1");
                }
                else
                {
                    d.setRemark("SIM\u4e0b\u53d1 " + stamp);
                }
                deviceMapper.updateVppDevice(d);
            }
        }
    }

    @Override
    public List<VppControlExecution> selectExecutionList(VppControlExecution query)
    {
        return controlMapper.selectExecutionList(query);
    }

    @Override
    /** 成绩单：计划 + 逐点执行明细 + 汇总指标 + 结算 + 碳减排，供前端一步展示 */
    public Map<String, Object> selectPlanReport(Long planId)
    {
        VppControlPlan plan = controlMapper.selectPlanById(planId);
        if (plan == null)
        {
            throw new ServiceException("调控计划不存在");
        }
        // 富化 demandNo / demandTitle / schemeName（这三个不在 vpp_control_plan 表里）
        fillBuildNote(plan);

        VppControlExecution eq = new VppControlExecution();
        eq.setPlanId(planId);
        List<VppControlExecution> execs = controlMapper.selectExecutionList(eq);
        List<VppControlExecution> rows = execs == null ? new ArrayList<>() : new ArrayList<>(execs);
        rows.sort(Comparator.comparing(
            VppControlExecution::getPointIndex, Comparator.nullsLast(Comparator.naturalOrder())));

        List<Map<String, Object>> execList = new ArrayList<>();
        BigDecimal sumTarget = BigDecimal.ZERO;
        BigDecimal sumExec = BigDecimal.ZERO;
        java.util.Set<Integer> pointSet = new java.util.HashSet<>();
        Set<Long> meterIds = new LinkedHashSet<>();
        List<String> meterNames = new ArrayList<>();
        // 逐点聚合：TreeMap 保证按 pointIndex 升序
        TreeMap<Integer, CurvePoint> curveAgg = new TreeMap<>();
        // 负荷曲线按户号缓存一整天 96 点，绝不在点位循环里逐点查库
        Map<Long, Map<Integer, VppLoadPoint>> dailyCache = new HashMap<>();
        for (VppControlExecution exec : rows)
        {
            BigDecimal t = nvl(exec.getTargetDownMw()).setScale(3, RoundingMode.HALF_UP);
            BigDecimal e = nvl(exec.getExecDownMw()).setScale(3, RoundingMode.HALF_UP);
            sumTarget = sumTarget.add(t);
            sumExec = sumExec.add(e);
            if (exec.getPointIndex() != null)
            {
                pointSet.add(exec.getPointIndex());
            }
            if (exec.getMeterId() != null && meterIds.add(exec.getMeterId())
                && StringUtils.isNotEmpty(exec.getMeterName()))
            {
                meterNames.add(exec.getMeterName());
            }

            // 调控前/后负荷：actualMw = 调控前基线，actualAfterMw = dispatchSim 回写后的值。
            // 查不到曲线就置 null（前端显示「—」），不补 0 —— 补 0 会让"调控前后对照图"看起来像削到 0。
            VppLoadPoint lp = null;
            if (exec.getMeterId() != null && exec.getPointIndex() != null)
            {
                Map<Integer, VppLoadPoint> daily = dailyCache.computeIfAbsent(
                    exec.getMeterId(), k -> indexDaily(loadPointMapper.selectDaily(k, plan.getTradeDate())));
                lp = daily.get(exec.getPointIndex());
            }
            BigDecimal beforeMw = lp == null || lp.getActualMw() == null
                ? null : lp.getActualMw().setScale(3, RoundingMode.HALF_UP);
            BigDecimal afterMw = lp == null || lp.getActualAfterMw() == null
                ? null : lp.getActualAfterMw().setScale(3, RoundingMode.HALF_UP);

            if (exec.getPointIndex() != null)
            {
                CurvePoint agg = curveAgg.computeIfAbsent(exec.getPointIndex(), k -> new CurvePoint());
                agg.target = agg.target.add(t);
                agg.exec = agg.exec.add(e);
                // 只累加真实有曲线的户号：一个都没有时保持 null，
                // 不能退化成 0 —— 前端会把 0 画成一条贴地的线，比断线更难看
                if (beforeMw != null)
                {
                    agg.before = agg.before.add(beforeMw);
                    agg.beforeCount++;
                }
                if (afterMw != null)
                {
                    agg.after = agg.after.add(afterMw);
                    agg.afterCount++;
                }
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("pointIndex", exec.getPointIndex());
            row.put("pointTime", exec.getPointIndex() == null ? null : pointLabel(exec.getPointIndex()));
            row.put("meterId", exec.getMeterId());
            row.put("meterName", exec.getMeterName());
            row.put("targetDownMw", t);
            row.put("execDownMw", e);
            row.put("beforeMw", beforeMw);
            row.put("afterMw", afterMw);
            row.put("resultTag", exec.getResultTag());
            execList.add(row);
        }

        // 园区级折线：同一时刻多户号求和，前端直接用，不用自己在前端聚合
        List<Map<String, Object>> curve = new ArrayList<>();
        for (Map.Entry<Integer, CurvePoint> entry : curveAgg.entrySet())
        {
            Integer point = entry.getKey();
            CurvePoint agg = entry.getValue();
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("pointIndex", point);
            c.put("pointTime", pointLabel(point));
            c.put("beforeMw", agg.beforeCount == 0 ? null : agg.before.setScale(3, RoundingMode.HALF_UP));
            c.put("afterMw", agg.afterCount == 0 ? null : agg.after.setScale(3, RoundingMode.HALF_UP));
            c.put("targetMw", agg.target.setScale(3, RoundingMode.HALF_UP));
            c.put("execMw", agg.exec.setScale(3, RoundingMode.HALF_UP));
            curve.add(c);
        }

        // 真实点位跨度：同一时刻可能被多个户号占用，取 distinct pointIndex 而非记录条数
        int pointCount = pointSet.isEmpty() ? 1 : pointSet.size();
        BigDecimal pc = BigDecimal.valueOf(pointCount);

        // 单点口径：目标/实际都折算成"同一时刻的总下调功率"，
        // 与需求页填写的削峰目标同量纲可比（否则需求页显示 1.25、成绩单显示 15 会被质疑）
        BigDecimal targetMw = sumTarget.divide(pc, 3, RoundingMode.HALF_UP);
        BigDecimal execMw = sumExec.divide(pc, 3, RoundingMode.HALF_UP);
        // 总电量仍按逐点累计（每点 15 分钟），与结算、碳排口径同源
        BigDecimal execMwh = sumExec.multiply(QUARTER).setScale(3, RoundingMode.HALF_UP);
        // 点位达成率（条数口径）：只取计划落库的 successRate，null 就是 null。
        // 不回退到电量口径计算，否则同一字段语义会随计划状态漂移（已下发=条数、未下发=电量）。
        BigDecimal successRate = plan.getSuccessRate() == null
            ? null : plan.getSuccessRate().setScale(2, RoundingMode.HALF_UP);

        BigDecimal incentive = BigDecimal.ZERO;
        BigDecimal penalty = BigDecimal.ZERO;
        BigDecimal net = BigDecimal.ZERO;
        // 结算单价：优先用结算明细里落库的单价（结算当时的价格），没有再取当前结算参数
        BigDecimal incentivePrice = null;
        BigDecimal penaltyPrice = null;
        List<Map<String, Object>> settleItems = new ArrayList<>();
        VppSettlementItem sq = new VppSettlementItem();
        sq.setPlanId(planId);
        List<VppSettlementItem> settles = settlementService.selectList(sq);
        if (settles != null)
        {
            for (VppSettlementItem item : settles)
            {
                incentive = incentive.add(nvl(item.getIncentiveAmount()));
                penalty = penalty.add(nvl(item.getPenaltyAmount()));
                net = net.add(nvl(item.getNetAmount()));
                if (incentivePrice == null && item.getIncentivePrice() != null)
                {
                    incentivePrice = item.getIncentivePrice();
                }
                if (penaltyPrice == null && item.getPenaltyPrice() != null)
                {
                    penaltyPrice = item.getPenaltyPrice();
                }

                Map<String, Object> row = new LinkedHashMap<>();
                row.put("settleId", item.getSettleId());
                row.put("meterId", item.getMeterId());
                row.put("meterName", item.getMeterName());
                row.put("customerName", item.getCustomerName());
                row.put("targetMwh", scale3(item.getTargetMwh()));
                row.put("execMwh", scale3(item.getExecMwh()));
                row.put("incentiveAmount", scale2(item.getIncentiveAmount()));
                row.put("penaltyAmount", scale2(item.getPenaltyAmount()));
                row.put("netAmount", scale2(item.getNetAmount()));
                settleItems.add(row);
            }
        }

        // 排放因子取全系统唯一入口（sys_config vpp.carbon.factor，缺省 0.5703），
        // 与碳排页同源，避免成绩单和碳排页对不上
        BigDecimal factor = carbonFactor.factor();
        BigDecimal reduceTco2 = execMwh.multiply(factor).setScale(3, RoundingMode.HALF_UP);

        // 调控时段：vpp_control_plan 表无 start/end_point 列，从执行明细首尾点位反推；
        // 未下发时没有执行记录，回退到计划明细的点位跨度
        Integer startPoint = rows.isEmpty() ? null : rows.get(0).getPointIndex();
        Integer endPoint = rows.isEmpty() ? null : rows.get(rows.size() - 1).getPointIndex();
        if (startPoint == null || endPoint == null)
        {
            List<VppControlPlanItem> planItems = controlMapper.selectPlanItems(planId);
            int lo = Integer.MAX_VALUE;
            int hi = Integer.MIN_VALUE;
            if (planItems != null)
            {
                for (VppControlPlanItem item : planItems)
                {
                    if (item.getPointIndex() == null) continue;
                    lo = Math.min(lo, item.getPointIndex());
                    hi = Math.max(hi, item.getPointIndex());
                }
            }
            if (lo <= hi)
            {
                startPoint = startPoint == null ? lo : startPoint;
                endPoint = endPoint == null ? hi : endPoint;
            }
        }
        int sp = startPoint == null ? 72 : startPoint;
        int ep = endPoint == null ? 83 : endPoint;

        // 未下发时没有执行记录，户号集合回退到计划明细，保证光伏/消纳口径仍可算
        if (meterIds.isEmpty())
        {
            List<VppControlPlanItem> planItems = controlMapper.selectPlanItems(planId);
            if (planItems != null)
            {
                for (VppControlPlanItem item : planItems)
                {
                    if (item.getMeterId() != null)
                    {
                        meterIds.add(item.getMeterId());
                    }
                }
            }
        }

        Map<String, Object> planMap = new LinkedHashMap<>();
        planMap.put("planId", plan.getPlanId());
        planMap.put("planNo", plan.getPlanNo());
        planMap.put("planName", plan.getPlanName());
        planMap.put("tradeDate", plan.getTradeDate() == null
            ? null : new SimpleDateFormat("yyyy-MM-dd").format(plan.getTradeDate()));
        planMap.put("status", plan.getStatus());
        planMap.put("successRate", successRate);
        planMap.put("demandId", plan.getDemandId());
        planMap.put("demandNo", plan.getDemandNo());
        planMap.put("demandTitle", plan.getDemandTitle());
        planMap.put("schemeName", plan.getSchemeName());
        // 分摊模式：表上无此列，按 demand → scheme 反查，查不到为 null
        planMap.put("allocMode", resolveAllocMode(plan));
        planMap.put("meterCount", meterIds.size());
        planMap.put("meterNames", String.join("、", meterNames));
        planMap.put("startPoint", sp);
        planMap.put("endPoint", ep);
        planMap.put("startTime", pointLabel(sp));
        planMap.put("endTime", pointLabel(ep));

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("targetMw", targetMw);
        summary.put("execMw", execMw);
        summary.put("execMwh", execMwh);
        summary.put("successRate", successRate);
        summary.put("achieveRate", achieveRate(execMw, targetMw));
        summary.put("pointCount", pointCount);
        // 点位达成率的分子分母（条数口径：SUCCESS 条数 / 总条数），供前端直接渲染不用自算
        int okPoints = 0;
        for (VppControlExecution exec : rows)
        {
            if ("SUCCESS".equals(exec.getResultTag()))
            {
                okPoints++;
            }
        }
        summary.put("okPoints", okPoints);
        summary.put("totalPoints", rows.size());

        Map<String, Object> settlement = new LinkedHashMap<>();
        // 电量必须用逐点累加值 ×0.25，与 execMwh、结算表 target_mwh/exec_mwh 及 items[] 分户明细同源；
        // 若用单点平均的 targetMw 会导致目标电量被缩小 pointCount 倍，且明细各行相加 ≠ 合计
        settlement.put("targetMwh", scale3(sumTarget.multiply(QUARTER)));
        settlement.put("execMwh", execMwh);
        settlement.put("incentiveAmount", incentive.setScale(2, RoundingMode.HALF_UP));
        settlement.put("penaltyAmount", penalty.setScale(2, RoundingMode.HALF_UP));
        settlement.put("netAmount", net.setScale(2, RoundingMode.HALF_UP));
        settlement.put("itemCount", settles == null ? 0 : settles.size());
        // 结算单价（元/MWh）：没有明细时回退当前结算参数；再取不到就是 null（不臆造）
        if (incentivePrice == null)
        {
            incentivePrice = parsePriceOrNull(settlementMapper.selectConfigValue("vpp.incentive.price"));
        }
        if (penaltyPrice == null)
        {
            penaltyPrice = parsePriceOrNull(settlementMapper.selectConfigValue("vpp.penalty.price"));
        }
        settlement.put("incentivePrice", incentivePrice == null ? null : scale2(incentivePrice));
        settlement.put("penaltyPrice", penaltyPrice == null ? null : scale2(penaltyPrice));
        settlement.put("items", settleItems);

        // 两本碳账：「这一次」的实测减排 + 「若坚持做」的月度外推
        BigDecimal monthReduceTco2 = reduceTco2.multiply(WORKDAYS_PER_MONTH).setScale(3, RoundingMode.HALF_UP);
        Map<String, Object> monthly = new LinkedHashMap<>();
        monthly.put("workdays", WORKDAYS_PER_MONTH.intValue());
        monthly.put("monthReduceTco2", monthReduceTco2);
        monthly.put("monthNetAmount", net.multiply(WORKDAYS_PER_MONTH).setScale(2, RoundingMode.HALF_UP));
        monthly.put("monthTreeCount", treeCount(monthReduceTco2));
        // 前端据此打「外推估算」标签，别把外推值当实测值讲
        monthly.put("extrapolated", Boolean.TRUE);

        Map<String, Object> carbon = new LinkedHashMap<>();
        carbon.put("reduceTco2", reduceTco2);
        carbon.put("treeCount", treeCount(reduceTco2));
        carbon.put("factor", factor);
        carbon.put("factorUnit", VppCarbonFactor.FACTOR_UNIT);
        carbon.put("factorSource", VppCarbonFactor.FACTOR_SOURCE);
        carbon.put("monthly", monthly);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("plan", planMap);
        out.put("executions", execList);
        out.put("summary", summary);
        out.put("settlement", settlement);
        out.put("carbon", carbon);
        out.put("curve", curve);
        out.put("pv", buildPvSection(plan, meterIds, rows, sp, ep));
        return out;
    }

    /**
     * 同一需求的策略对照。只读取已有计划，并从同一份成绩单汇总字段取值，
     * 让均衡、储能优先、电价加权等策略可以在同一页面复核。
     */
    @Override
    public Map<String, Object> selectPlanComparison(Long planId)
    {
        VppControlPlan current = controlMapper.selectPlanById(planId);
        if (current == null)
        {
            throw new ServiceException("调控计划不存在");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("planId", planId);
        out.put("demandId", current.getDemandId());
        List<Map<String, Object>> rows = new ArrayList<>();
        if (current.getDemandId() != null)
        {
            VppControlPlan query = new VppControlPlan();
            query.setDemandId(current.getDemandId());
            List<VppControlPlan> plans = controlMapper.selectPlanList(query);
            if (plans != null)
            {
                int count = 0;
                for (VppControlPlan candidate : plans)
                {
                    if (candidate.getPlanId() == null || count >= 8)
                    {
                        break;
                    }
                    Map<String, Object> report = selectPlanReport(candidate.getPlanId());
                    Map<String, Object> plan = castMap(report.get("plan"));
                    Map<String, Object> summary = castMap(report.get("summary"));
                    Map<String, Object> settlement = castMap(report.get("settlement"));
                    Map<String, Object> carbon = castMap(report.get("carbon"));
                    Map<String, Object> pv = castMap(report.get("pv"));
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("planId", plan.get("planId"));
                    row.put("planNo", plan.get("planNo"));
                    row.put("planName", plan.get("planName"));
                    row.put("schemeName", plan.get("schemeName"));
                    row.put("allocMode", plan.get("allocMode"));
                    row.put("status", plan.get("status"));
                    row.put("targetMw", summary.get("targetMw"));
                    row.put("execMw", summary.get("execMw"));
                    row.put("execMwh", summary.get("execMwh"));
                    row.put("achieveRate", summary.get("achieveRate"));
                    row.put("successRate", summary.get("successRate"));
                    row.put("netAmount", settlement.get("netAmount"));
                    row.put("reduceTco2", carbon.get("reduceTco2"));
                    row.put("consumeMwh", pv.get("consumeMwh"));
                    row.put("curtailMwh", pv.get("curtailMwh"));
                    rows.add(row);
                    count++;
                }
            }
        }
        out.put("rows", rows);
        out.put("sameDemand", rows.size() > 1);
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object value)
    {
        return value instanceof Map ? (Map<String, Object>) value : java.util.Collections.emptyMap();
    }

    /**
     * 成绩单折线的逐点聚合容器（园区口径：同一时刻多户号求和）。
     * before/after 单独记数，用来区分「该点真的没有负荷曲线」和「负荷就是 0」——
     * 前者必须给 null（前端断线），给 0 会画出一条贴地的假线。
     */
    private static class CurvePoint
    {
        BigDecimal target = BigDecimal.ZERO;
        BigDecimal exec = BigDecimal.ZERO;
        BigDecimal before = BigDecimal.ZERO;
        BigDecimal after = BigDecimal.ZERO;
        int beforeCount = 0;
        int afterCount = 0;
    }

    /** 把一天的 96 点负荷按 pointIndex 建索引，供逐点取用（一天只查一次库） */
    private static Map<Integer, VppLoadPoint> indexDaily(List<VppLoadPoint> points)
    {
        Map<Integer, VppLoadPoint> idx = new HashMap<>();
        if (points == null)
        {
            return idx;
        }
        for (VppLoadPoint p : points)
        {
            if (p.getPointIndex() != null)
            {
                idx.put(p.getPointIndex(), p);
            }
        }
        return idx;
    }

    /** 解析 sys_config 里的单价；为空或非法一律返回 null（不臆造价格） */
    private static BigDecimal parsePriceOrNull(String raw)
    {
        if (StringUtils.isEmpty(raw))
        {
            return null;
        }
        try
        {
            return new BigDecimal(raw.trim());
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /**
     * 消纳电量与限发电量：本计划涉及的户号里资源类型为 PV 的部分。
     * 限发 = Σ(光伏户号执行下调 MW) × 0.25h；
     * 消纳 = 窗口内光伏实际发电电量 − 限发电量（拿不到负荷曲线时只给限发，消纳置 null）。
     * 没有光伏户号时返回 hasPv:false，不硬编 0。
     */
    private Map<String, Object> buildPvSection(VppControlPlan plan, Set<Long> meterIds,
        List<VppControlExecution> rows, int start, int end)
    {
        Map<String, Object> pv = new LinkedHashMap<>();
        Set<Long> pvMeters = new LinkedHashSet<>();
        for (Long mid : meterIds)
        {
            if (mid == null)
            {
                continue;
            }
            VppMeter meter = meterMapper.selectVppMeterById(mid);
            if (meter != null && "PV".equals(meter.getResourceType()))
            {
                pvMeters.add(mid);
            }
        }
        if (pvMeters.isEmpty())
        {
            pv.put("hasPv", Boolean.FALSE);
            pv.put("pvMeterCount", Integer.valueOf(0));
            return pv;
        }

        // 限发电量：光伏户号被下调的部分即为被弃掉的绿电
        BigDecimal curtailMw = BigDecimal.ZERO;
        for (VppControlExecution exec : rows)
        {
            if (exec.getMeterId() != null && pvMeters.contains(exec.getMeterId()))
            {
                curtailMw = curtailMw.add(nvl(exec.getExecDownMw()));
            }
        }
        BigDecimal curtailMwh = curtailMw.multiply(QUARTER).setScale(3, RoundingMode.HALF_UP);

        // 窗口内光伏发电电量：取负荷曲线 actual_mw（调控前实际值）
        BigDecimal genMw = BigDecimal.ZERO;
        boolean hasCurve = false;
        for (Long mid : pvMeters)
        {
            List<VppLoadPoint> points = loadPointMapper.selectDaily(mid, plan.getTradeDate());
            if (points == null || points.isEmpty())
            {
                continue;
            }
            hasCurve = true;
            for (VppLoadPoint p : points)
            {
                Integer idx = p.getPointIndex();
                if (idx == null || idx < start || idx > end)
                {
                    continue;
                }
                genMw = genMw.add(nvl(p.getActualMw()));
            }
        }

        pv.put("hasPv", Boolean.TRUE);
        pv.put("pvMeterCount", Integer.valueOf(pvMeters.size()));
        pv.put("curtailMwh", curtailMwh);
        if (!hasCurve)
        {
            pv.put("consumeMwh", null);
            pv.put("note", "无光伏负荷曲线");
        }
        else
        {
            BigDecimal genMwh = genMw.multiply(QUARTER).setScale(3, RoundingMode.HALF_UP);
            BigDecimal consumeMwh = genMwh.subtract(curtailMwh);
            if (consumeMwh.compareTo(BigDecimal.ZERO) < 0)
            {
                consumeMwh = BigDecimal.ZERO;
            }
            pv.put("genMwh", genMwh);
            pv.put("consumeMwh", consumeMwh.setScale(3, RoundingMode.HALF_UP));
        }
        return pv;
    }

    /**
     * 计划的分摊模式：vpp_control_plan 表没有 alloc_mode 列（也不为此改表），
     * 所以反查 计划.demand_id → vpp_gov_demand.scheme_id → vpp_control_scheme.alloc_mode。
     * 任何一环查不到就返回 null。
     */
    private String resolveAllocMode(VppControlPlan plan)
    {
        if (StringUtils.isNotEmpty(plan.getAllocMode()))
        {
            return plan.getAllocMode();
        }
        if (plan.getDemandId() == null)
        {
            return null;
        }
        VppGovDemand demand = schemeMapper.selectDemandById(plan.getDemandId());
        if (demand == null || demand.getSchemeId() == null)
        {
            return null;
        }
        VppControlScheme scheme = schemeMapper.selectSchemeById(demand.getSchemeId());
        return scheme == null ? null : scheme.getAllocMode();
    }

    /** 目标达成率（电量口径）：ΣexecDownMw / ΣtargetDownMw × 100，保留 1 位；分母为 0 时返回 0 */
    private static BigDecimal achieveRate(BigDecimal execMw, BigDecimal targetMw)
    {
        BigDecimal target = nvl(targetMw);
        if (target.compareTo(BigDecimal.ZERO) <= 0)
        {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return nvl(execMw).multiply(new BigDecimal("100"))
            .divide(target, 1, RoundingMode.HALF_UP);
    }

    /** 96 点转时刻：72→18:00、83→20:45（与前端 pointToLabel 一致） */
    private static String pointLabel(int point)
    {
        int p = point < 0 ? 0 : (point > 95 ? 95 : point);
        return String.format("%02d:%02d", p / 4, (p % 4) * 15);
    }

    private static BigDecimal nvl(BigDecimal v)
    {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal scale2(BigDecimal v)
    {
        return nvl(v).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale3(BigDecimal v)
    {
        return nvl(v).setScale(3, RoundingMode.HALF_UP);
    }

    /** 等效植树棵数：tCO2 / 0.018 向下取整 */
    private static int treeCount(BigDecimal tco2)
    {
        BigDecimal v = tco2 == null ? BigDecimal.ZERO : tco2;
        if (v.compareTo(BigDecimal.ZERO) <= 0)
        {
            return 0;
        }
        // 与碳排页口径保持一致（Math.round 语义），避免同一份数据两处相差 1 棵
        return v.divide(TREE_TCO2, 0, RoundingMode.HALF_UP).intValue();
    }
}

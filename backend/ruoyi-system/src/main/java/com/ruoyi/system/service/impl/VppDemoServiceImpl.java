package com.ruoyi.system.service.impl;

import java.math.BigDecimal;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.system.domain.VppCustomer;
import com.ruoyi.system.domain.VppDevice;
import com.ruoyi.system.domain.VppMeter;
import com.ruoyi.system.mapper.VppCustomerMapper;
import com.ruoyi.system.mapper.VppDeviceMapper;
import com.ruoyi.system.mapper.VppMeterMapper;
import com.ruoyi.system.service.IVppDemoService;
import com.ruoyi.system.service.IVppLoadService;

/**
 * VPP-演示初始化：无数据时写入山西示例用户/户号，并为各户号生成当日 SIM 负荷。
 */
@Service
public class VppDemoServiceImpl implements IVppDemoService
{
    @Autowired
    private VppCustomerMapper customerMapper;

    @Autowired
    private VppMeterMapper meterMapper;

    @Autowired
    private VppDeviceMapper deviceMapper;

    @Autowired
    private IVppLoadService loadService;

    @Override
    @Transactional
    public Map<String, Object> initDemo(Date tradeDate, String username)
    {
        Date day = tradeDate != null ? tradeDate : DateUtils.getNowDate();
        int customerCreated = 0;
        int meterCreated = 0;
        int loadPoints = 0;

        List<VppCustomer> customers = customerMapper.selectVppCustomerList(new VppCustomer());
        if (customers == null || customers.isEmpty())
        {
            String[][] rows = {
                {"SX-TY-01", "\u592a\u539f\u5de5\u4e1a\u805a\u5408\u7528\u6237", "\u738b\u5de5", "13800001001", "\u592a\u539f\u5e02"},
                {"SX-DT-02", "\u5927\u540c\u50a8\u80fd\u8fd0\u8425\u7528\u6237", "\u674e\u5de5", "13800001002", "\u5927\u540c\u5e02"},
                {"SX-CZ-03", "\u957f\u6cbb\u5149\u4f0f\u56ed\u533a\u7528\u6237", "\u8d75\u5de5", "13800001003", "\u957f\u6cbb\u5e02"},
                {"SX-YC-04", "\u8fd0\u57ce\u5145\u7535\u8bbe\u65bd\u7528\u6237", "\u9648\u5de5", "13800001004", "\u8fd0\u57ce\u5e02"}
            };
            for (String[] r : rows)
            {
                VppCustomer c = new VppCustomer();
                c.setCustomerCode(r[0]);
                c.setCustomerName(r[1]);
                c.setContactName(r[2]);
                c.setContactPhone(r[3]);
                c.setOrgCode(r[4]);
                c.setStatus("0");
                c.setCreateBy(username);
                customerMapper.insertVppCustomer(c);
                customerCreated++;
            }
            customers = customerMapper.selectVppCustomerList(new VppCustomer());
        }

        List<VppMeter> meters = meterMapper.selectVppMeterList(new VppMeter());
        if (meters == null || meters.isEmpty())
        {
            Map<String, Long> codeToId = new HashMap<>();
            for (VppCustomer c : customers)
            {
                codeToId.put(c.getCustomerCode(), c.getCustomerId());
            }
            String[][] metersDef = {
                {"SX-TY-01", "M-TY-LOAD-01", "\u592a\u539f\u5de5\u4e1a\u8d1f\u8377", "LOAD", "1.250", "0.200", "0.350", "\u592a\u539f\u5e02\u4e07\u67cf\u6797\u533a"},
                {"SX-TY-01", "M-TY-COMM-01", "\u592a\u539f\u5546\u4e1a\u7efc\u5408\u4f53", "LOAD", "0.680", "0.080", "0.180", "\u592a\u539f\u5e02\u5c0f\u5e97\u533a"},
                {"SX-DT-02", "M-DT-ESS-01", "\u5927\u540c\u50a8\u80fd\u7535\u7ad9", "STORAGE", "0.500", "0.450", "0.450", "\u5927\u540c\u5e02\u4e91\u5188\u533a"},
                {"SX-CZ-03", "M-CZ-PV-01", "\u957f\u6cbb\u5206\u5e03\u5f0f\u5149\u4f0f", "PV", "0.860", "0.100", "0.050", "\u957f\u6cbb\u5e02\u6f5e\u5dde\u533a"},
                {"SX-YC-04", "M-YC-EV-01", "\u8fd0\u57ce\u5145\u7535\u8bbe\u65bd", "CHARGE", "0.420", "0.150", "0.280", "\u8fd0\u57ce\u5e02\u76d0\u6e56\u533a"},
                {"SX-TY-01", "M-TY-DC-01", "\u664b\u4e2d\u6570\u636e\u4e2d\u5fc3", "LOAD", "0.920", "0.050", "0.220", "\u664b\u4e2d\u5e02\u6986\u6b21\u533a"}
            };
            for (String[] r : metersDef)
            {
                Long cid = codeToId.get(r[0]);
                if (cid == null)
                {
                    continue;
                }
                VppMeter m = new VppMeter();
                m.setCustomerId(cid);
                m.setMeterNo(r[1]);
                m.setMeterName(r[2]);
                m.setResourceType(r[3]);
                m.setRatedMw(new BigDecimal(r[4]));
                m.setAggregateMw(new BigDecimal(r[4]));
                m.setMaxUpMw(new BigDecimal(r[5]));
                m.setMaxDownMw(new BigDecimal(r[6]));
                m.setResponseLevel("DAY_AHEAD");
                m.setAddress(r[7]);
                m.setStatus("0");
                m.setCreateBy(username);
                meterMapper.insertVppMeter(m);
                meterCreated++;
            }
            meters = meterMapper.selectVppMeterList(new VppMeter());
        }

        for (VppMeter m : meters)
        {
            loadPoints += loadService.generateSimLoad(m.getMeterId(), day);
        }

        int deviceCreated = ensureDemoDevices(meters, username);

        Map<String, Object> result = new HashMap<>();
        result.put("customerCreated", customerCreated);
        result.put("meterCreated", meterCreated);
        result.put("deviceCreated", deviceCreated);
        result.put("meterTotal", meters.size());
        result.put("loadPoints", loadPoints);
        result.put("tradeDate", DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD, day));
        return result;
    }

    /** Seed a few SIM devices under demo meters when empty */
    private int ensureDemoDevices(List<VppMeter> meters, String username)
    {
        int created = 0;
        Map<String, Long> noToId = new HashMap<>();
        for (VppMeter m : meters)
        {
            if (m.getMeterNo() != null)
            {
                noToId.put(m.getMeterNo(), m.getMeterId());
            }
        }
        Object[][] defs = {
            {"M-TY-LOAD-01", "DEV-TY-AC-01", "\u6559\u5b66\u697c\u4e2d\u592e\u7a7a\u8c03A", "LOAD", "AC_CENTRAL", "VRV-X", 4,
                "26", "24", "28", null, null, null, "0.320", "0.280", "0.050", "0.120", "\u4e3b\u6559\u5b66\u697c3F"},
            {"M-TY-COMM-01", "DEV-TY-AC-02", "\u5b9e\u9a8c\u697c\u5206\u4f53\u7a7a\u8c03\u7fa4", "LOAD", "AC_SPLIT", "KFR-35", 12,
                "25", "24", "28", null, null, null, "0.180", "0.150", "0.020", "0.080", "\u5b9e\u9a8c\u697c2-4F"},
            {"M-DT-ESS-01", "DEV-DT-ESS-01", "\u50a8\u80fd\u96c6\u88c5\u7bb1#1", "STORAGE", "ESS", "ESS-2MWh", 1,
                null, null, null, "2.000", "20", "72", "0.500", "0.000", "0.450", "0.450", "\u4e91\u5188\u7ad9\u533a"},
            {"M-YC-EV-01", "DEV-YC-EV-01", "\u505c\u8f66\u573a\u5145\u7535\u6869\u7fa4", "CHARGE", "EV_PILE", "DC-60kW", 8,
                null, null, null, null, null, null, "0.420", "0.300", "0.100", "0.250", "\u5357\u95e8\u505c\u8f66\u573a"},
            {"M-CZ-PV-01", "DEV-CZ-PV-01", "\u957f\u6cbb\u5c4b\u9876\u5149\u4f0f\u9635\u5217", "PV", "ROOFTOP_PV", "PV-860kW", 1,
                null, null, null, null, null, null, "0.860", "0.620", "0.100", "0.050", "\u6f5e\u5dde\u56ed\u533a\u5c4b\u9876"},
            {"M-TY-DC-01", "DEV-TY-DC-01", "\u673a\u623f\u7cbe\u5bc6\u7a7a\u8c03", "LOAD", "AC_CENTRAL", "CRAC-A", 2,
                "22", "20", "26", null, null, null, "0.220", "0.200", "0.020", "0.100", "\u664b\u4e2d\u6570\u636e\u4e2d\u5fc3"}
        };
        for (Object[] r : defs)
        {
            String meterNo = (String) r[0];
            String code = (String) r[1];
            Long meterId = noToId.get(meterNo);
            if (meterId == null)
            {
                continue;
            }
            if (deviceMapper.checkDeviceCodeUnique(code) != null)
            {
                continue;
            }
            VppDevice d = new VppDevice();
            d.setMeterId(meterId);
            d.setDeviceCode(code);
            d.setDeviceName((String) r[2]);
            d.setResourceType((String) r[3]);
            d.setDeviceSubtype((String) r[4]);
            d.setDeviceModel((String) r[5]);
            d.setDeviceCount((Integer) r[6]);
            d.setControlMode("REMOTE");
            if (r[7] != null) d.setSetpointDefault(new BigDecimal((String) r[7]));
            if (r[8] != null) d.setSetpointMin(new BigDecimal((String) r[8]));
            if (r[9] != null) d.setSetpointMax(new BigDecimal((String) r[9]));
            if (r[10] != null) d.setCapacityMwh(new BigDecimal((String) r[10]));
            if (r[11] != null) d.setSocMinPct(new BigDecimal((String) r[11]));
            if (r[12] != null) d.setSocPct(new BigDecimal((String) r[12]));
            d.setRatedMw(new BigDecimal((String) r[13]));
            d.setSimPowerMw(new BigDecimal((String) r[14]));
            d.setMaxUpMw(new BigDecimal((String) r[15]));
            d.setMaxDownMw(new BigDecimal((String) r[16]));
            d.setLocationNote((String) r[17]);
            d.setStatus("0");
            d.setRunStatus("IDLE");
            d.setRemark("\u6f14\u793a\u8bbe\u5907");
            d.setCreateBy(username);
            deviceMapper.insertVppDevice(d);
            created++;
        }
        return created;
    }
}

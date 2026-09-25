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
 * VPP-演示初始化：山西示例用户/户号（每类资源含原有+新增），并为各户号生成当日 SIM 负荷与演示设备。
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
        int customerCreated = ensureDemoCustomers(username);
        int meterCreated = ensureDemoMeters(username);
        List<VppMeter> meters = meterMapper.selectVppMeterList(new VppMeter());
        int loadPoints = 0;
        if (meters != null)
        {
            for (VppMeter m : meters)
            {
                loadPoints += loadService.generateSimLoad(m.getMeterId(), day);
            }
        }
        int deviceCreated = ensureDemoDevices(meters, username);

        Map<String, Object> result = new HashMap<>();
        result.put("customerCreated", customerCreated);
        result.put("meterCreated", meterCreated);
        result.put("deviceCreated", deviceCreated);
        result.put("meterTotal", meters == null ? 0 : meters.size());
        result.put("loadPoints", loadPoints);
        result.put("tradeDate", DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD, day));
        return result;
    }

    private int ensureDemoCustomers(String username)
    {
        int created = 0;
        String[][] rows = {
            {"SX-TY-01", "太原工业聚合用户", "王工", "13800001001", "太原市"},
            {"SX-DT-02", "大同储能运营用户", "李工", "13800001002", "大同市"},
            {"SX-CZ-03", "长治光伏园区用户", "赵工", "13800001003", "长治市"},
            {"SX-YC-04", "运城充电设施用户", "陈工", "13800001004", "运城市"}
        };
        for (String[] r : rows)
        {
            if (customerMapper.checkCustomerCodeUnique(r[0]) != null)
            {
                continue;
            }
            VppCustomer c = new VppCustomer();
            c.setCustomerCode(r[0]);
            c.setCustomerName(r[1]);
            c.setContactName(r[2]);
            c.setContactPhone(r[3]);
            c.setOrgCode(r[4]);
            c.setStatus("0");
            c.setCreateBy(username);
            customerMapper.insertVppCustomer(c);
            created++;
        }
        return created;
    }

    /**
     * 按户号编码补全演示户号：原有 6 条 + 每类资源再增 3 条（LOAD/PV/STORAGE/CHARGE 各 +3）。
     */
    private int ensureDemoMeters(String username)
    {
        int created = 0;
        List<VppCustomer> customers = customerMapper.selectVppCustomerList(new VppCustomer());
        Map<String, Long> codeToId = new HashMap<>();
        if (customers != null)
        {
            for (VppCustomer c : customers)
            {
                codeToId.put(c.getCustomerCode(), c.getCustomerId());
            }
        }
        // customerCode, meterNo, meterName, resourceType, rated, maxUp, maxDown, address, subtype, model, count
        String[][] metersDef = {
            // —— 原有 ——
            {"SX-TY-01", "M-TY-LOAD-01", "太原工业负荷", "LOAD", "1.250", "0.200", "0.350", "太原市万柏林区", "AC_CENTRAL", "VRV-X", "4"},
            {"SX-TY-01", "M-TY-COMM-01", "太原商业综合体", "LOAD", "0.680", "0.080", "0.180", "太原市小店区", "AC_SPLIT", "KFR-35", "12"},
            {"SX-DT-02", "M-DT-ESS-01", "大同储能电站", "STORAGE", "0.500", "0.450", "0.450", "大同市云冈区", "ESS", "ESS-2MWh", "1"},
            {"SX-CZ-03", "M-CZ-PV-01", "长治分布式光伏", "PV", "0.860", "0.100", "0.050", "长治市潞州区", "PV_ROOF", "PV-860kW", "1"},
            {"SX-YC-04", "M-YC-EV-01", "运城充电设施", "CHARGE", "0.420", "0.150", "0.280", "运城市盐湖区", "EV_PILE", "DC-60kW", "8"},
            {"SX-TY-01", "M-TY-DC-01", "晋中数据中心", "LOAD", "0.920", "0.050", "0.220", "晋中市榆次区", "AC_CENTRAL", "CRAC-A", "2"},
            // —— LOAD +3 ——
            {"SX-TY-01", "M-JZ-MALL-01", "晋中商业综合体", "LOAD", "0.540", "0.060", "0.160", "晋中市榆次区", "AC_CENTRAL", "VRV-M", "6"},
            {"SX-CZ-03", "M-LF-FACT-01", "临汾工业厂房", "LOAD", "0.780", "0.100", "0.240", "临汾市尧都区", "OTHER_LOAD", "IND-LINE", "3"},
            {"SX-DT-02", "M-YQ-OFF-01", "阳泉办公楼宇", "LOAD", "0.360", "0.040", "0.110", "阳泉市城区", "LIGHTING", "LED-B", "20"},
            // —— PV +3 ——
            {"SX-TY-01", "M-TY-PV-01", "太原屋顶光伏", "PV", "0.480", "0.060", "0.040", "太原市尖草坪区", "PV_ROOF", "PV-480kW", "1"},
            {"SX-DT-02", "M-DT-PV-01", "大同分布式光伏", "PV", "0.620", "0.080", "0.050", "大同市平城区", "PV_GROUND", "PV-620kW", "1"},
            {"SX-YC-04", "M-YC-PV-01", "运城光伏电站", "PV", "0.720", "0.090", "0.060", "运城市盐湖区", "PV_GROUND", "PV-720kW", "1"},
            // —— STORAGE +3 ——
            {"SX-TY-01", "M-TY-ESS-02", "太原储能站", "STORAGE", "0.400", "0.350", "0.350", "太原市杏花岭区", "ESS", "ESS-1.5MWh", "1"},
            {"SX-YC-04", "M-YC-ESS-01", "运城储能站", "STORAGE", "0.350", "0.300", "0.300", "运城市盐湖区", "ESS", "ESS-1.2MWh", "1"},
            {"SX-CZ-03", "M-JZ-ESS-01", "晋中储能站", "STORAGE", "0.280", "0.240", "0.240", "晋中市榆次区", "ESS", "ESS-1.0MWh", "1"},
            // —— CHARGE +3 ——
            {"SX-TY-01", "M-TY-EV-01", "太原充电站", "CHARGE", "0.360", "0.120", "0.220", "太原市迎泽区", "EV_STATION", "DC-120kW", "6"},
            {"SX-DT-02", "M-DT-EV-01", "大同充电枢纽", "CHARGE", "0.300", "0.100", "0.180", "大同市平城区", "EV_PILE", "DC-60kW", "10"},
            {"SX-CZ-03", "M-CZ-EV-01", "长治充电设施", "CHARGE", "0.260", "0.080", "0.150", "长治市潞州区", "EV_PILE", "AC-7kW", "16"}
        };
        for (String[] r : metersDef)
        {
            if (meterMapper.checkMeterNoUnique(r[1]) != null)
            {
                continue;
            }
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
            m.setDeviceSubtype(r[8]);
            m.setDeviceModel(r[9]);
            m.setDeviceCount(Integer.valueOf(r[10]));
            m.setControlMode("REMOTE");
            m.setStatus("0");
            m.setCreateBy(username);
            meterMapper.insertVppMeter(m);
            created++;
        }
        return created;
    }

    /** 每个演示户号补 1 台设备（已存在 device_code 则跳过） */
    private int ensureDemoDevices(List<VppMeter> meters, String username)
    {
        int created = 0;
        if (meters == null || meters.isEmpty())
        {
            return 0;
        }
        Map<String, Long> noToId = new HashMap<>();
        for (VppMeter m : meters)
        {
            if (m.getMeterNo() != null)
            {
                noToId.put(m.getMeterNo(), m.getMeterId());
            }
        }
        Object[][] defs = {
            // 原有
            {"M-TY-LOAD-01", "DEV-TY-AC-01", "教学楼中央空调A", "LOAD", "AC_CENTRAL", "VRV-X", 4,
                "26", "24", "28", null, null, null, "0.320", "0.280", "0.050", "0.120", "主教学楼3F"},
            {"M-TY-COMM-01", "DEV-TY-AC-02", "实验楼分体空调群", "LOAD", "AC_SPLIT", "KFR-35", 12,
                "25", "24", "28", null, null, null, "0.180", "0.150", "0.020", "0.080", "实验楼2-4F"},
            {"M-DT-ESS-01", "DEV-DT-ESS-01", "储能集装箱#1", "STORAGE", "ESS", "ESS-2MWh", 1,
                null, null, null, "2.000", "20", "72", "0.500", "0.000", "0.450", "0.450", "云冈站区"},
            {"M-YC-EV-01", "DEV-YC-EV-01", "停车场充电桩群", "CHARGE", "EV_PILE", "DC-60kW", 8,
                null, null, null, null, null, null, "0.420", "0.300", "0.100", "0.250", "南门停车场"},
            {"M-CZ-PV-01", "DEV-CZ-PV-01", "长治屋顶光伏阵列", "PV", "PV_ROOF", "PV-860kW", 1,
                null, null, null, null, null, null, "0.860", "0.620", "0.100", "0.050", "潞州园区屋顶"},
            {"M-TY-DC-01", "DEV-TY-DC-01", "机房精密空调", "LOAD", "AC_CENTRAL", "CRAC-A", 2,
                "22", "20", "26", null, null, null, "0.220", "0.200", "0.020", "0.100", "晋中数据中心"},
            // LOAD +3
            {"M-JZ-MALL-01", "DEV-JZ-AC-01", "晋中商场中央空调", "LOAD", "AC_CENTRAL", "VRV-M", 6,
                "26", "24", "28", null, null, null, "0.280", "0.240", "0.040", "0.100", "晋中商场B1-3F"},
            {"M-LF-FACT-01", "DEV-LF-LOAD-01", "临汾产线可调负荷", "LOAD", "OTHER_LOAD", "IND-LINE", 3,
                null, null, null, null, null, null, "0.400", "0.360", "0.050", "0.150", "临汾厂房A区"},
            {"M-YQ-OFF-01", "DEV-YQ-LIGHT-01", "阳泉办公照明回路", "LOAD", "LIGHTING", "LED-B", 20,
                null, null, null, null, null, null, "0.120", "0.100", "0.010", "0.050", "阳泉办公楼"},
            // PV +3
            {"M-TY-PV-01", "DEV-TY-PV-01", "太原屋顶光伏逆变器", "PV", "PV_ROOF", "PV-480kW", 1,
                null, null, null, null, null, null, "0.480", "0.350", "0.060", "0.040", "太原厂房屋顶"},
            {"M-DT-PV-01", "DEV-DT-PV-01", "大同地面光伏阵列", "PV", "PV_GROUND", "PV-620kW", 1,
                null, null, null, null, null, null, "0.620", "0.450", "0.080", "0.050", "大同光伏场"},
            {"M-YC-PV-01", "DEV-YC-PV-01", "运城光伏逆变器组", "PV", "PV_GROUND", "PV-720kW", 1,
                null, null, null, null, null, null, "0.720", "0.520", "0.090", "0.060", "运城光伏站"},
            // STORAGE +3
            {"M-TY-ESS-02", "DEV-TY-ESS-02", "太原储能集装箱", "STORAGE", "ESS", "ESS-1.5MWh", 1,
                null, null, null, "1.500", "20", "70", "0.400", "0.000", "0.350", "0.350", "太原储能仓"},
            {"M-YC-ESS-01", "DEV-YC-ESS-01", "运城储能机组", "STORAGE", "ESS", "ESS-1.2MWh", 1,
                null, null, null, "1.200", "20", "68", "0.350", "0.000", "0.300", "0.300", "运城储能站"},
            {"M-JZ-ESS-01", "DEV-JZ-ESS-01", "晋中储能柜组", "STORAGE", "ESS", "ESS-1.0MWh", 1,
                null, null, null, "1.000", "20", "65", "0.280", "0.000", "0.240", "0.240", "晋中园区储能"},
            // CHARGE +3
            {"M-TY-EV-01", "DEV-TY-EV-01", "太原快充桩群", "CHARGE", "EV_STATION", "DC-120kW", 6,
                null, null, null, null, null, null, "0.360", "0.260", "0.080", "0.180", "太原北站停车场"},
            {"M-DT-EV-01", "DEV-DT-EV-01", "大同充电枢纽桩", "CHARGE", "EV_PILE", "DC-60kW", 10,
                null, null, null, null, null, null, "0.300", "0.220", "0.060", "0.150", "大同枢纽站"},
            {"M-CZ-EV-01", "DEV-CZ-EV-01", "长治慢充桩群", "CHARGE", "EV_PILE", "AC-7kW", 16,
                null, null, null, null, null, null, "0.260", "0.180", "0.040", "0.120", "长治园区停车场"}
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
            d.setRemark("演示设备");
            d.setCreateBy(username);
            deviceMapper.insertVppDevice(d);
            created++;
        }
        return created;
    }
}

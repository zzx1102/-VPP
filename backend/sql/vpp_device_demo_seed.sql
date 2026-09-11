-- 写入约 5 台演示设备（依赖演示户号；户号不存在则该条自动跳过）
-- 同一 device_code 已存在则跳过，可重复执行
-- 请先执行 vpp_device_sim_fields.sql（或确认设备表已有 soc_pct / sim_power_mw / run_status）
-- 建议用 UTF-8：mysql --default-character-set=utf8mb4

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-TY-AC-01', '教学楼中央空调A', 'LOAD', 'AC_CENTRAL', 'VRV-X', 4,
       'REMOTE', 26.0, 24.0, 28.0, NULL, NULL, NULL,
       0.320, 0.280, 0.050, 0.120, '主教学楼3F', '演示空调', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-TY-LOAD-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-TY-AC-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-TY-AC-02', '实验楼分体空调群', 'LOAD', 'AC_SPLIT', 'KFR-35', 12,
       'REMOTE', 25.0, 24.0, 28.0, NULL, NULL, NULL,
       0.180, 0.150, 0.020, 0.080, '实验楼2-4F', '演示空调群', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-TY-COMM-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-TY-AC-02');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-DT-ESS-01', '储能集装箱#1', 'STORAGE', 'ESS', 'ESS-2MWh', 1,
       'REMOTE', NULL, NULL, NULL, 2.000, 20.0, 72.0,
       0.500, 0.000, 0.450, 0.450, '云冈站区', '演示储能', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-DT-ESS-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-DT-ESS-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-YC-EV-01', '停车场充电桩群', 'CHARGE', 'EV_PILE', 'DC-60kW', 8,
       'REMOTE', NULL, NULL, NULL, NULL, NULL, NULL,
       0.420, 0.300, 0.100, 0.250, '南门停车场', '演示充电', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-YC-EV-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-YC-EV-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-CZ-PV-01', '长治屋顶光伏阵列', 'PV', 'ROOFTOP_PV', 'PV-860kW', 1,
       'REMOTE', NULL, NULL, NULL, NULL, NULL, NULL,
       0.860, 0.620, 0.100, 0.050, '潞州园区屋顶', '演示光伏', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-CZ-PV-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-CZ-PV-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-TY-DC-01', '机房精密空调', 'LOAD', 'AC_CENTRAL', 'CRAC-A', 2,
       'REMOTE', 22.0, 20.0, 26.0, NULL, NULL, NULL,
       0.220, 0.200, 0.020, 0.100, '晋中数据中心', '演示机房', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-TY-DC-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-TY-DC-01');

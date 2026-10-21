-- ����ÿ����Դ���� 3 ������Ϊÿ���»��Ų� 1 ̨�豸�����ظ�ִ�У��Ѵ�����������
-- mysql --default-character-set=utf8mb4 < vpp_meter_device_extra_seed.sql

-- ========== LOAD +3 ==========
INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-JZ-MALL-01', '������ҵ�ۺ���', 'LOAD', 'AC_CENTRAL', 'VRV-M', 6,
       'REMOTE', 0.540, 0.540, 0.060, 0.160, 'DAY_AHEAD', '�������ܴ���', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-TY-01'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-JZ-MALL-01');

INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-LF-FACT-01', '�ٷڹ�ҵ����', 'LOAD', 'OTHER_LOAD', 'IND-LINE', 3,
       'REMOTE', 0.780, 0.780, 0.100, 0.240, 'DAY_AHEAD', '�ٷ���Ң����', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-CZ-03'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-LF-FACT-01');

INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-YQ-OFF-01', '��Ȫ�칫¥��', 'LOAD', 'LIGHTING', 'LED-B', 20,
       'REMOTE', 0.360, 0.360, 0.040, 0.110, 'DAY_AHEAD', '��Ȫ�г���', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-DT-02'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-YQ-OFF-01');

-- ========== PV +3 ==========
INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-TY-PV-01', '̫ԭ�ݶ����', 'PV', 'PV_ROOF', 'PV-480kW', 1,
       'REMOTE', 0.480, 0.480, 0.060, 0.040, 'DAY_AHEAD', '̫ԭ�м��ƺ��', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-TY-01'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-TY-PV-01');

INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-DT-PV-01', '��ͬ�ֲ�ʽ���', 'PV', 'PV_GROUND', 'PV-620kW', 1,
       'REMOTE', 0.620, 0.620, 0.080, 0.050, 'DAY_AHEAD', '��ͬ��ƽ����', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-DT-02'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-DT-PV-01');

INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-YC-PV-01', '�˳ǹ����վ', 'PV', 'PV_GROUND', 'PV-720kW', 1,
       'REMOTE', 0.720, 0.720, 0.090, 0.060, 'DAY_AHEAD', '�˳����κ���', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-YC-04'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-YC-PV-01');

-- ========== STORAGE +3 ==========
INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-TY-ESS-02', '̫ԭ����վ', 'STORAGE', 'ESS', 'ESS-1.5MWh', 1,
       'REMOTE', 0.400, 0.400, 0.350, 0.350, 'DAY_AHEAD', '̫ԭ���ӻ�����', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-TY-01'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-TY-ESS-02');

INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-YC-ESS-01', '�˳Ǵ���վ', 'STORAGE', 'ESS', 'ESS-1.2MWh', 1,
       'REMOTE', 0.350, 0.350, 0.300, 0.300, 'DAY_AHEAD', '�˳����κ���', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-YC-04'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-YC-ESS-01');

INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-JZ-ESS-01', '���д���վ', 'STORAGE', 'ESS', 'ESS-1.0MWh', 1,
       'REMOTE', 0.280, 0.280, 0.240, 0.240, 'DAY_AHEAD', '�������ܴ���', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-CZ-03'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-JZ-ESS-01');

-- ========== CHARGE +3 ==========
INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-TY-EV-01', '̫ԭ���վ', 'CHARGE', 'EV_STATION', 'DC-120kW', 6,
       'REMOTE', 0.360, 0.360, 0.120, 0.220, 'DAY_AHEAD', '̫ԭ��ӭ����', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-TY-01'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-TY-EV-01');

INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-DT-EV-01', '��ͬ�����Ŧ', 'CHARGE', 'EV_PILE', 'DC-60kW', 10,
       'REMOTE', 0.300, 0.300, 0.100, 0.180, 'DAY_AHEAD', '��ͬ��ƽ����', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-DT-02'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-DT-EV-01');

INSERT INTO vpp_meter (customer_id, meter_no, meter_name, resource_type, device_subtype, device_model, device_count,
  control_mode, rated_mw, aggregate_mw, max_up_mw, max_down_mw, response_level, address, status, create_by, create_time)
SELECT c.customer_id, 'M-CZ-EV-01', '���γ����ʩ', 'CHARGE', 'EV_PILE', 'AC-7kW', 16,
       'REMOTE', 0.260, 0.260, 0.080, 0.150, 'DAY_AHEAD', '������º����', '0', 'admin', NOW()
FROM vpp_customer c WHERE c.customer_code = 'SX-CZ-03'
AND NOT EXISTS (SELECT 1 FROM vpp_meter m WHERE m.meter_no = 'M-CZ-EV-01');

-- ========== ÿ���� 1 ̨�豸 ==========
INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-JZ-AC-01', '�����̳�����յ�', 'LOAD', 'AC_CENTRAL', 'VRV-M', 6,
       'REMOTE', 26.0, 24.0, 28.0, NULL, NULL, NULL,
       0.280, 0.240, 0.040, 0.100, '�����̳�B1-3F', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-JZ-MALL-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-JZ-AC-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-LF-LOAD-01', '�ٷڲ��߿ɵ�����', 'LOAD', 'OTHER_LOAD', 'IND-LINE', 3,
       'REMOTE', NULL, NULL, NULL, NULL, NULL, NULL,
       0.400, 0.360, 0.050, 0.150, '�ٷڳ���A��', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-LF-FACT-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-LF-LOAD-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-YQ-LIGHT-01', '��Ȫ�칫������·', 'LOAD', 'LIGHTING', 'LED-B', 20,
       'REMOTE', NULL, NULL, NULL, NULL, NULL, NULL,
       0.120, 0.100, 0.010, 0.050, '��Ȫ�칫¥', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-YQ-OFF-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-YQ-LIGHT-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-TY-PV-01', '̫ԭ�ݶ���������', 'PV', 'PV_ROOF', 'PV-480kW', 1,
       'REMOTE', NULL, NULL, NULL, NULL, NULL, NULL,
       0.480, 0.350, 0.060, 0.040, '̫ԭ�����ݶ�', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-TY-PV-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-TY-PV-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-DT-PV-01', '��ͬ����������', 'PV', 'PV_GROUND', 'PV-620kW', 1,
       'REMOTE', NULL, NULL, NULL, NULL, NULL, NULL,
       0.620, 0.450, 0.080, 0.050, '��ͬ�����', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-DT-PV-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-DT-PV-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-YC-PV-01', '�˳ǹ���������', 'PV', 'PV_GROUND', 'PV-720kW', 1,
       'REMOTE', NULL, NULL, NULL, NULL, NULL, NULL,
       0.720, 0.520, 0.090, 0.060, '�˳ǹ��վ', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-YC-PV-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-YC-PV-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-TY-ESS-02', '̫ԭ���ܼ�װ��', 'STORAGE', 'ESS', 'ESS-1.5MWh', 1,
       'REMOTE', NULL, NULL, NULL, 1.500, 20.0, 70.0,
       0.400, 0.000, 0.350, 0.350, '̫ԭ���ܲ�', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-TY-ESS-02'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-TY-ESS-02');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-YC-ESS-01', '�˳Ǵ��ܻ���', 'STORAGE', 'ESS', 'ESS-1.2MWh', 1,
       'REMOTE', NULL, NULL, NULL, 1.200, 20.0, 68.0,
       0.350, 0.000, 0.300, 0.300, '�˳Ǵ���վ', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-YC-ESS-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-YC-ESS-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-JZ-ESS-01', '���д��ܹ���', 'STORAGE', 'ESS', 'ESS-1.0MWh', 1,
       'REMOTE', NULL, NULL, NULL, 1.000, 20.0, 65.0,
       0.280, 0.000, 0.240, 0.240, '����԰������', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-JZ-ESS-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-JZ-ESS-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-TY-EV-01', '̫ԭ���׮Ⱥ', 'CHARGE', 'EV_STATION', 'DC-120kW', 6,
       'REMOTE', NULL, NULL, NULL, NULL, NULL, NULL,
       0.360, 0.260, 0.080, 0.180, '̫ԭ��վͣ����', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-TY-EV-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-TY-EV-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-DT-EV-01', '��ͬ�����Ŧ׮', 'CHARGE', 'EV_PILE', 'DC-60kW', 10,
       'REMOTE', NULL, NULL, NULL, NULL, NULL, NULL,
       0.300, 0.220, 0.060, 0.150, '��ͬ��Ŧվ', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-DT-EV-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-DT-EV-01');

INSERT INTO vpp_device (
  meter_id, device_code, device_name, resource_type, device_subtype, device_model, device_count,
  control_mode, setpoint_default, setpoint_min, setpoint_max, capacity_mwh, soc_min_pct, soc_pct,
  rated_mw, sim_power_mw, max_up_mw, max_down_mw, location_note, remark, status, run_status, create_by, create_time
)
SELECT m.meter_id, 'DEV-CZ-EV-01', '��������׮Ⱥ', 'CHARGE', 'EV_PILE', 'AC-7kW', 16,
       'REMOTE', NULL, NULL, NULL, NULL, NULL, NULL,
       0.260, 0.180, 0.040, 0.120, '����԰��ͣ����', '��ʾ�豸', '0', 'IDLE', 'admin', NOW()
FROM vpp_meter m WHERE m.meter_no = 'M-CZ-EV-01'
AND NOT EXISTS (SELECT 1 FROM vpp_device d WHERE d.device_code = 'DEV-CZ-EV-01');

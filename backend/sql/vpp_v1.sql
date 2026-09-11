-- 聚能云枢 V1 业务表 + 菜单（在已导入若依基础表之后执行）
-- 库：gatherenergy?vpp

-- ----------------------------
-- 品牌与角色微调
-- ----------------------------
UPDATE sys_dept SET dept_name = '聚能云枢' WHERE dept_id = 100;
UPDATE sys_user SET nick_name = '运营管理员' WHERE user_id = 1;
UPDATE sys_menu SET visible = '1', status = '1' WHERE menu_id = 4;
UPDATE sys_menu SET menu_name = '聚能云枢官网', visible = '1', status = '1' WHERE menu_id = 4;
-- 隐藏若依外链菜单
UPDATE sys_menu SET visible = '1', status = '1' WHERE menu_id = 4;
DELETE FROM sys_menu WHERE menu_id = 4;

INSERT INTO sys_config(config_name, config_key, config_value, config_type, create_by, create_time, remark)
SELECT '市场激励单价', 'vpp.incentive.price', '120', 'Y', 'admin', sysdate(), '元/MWh'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'vpp.incentive.price');

INSERT INTO sys_config(config_name, config_key, config_value, config_type, create_by, create_time, remark)
SELECT '市场偏差惩罚单价', 'vpp.penalty.price', '80', 'Y', 'admin', sysdate(), '元/MWh'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'vpp.penalty.price');

INSERT INTO sys_config(config_name, config_key, config_value, config_type, create_by, create_time, remark)
SELECT '基准电能量价格', 'vpp.base.price', '400', 'Y', 'admin', sysdate(), '元/MWh'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'vpp.base.price');

-- ----------------------------
-- 业务表
-- ----------------------------
DROP TABLE IF EXISTS vpp_settlement_item;
DROP TABLE IF EXISTS vpp_control_execution;
DROP TABLE IF EXISTS vpp_control_plan_item;
DROP TABLE IF EXISTS vpp_control_plan;
DROP TABLE IF EXISTS vpp_flex_item;
DROP TABLE IF EXISTS vpp_flex_declaration;
DROP TABLE IF EXISTS vpp_load_point;
DROP TABLE IF EXISTS vpp_meter;
DROP TABLE IF EXISTS vpp_customer;

CREATE TABLE vpp_customer (
  customer_id       bigint(20)      NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  customer_code     varchar(32)     NOT NULL COMMENT '用户编号',
  customer_name     varchar(50)     NOT NULL COMMENT '用户名称',
  contact_name      varchar(20)     DEFAULT '' COMMENT '联系人',
  contact_phone     varchar(11)     DEFAULT '' COMMENT '联系电话',
  org_code          varchar(32)     DEFAULT '' COMMENT '组织编码',
  status            char(1)         DEFAULT '0' COMMENT '状态（0正常 1停用）',
  remark            varchar(200)    DEFAULT NULL COMMENT '备注',
  create_by         varchar(64)     DEFAULT '' COMMENT '创建者',
  create_time       datetime        DEFAULT NULL COMMENT '创建时间',
  update_by         varchar(64)     DEFAULT '' COMMENT '更新者',
  update_time       datetime        DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (customer_id),
  UNIQUE KEY uk_customer_code (customer_code),
  UNIQUE KEY uk_contact_phone (contact_phone)
) ENGINE=InnoDB COMMENT='聚合电力用户';

CREATE TABLE vpp_meter (
  meter_id          bigint(20)      NOT NULL AUTO_INCREMENT COMMENT '户号ID',
  customer_id       bigint(20)      NOT NULL COMMENT '所属用户',
  meter_no          varchar(32)     NOT NULL COMMENT '户号编码',
  meter_name        varchar(32)     NOT NULL COMMENT '户号名称',
  resource_type     varchar(20)     NOT NULL COMMENT '资源类型 LOAD/PV/STORAGE/CHARGE',
  device_subtype    varchar(32)     DEFAULT '' COMMENT '设备细类',
  device_model      varchar(64)     DEFAULT '' COMMENT '设备型号',
  device_count      int(8)          DEFAULT 1 COMMENT '设备台数',
  control_mode      varchar(20)     DEFAULT 'REMOTE' COMMENT '控制方式 REMOTE/LOCAL/SEMI',
  setpoint_default  decimal(8,2)    DEFAULT NULL COMMENT '默认设定值(空调℃等)',
  setpoint_min      decimal(8,2)    DEFAULT NULL COMMENT '可调下限',
  setpoint_max      decimal(8,2)    DEFAULT NULL COMMENT '可调上限',
  capacity_mwh      decimal(12,3)   DEFAULT NULL COMMENT '储能容量MWh',
  soc_min_pct       decimal(6,2)    DEFAULT NULL COMMENT 'SOC下限%',
  location_note     varchar(100)    DEFAULT '' COMMENT '安装位置/楼层区域',
  device_detail     varchar(500)    DEFAULT '' COMMENT '设备补充说明',
  rated_mw          decimal(12,3)   DEFAULT 0 COMMENT '额定功率MW',
  aggregate_mw      decimal(12,3)   DEFAULT 0 COMMENT '聚合容量MW',
  max_up_mw         decimal(12,3)   DEFAULT 0 COMMENT '最大可上调MW',
  max_down_mw       decimal(12,3)   DEFAULT 0 COMMENT '最大可下调MW',
  response_level    varchar(20)     DEFAULT 'DAY_AHEAD' COMMENT '响应级别',
  address           varchar(100)    DEFAULT '' COMMENT '地址简述',
  status            char(1)         DEFAULT '0' COMMENT '状态（0正常 1停用）',
  create_by         varchar(64)     DEFAULT '' COMMENT '创建者',
  create_time       datetime        DEFAULT NULL COMMENT '创建时间',
  update_by         varchar(64)     DEFAULT '' COMMENT '更新者',
  update_time       datetime        DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (meter_id),
  UNIQUE KEY uk_meter_no (meter_no),
  KEY idx_meter_customer (customer_id)
) ENGINE=InnoDB COMMENT='户号资源';

CREATE TABLE vpp_load_point (
  id                bigint(20)      NOT NULL AUTO_INCREMENT,
  meter_id          bigint(20)      NOT NULL,
  trade_date        date            NOT NULL,
  point_index       int(4)          NOT NULL COMMENT '0-95',
  baseline_mw       decimal(12,3)   DEFAULT NULL,
  actual_mw         decimal(12,3)   NOT NULL DEFAULT 0,
  actual_after_mw   decimal(12,3)   DEFAULT NULL,
  source            varchar(20)     DEFAULT 'MANUAL',
  create_time       datetime        DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_load (meter_id, trade_date, point_index)
) ENGINE=InnoDB COMMENT='负荷96点';

CREATE TABLE vpp_flex_declaration (
  declaration_id    bigint(20)      NOT NULL AUTO_INCREMENT,
  meter_id          bigint(20)      NOT NULL,
  trade_date        date            NOT NULL,
  status            varchar(20)     DEFAULT 'DRAFT' COMMENT 'DRAFT/SUBMITTED',
  create_by         varchar(64)     DEFAULT '',
  create_time       datetime        DEFAULT NULL,
  update_by         varchar(64)     DEFAULT '',
  update_time       datetime        DEFAULT NULL,
  PRIMARY KEY (declaration_id),
  UNIQUE KEY uk_flex (meter_id, trade_date)
) ENGINE=InnoDB COMMENT='可调能力申报';

CREATE TABLE vpp_flex_item (
  item_id           bigint(20)      NOT NULL AUTO_INCREMENT,
  declaration_id    bigint(20)      NOT NULL,
  point_index       int(4)          NOT NULL,
  up_mw             decimal(12,3)   DEFAULT 0,
  down_mw           decimal(12,3)   DEFAULT 0,
  PRIMARY KEY (item_id),
  UNIQUE KEY uk_flex_item (declaration_id, point_index)
) ENGINE=InnoDB COMMENT='可调能力明细';

CREATE TABLE vpp_control_plan (
  plan_id           bigint(20)      NOT NULL AUTO_INCREMENT,
  plan_no           varchar(32)     NOT NULL,
  plan_name         varchar(50)     NOT NULL,
  trade_date        date            NOT NULL,
  direction         varchar(20)     DEFAULT 'DOWN',
  status            varchar(20)     DEFAULT 'DRAFT' COMMENT 'DRAFT/DISPATCHED/DONE/CANCELLED',
  success_rate      decimal(8,2)    DEFAULT NULL,
  remark            varchar(200)    DEFAULT NULL,
  create_by         varchar(64)     DEFAULT '',
  create_time       datetime        DEFAULT NULL,
  update_by         varchar(64)     DEFAULT '',
  update_time       datetime        DEFAULT NULL,
  PRIMARY KEY (plan_id),
  UNIQUE KEY uk_plan_no (plan_no)
) ENGINE=InnoDB COMMENT='调控计划';

CREATE TABLE vpp_control_plan_item (
  item_id           bigint(20)      NOT NULL AUTO_INCREMENT,
  plan_id           bigint(20)      NOT NULL,
  meter_id          bigint(20)      NOT NULL,
  device_id         bigint(20)      DEFAULT NULL COMMENT '设备ID，精确到设备时填写',
  point_index       int(4)          NOT NULL,
  target_down_mw    decimal(12,3)   NOT NULL DEFAULT 0,
  PRIMARY KEY (item_id),
  KEY idx_plan (plan_id),
  KEY idx_plan_item_device (device_id)
) ENGINE=InnoDB COMMENT='调控计划明细';

CREATE TABLE vpp_control_execution (
  exec_id           bigint(20)      NOT NULL AUTO_INCREMENT,
  plan_item_id      bigint(20)      NOT NULL,
  plan_id           bigint(20)      NOT NULL,
  meter_id          bigint(20)      NOT NULL,
  device_id         bigint(20)      DEFAULT NULL COMMENT '设备ID',
  point_index       int(4)          NOT NULL,
  target_down_mw    decimal(12,3)   DEFAULT 0,
  exec_down_mw      decimal(12,3)   DEFAULT 0,
  result_tag        varchar(20)     DEFAULT 'SUCCESS',
  create_time       datetime        DEFAULT NULL,
  PRIMARY KEY (exec_id),
  KEY idx_exec_plan (plan_id),
  KEY idx_exec_device (device_id)
) ENGINE=InnoDB COMMENT='调控执行结果';

CREATE TABLE vpp_settlement_item (
  settle_id         bigint(20)      NOT NULL AUTO_INCREMENT,
  trade_date        date            NOT NULL,
  customer_id       bigint(20)      NOT NULL,
  meter_id          bigint(20)      NOT NULL,
  plan_id           bigint(20)      DEFAULT NULL,
  target_mwh        decimal(12,3)   DEFAULT 0,
  exec_mwh          decimal(12,3)   DEFAULT 0,
  incentive_amount  decimal(12,2)   DEFAULT 0,
  penalty_amount    decimal(12,2)   DEFAULT 0,
  net_amount        decimal(12,2)   DEFAULT 0,
  incentive_price   decimal(12,2)   DEFAULT 0,
  penalty_price     decimal(12,2)   DEFAULT 0,
  create_time       datetime        DEFAULT NULL,
  PRIMARY KEY (settle_id),
  KEY idx_settle_date (trade_date)
) ENGINE=InnoDB COMMENT='收益结算明细';

-- ----------------------------
-- V1 菜单（directory / menu）
-- ----------------------------
-- 驾驶舱
INSERT INTO sys_menu VALUES('2000', '运营驾驶舱', '0', '0', 'cockpit', 'vpp/cockpit/index', '', 'Cockpit', 1, 0, 'C', '0', '0', 'vpp:cockpit:view', 'dashboard', 'admin', sysdate(), '', null, '深蓝驾驶舱');

-- 用户管理
INSERT INTO sys_menu VALUES('2100', '资源管理', '0', '1', 'resource', null, '', '', 1, 0, 'M', '0', '0', '', 'peoples', 'admin', sysdate(), '', null, '聚合用户与户号');
INSERT INTO sys_menu VALUES('2101', '聚合用户', '2100', '1', 'customer', 'vpp/customer/index', '', '', 1, 0, 'C', '0', '0', 'vpp:customer:list', 'user', 'admin', sysdate(), '', null, '聚合用户');
INSERT INTO sys_menu VALUES('2102', '户号资源', '2100', '2', 'meter', 'vpp/meter/index', '', '', 1, 0, 'C', '0', '0', 'vpp:meter:list', 'tree', 'admin', sysdate(), '', null, '户号资源');

INSERT INTO sys_menu VALUES('21010', '用户查询', '2101', '1', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:customer:query', '#', 'admin', sysdate(), '', null, '');
INSERT INTO sys_menu VALUES('21011', '用户新增', '2101', '2', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:customer:add', '#', 'admin', sysdate(), '', null, '');
INSERT INTO sys_menu VALUES('21012', '用户修改', '2101', '3', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:customer:edit', '#', 'admin', sysdate(), '', null, '');
INSERT INTO sys_menu VALUES('21013', '用户删除', '2101', '4', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:customer:remove', '#', 'admin', sysdate(), '', null, '');
INSERT INTO sys_menu VALUES('21020', '户号查询', '2102', '1', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:meter:query', '#', 'admin', sysdate(), '', null, '');
INSERT INTO sys_menu VALUES('21021', '户号新增', '2102', '2', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:meter:add', '#', 'admin', sysdate(), '', null, '');
INSERT INTO sys_menu VALUES('21022', '户号修改', '2102', '3', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:meter:edit', '#', 'admin', sysdate(), '', null, '');
INSERT INTO sys_menu VALUES('21023', '户号删除', '2102', '4', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:meter:remove', '#', 'admin', sysdate(), '', null, '');

-- 负荷
INSERT INTO sys_menu VALUES('2200', '负荷分析', '0', '2', 'load', null, '', '', 1, 0, 'M', '0', '0', '', 'chart', 'admin', sysdate(), '', null, '负荷曲线');
INSERT INTO sys_menu VALUES('2201', '单日曲线', '2200', '1', 'daily', 'vpp/load/daily', '', '', 1, 0, 'C', '0', '0', 'vpp:load:list', 'chart', 'admin', sysdate(), '', null, '单日曲线');
INSERT INTO sys_menu VALUES('2202', '多日对比', '2200', '2', 'compare', 'vpp/load/compare', '', '', 1, 0, 'C', '0', '0', 'vpp:load:list', 'chart', 'admin', sysdate(), '', null, '多日对比');

-- 可调
INSERT INTO sys_menu VALUES('2300', '可调能力', '0', '3', 'flex', null, '', '', 1, 0, 'M', '0', '0', '', 'edit', 'admin', sysdate(), '', null, '可调申报');
INSERT INTO sys_menu VALUES('2301', '能力汇总', '2300', '1', 'summary', 'vpp/flex/summary', '', '', 1, 0, 'C', '0', '0', 'vpp:flex:list', 'list', 'admin', sysdate(), '', null, '运营汇总');
INSERT INTO sys_menu VALUES('2302', '能力申报', '2300', '2', 'declare', 'vpp/flex/declare', '', '', 1, 0, 'C', '0', '0', 'vpp:flex:list', 'edit', 'admin', sysdate(), '', null, '申报编辑');

-- 调控
INSERT INTO sys_menu VALUES('2400', '调控管理', '0', '4', 'control', null, '', '', 1, 0, 'M', '0', '0', '', 'skill', 'admin', sysdate(), '', null, '调控');
INSERT INTO sys_menu VALUES('2401', '调控计划', '2400', '1', 'plan', 'vpp/control/plan', '', '', 1, 0, 'C', '0', '0', 'vpp:plan:list', 'form', 'admin', sysdate(), '', null, '调控计划');
INSERT INTO sys_menu VALUES('2402', '执行监控', '2400', '2', 'monitor', 'vpp/control/monitor', '', '', 1, 0, 'C', '0', '0', 'vpp:plan:list', 'eye-open', 'admin', sysdate(), '', null, '执行监控');

-- 收益
INSERT INTO sys_menu VALUES('2500', '收益测算', '0', '5', 'settle', 'vpp/settle/index', '', '', 1, 0, 'C', '0', '0', 'vpp:settle:list', 'money', 'admin', sysdate(), '', null, '收益测算');

-- 给超级管理员角色授权新菜单（role_id=1）
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, menu_id FROM sys_menu WHERE menu_id >= 2000 AND menu_id < 3000
AND NOT EXISTS (SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = sys_menu.menu_id);

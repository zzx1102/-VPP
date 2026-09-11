-- VPP 设备台账：户号 1 : N 设备（UTF-8）
-- 执行后：系统管理 → 角色，给相关角色勾选「设备台账」菜单；或依赖下方 role_menu 插入

CREATE TABLE IF NOT EXISTS vpp_device (
  device_id         bigint(20)      NOT NULL AUTO_INCREMENT COMMENT '设备ID',
  meter_id          bigint(20)      NOT NULL COMMENT '所属户号',
  device_code       varchar(32)     NOT NULL COMMENT '设备编码',
  device_name       varchar(64)     NOT NULL COMMENT '设备名称',
  resource_type     varchar(20)     NOT NULL COMMENT '资源类型 LOAD/PV/STORAGE/CHARGE',
  device_subtype    varchar(32)     DEFAULT '' COMMENT '设备细类',
  device_model      varchar(64)     DEFAULT '' COMMENT '设备型号',
  device_count      int(8)          DEFAULT 1 COMMENT '同类台数',
  control_mode      varchar(20)     DEFAULT 'REMOTE' COMMENT 'REMOTE/LOCAL/SEMI',
  setpoint_default  decimal(8,2)    DEFAULT NULL COMMENT '当前设定℃',
  setpoint_min      decimal(8,2)    DEFAULT NULL COMMENT '可调下限℃',
  setpoint_max      decimal(8,2)    DEFAULT NULL COMMENT '可调上限℃',
  capacity_mwh      decimal(12,3)   DEFAULT NULL COMMENT '储能容量MWh',
  soc_min_pct       decimal(6,2)    DEFAULT NULL COMMENT 'SOC下限%',
  rated_mw          decimal(12,3)   DEFAULT 0 COMMENT '额定功率MW',
  max_up_mw         decimal(12,3)   DEFAULT 0 COMMENT '最大可上调MW',
  max_down_mw       decimal(12,3)   DEFAULT 0 COMMENT '最大可下调MW',
  location_note     varchar(100)    DEFAULT '' COMMENT '安装位置',
  remark            varchar(500)    DEFAULT '' COMMENT '补充说明',
  status            char(1)         DEFAULT '0' COMMENT '0正常 1停用',
  create_by         varchar(64)     DEFAULT '' COMMENT '创建者',
  create_time       datetime        DEFAULT NULL COMMENT '创建时间',
  update_by         varchar(64)     DEFAULT '' COMMENT '更新者',
  update_time       datetime        DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (device_id),
  UNIQUE KEY uk_device_code (device_code),
  KEY idx_device_meter (meter_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='户号下属设备台账';

-- 菜单：资源管理(2100) 下「设备台账」
INSERT INTO sys_menu VALUES('2103', '设备台账', '2100', '3', 'device', 'vpp/device/index', '', '', 1, 0, 'C', '0', '0', 'vpp:device:list', 'server', 'admin', sysdate(), '', null, '户号一对多设备明细')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), component=VALUES(component), perms=VALUES(perms), order_num=VALUES(order_num), remark=VALUES(remark);

INSERT INTO sys_menu VALUES('21030', '设备查询', '2103', '1', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:device:query', '#', 'admin', sysdate(), '', null, '')
ON DUPLICATE KEY UPDATE perms=VALUES(perms);
INSERT INTO sys_menu VALUES('21031', '设备新增', '2103', '2', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:device:add', '#', 'admin', sysdate(), '', null, '')
ON DUPLICATE KEY UPDATE perms=VALUES(perms);
INSERT INTO sys_menu VALUES('21032', '设备修改', '2103', '3', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:device:edit', '#', 'admin', sysdate(), '', null, '')
ON DUPLICATE KEY UPDATE perms=VALUES(perms);
INSERT INTO sys_menu VALUES('21033', '设备删除', '2103', '4', '', '', '', '', 1, 0, 'F', '0', '0', 'vpp:device:remove', '#', 'admin', sysdate(), '', null, '')
ON DUPLICATE KEY UPDATE perms=VALUES(perms);

-- 超管 + 资源管理员角色
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 1, 2103 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=2103);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 1, 21030 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=21030);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 1, 21031 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=21031);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 1, 21032 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=21032);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 1, 21033 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=21033);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 102, 2103 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=102 AND menu_id=2103);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 102, 21030 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=102 AND menu_id=21030);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 102, 21031 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=102 AND menu_id=21031);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 102, 21032 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=102 AND menu_id=21032);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 102, 21033 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=102 AND menu_id=21033);
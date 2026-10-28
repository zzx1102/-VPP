-- Grid regulation demand + existing schemes (run after vpp_v1.sql)
-- DB: gatherenergy-vpp

CREATE TABLE IF NOT EXISTS vpp_control_scheme (
  scheme_id     bigint(20)    NOT NULL AUTO_INCREMENT,
  scheme_code   varchar(32)   NOT NULL,
  scheme_name   varchar(64)   NOT NULL,
  alloc_mode    varchar(32)   NOT NULL DEFAULT 'BALANCED' COMMENT 'BALANCED/INDUSTRY_FIRST/STORAGE_FIRST/CHARGE_FIRST/PRICE_WEIGHT/CONSUME_FIRST/AI_PPO',
  description   varchar(255)  DEFAULT '',
  status        char(1)       DEFAULT '0',
  create_by     varchar(64)   DEFAULT '',
  create_time   datetime      DEFAULT NULL,
  update_by     varchar(64)   DEFAULT '',
  update_time   datetime      DEFAULT NULL,
  PRIMARY KEY (scheme_id),
  UNIQUE KEY uk_scheme_code (scheme_code)
) ENGINE=InnoDB COMMENT='调控既有方案';

CREATE TABLE IF NOT EXISTS vpp_gov_demand (
  demand_id       bigint(20)    NOT NULL AUTO_INCREMENT,
  demand_no       varchar(32)   NOT NULL,
  title           varchar(100)  NOT NULL,
  trade_date      date          NOT NULL,
  start_point     int(4)        NOT NULL DEFAULT 72,
  end_point       int(4)        NOT NULL DEFAULT 83,
  target_down_mw  decimal(12,3) NOT NULL DEFAULT 0,
  scheme_id       bigint(20)    DEFAULT NULL,
  status          varchar(20)   DEFAULT 'DRAFT' COMMENT 'DRAFT/PLANNED/DISPATCHED/DONE',
  remark          varchar(255)  DEFAULT NULL,
  create_by       varchar(64)   DEFAULT '',
  create_time     datetime      DEFAULT NULL,
  update_by       varchar(64)   DEFAULT '',
  update_time     datetime      DEFAULT NULL,
  PRIMARY KEY (demand_id),
  UNIQUE KEY uk_demand_no (demand_no)
) ENGINE=InnoDB COMMENT='电网调控需求';

-- link plans to grid demand
SET @col_exists := (
  SELECT COUNT(1) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'vpp_control_plan' AND COLUMN_NAME = 'demand_id'
);
SET @sql := IF(@col_exists = 0,
  'ALTER TABLE vpp_control_plan ADD COLUMN demand_id bigint(20) DEFAULT NULL COMMENT ''grid demand id'' AFTER remark, ADD KEY idx_plan_demand (demand_id)',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

INSERT INTO vpp_control_scheme(scheme_code, scheme_name, alloc_mode, description, status, create_by, create_time)
SELECT 'SCH-BALANCED', '均衡分摊方案', 'BALANCED', '按各户号最大可下调能力比例分摊电网削峰目标', '0', 'admin', sysdate()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM vpp_control_scheme WHERE scheme_code='SCH-BALANCED');

INSERT INTO vpp_control_scheme(scheme_code, scheme_name, alloc_mode, description, status, create_by, create_time)
SELECT 'SCH-INDUSTRY', '工业优先削峰方案', 'INDUSTRY_FIRST', '优先调用工业/商业负荷资源，不足再调用储能与充电设施', '0', 'admin', sysdate()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM vpp_control_scheme WHERE scheme_code='SCH-INDUSTRY');

INSERT INTO vpp_control_scheme(scheme_code, scheme_name, alloc_mode, description, status, create_by, create_time)
SELECT 'SCH-STORAGE', '储能优先响应方案', 'STORAGE_FIRST', '优先调用储能快速响应，再分摊至负荷与充电资源', '0', 'admin', sysdate()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM vpp_control_scheme WHERE scheme_code='SCH-STORAGE');

INSERT INTO vpp_control_scheme(scheme_code, scheme_name, alloc_mode, description, status, create_by, create_time)
SELECT 'SCH-CHARGE', '有序充电调节方案', 'CHARGE_FIRST', '优先调节充电设施有序用电，保护工业连续生产', '0', 'admin', sysdate()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM vpp_control_scheme WHERE scheme_code='SCH-CHARGE');

INSERT INTO vpp_control_scheme(scheme_code, scheme_name, alloc_mode, description, status, create_by, create_time)
SELECT 'SCH-AI-PPO', 'AI强化学习分摊方案', 'AI_PPO', '安全约束 PPO 按负荷、储能、充电、光伏资源组协同分配；推理服务不可用时自动回退均衡分摊', '0', 'admin', sysdate()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM vpp_control_scheme WHERE scheme_code='SCH-AI-PPO');

-- rename legacy "政府" labels if already seeded
UPDATE vpp_control_scheme
SET description = '按各户号最大可下调能力比例分摊电网削峰目标'
WHERE scheme_code = 'SCH-BALANCED' AND description LIKE '%政府%';

-- menus under 调控管理(2400)
INSERT INTO sys_menu VALUES('2403', '电网调控需求', '2400', '3', 'demand', 'vpp/control/demand', '', '', 1, 0, 'C', '0', '0', 'vpp:demand:list', 'message', 'admin', sysdate(), '', null, '电网调控指令')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), component=VALUES(component), perms=VALUES(perms), remark=VALUES(remark);
INSERT INTO sys_menu VALUES('2404', '调控方案库', '2400', '4', 'scheme', 'vpp/control/scheme', '', '', 1, 0, 'C', '0', '0', 'vpp:scheme:list', 'form', 'admin', sysdate(), '', null, '既有调控方案')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), component=VALUES(component), perms=VALUES(perms);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, 2403 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=2403);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, 2404 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=2404);

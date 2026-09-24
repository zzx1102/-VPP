-- vpp price forecast vs Shanxi 96-point simulated actual
-- Weather model + Shanxi public day-stat (avg/max/min) curve simulator

CREATE TABLE IF NOT EXISTS vpp_price_curve (
  id            bigint(20)      NOT NULL AUTO_INCREMENT,
  trade_date    date            NOT NULL,
  hour_slot     smallint(6)     NOT NULL COMMENT '0-95 (15min)',
  role_type     varchar(16)     NOT NULL COMMENT 'FORECAST / ACTUAL',
  city          varchar(32)     NOT NULL DEFAULT 'Taiyuan',
  price_cny     decimal(12,2)   DEFAULT NULL,
  price_src     decimal(12,2)   DEFAULT NULL,
  currency_src  varchar(8)      DEFAULT 'CNY',
  source_code   varchar(64)     DEFAULT '',
  price_index   decimal(10,2)   DEFAULT NULL,
  remark        varchar(255)    DEFAULT NULL,
  create_time   datetime        DEFAULT NULL,
  update_time   datetime        DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_curve (trade_date, hour_slot, role_type, city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='vpp 96pt price curve';

CREATE TABLE IF NOT EXISTS vpp_price_compare_day (
  id             bigint(20)      NOT NULL AUTO_INCREMENT,
  trade_date     date            NOT NULL,
  city           varchar(32)     NOT NULL DEFAULT 'Taiyuan',
  mae            decimal(12,4)   DEFAULT NULL,
  mape           decimal(12,4)   DEFAULT NULL,
  rmse           decimal(12,4)   DEFAULT NULL,
  peak_hour_err  decimal(12,4)   DEFAULT NULL,
  sample_hours   int(11)         DEFAULT 0,
  status_code    varchar(16)     DEFAULT 'MISSING',
  actual_source  varchar(64)     DEFAULT '',
  forecast_source varchar(64)    DEFAULT '',
  ai_review      mediumtext      DEFAULT NULL COMMENT 'DeepSeek nightly review',
  create_time    datetime        DEFAULT NULL,
  update_time    datetime        DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_compare (trade_date, city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='vpp daily compare metrics';

INSERT INTO sys_config (config_name, config_key, config_value, config_type, create_by, create_time, remark)
SELECT 'VPP market zone', 'vpp.price.zone', 'SX-SPOT', 'Y', 'admin', sysdate(), 'Shanxi spot day-stat + 96pt sim'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'vpp.price.zone');

INSERT INTO sys_config (config_name, config_key, config_value, config_type, create_by, create_time, remark)
SELECT 'VPP base price CNY', 'vpp.base.price', '400', 'Y', 'admin', sysdate(), 'Weather model base CNY/MWh'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'vpp.base.price');

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(2903, CONVERT(UNHEX('E9A284E6B58BE5AFB9E6AF94') USING utf8mb4), '2900', 3, 'compare', 'vpp/weather/compare', '', 'WeatherPriceCompare', 1, 0, 'C', '0', '0', 'vpp:weather:view', 'skill', 'admin', sysdate(), '', NULL, 'forecast vs Shanxi 96pt')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), parent_id=VALUES(parent_id), order_num=VALUES(order_num), path=VALUES(path), component=VALUES(component), route_name=VALUES(route_name), menu_type=VALUES(menu_type), perms=VALUES(perms), icon=VALUES(icon), remark=VALUES(remark);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 2903
FROM (SELECT 1 AS role_id UNION SELECT 100 UNION SELECT 101) r
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id=r.role_id AND x.menu_id=2903);

INSERT INTO sys_job (job_name, job_group, invoke_target, cron_expression, misfire_policy, concurrent, status, create_by, create_time, remark)
SELECT 'VPP pull official DA+1', 'DEFAULT', 'vppPriceTask.pullOfficialTomorrow', '0 30 20 * * ?', '3', '1', '1', 'admin', sysdate(), 'Shanxi day-stat 96pt D+1'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_job WHERE invoke_target = 'vppPriceTask.pullOfficialTomorrow');

INSERT INTO sys_job (job_name, job_group, invoke_target, cron_expression, misfire_policy, concurrent, status, create_by, create_time, remark)
SELECT 'VPP forecast tomorrow', 'DEFAULT', 'vppPriceTask.forecastTomorrow', '0 0 23 * * ?', '3', '1', '1', 'admin', sysdate(), 'weather model 96pt'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_job WHERE invoke_target = 'vppPriceTask.forecastTomorrow');

INSERT INTO sys_job (job_name, job_group, invoke_target, cron_expression, misfire_policy, concurrent, status, create_by, create_time, remark)
SELECT 'VPP compare yesterday', 'DEFAULT', 'vppPriceTask.compareYesterday', '0 10 1 * * ?', '3', '1', '1', 'admin', sysdate(), 'MAE MAPE yesterday 96pt'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_job WHERE invoke_target = 'vppPriceTask.compareYesterday');

INSERT INTO sys_job (job_name, job_group, invoke_target, cron_expression, misfire_policy, concurrent, status, create_by, create_time, remark)
SELECT 'VPP AI review tonight', 'DEFAULT', 'vppPriceTask.reviewTonight', '0 0 22 * * ?', '3', '1', '0', 'admin', sysdate(), '22:00 DeepSeek review'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_job WHERE invoke_target = 'vppPriceTask.reviewTonight');

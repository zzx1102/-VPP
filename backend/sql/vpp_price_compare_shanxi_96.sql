-- Shanxi 96-point spot + DeepSeek nightly review migration
-- Run after vpp_price_compare.sql (ignore duplicate-column error if already applied)

ALTER TABLE vpp_price_curve
  MODIFY COLUMN hour_slot smallint(6) NOT NULL COMMENT '0-95 (15min slots)';

ALTER TABLE vpp_price_compare_day
  ADD COLUMN ai_review mediumtext NULL COMMENT 'DeepSeek nightly review' AFTER forecast_source;

UPDATE sys_config SET config_value = 'SX-SPOT', remark = 'Shanxi spot day-stat + 96pt sim'
WHERE config_key = 'vpp.price.zone';

INSERT INTO sys_job (job_name, job_group, invoke_target, cron_expression, misfire_policy, concurrent, status, create_by, create_time, remark)
SELECT 'VPP AI review tonight', 'DEFAULT', 'vppPriceTask.reviewTonight', '0 0 22 * * ?', '3', '1', '0', 'admin', sysdate(), '22:00 DeepSeek review forecast vs Shanxi 96pt'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_job WHERE invoke_target = 'vppPriceTask.reviewTonight');

UPDATE sys_job SET remark = 'Shanxi day-stat 96pt D+1'
WHERE invoke_target = 'vppPriceTask.pullOfficialTomorrow';

UPDATE sys_job SET remark = 'weather model 96pt'
WHERE invoke_target = 'vppPriceTask.forecastTomorrow';

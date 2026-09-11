-- 若 soc_pct 等列已存在、仅 COMMENT 乱码，可单独执行本文件修复注释（不会重复加列）
-- mysql --default-character-set=utf8mb4 < vpp_device_sim_fields_fix_comment.sql

ALTER TABLE vpp_device MODIFY COLUMN soc_pct decimal(6,2) DEFAULT NULL COMMENT '当前SOC%';
ALTER TABLE vpp_device MODIFY COLUMN sim_power_mw decimal(12,3) DEFAULT NULL COMMENT '当前运行功率MW';
ALTER TABLE vpp_device MODIFY COLUMN run_status varchar(20) DEFAULT 'IDLE' COMMENT 'IDLE空闲/CTRL调控中';

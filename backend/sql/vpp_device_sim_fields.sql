-- 设备运行仿真字段（执行一次即可）
-- 若报 Duplicate column / 重复列名，说明已加过，可忽略继续执行下一个脚本
-- 建议用 UTF-8 连接执行（Navicat / mysql --default-character-set=utf8mb4）

ALTER TABLE vpp_device
  ADD COLUMN soc_pct decimal(6,2) DEFAULT NULL COMMENT '当前SOC%' AFTER soc_min_pct;

ALTER TABLE vpp_device
  ADD COLUMN sim_power_mw decimal(12,3) DEFAULT NULL COMMENT '当前运行功率MW' AFTER rated_mw;

ALTER TABLE vpp_device
  ADD COLUMN run_status varchar(20) DEFAULT 'IDLE' COMMENT 'IDLE空闲/CTRL调控中' AFTER status;

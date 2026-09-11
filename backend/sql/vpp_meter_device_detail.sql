-- Add device detail columns on vpp_meter (for AI regulation advice)
-- Run on existing DB after vpp_v1.sql

ALTER TABLE vpp_meter
  ADD COLUMN device_subtype   varchar(32)    DEFAULT '' COMMENT '设备细类 AC_CENTRAL/AC_SPLIT/LIGHTING/ESS/EV_PILE/PV_ROOF/OTHER' AFTER resource_type,
  ADD COLUMN device_model     varchar(64)    DEFAULT '' COMMENT '设备型号' AFTER device_subtype,
  ADD COLUMN device_count     int(8)         DEFAULT 1 COMMENT '设备台数' AFTER device_model,
  ADD COLUMN control_mode     varchar(20)    DEFAULT 'REMOTE' COMMENT '控制方式 REMOTE/LOCAL/SEMI' AFTER device_count,
  ADD COLUMN setpoint_default decimal(8,2)   DEFAULT NULL COMMENT '默认设定值(空调℃等)' AFTER control_mode,
  ADD COLUMN setpoint_min     decimal(8,2)   DEFAULT NULL COMMENT '可调下限' AFTER setpoint_default,
  ADD COLUMN setpoint_max     decimal(8,2)   DEFAULT NULL COMMENT '可调上限' AFTER setpoint_min,
  ADD COLUMN capacity_mwh     decimal(12,3)  DEFAULT NULL COMMENT '储能容量MWh' AFTER setpoint_max,
  ADD COLUMN soc_min_pct      decimal(6,2)   DEFAULT NULL COMMENT 'SOC下限%' AFTER capacity_mwh,
  ADD COLUMN location_note    varchar(100)   DEFAULT '' COMMENT '安装位置/楼层区域' AFTER soc_min_pct,
  ADD COLUMN device_detail    varchar(500)   DEFAULT '' COMMENT '设备补充说明' AFTER location_note;

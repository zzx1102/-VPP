-- control plan item / execution: add device_id (idempotent)
-- Fixes: Unknown column 'i.device_id' in 'field list'
-- Run in gatherenergy DB (Navicat or mysql client).

SET @db := DATABASE();

SET @exists := (
  SELECT COUNT(1) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'vpp_control_plan_item' AND COLUMN_NAME = 'device_id'
);
SET @sql := IF(@exists = 0,
  'ALTER TABLE vpp_control_plan_item ADD COLUMN device_id bigint(20) DEFAULT NULL COMMENT ''device id'' AFTER meter_id, ADD KEY idx_plan_item_device (device_id)',
  'SELECT ''vpp_control_plan_item.device_id already exists'' AS msg'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @exists2 := (
  SELECT COUNT(1) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'vpp_control_execution' AND COLUMN_NAME = 'device_id'
);
SET @sql2 := IF(@exists2 = 0,
  'ALTER TABLE vpp_control_execution ADD COLUMN device_id bigint(20) DEFAULT NULL COMMENT ''device id'' AFTER meter_id, ADD KEY idx_exec_device (device_id)',
  'SELECT ''vpp_control_execution.device_id already exists'' AS msg'
);
PREPARE stmt2 FROM @sql2;
EXECUTE stmt2;
DEALLOCATE PREPARE stmt2;

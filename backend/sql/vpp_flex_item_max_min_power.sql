-- 可调能力明细：由「上调/下调能力」改为「最大功率 / 最小功率」
-- 可重复执行；已改名则跳过，并校正字段注释
-- Navicat 选中库后执行，连接/查询字符集选 UTF-8；或：
-- mysql --default-character-set=utf8mb4 -h ... -P ... -u ... -p gatherenergy < vpp_flex_item_max_min_power.sql

SET NAMES utf8mb4;
SET CHARACTER SET utf8mb4;

SET @db := DATABASE();

-- up_mw -> max_mw
SET @has_up := (
  SELECT COUNT(1) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'vpp_flex_item' AND COLUMN_NAME = 'up_mw'
);
SET @has_max := (
  SELECT COUNT(1) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'vpp_flex_item' AND COLUMN_NAME = 'max_mw'
);
SET @sql1 := IF(@has_up > 0 AND @has_max = 0,
  'ALTER TABLE vpp_flex_item CHANGE COLUMN up_mw max_mw decimal(12,3) DEFAULT 0 COMMENT ''该时段最大功率MW''',
  IF(@has_max > 0,
    'ALTER TABLE vpp_flex_item MODIFY COLUMN max_mw decimal(12,3) DEFAULT 0 COMMENT ''该时段最大功率MW''',
    'SELECT ''vpp_flex_item.max_mw skip'' AS msg')
);
PREPARE stmt1 FROM @sql1;
EXECUTE stmt1;
DEALLOCATE PREPARE stmt1;

-- down_mw -> min_mw
SET @has_down := (
  SELECT COUNT(1) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'vpp_flex_item' AND COLUMN_NAME = 'down_mw'
);
SET @has_min := (
  SELECT COUNT(1) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = @db AND TABLE_NAME = 'vpp_flex_item' AND COLUMN_NAME = 'min_mw'
);
SET @sql2 := IF(@has_down > 0 AND @has_min = 0,
  'ALTER TABLE vpp_flex_item CHANGE COLUMN down_mw min_mw decimal(12,3) DEFAULT 0 COMMENT ''该时段最小功率MW''',
  IF(@has_min > 0,
    'ALTER TABLE vpp_flex_item MODIFY COLUMN min_mw decimal(12,3) DEFAULT 0 COMMENT ''该时段最小功率MW''',
    'SELECT ''vpp_flex_item.min_mw skip'' AS msg')
);
PREPARE stmt2 FROM @sql2;
EXECUTE stmt2;
DEALLOCATE PREPARE stmt2;

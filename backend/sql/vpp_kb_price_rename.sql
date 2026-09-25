-- 菜单：调控知识库 / 调控与电价知识库 → 知识库
-- charset: utf8mb4

UPDATE sys_menu
SET menu_name = '知识库',
    remark = '设备调控 + 电价误差知识条目'
WHERE menu_id = 2701;

-- 表注释同步（可选）
ALTER TABLE vpp_kb_article
  MODIFY COLUMN resource_type varchar(20) NOT NULL DEFAULT 'ALL'
    COMMENT 'LOAD/STORAGE/PV/CHARGE/PRICE/ALL',
  MODIFY COLUMN action_code varchar(32) DEFAULT ''
    COMMENT 'AC_TEMP/ESS_DISCHARGE/EV_DELAY/LOAD_SHED/PV_CURTAIL/PRICE_ERR',
  COMMENT = '知识库条目';

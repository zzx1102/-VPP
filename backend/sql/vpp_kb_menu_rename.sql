-- 菜单：调控知识库 / 调控与电价知识库 → 知识库
-- charset: utf8mb4

UPDATE sys_menu
SET menu_name = '知识库',
    remark = '设备调控 + 电价误差知识条目'
WHERE menu_id = 2701;

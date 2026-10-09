-- 3D 模拟沙盘：数据库菜单，供菜单管理展示与角色授权。
-- 执行后重新登录，前端通过 getRouters 动态加载 /twin。
SET NAMES utf8mb4;

INSERT INTO sys_menu
(menu_name, parent_id, order_num, path, component, `query`, route_name,
 is_frame, is_cache, menu_type, visible, status, perms, icon,
 create_by, create_time, update_by, update_time, remark)
SELECT '3D 模拟沙盘', 0, 0, 'twin', 'vpp/twin/index', '', 'VppTwin',
       1, 1, 'C', '0', '0', 'vpp:twin:view', 'chart',
       'admin', NOW(), '', NULL, '数字孪生1本地三维模拟沙盘'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM sys_menu WHERE component = 'vpp/twin/index'
);

-- 再次执行时也修正此菜单的关键字段。
UPDATE sys_menu
SET menu_name = '3D 模拟沙盘', parent_id = 0, order_num = 0,
    path = 'twin', route_name = 'VppTwin', is_frame = 1, is_cache = 1,
    menu_type = 'C', visible = '0', status = '0',
    perms = 'vpp:twin:view', icon = 'chart', update_time = NOW()
WHERE component = 'vpp/twin/index';

-- 给已有“运营驾驶舱”权限的角色同步授权沙盘。
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, m.menu_id
FROM sys_role_menu rm
JOIN sys_menu m ON m.component = 'vpp/twin/index'
WHERE rm.menu_id = 2000
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_menu x
    WHERE x.role_id = rm.role_id AND x.menu_id = m.menu_id
  );

-- 超级管理员兜底授权。
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, m.menu_id
FROM sys_menu m
WHERE m.component = 'vpp/twin/index'
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_menu x
    WHERE x.role_id = 1 AND x.menu_id = m.menu_id
  );

SELECT menu_id, menu_name, parent_id, path, component, menu_type, visible, status
FROM sys_menu WHERE component = 'vpp/twin/index';
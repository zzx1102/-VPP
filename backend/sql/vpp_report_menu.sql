-- 调控成绩单菜单：父菜单「调控管理」(2400)，可重复执行（幂等）
-- 路径：/control/report → 组件 vpp/control/report
-- 权限标识复用已有的 vpp:plan:list（与 2401 调控计划 / 2402 执行监控一致），不新增权限字符串
SET NAMES utf8mb4;

INSERT INTO sys_menu
(menu_id, menu_name, parent_id, order_num, path, component, `query`, route_name,
 is_frame, is_cache, menu_type, visible, status, perms, icon,
 create_by, create_time, update_by, update_time, remark)
SELECT '2405', '调控成绩单', '2400', '5', 'report', 'vpp/control/report', '', 'VppControlReport',
       1, 0, 'C', '0', '0', 'vpp:plan:list', 'chart',
       'admin', NOW(), '', NULL, '单次调控复盘：负荷对比/结算三项/碳排三项/消纳限发/月度外推'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM sys_menu WHERE component = 'vpp/control/report'
);

-- 再次执行时同步修正关键字段
UPDATE sys_menu
SET menu_name = '调控成绩单', parent_id = 2400, order_num = 5,
    path = 'report', route_name = 'VppControlReport',
    menu_type = 'C', visible = '0', status = '0',
    perms = 'vpp:plan:list', icon = 'chart', update_time = NOW()
WHERE component = 'vpp/control/report';

-- 给已有「调控计划」(2401) 权限的角色同步授权成绩单
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, m.menu_id
FROM sys_role_menu rm
JOIN sys_menu m ON m.component = 'vpp/control/report'
WHERE rm.menu_id = 2401
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_menu x
    WHERE x.role_id = rm.role_id AND x.menu_id = m.menu_id
  );

-- 超级管理员兜底授权
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, m.menu_id
FROM sys_menu m
WHERE m.component = 'vpp/control/report'
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_menu x
    WHERE x.role_id = 1 AND x.menu_id = m.menu_id
  );

SELECT menu_id, menu_name, parent_id, path, component, menu_type, visible, status, perms
FROM sys_menu WHERE component = 'vpp/control/report';

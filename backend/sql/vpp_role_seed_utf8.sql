-- VPP 业务角色初始化（UTF-8）
-- 依赖：若依基础表、vpp_v1.sql 以及其它 VPP 菜单脚本。
-- 本脚本只创建角色和菜单授权，不创建固定密码的演示账号。

INSERT INTO sys_role
  (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly,
   dept_check_strictly, status, del_flag, create_by, create_time, remark)
VALUES
  (100, 'VPP运营管理员', 'vpp_ops', 10, '1', 1, 1, '0', '0', 'admin', sysdate(), '资源、调控、执行和结算运营'),
  (101, 'VPP调度员', 'vpp_dispatch', 11, '1', 1, 1, '0', '0', 'admin', sysdate(), '需求、方案、调控计划和下发'),
  (102, 'VPP资源管理员', 'vpp_resource', 12, '1', 1, 1, '0', '0', 'admin', sysdate(), '聚合用户、户号、设备和申报'),
  (103, 'VPP结算人员', 'vpp_settlement', 13, '1', 1, 1, '0', '0', 'admin', sysdate(), '执行结果和收益结算'),
  (104, 'VPP设备运维', 'vpp_device_ops', 14, '1', 1, 1, '0', '0', 'admin', sysdate(), '设备状态、导入和运行维护'),
  (105, 'VPP审计只读', 'vpp_auditor', 15, '1', 1, 1, '0', '0', 'admin', sysdate(), '业务报表和日志只读')
ON DUPLICATE KEY UPDATE
  role_name = VALUES(role_name), role_key = VALUES(role_key), role_sort = VALUES(role_sort),
  remark = VALUES(remark), status = '0', del_flag = '0';

-- 重新授权只影响这些 VPP 角色，不会修改超级管理员或其它角色。
DELETE FROM sys_role_menu WHERE role_id IN (100, 101, 102, 103, 104, 105);

-- 运营管理员：所有已安装的 VPP 菜单。
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT 100, menu_id FROM sys_menu WHERE menu_id >= 2000 AND menu_id < 3000;

-- 调度员：需求、方案、计划、执行监控及驾驶舱/负荷查看。
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT 101, menu_id FROM sys_menu
WHERE menu_id >= 2000 AND menu_id < 3000
  AND (menu_id IN (2000, 2200, 2201, 2400, 2401, 2402, 2403, 2404, 2500)
       OR perms IN ('vpp:cockpit:view', 'vpp:load:list', 'vpp:plan:list', 'vpp:plan:query',
                    'vpp:plan:add', 'vpp:plan:edit', 'vpp:plan:dispatch', 'vpp:execution:list',
                    'vpp:demand:list', 'vpp:demand:query', 'vpp:demand:add', 'vpp:demand:edit',
                    'vpp:demand:plan', 'vpp:demand:dispatch', 'vpp:scheme:list', 'vpp:scheme:query',
                    'vpp:scheme:add', 'vpp:scheme:edit', 'vpp:scheme:remove'));

-- 资源管理员：用户、户号、设备、负荷和可调申报。
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT 102, menu_id FROM sys_menu
WHERE menu_id >= 2000 AND menu_id < 3000
  AND (menu_id IN (2000, 2100, 2101, 2102, 2103, 2200, 2201, 2300, 2301, 2302)
       OR perms LIKE 'vpp:customer:%' OR perms LIKE 'vpp:meter:%'
       OR perms LIKE 'vpp:device:%' OR perms LIKE 'vpp:flex:%'
       OR perms IN ('vpp:load:list', 'vpp:load:query'));

-- 结算人员：结算、执行结果和运营报表查询。
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT 103, menu_id FROM sys_menu
WHERE menu_id >= 2000 AND menu_id < 3000
  AND (menu_id IN (2000, 2400, 2402, 2500)
       OR perms IN ('vpp:cockpit:view', 'vpp:execution:list', 'vpp:settle:list',
                    'vpp:settle:generate', 'vpp:load:list'));

-- 设备运维：设备管理及资源基础查询，不授予计划下发和结算生成。
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT 104, menu_id FROM sys_menu
WHERE menu_id >= 2000 AND menu_id < 3000
  AND (menu_id IN (2000, 2100, 2102, 2103)
       OR perms LIKE 'vpp:device:%' OR perms IN ('vpp:meter:query', 'vpp:meter:list', 'vpp:customer:query'));

-- 审计只读：父菜单加上以 query/list/view 结尾的权限。
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT 105, menu_id FROM sys_menu
WHERE menu_id >= 2000 AND menu_id < 3000
  AND (menu_type IN ('M', 'C') OR perms LIKE '%:query' OR perms LIKE '%:list' OR perms LIKE '%:view');


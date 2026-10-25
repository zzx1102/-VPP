-- =============================================================================
-- 聚能云枢 · 比赛演示角色与账号（可重复执行）
-- 依赖：VPP 菜单已存在（vpp_v1 / gov_scheme / weather / carbon / twin 等）
-- 统一口令：admin123（与若依默认哈希一致）
-- =============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 0) 补「调控成绩单」菜单（若尚未创建）
-- ---------------------------------------------------------------------------
INSERT INTO sys_menu
(menu_id, menu_name, parent_id, order_num, path, component, `query`, route_name,
 is_frame, is_cache, menu_type, visible, status, perms, icon,
 create_by, create_time, update_by, update_time, remark)
SELECT 2405, '调控成绩单', 2400, 5, 'report', 'vpp/control/report', '', 'VppControlReport',
       1, 0, 'C', '0', '0', 'vpp:plan:list', 'chart',
       'admin', NOW(), '', NULL, '单次调控复盘成绩单'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE component = 'vpp/control/report' OR menu_id = 2405);

-- ---------------------------------------------------------------------------
-- 1) 补齐接口用到的细粒度按钮权限（用 241xx，避开已占用的 21034 孪生菜单）
-- ---------------------------------------------------------------------------
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, `query`, route_name,
   is_frame, is_cache, menu_type, visible, status, perms, icon,
   create_by, create_time, update_by, update_time, remark)
VALUES
 (24101,'户号导出',2102,5,'','','','',1,0,'F','0','0','vpp:meter:export','#','admin',NOW(),'',NULL,''),
 (24102,'户号导入',2102,6,'','','','',1,0,'F','0','0','vpp:meter:import','#','admin',NOW(),'',NULL,''),
 (24103,'设备导入',2103,5,'','','','',1,0,'F','0','0','vpp:device:import','#','admin',NOW(),'',NULL,''),
 (24104,'模拟负荷生成',2201,1,'','','','',1,0,'F','0','0','vpp:load:generate','#','admin',NOW(),'',NULL,''),
 (24105,'演示数据初始化',2201,2,'','','','',1,0,'F','0','0','vpp:load:demo','#','admin',NOW(),'',NULL,''),
 (24106,'申报查询',2302,1,'','','','',1,0,'F','0','0','vpp:flex:query','#','admin',NOW(),'',NULL,''),
 (24107,'申报新增',2302,2,'','','','',1,0,'F','0','0','vpp:flex:add','#','admin',NOW(),'',NULL,''),
 (24108,'申报提交',2302,3,'','','','',1,0,'F','0','0','vpp:flex:submit','#','admin',NOW(),'',NULL,''),
 (24109,'申报删除',2302,4,'','','','',1,0,'F','0','0','vpp:flex:remove','#','admin',NOW(),'',NULL,''),
 (24110,'申报导入',2302,5,'','','','',1,0,'F','0','0','vpp:flex:import','#','admin',NOW(),'',NULL,''),
 (24111,'计划查询',2401,1,'','','','',1,0,'F','0','0','vpp:plan:query','#','admin',NOW(),'',NULL,''),
 (24112,'计划新增',2401,2,'','','','',1,0,'F','0','0','vpp:plan:add','#','admin',NOW(),'',NULL,''),
 (24113,'计划修改',2401,3,'','','','',1,0,'F','0','0','vpp:plan:edit','#','admin',NOW(),'',NULL,''),
 (24114,'计划下发',2401,4,'','','','',1,0,'F','0','0','vpp:plan:dispatch','#','admin',NOW(),'',NULL,''),
 (24115,'计划删除',2401,5,'','','','',1,0,'F','0','0','vpp:plan:remove','#','admin',NOW(),'',NULL,''),
 (24116,'执行查询',2402,1,'','','','',1,0,'F','0','0','vpp:execution:list','#','admin',NOW(),'',NULL,''),
 (24117,'需求查询',2403,1,'','','','',1,0,'F','0','0','vpp:demand:query','#','admin',NOW(),'',NULL,''),
 (24118,'需求新增',2403,2,'','','','',1,0,'F','0','0','vpp:demand:add','#','admin',NOW(),'',NULL,''),
 (24119,'需求修改',2403,3,'','','','',1,0,'F','0','0','vpp:demand:edit','#','admin',NOW(),'',NULL,''),
 (24120,'需求删除',2403,4,'','','','',1,0,'F','0','0','vpp:demand:remove','#','admin',NOW(),'',NULL,''),
 (24121,'需求编制',2403,5,'','','','',1,0,'F','0','0','vpp:demand:plan','#','admin',NOW(),'',NULL,''),
 (24122,'需求下发',2403,6,'','','','',1,0,'F','0','0','vpp:demand:dispatch','#','admin',NOW(),'',NULL,''),
 (24123,'方案查询',2404,1,'','','','',1,0,'F','0','0','vpp:scheme:query','#','admin',NOW(),'',NULL,''),
 (24124,'方案新增',2404,2,'','','','',1,0,'F','0','0','vpp:scheme:add','#','admin',NOW(),'',NULL,''),
 (24125,'方案修改',2404,3,'','','','',1,0,'F','0','0','vpp:scheme:edit','#','admin',NOW(),'',NULL,''),
 (24126,'方案删除',2404,4,'','','','',1,0,'F','0','0','vpp:scheme:remove','#','admin',NOW(),'',NULL,''),
 (24127,'知识库查询',2701,1,'','','','',1,0,'F','0','0','vpp:kb:query','#','admin',NOW(),'',NULL,''),
 (24128,'知识库新增',2701,2,'','','','',1,0,'F','0','0','vpp:kb:add','#','admin',NOW(),'',NULL,''),
 (24129,'知识库修改',2701,3,'','','','',1,0,'F','0','0','vpp:kb:edit','#','admin',NOW(),'',NULL,''),
 (24130,'知识库删除',2701,4,'','','','',1,0,'F','0','0','vpp:kb:remove','#','admin',NOW(),'',NULL,''),
 (24131,'价格刷新',2900,1,'','','','',1,0,'F','0','0','vpp:weather:refresh','#','admin',NOW(),'',NULL,''),
 (24132,'价格复盘',2900,2,'','','','',1,0,'F','0','0','vpp:weather:review','#','admin',NOW(),'',NULL,''),
 (24133,'价格问答',2900,3,'','','','',1,0,'F','0','0','vpp:weather:chat','#','admin',NOW(),'',NULL,''),
 (24134,'复盘入库',2900,4,'','','','',1,0,'F','0','0','vpp:weather:archive','#','admin',NOW(),'',NULL,''),
 (24135,'结算列表',2500,1,'','','','',1,0,'F','0','0','vpp:settle:list','#','admin',NOW(),'',NULL,''),
 (24136,'结算生成',2500,2,'','','','',1,0,'F','0','0','vpp:settle:generate','#','admin',NOW(),'',NULL,''),
 (24137,'碳排总览',2800,1,'','','','',1,0,'F','0','0','vpp:carbon:view','#','admin',NOW(),'',NULL,'')
ON DUPLICATE KEY UPDATE
  menu_name=VALUES(menu_name), parent_id=VALUES(parent_id), order_num=VALUES(order_num),
  perms=VALUES(perms), menu_type='F', status='0', visible='0';

-- ---------------------------------------------------------------------------
-- 2) 比赛业务角色
-- ---------------------------------------------------------------------------
INSERT INTO sys_role
  (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly,
   dept_check_strictly, status, del_flag, create_by, create_time, remark)
VALUES
  (100, '运营值班员', 'vpp_ops', 10, '1', 1, 1, '0', '0', 'admin', NOW(), '驾驶舱值班、全链路演示、重置演示数据'),
  (101, '电网调度员', 'vpp_dispatch', 11, '1', 1, 1, '0', '0', 'admin', NOW(), '需求→方案→编制→下发→成绩单'),
  (102, '资源管理员', 'vpp_resource', 12, '1', 1, 1, '0', '0', 'admin', NOW(), '用户/户号/设备/可调申报'),
  (103, '结算专员', 'vpp_settlement', 13, '1', 1, 1, '0', '0', 'admin', NOW(), '收益测算、碳排、执行监测'),
  (104, '设备运维员', 'vpp_device_ops', 14, '1', 1, 1, '0', '0', 'admin', NOW(), '设备台账与孪生沙盘'),
  (105, '评委只读', 'vpp_auditor', 15, '1', 1, 1, '0', '0', 'admin', NOW(), '比赛演示只读，无增删改下发')
ON DUPLICATE KEY UPDATE
  role_name=VALUES(role_name), role_key=VALUES(role_key), role_sort=VALUES(role_sort),
  remark=VALUES(remark), status='0', del_flag='0';

-- ---------------------------------------------------------------------------
-- 3) 比赛演示账号（密码均为 admin123）
-- ---------------------------------------------------------------------------
-- bcrypt(admin123) = $2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2
INSERT INTO sys_user
  (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar,
   password, status, del_flag, login_ip, login_date, pwd_update_date, create_by, create_time, remark)
VALUES
  (110, 100, 'ops', '运营值班', '00', 'ops@vpp.local', '13800000110', '0', '',
   '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '', NULL, NOW(), 'admin', NOW(), '比赛·运营值班员'),
  (111, 100, 'dispatch', '电网调度', '00', 'dispatch@vpp.local', '13800000111', '1', '',
   '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '', NULL, NOW(), 'admin', NOW(), '比赛·电网调度员'),
  (112, 100, 'resource', '资源管理', '00', 'resource@vpp.local', '13800000112', '0', '',
   '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '', NULL, NOW(), 'admin', NOW(), '比赛·资源管理员'),
  (113, 100, 'settle', '结算专员', '00', 'settle@vpp.local', '13800000113', '1', '',
   '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '', NULL, NOW(), 'admin', NOW(), '比赛·结算专员'),
  (114, 100, 'device', '设备运维', '00', 'device@vpp.local', '13800000114', '0', '',
   '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '', NULL, NOW(), 'admin', NOW(), '比赛·设备运维员'),
  (115, 100, 'guest', '评委演示', '00', 'guest@vpp.local', '13800000115', '0', '',
   '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '', NULL, NOW(), 'admin', NOW(), '比赛·评委只读账号')
ON DUPLICATE KEY UPDATE
  nick_name=VALUES(nick_name), dept_id=VALUES(dept_id), password=VALUES(password),
  status='0', del_flag='0', remark=VALUES(remark);

DELETE FROM sys_user_role WHERE user_id BETWEEN 110 AND 115;
INSERT INTO sys_user_role(user_id, role_id) VALUES
 (110, 100), (111, 101), (112, 102), (113, 103), (114, 104), (115, 105);

-- ---------------------------------------------------------------------------
-- 4) 角色菜单：先清再授（只动 100~105，不动超管）
-- ---------------------------------------------------------------------------
DELETE FROM sys_role_menu WHERE role_id IN (100, 101, 102, 103, 104, 105);

-- 100 运营值班：全部 VPP 菜单（含按钮）——主演示账号
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT DISTINCT 100, menu_id FROM sys_menu
WHERE (menu_id BETWEEN 2000 AND 2999)
   OR (menu_id BETWEEN 24101 AND 24137)
   OR (perms LIKE 'vpp:%')
   OR (component LIKE 'vpp/%');

-- 101 电网调度：驾驶舱/负荷只读 + 调控全链路 + 智能助手 + 气象 + 孪生 + 成绩单
-- （故意不授删除：24115/24120/24126）
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT DISTINCT 101, menu_id FROM sys_menu
WHERE menu_id IN (
  2000,
  2200, 2201,
  2400, 2401, 2402, 2403, 2404, 2405,
  2500, 2501, 2502,
  2700, 2701, 2702, 2703,
  2800, 2801, 2802,
  2900, 2901, 2902, 2903,
  24104, 24105,
  24111, 24112, 24113, 24114, 24116,
  24117, 24118, 24119, 24121, 24122,
  24123, 24124, 24125,
  24127, 24128, 24129,
  24131, 24132, 24133, 24134,
  24135, 24137
)
OR component IN ('vpp/twin/index', 'vpp/control/report');

-- 102 资源管理：资源 + 申报 + 负荷 + 驾驶舱/孪生
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT DISTINCT 102, menu_id FROM sys_menu
WHERE menu_id IN (
  2000,
  2100, 2101, 2102, 2103,
  21010, 21011, 21012, 21013,
  21020, 21021, 21022, 21023,
  21030, 21031, 21032, 21033,
  2200, 2201,
  2300, 2301, 2302,
  24101, 24102, 24103, 24104, 24105,
  24106, 24107, 24108, 24109, 24110
)
OR component = 'vpp/twin/index';

-- 103 结算专员：结算/碳排/执行监测/成绩单/驾驶舱/负荷
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT DISTINCT 103, menu_id FROM sys_menu
WHERE menu_id IN (
  2000,
  2200, 2201,
  2400, 2401, 2402, 2405,
  2500, 2501, 2502,
  2800, 2801, 2802,
  24111, 24116, 24135, 24136, 24137
)
OR component = 'vpp/control/report';

-- 104 设备运维：设备为主 + 户号/用户查询 + 孪生 + 驾驶舱
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT DISTINCT 104, menu_id FROM sys_menu
WHERE menu_id IN (
  2000,
  2100, 2101, 2102, 2103,
  21010, 21020, 21030, 21031, 21032, 21033,
  24103
)
OR component = 'vpp/twin/index';

-- 105 评委只读：所有目录/页面 + 查询类按钮，不含增删改下发提交生成导入
INSERT IGNORE INTO sys_role_menu(role_id, menu_id)
SELECT DISTINCT 105, menu_id FROM sys_menu
WHERE (menu_id BETWEEN 2000 AND 2999 AND menu_type IN ('M', 'C'))
   OR (perms LIKE 'vpp:%:list' OR perms LIKE 'vpp:%:query' OR perms LIKE 'vpp:%:view'
       OR perms IN ('vpp:kb:advice', 'vpp:carbon:calc', 'vpp:carbon:record',
                    'vpp:settle:sim', 'vpp:settle:detail', 'vpp:execution:list',
                    'vpp:twin:view'))
   OR component IN ('vpp/twin/index', 'vpp/control/report');

-- 超管兜底：全部 VPP 菜单
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, m.menu_id FROM sys_menu m
WHERE (m.menu_id >= 2000 AND m.menu_id < 30000)
  AND (m.perms LIKE 'vpp:%' OR m.menu_id BETWEEN 2000 AND 2999 OR m.menu_id BETWEEN 24101 AND 24137
       OR m.component LIKE 'vpp/%')
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_menu x WHERE x.role_id = 1 AND x.menu_id = m.menu_id
  );

-- ---------------------------------------------------------------------------
-- 5) 验收查询（执行脚本后可看）
-- ---------------------------------------------------------------------------
-- SELECT u.user_name, u.nick_name, r.role_name, r.role_key
-- FROM sys_user u
-- JOIN sys_user_role ur ON ur.user_id = u.user_id
-- JOIN sys_role r ON r.role_id = ur.role_id
-- WHERE u.user_id BETWEEN 110 AND 115
-- ORDER BY u.user_id;

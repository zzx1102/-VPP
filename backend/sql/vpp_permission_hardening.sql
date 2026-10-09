-- Fine-grained VPP permissions used by the write endpoints.
-- Run once after the existing VPP menu scripts. Safe to re-run.
INSERT INTO sys_menu
  (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type,
   visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
VALUES
 (21024,'户号导出','2102',5,'','','0','0','F','0','0','vpp:meter:export','#','admin',sysdate(),'',null,''),
 (21025,'户号导入','2102',6,'','','0','0','F','0','0','vpp:meter:import','#','admin',sysdate(),'',null,''),
 (21034,'设备导入','2103',5,'','','0','0','F','0','0','vpp:device:import','#','admin',sysdate(),'',null,''),
 (22010,'模拟负荷生成','2201',1,'','','0','0','F','0','0','vpp:load:generate','#','admin',sysdate(),'',null,''),
 (22011,'演示数据初始化','2201',2,'','','0','0','F','0','0','vpp:load:demo','#','admin',sysdate(),'',null,''),
 (23020,'申报查询','2302',1,'','','0','0','F','0','0','vpp:flex:query','#','admin',sysdate(),'',null,''),
 (23021,'申报新增','2302',2,'','','0','0','F','0','0','vpp:flex:add','#','admin',sysdate(),'',null,''),
 (23022,'申报提交','2302',3,'','','0','0','F','0','0','vpp:flex:submit','#','admin',sysdate(),'',null,''),
 (23023,'申报删除','2302',4,'','','0','0','F','0','0','vpp:flex:remove','#','admin',sysdate(),'',null,''),
 (23024,'申报导入','2302',5,'','','0','0','F','0','0','vpp:flex:import','#','admin',sysdate(),'',null,''),
 (24010,'计划查询','2401',1,'','','0','0','F','0','0','vpp:plan:query','#','admin',sysdate(),'',null,''),
 (24011,'计划新增','2401',2,'','','0','0','F','0','0','vpp:plan:add','#','admin',sysdate(),'',null,''),
 (24012,'计划修改','2401',3,'','','0','0','F','0','0','vpp:plan:edit','#','admin',sysdate(),'',null,''),
 (24013,'计划下发','2401',4,'','','0','0','F','0','0','vpp:plan:dispatch','#','admin',sysdate(),'',null,''),
 (24014,'计划删除','2401',5,'','','0','0','F','0','0','vpp:plan:remove','#','admin',sysdate(),'',null,''),
 (24020,'执行查询','2402',1,'','','0','0','F','0','0','vpp:execution:list','#','admin',sysdate(),'',null,''),
 (24030,'需求查询','2403',1,'','','0','0','F','0','0','vpp:demand:query','#','admin',sysdate(),'',null,''),
 (24031,'需求新增','2403',2,'','','0','0','F','0','0','vpp:demand:add','#','admin',sysdate(),'',null,''),
 (24032,'需求修改','2403',3,'','','0','0','F','0','0','vpp:demand:edit','#','admin',sysdate(),'',null,''),
 (24033,'需求删除','2403',4,'','','0','0','F','0','0','vpp:demand:remove','#','admin',sysdate(),'',null,''),
 (24034,'需求编制','2403',5,'','','0','0','F','0','0','vpp:demand:plan','#','admin',sysdate(),'',null,''),
 (24035,'需求下发','2403',6,'','','0','0','F','0','0','vpp:demand:dispatch','#','admin',sysdate(),'',null,''),
 (24040,'方案查询','2404',1,'','','0','0','F','0','0','vpp:scheme:query','#','admin',sysdate(),'',null,''),
 (24041,'方案新增','2404',2,'','','0','0','F','0','0','vpp:scheme:add','#','admin',sysdate(),'',null,''),
 (24042,'方案修改','2404',3,'','','0','0','F','0','0','vpp:scheme:edit','#','admin',sysdate(),'',null,''),
 (24043,'方案删除','2404',4,'','','0','0','F','0','0','vpp:scheme:remove','#','admin',sysdate(),'',null,''),
 (27010,'知识库查询','2701',1,'','','0','0','F','0','0','vpp:kb:query','#','admin',sysdate(),'',null,''),
 (27011,'知识库新增','2701',2,'','','0','0','F','0','0','vpp:kb:add','#','admin',sysdate(),'',null,''),
 (27012,'知识库修改','2701',3,'','','0','0','F','0','0','vpp:kb:edit','#','admin',sysdate(),'',null,''),
 (27013,'知识库删除','2701',4,'','','0','0','F','0','0','vpp:kb:remove','#','admin',sysdate(),'',null,''),
 (29010,'价格刷新','2900',1,'','','0','0','F','0','0','vpp:weather:refresh','#','admin',sysdate(),'',null,''),
 (29011,'价格复盘','2900',2,'','','0','0','F','0','0','vpp:weather:review','#','admin',sysdate(),'',null,''),
 (29012,'价格问答','2900',3,'','','0','0','F','0','0','vpp:weather:chat','#','admin',sysdate(),'',null,''),
 (29013,'复盘入库','2900',4,'','','0','0','F','0','0','vpp:weather:archive','#','admin',sysdate(),'',null,''),
 (25010,'结算生成','2500',1,'','','0','0','F','0','0','vpp:settle:generate','#','admin',sysdate(),'',null,'')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), parent_id=VALUES(parent_id), order_num=VALUES(order_num), perms=VALUES(perms), status=VALUES(status);

-- Roles that already have「气象电价」目录(2900)或「预测对比」(2903)时，补勾价格刷新/复盘/问答/入库按钮权限
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT rm.role_id, btn.menu_id
FROM sys_role_menu rm
JOIN sys_menu btn ON btn.menu_id IN (29010, 29011, 29012, 29013)
WHERE rm.menu_id IN (2900, 2903);

-- Remove the exposed secret from local files; provide VPP_DEEPSEEK_API_KEY at runtime.

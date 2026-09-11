-- Service assistant + rebrand menus (run after vpp_kb.sql)
-- 服务助手 = AI 运维问答；原 AI调控助手 改名为 调控规则建议

INSERT INTO sys_menu VALUES('2703', '服务助手', '2700', '1', 'chat', 'vpp/kb/chat', '', '', 1, 0, 'C', '0', '0', 'vpp:kb:advice', 'message', 'admin', sysdate(), '', null, '名词解释与运维问答（AI定位）')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), component=VALUES(component), perms=VALUES(perms), path=VALUES(path), order_num=VALUES(order_num), remark=VALUES(remark);

UPDATE sys_menu SET menu_name='调控规则建议', order_num=3, remark='规则引擎按需求生成参数建议（非大模型）'
WHERE menu_id=2702;

UPDATE sys_menu SET remark='知识库、服务助手与规则建议'
WHERE menu_id=2700;

INSERT INTO sys_role_menu (role_id, menu_id) SELECT 1, 2703 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=2703);

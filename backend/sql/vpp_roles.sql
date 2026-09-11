-- VPP roles + demo users (run after vpp_v1 / vpp_gov_scheme / vpp_kb / vpp_adapter_menu)
-- 4 business roles + demo accounts (password = admin123, same hash as RuoYi default)
-- role_id: 100 ��Ӫֵ�� | 101 ���ص��� | 102 ��Դ���� | 103 ϵͳ����

-- ----------------------------
-- Roles
-- ----------------------------
INSERT INTO sys_role(role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly, dept_check_strictly, status, del_flag, create_by, create_time, remark)
VALUES
(100, '��Ӫֵ��Ա', 'vpp_ops', 10, '1', 1, 1, '0', '0', 'admin', sysdate(), '����ʻ�ա�ִ��������'),
(101, '���ص���Ա', 'vpp_dispatch', 11, '1', 1, 1, '0', '0', 'admin', sysdate(), '����/����/�ƻ�/�·�'),
(102, '��Դ����Ա', 'vpp_resource', 12, '1', 1, 1, '0', '0', 'admin', sysdate(), '�û�/����/�ɵ��걨'),
(103, 'ϵͳ����Ա', 'vpp_config', 13, '1', 1, 1, '0', '0', 'admin', sysdate(), '��Դ�Խ�������')
ON DUPLICATE KEY UPDATE role_name=VALUES(role_name), role_key=VALUES(role_key), remark=VALUES(remark), status='0', del_flag='0';

-- ----------------------------
-- Demo users (user_id 110~113)
-- ----------------------------
INSERT INTO sys_user(user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar, password, status, del_flag, login_ip, login_date, pwd_update_date, create_by, create_time, remark)
VALUES
(110, 103, 'vpp_ops', '��Ӫֵ��', '00', 'ops@vpp.local', '13800000110', '0', '', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '', null, sysdate(), 'admin', sysdate(), '��ʾ����Ӫֵ��Ա'),
(111, 103, 'vpp_dispatch', '���ص���', '00', 'dispatch@vpp.local', '13800000111', '0', '', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '', null, sysdate(), 'admin', sysdate(), '��ʾ�����ص���Ա'),
(112, 103, 'vpp_resource', '��Դ����', '00', 'resource@vpp.local', '13800000112', '0', '', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '', null, sysdate(), 'admin', sysdate(), '��ʾ����Դ����Ա'),
(113, 103, 'vpp_config', 'ϵͳ����', '00', 'config@vpp.local', '13800000113', '0', '', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '', null, sysdate(), 'admin', sysdate(), '��ʾ��ϵͳ����Ա')
ON DUPLICATE KEY UPDATE nick_name=VALUES(nick_name), password=VALUES(password), status='0', del_flag='0', remark=VALUES(remark);

INSERT INTO sys_user_role(user_id, role_id)
SELECT 110, 100 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id=110 AND role_id=100);
INSERT INTO sys_user_role(user_id, role_id)
SELECT 111, 101 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id=111 AND role_id=101);
INSERT INTO sys_user_role(user_id, role_id)
SELECT 112, 102 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id=112 AND role_id=102);
INSERT INTO sys_user_role(user_id, role_id)
SELECT 113, 103 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id=113 AND role_id=103);

-- ----------------------------
-- Helper: grant menu list to a role (idempotent)
-- ----------------------------
-- 100 ��Ӫֵ�ࣺ��ʻ�ա����ɡ�ִ�м�⡢���桢�������֡�֪ʶ��ֻ��
DELETE FROM sys_role_menu WHERE role_id = 100;
INSERT INTO sys_role_menu(role_id, menu_id) VALUES
(100, 2000),
(100, 2200),(100, 2201),(100, 2202),
(100, 2400),(100, 2402),
(100, 2500),
(100, 2700),(100, 2701),(100, 2703);

-- 101 ���ص��ȣ�����ȫ�� + ���ܵ��� + ���ɲ鿴 + ��ʻ��
DELETE FROM sys_role_menu WHERE role_id = 101;
INSERT INTO sys_role_menu(role_id, menu_id) VALUES
(101, 2000),
(101, 2200),(101, 2201),(101, 2202),
(101, 2400),(101, 2401),(101, 2402),(101, 2403),(101, 2404),
(101, 2500),
(101, 2700),(101, 2701),(101, 2702),(101, 2703);

-- 102 ��Դ�������û�/����/�ɵ�/���� + ��ʻ��ֻ����Ч��
DELETE FROM sys_role_menu WHERE role_id = 102;
INSERT INTO sys_role_menu(role_id, menu_id) VALUES
(102, 2000),
(102, 2100),(102, 2101),(102, 2102),
(102, 21010),(102, 21011),(102, 21012),(102, 21013),
(102, 21020),(102, 21021),(102, 21022),(102, 21023),
(102, 2200),(102, 2201),(102, 2202),
(102, 2300),(102, 2301),(102, 2302),
(102, 2700),(102, 2703);

-- 103 system config: knowledge + cockpit (adapter menu removed)
DELETE FROM sys_role_menu WHERE role_id = 103;
INSERT INTO sys_role_menu(role_id, menu_id) VALUES
(103, 2000),
(103, 2700),(103, 2703);

-- keep admin (role 1) fully authorized for VPP menus
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, menu_id FROM sys_menu WHERE menu_id >= 2000 AND menu_id < 3000
AND NOT EXISTS (SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = sys_menu.menu_id);

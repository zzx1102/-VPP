-- settle/carbon menu split (safe ASCII file; names set via HEX UTF-8)
UPDATE sys_menu SET menu_name=CONVERT(UNHEX('E694B6E79B8AE6B58BE7AE97') USING utf8mb4), parent_id='0', order_num=5, path='settle', component=NULL, query='', route_name='', is_frame=1, is_cache=0, menu_type='M', visible='0', status='0', perms='', icon='money', remark='settle dir' WHERE menu_id=2500;

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(2501, CONVERT(UNHEX('E694B6E79B8AE6A8A1E68B9FE6B58BE7AE97') USING utf8mb4), '2500', 1, 'sim', 'vpp/settle/sim', '', 'SettleSim', 1, 0, 'C', '0', '0', 'vpp:settle:sim', 'edit', 'admin', sysdate(), '', NULL, 'settle sim'),
(2502, CONVERT(UNHEX('E7BB93E7AE97E58FB0E8B4A6') USING utf8mb4), '2500', 2, 'detail', 'vpp/settle/detail', '', 'SettleDetail', 1, 0, 'C', '0', '0', 'vpp:settle:detail', 'list', 'admin', sysdate(), '', NULL, 'settle ledger')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), parent_id=VALUES(parent_id), order_num=VALUES(order_num), path=VALUES(path), component=VALUES(component), route_name=VALUES(route_name), menu_type=VALUES(menu_type), perms=VALUES(perms), icon=VALUES(icon), remark=VALUES(remark);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(2800, CONVERT(UNHEX('E7A2B3E8B584E4BAA7E7AEA1E79086') USING utf8mb4), '0', 6, 'carbon', NULL, '', '', 1, 0, 'M', '0', '0', '', 'chart', 'admin', sysdate(), '', NULL, 'carbon dir')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), parent_id=VALUES(parent_id), order_num=VALUES(order_num), path=VALUES(path), component=VALUES(component), menu_type=VALUES(menu_type), perms=VALUES(perms), icon=VALUES(icon), remark=VALUES(remark);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(2801, CONVERT(UNHEX('E7A2B3E68E92E6A0B8E7AE97') USING utf8mb4), '2800', 1, 'calc', 'vpp/carbon/calc', '', 'CarbonCalc', 1, 0, 'C', '0', '0', 'vpp:carbon:calc', 'dashboard', 'admin', sysdate(), '', NULL, 'carbon calc'),
(2802, CONVERT(UNHEX('E5878FE68E92E58FB0E8B4A6') USING utf8mb4), '2800', 2, 'record', 'vpp/carbon/record', '', 'CarbonRecord', 1, 0, 'C', '0', '0', 'vpp:carbon:record', 'documentation', 'admin', sysdate(), '', NULL, 'carbon record')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), parent_id=VALUES(parent_id), order_num=VALUES(order_num), path=VALUES(path), component=VALUES(component), route_name=VALUES(route_name), menu_type=VALUES(menu_type), perms=VALUES(perms), icon=VALUES(icon), remark=VALUES(remark);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM (SELECT 1 AS role_id UNION SELECT 100 UNION SELECT 101) r
CROSS JOIN (SELECT 2500 AS menu_id UNION SELECT 2501 UNION SELECT 2502 UNION SELECT 2800 UNION SELECT 2801 UNION SELECT 2802) m
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id=r.role_id AND x.menu_id=m.menu_id);

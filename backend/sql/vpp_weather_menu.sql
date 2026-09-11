-- weather-price menu (safe ASCII; names via HEX UTF-8)
-- 气象电价 / 气象地图 / 预测与电价

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(2900, CONVERT(UNHEX('E6B094E8B1A1E794B5E4BBB7') USING utf8mb4), '0', 7, 'weather', NULL, '', '', 1, 0, 'M', '0', '0', '', 'international', 'admin', sysdate(), '', NULL, 'weather price dir')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), parent_id=VALUES(parent_id), order_num=VALUES(order_num), path=VALUES(path), component=VALUES(component), menu_type=VALUES(menu_type), perms=VALUES(perms), icon=VALUES(icon), remark=VALUES(remark);

INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark) VALUES
(2901, CONVERT(UNHEX('E6B094E8B1A1E59CB0E59BBE') USING utf8mb4), '2900', 1, 'map', 'vpp/weather/map', '', 'WeatherMap', 1, 0, 'C', '0', '0', 'vpp:weather:view', 'guide', 'admin', sysdate(), '', NULL, 'shanxi weather map'),
(2902, CONVERT(UNHEX('E9A284E6B58BE4B88EE794B5E4BBB7') USING utf8mb4), '2900', 2, 'price', 'vpp/weather/price', '', 'WeatherPrice', 1, 0, 'C', '0', '0', 'vpp:weather:view', 'chart', 'admin', sysdate(), '', NULL, 'forecast and price impact')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), parent_id=VALUES(parent_id), order_num=VALUES(order_num), path=VALUES(path), component=VALUES(component), route_name=VALUES(route_name), menu_type=VALUES(menu_type), perms=VALUES(perms), icon=VALUES(icon), remark=VALUES(remark);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM (SELECT 1 AS role_id UNION SELECT 100 UNION SELECT 101) r
CROSS JOIN (SELECT 2900 AS menu_id UNION SELECT 2901 UNION SELECT 2902) m
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id=r.role_id AND x.menu_id=m.menu_id);

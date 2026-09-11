-- 碳排放中和菜单（执行一次即可）
-- 路径：碳排放中和 → vpp/carbon/index
-- 建议：mysql --default-character-set=utf8mb4

INSERT INTO sys_menu VALUES('2800', '碳排放中和', '0', '6', 'carbon', 'vpp/carbon/index', '', 'Carbon', 1, 0, 'C', '0', '0', 'vpp:carbon:view', 'chart', 'admin', sysdate(), '', null, '排放/减排/绿电抵消与中和进度')
ON DUPLICATE KEY UPDATE menu_name = VALUES(menu_name), path = VALUES(path), component = VALUES(component), perms = VALUES(perms), remark = VALUES(remark);

-- 超管角色授权
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, 2800 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1 AND menu_id = 2800);

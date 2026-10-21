-- Remove multi-day load compare menu (menu_id 2202)
DELETE FROM sys_role_menu WHERE menu_id = 2202;
DELETE FROM sys_menu WHERE menu_id = 2202;

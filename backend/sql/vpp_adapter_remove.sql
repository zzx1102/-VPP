-- Remove energy adapter menu completely (menu_id 2600)
DELETE FROM sys_role_menu WHERE menu_id = 2600;
DELETE FROM sys_menu WHERE menu_id = 2600;

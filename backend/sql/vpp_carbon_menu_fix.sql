-- Fix carbon menu Chinese (run with utf8mb4)
UPDATE sys_menu
SET menu_name = '碳排放中和',
    remark = '排放/减排/绿电抵消与中和进度',
    path = 'carbon',
    component = 'vpp/carbon/index',
    perms = 'vpp:carbon:view'
WHERE menu_id = 2800;

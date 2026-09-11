-- Rename menu/scheme labels: 政府调控 -> 电网调控 (safe to re-run)
UPDATE sys_menu
SET menu_name = '电网调控需求', remark = '电网调控指令'
WHERE menu_id = 2403;

UPDATE vpp_control_scheme
SET description = '按各户号最大可下调能力比例分摊电网削峰目标'
WHERE scheme_code = 'SCH-BALANCED' AND description LIKE '%政府%';

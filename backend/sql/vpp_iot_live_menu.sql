-- �ѷ����������·������Ѳ��� 3D ģ��ɳ�̣�ѡ����ɫ LED ���·�����
-- ����ִ�й��ɰ�ű������б��ļ�����������˵���
SET NAMES utf8mb4;

DELETE FROM sys_role_menu
WHERE menu_id IN (SELECT menu_id FROM sys_menu WHERE component = 'vpp/control/live');

DELETE FROM sys_menu WHERE component = 'vpp/control/live';

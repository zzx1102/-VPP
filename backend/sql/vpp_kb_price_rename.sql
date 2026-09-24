-- ����֪ʶ�� �� ��������֪ʶ�⣨���п������ű���
-- charset: utf8mb4

-- 1) �˵�����
UPDATE sys_menu
SET menu_name = '��������֪ʶ��',
    remark = '�豸���� + ������֪ʶ��Ŀ'
WHERE menu_id = 2701;

-- 2) ��ע����չ��֧�� PRICE ���ͣ�varchar ����Ľṹ��
ALTER TABLE vpp_kb_article
  MODIFY COLUMN resource_type varchar(20) NOT NULL DEFAULT 'ALL'
    COMMENT 'LOAD/STORAGE/PV/CHARGE/PRICE/ALL',
  MODIFY COLUMN action_code varchar(32) DEFAULT ''
    COMMENT 'AC_TEMP/ESS_DISCHARGE/EV_DELAY/LOAD_SHED/PV_CURTAIL/PRICE_ERR',
  COMMENT = '��������֪ʶ����Ŀ';

-- 3) ���֪ʶʾ��
INSERT INTO vpp_kb_article(title, resource_type, scenario, keywords, summary, content, action_code, param_hint, priority, status, create_by, create_time)
SELECT * FROM (
  SELECT '����۵͹�������Դ����' AS title, 'PRICE' AS resource_type, 'PEAK_DOWN' AS scenario,
    '���,���,����Դ,���,Ԥ��Ա�' AS keywords,
    '���Ԥ��ƫ�ͳ�����/����Դ��������ƫ���й�' AS summary,
    'Ԥ��Աȳ���ģʽ�����Ԥ�����ʵ�ʶ�����/���ɹ����йأ������߷�ƫ����˶Լ���������Դռ�ȡ�' AS content,
    'PRICE_ERR' AS action_code, 'focus=noon,renewable' AS param_hint, 35 AS priority,
    '0' AS status, 'admin' AS create_by, sysdate() AS create_time
) t WHERE NOT EXISTS (SELECT 1 FROM vpp_kb_article WHERE title='����۵͹�������Դ����');

-- 4) �ɵ�������ˮ˵���������ࣩ
INSERT INTO vpp_kb_article(title, resource_type, scenario, keywords, summary, content, action_code, param_hint, priority, status, create_by, create_time)
SELECT * FROM (
  SELECT '����Ǳ����ʵ�ʿ�����ˮ' AS title, 'ALL' AS resource_type, 'PEAK_DOWN' AS scenario,
    '�ɵ�����,����Ǳ��,��ˮ,�걨,ͬʱ��,SOC' AS keywords,
    '�/���ɵ������ޣ��걨�����Ҫ�����ʡ�SOC��ͬʱ������Ʒ�ʽ' AS summary,
    '�ۺϿյ�/����/���/���ʱ����������µ����������ޣ�ʵ�ʿ����������Լ����SOC��ͬʱ������Ʒ�ʽ����ϵͳ�Կɵ�����96���걨Ϊʵ�ʿ�������' AS content,
    'CAPACITY_NOTE' AS action_code, 'useFlexDeclare=true' AS param_hint, 30 AS priority,
    '0' AS status, 'admin' AS create_by, sysdate() AS create_time
) t WHERE NOT EXISTS (SELECT 1 FROM vpp_kb_article WHERE title='����Ǳ����ʵ�ʿ�����ˮ');

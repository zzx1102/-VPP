-- 分摊方案种子数据补充：电价加权 / 消纳优先 / AI 强化学习
-- 幂等写法（INSERT ... SELECT ... FROM DUAL WHERE NOT EXISTS），可重复执行

INSERT INTO vpp_control_scheme(scheme_code, scheme_name, alloc_mode, description, status, create_by, create_time)
SELECT 'SCH-PRICE', '按电价加权分摊方案', 'PRICE_WEIGHT', '窗口内各点目标按预测电价加权，高价时段多削、低价时段少削，总削减电量与均衡分摊持平', '0', 'admin', sysdate()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM vpp_control_scheme WHERE scheme_code='SCH-PRICE');

INSERT INTO vpp_control_scheme(scheme_code, scheme_name, alloc_mode, description, status, create_by, create_time)
SELECT 'SCH-CONSUME', '消纳优先分摊方案', 'CONSUME_FIRST', '优先调用可调负荷与充电设施，其次储能放电，光伏限发垫后，避免为降负荷丢弃绿电', '0', 'admin', sysdate()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM vpp_control_scheme WHERE scheme_code='SCH-CONSUME');

INSERT INTO vpp_control_scheme(scheme_code, scheme_name, alloc_mode, description, status, create_by, create_time)
SELECT 'SCH-AI-PPO', 'AI强化学习分摊方案', 'AI_PPO', '安全约束 PPO 按负荷、储能、充电、光伏资源组协同分配；推理服务不可用时自动回退均衡分摊', '0', 'admin', sysdate()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM vpp_control_scheme WHERE scheme_code='SCH-AI-PPO');

-- 电网排放因子：留空表示使用代码兜底值 0.5703（修改此处即可全局生效，成绩单与碳排页同源）
INSERT INTO sys_config(config_name, config_key, config_value, config_type, create_by, create_time, remark)
SELECT '虚拟电厂电网排放因子', 'vpp.carbon.factor', '0.5703', 'N', 'admin', sysdate(), 'tCO2/MWh，用于减排量折算；留空则用代码兜底值'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key='vpp.carbon.factor');

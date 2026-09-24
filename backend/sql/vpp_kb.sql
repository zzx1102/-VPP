-- VPP regulation knowledge base + AI advice (run after vpp_v1 / vpp_gov_scheme)
-- charset: utf8mb4
CREATE TABLE IF NOT EXISTS vpp_kb_article (
  article_id      bigint(20)     NOT NULL AUTO_INCREMENT,
  title           varchar(100)   NOT NULL,
  resource_type   varchar(20)    NOT NULL DEFAULT 'ALL' COMMENT 'LOAD/STORAGE/PV/CHARGE/PRICE/ALL',
  scenario        varchar(32)    NOT NULL DEFAULT 'PEAK_DOWN' COMMENT 'PEAK_DOWN/VALLEY_UP/EMERGENCY',
  keywords        varchar(200)   DEFAULT '',
  summary         varchar(255)   DEFAULT '',
  content         text           NOT NULL,
  action_code     varchar(32)    DEFAULT '' COMMENT 'AC_TEMP/ESS_DISCHARGE/EV_DELAY/LOAD_SHED/PV_CURTAIL/PRICE_ERR',
  param_hint      varchar(255)   DEFAULT '' COMMENT 'e.g. deltaTempC=1~3',
  priority        int(4)         DEFAULT 50,
  status          char(1)        DEFAULT '0' COMMENT '0=enable 1=disable',
  create_by       varchar(64)    DEFAULT '',
  create_time     datetime       DEFAULT NULL,
  update_by       varchar(64)    DEFAULT '',
  update_time     datetime       DEFAULT NULL,
  remark          varchar(255)   DEFAULT NULL,
  PRIMARY KEY (article_id),
  KEY idx_kb_type (resource_type, scenario, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='调控与电价知识库条目';

INSERT INTO vpp_kb_article(title, resource_type, scenario, keywords, summary, content, action_code, param_hint, priority, status, create_by, create_time)
SELECT * FROM (
  SELECT '办公空调上调设定温度' AS title, 'LOAD' AS resource_type, 'PEAK_DOWN' AS scenario,
    '空调,温度,暖通,中央空调' AS keywords,
    '削峰时段上调冷房设定温度，降低压缩机负荷' AS summary,
    '电网要求削峰时，企业/办公负荷优先调节暖通空调：
1) 将设定温度上调 1〖3℃（在舒适区间内）；
2) 关闭非必要区域末端；
3) 预冷/预热在窗口前完成。
经验：温度每上调约 1℃，中央空调电耗可下降约 5%〖10%（视建筑与设备而定）。' AS content,
    'AC_TEMP' AS action_code, 'deltaTempC=1~3,comfortMax=28' AS param_hint, 10 AS priority, '0' AS status, 'admin' AS create_by, sysdate() AS create_time
) t WHERE NOT EXISTS (SELECT 1 FROM vpp_kb_article WHERE title='办公空调上调设定温度');

INSERT INTO vpp_kb_article(title, resource_type, scenario, keywords, summary, content, action_code, param_hint, priority, status, create_by, create_time)
SELECT * FROM (
  SELECT '照明与非生产负荷削减', 'LOAD', 'PEAK_DOWN', '照明,插座,办公设备',
    '关闭非必要照明与休眠/办公设备',
    '适用商场、写字楼、校园公共区域：
1) 公共区域照明降到安全照度；
2) 休眠与墙插非必要设备；
3) 与空调调节配合可提高响应成功率。
注意保留安全照明与应急通道。',
    'LOAD_SHED', 'shedRatio=0.05~0.15', 20, '0', 'admin', sysdate()
) t WHERE NOT EXISTS (SELECT 1 FROM vpp_kb_article WHERE title='照明与非生产负荷削减');

INSERT INTO vpp_kb_article(title, resource_type, scenario, keywords, summary, content, action_code, param_hint, priority, status, create_by, create_time)
SELECT * FROM (
  SELECT '储能电站放电支撑', 'STORAGE', 'PEAK_DOWN', '储能,放电,SOC',
    '削峰窗口内按幂储能放电，快速填补下调目标',
    '储能资源响应速度快，适合电网紧急时段：
1) 提前核实可用 SOC（建议 ≥40%）；
2) 在指令时段按分摊功率放电；
3) 监控 SOC 下限，避免过放。
若计划功率不超过户号 maxDownMw，时段与需求起止点一致。',
    'ESS_DISCHARGE', 'socMin=0.2,useMaxDown=true', 5, '0', 'admin', sysdate()
) t WHERE NOT EXISTS (SELECT 1 FROM vpp_kb_article WHERE title='储能电站放电支撑');

INSERT INTO vpp_kb_article(title, resource_type, scenario, keywords, summary, content, action_code, param_hint, priority, status, create_by, create_time)
SELECT * FROM (
  SELECT '充电设施有序控制', 'CHARGE', 'PEAK_DOWN', '充电桩,有序充,限幂',
    '推迟或限功率充电，将载荷移出峰窗口',
    '充电设施可调性强：
1) 峰时段限制枪/站功率；
2) 预约充电移至谷段；
3) V2G 场景可短时反向放电（若设备支持）。
建议：按目标下调占比决定限功比例与是否允许新启动。',
    'EV_DELAY', 'limitRatio=0.3~0.8;shiftToValley=true', 8, '0', 'admin', sysdate()
) t WHERE NOT EXISTS (SELECT 1 FROM vpp_kb_article WHERE title='充电设施有序控制');

INSERT INTO vpp_kb_article(title, resource_type, scenario, keywords, summary, content, action_code, param_hint, priority, status, create_by, create_time)
SELECT * FROM (
  SELECT '分布式光伏限发说明', 'PV', 'PEAK_DOWN', '光伏,限发,消纳',
    '下调场景一般不优先限光，仅在特殊要求时限发',
    '若峰时段光伏占比高且由电网要求下调有限。
仅在局地消纳与并网约束需要时，可短时限发。
优先调用储能、可中断负荷，避免影响绿电消纳指标。',
    'PV_CURTAIL', 'preferOther=true', 80, '0', 'admin', sysdate()
) t WHERE NOT EXISTS (SELECT 1 FROM vpp_kb_article WHERE title='分布式光伏限发说明');

INSERT INTO vpp_kb_article(title, resource_type, scenario, keywords, summary, content, action_code, param_hint, priority, status, create_by, create_time)
SELECT * FROM (
  SELECT '通用调控响应检查清单', 'ALL', 'PEAK_DOWN', '检查,清单,安全',
    '下发前安全与执行约束',
    '不论资源类型，执行前确认：
1) 参与户号通讯正常；
2) 不影响生产/设备安全；
3) 目标功率不超过申报可下调容量；
4) 回滚与偏差考核已就位；
5) 模式明确（仿真 SIM / 实控 LIVE）。',
    'CHECKLIST', 'mustPass=true', 100, '0', 'admin', sysdate()
) t WHERE NOT EXISTS (SELECT 1 FROM vpp_kb_article WHERE title='通用调控响应检查清单');

INSERT INTO vpp_kb_article(title, resource_type, scenario, keywords, summary, content, action_code, param_hint, priority, status, create_by, create_time)
SELECT * FROM (
  SELECT '午间电价低估与新能源出力', 'PRICE', 'PEAK_DOWN', '电价,误差,新能源,午间,预测对比',
    '午间预测偏低常与光伏/新能源出力估计偏差有关',
    '预测对比常见模式：
1) 午间（11:00~14:00）预测低于实际：多与光伏出力或负荷回升估计不准有关；
2) 早晚高峰预测偏高：气象规则对尖峰抬升过猛；
3) 峰时误差大时，先核对新能源宏观占比与季节特征，再调调度关注点。
用户确认「分析没问题」后，可将当日误差判断沉淀为本类电价知识。',
    'PRICE_ERR', 'focus=noon,renewable', 35, '0', 'admin', sysdate()
) t WHERE NOT EXISTS (SELECT 1 FROM vpp_kb_article WHERE title='午间电价低估与新能源出力');

INSERT INTO vpp_kb_article(title, resource_type, scenario, keywords, summary, content, action_code, param_hint, priority, status, create_by, create_time)
SELECT * FROM (
  SELECT '理论潜力大实际可用缩水', 'ALL', 'PEAK_DOWN', '可调容量,理论潜力,缩水,申报,同时率,SOC',
    '额定/最大可调是上限；申报与调用要扣舒适、SOC、同时率与控制方式',
    '聚合空调、储能、光伏、充电等资源时：
1) 户号额定功率、最大可下调是理论上限；
2) 空调受舒适区限制，储能受 SOC/倍率限制；
3) 资源不同时在线，不能简单相加；
4) LOCAL 控制与通讯风险需留裕度。
本系统以【可调能力】96 点申报为实际可用量，编制计划优先用申报而非理论最大值。',
    'CAPACITY_NOTE', 'useFlexDeclare=true', 30, '0', 'admin', sysdate()
) t WHERE NOT EXISTS (SELECT 1 FROM vpp_kb_article WHERE title='理论潜力大实际可用缩水');

-- menus
INSERT INTO sys_menu VALUES('2700', '智能调控', '0', '7', 'ai', null, '', '', 1, 0, 'M', '0', '0', '', 'education', 'admin', sysdate(), '', null, '知识库、服务助手与规则建议')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), path=VALUES(path), remark=VALUES(remark);
INSERT INTO sys_menu VALUES('2701', '调控与电价知识库', '2700', '2', 'kb', 'vpp/kb/index', '', '', 1, 0, 'C', '0', '0', 'vpp:kb:list', 'documentation', 'admin', sysdate(), '', null, '设备调控 + 电价误差知识条目')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), component=VALUES(component), perms=VALUES(perms), order_num=VALUES(order_num), remark=VALUES(remark);
INSERT INTO sys_menu VALUES('2702', '调控规则建议', '2700', '3', 'advice', 'vpp/kb/advice', '', '', 1, 0, 'C', '0', '0', 'vpp:kb:advice', 'guide', 'admin', sysdate(), '', null, '规则引擎按需求生成参数建议')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), component=VALUES(component), perms=VALUES(perms), order_num=VALUES(order_num), remark=VALUES(remark);
INSERT INTO sys_menu VALUES('2703', '服务助手', '2700', '1', 'chat', 'vpp/kb/chat', '', '', 1, 0, 'C', '0', '0', 'vpp:kb:advice', 'message', 'admin', sysdate(), '', null, '名词解释与运维问答（AI定位）')
ON DUPLICATE KEY UPDATE menu_name=VALUES(menu_name), component=VALUES(component), perms=VALUES(perms), order_num=VALUES(order_num), remark=VALUES(remark);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 1, 2700 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=2700);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 1, 2701 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=2701);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 1, 2702 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=2702);
INSERT INTO sys_role_menu (role_id, menu_id) SELECT 1, 2703 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id=1 AND menu_id=2703);

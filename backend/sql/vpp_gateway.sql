-- 网关与小设备接入基础表
-- 只定义平台侧通用模型，不绑定具体厂商协议；协议适配由后续接入服务实现。

CREATE TABLE IF NOT EXISTS vpp_gateway (
  gateway_id              bigint(20)      NOT NULL AUTO_INCREMENT COMMENT '网关ID',
  gateway_code            varchar(64)     NOT NULL COMMENT '网关编号',
  gateway_name            varchar(100)    NOT NULL COMMENT '网关名称',
  protocol                varchar(20)     NOT NULL COMMENT 'MQTT/HTTP/MODBUS_TCP',
  endpoint                varchar(255)    DEFAULT NULL COMMENT '接入地址',
  credential_ciphertext   varchar(512)    DEFAULT NULL COMMENT '加密后的接入凭据',
  firmware_version        varchar(64)     DEFAULT NULL COMMENT '固件版本',
  online_status            char(1)         DEFAULT '0' COMMENT '0离线 1在线',
  last_heartbeat           datetime        DEFAULT NULL COMMENT '最后心跳时间',
  status                  char(1)         DEFAULT '0' COMMENT '0正常 1停用',
  dept_id                 bigint(20)      DEFAULT NULL COMMENT '所属部门',
  remark                  varchar(500)    DEFAULT NULL COMMENT '备注',
  create_by               varchar(64)     DEFAULT '',
  create_time             datetime        DEFAULT NULL,
  update_by               varchar(64)     DEFAULT '',
  update_time             datetime        DEFAULT NULL,
  PRIMARY KEY (gateway_id),
  UNIQUE KEY uk_gateway_code (gateway_code),
  KEY idx_gateway_status (status, online_status),
  KEY idx_gateway_heartbeat (last_heartbeat),
  KEY idx_gateway_dept (dept_id)
) ENGINE=InnoDB COMMENT='虚拟电厂接入网关';

CREATE TABLE IF NOT EXISTS vpp_gateway_device (
  gateway_device_id       bigint(20)      NOT NULL AUTO_INCREMENT COMMENT '绑定ID',
  gateway_id              bigint(20)      NOT NULL COMMENT '网关ID',
  device_id               bigint(20)      NOT NULL COMMENT 'VPP设备ID',
  point_code              varchar(100)    NOT NULL COMMENT '设备点位编码',
  telemetry_mapping       text            COMMENT '遥测点位映射JSON',
  control_mapping         text            COMMENT '控制点位映射JSON',
  status                  char(1)         DEFAULT '0' COMMENT '0正常 1停用',
  create_time             datetime        DEFAULT NULL,
  update_time             datetime        DEFAULT NULL,
  PRIMARY KEY (gateway_device_id),
  UNIQUE KEY uk_gateway_device_point (gateway_id, device_id, point_code),
  KEY idx_gateway_device_device (device_id),
  KEY idx_gateway_device_gateway (gateway_id)
) ENGINE=InnoDB COMMENT='网关设备与点位映射';

CREATE TABLE IF NOT EXISTS vpp_device_telemetry (
  telemetry_id            bigint(20)      NOT NULL AUTO_INCREMENT COMMENT '遥测记录ID',
  device_id               bigint(20)      NOT NULL COMMENT '设备ID',
  metric_code             varchar(64)     NOT NULL COMMENT '指标编码',
  metric_value            decimal(18,6)   DEFAULT NULL COMMENT '指标值',
  metric_text             varchar(255)    DEFAULT NULL COMMENT '非数值指标值',
  quality                 varchar(20)     DEFAULT 'GOOD' COMMENT 'GOOD/BAD/UNCERTAIN',
  collect_time            datetime        NOT NULL COMMENT '设备采集时间',
  receive_time            datetime        NOT NULL COMMENT '平台接收时间',
  PRIMARY KEY (telemetry_id),
  KEY idx_telemetry_device_time (device_id, collect_time),
  KEY idx_telemetry_metric_time (metric_code, collect_time)
) ENGINE=InnoDB COMMENT='设备遥测历史';

CREATE TABLE IF NOT EXISTS vpp_control_command (
  command_id              bigint(20)      NOT NULL AUTO_INCREMENT COMMENT '指令ID',
  command_no              varchar(64)     NOT NULL COMMENT '幂等指令号',
  device_id               bigint(20)      NOT NULL COMMENT '设备ID',
  plan_id                 bigint(20)      DEFAULT NULL COMMENT '来源调控计划',
  command_type            varchar(40)     NOT NULL COMMENT '指令类型',
  payload                 text            NOT NULL COMMENT '下发参数JSON',
  status                  varchar(20)     NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/SENT/ACK/FAILED/TIMEOUT',
  retry_count             int(8)          NOT NULL DEFAULT 0,
  sent_time               datetime        DEFAULT NULL,
  ack_time                datetime        DEFAULT NULL,
  error_message           varchar(500)    DEFAULT NULL,
  create_by               varchar(64)     DEFAULT '',
  create_time             datetime        DEFAULT NULL,
  PRIMARY KEY (command_id),
  UNIQUE KEY uk_command_no (command_no),
  KEY idx_command_device_time (device_id, create_time),
  KEY idx_command_plan (plan_id),
  KEY idx_command_status (status, create_time)
) ENGINE=InnoDB COMMENT='设备控制指令审计';


# ESP32-S3 本机联调：Wi-Fi → HTTP → 虚拟电厂遥测表

这个示例每 10 秒读取一次 ESP32-S3 的 GPIO4 ADC 原始值，向后端上报 `adc_raw`。它先验证网络、鉴权和数据库链路；**原始值不是电压、功率或其他真实传感器读数**。确定传感器型号后，再替换 `.ino` 中的 `analogRead(SENSOR_PIN)` 和 `metricCode`。

## 1. 后端准备

1. 在目标 MySQL 库执行 `backend/sql/vpp_gateway.sql`，创建网关、点位映射和遥测表。若这些表已存在，不需要重建。
2. 在平台「设备台账」里创建或找到**三个正常状态的设备**，分别记下互不相同的 `device_code`。若先只想看到三个离线网关，也可以先登记网关，稍后再绑定设备。
3. 把 `backend/sql/vpp_gateway_esp32_setup.sql` 中的 `@device_code_1/2/3` 改为这三个真实编码，并将 `@endpoint` 改为后端地址，然后执行脚本。最后的 `SELECT` 应返回 `ESP32S3-001/002/003` 三行；`device_code` 为空表示该网关尚未绑定设备。
4. 启动 Spring Boot 前设置环境变量 `VPP_GATEWAY_INGEST_TOKEN`（至少 32 个字符），固件里填同一个令牌。不要把真实令牌提交到 Git。未配置时上报接口返回 HTTP 503。
5. 确保开发板能访问后端的 IP 和端口 8080。固件里的 `API_URL` 必须填写电脑/服务器的可达 IP，不能填 `localhost`。

接口为 `POST /iot/gateway/telemetry`，请求头为 `X-Gateway-Token: <你的令牌>`。后端按 `gatewayCode + pointCode` 查找已绑定设备，然后写入 `vpp_device_telemetry` 并更新 `vpp_gateway.last_heartbeat`。

## 2. 烧录开发板

1. 在 Arduino IDE 安装 Espressif ESP32 开发板支持包，选择与实际板卡相符的 ESP32-S3 型号、USB 串口选项和端口。
2. 打开 `esp32s3-http-gateway.ino`，修改 `WIFI_SSID`、`WIFI_PASSWORD`、`API_URL`、`GATEWAY_TOKEN`。
3. 三块板分别烧录，`GATEWAY_CODE` 依次填写 `ESP32S3-001`、`ESP32S3-002`、`ESP32S3-003`；`POINT_CODE` 都填 `GPIO4-ADC`。每块板都要使用自己的网关编号，否则平台无法区分三块板。
4. 用 USB-C 烧录，打开 115200 波特率串口监视器。看到 `Telemetry HTTP status: 200` 表示上报成功。

ESP32-S3 使用 2.4 GHz Wi-Fi。这个测试不要求传感器接线：GPIO4 若悬空，`adc_raw` 数字会变化，但仍能验证数据链路。若接模拟传感器，先核对**实际开发板的引脚图**和传感器输出范围；传感器 GND 与开发板 GND 共地，输出只接可承受 3.3 V 逻辑的 ADC 引脚，不要直接接 5 V。RS485、LoRa、Zigbee 需要对应的收发模块和协议代码；本示例不包含这些协议。

若网络没有公网 NTP，固件会省略 `timestamp`，后端以接收时间记录 `collect_time`，仍可在局域网联调。

## 3. 查验数据库

启动虚拟电厂后，打开**资源管理 → 设备台账**，页面上方的「ESP32 网关接入」会显示三张卡片。只执行登记 SQL 时显示“待上线”；固件开始上报后，卡片显示在线状态、绑定设备、最后心跳和最新 `adc_raw`。页面每 10 秒刷新一次；超过 90 秒没有心跳会显示离线。网关状态与设备台账是两个概念：登记三块网关不会凭空生成三个 VPP 设备。

```sql
SELECT t.device_id, d.device_code, t.metric_code, t.metric_value,
       t.collect_time, t.receive_time
FROM vpp_device_telemetry t
JOIN vpp_device d ON d.device_id = t.device_id
ORDER BY t.telemetry_id DESC
LIMIT 20;
```

常见状态码：`401` 为令牌不匹配；`404` 为网关未登记或已停用；`400` 为点位未绑定、映射不唯一或 JSON 格式错误；`503` 为后端令牌未配置或数据库不可用。连接超时通常是 IP、端口、防火墙或网络不通。

当前固件用明文 HTTP，只适合可信的本机或局域网联调。以后连接公网服务器时，应改为 HTTPS 并验证服务器证书，然后再填公网地址。

-- 三块 ESP32-S3 的网关登记；先执行 backend/sql/vpp_gateway.sql。
-- 每块板烧录时分别填写唯一的 GATEWAY_CODE：ESP32S3-001、002、003。
-- 将下面三个设备编码改为设备台账里真实、互不相同的 device_code。
SET @device_code_1 = 'DEVICE-001';
SET @device_code_2 = 'DEVICE-002';
SET @device_code_3 = 'DEVICE-003';
SET @endpoint = 'http://<server-ip>:8080/iot/gateway/telemetry';

INSERT INTO vpp_gateway (gateway_code, gateway_name, protocol, endpoint, status, create_by, create_time)
VALUES
('ESP32S3-001', 'ESP32-S3 网关 1', 'HTTP', @endpoint, '0', 'admin', NOW()),
('ESP32S3-002', 'ESP32-S3 网关 2', 'HTTP', @endpoint, '0', 'admin', NOW()),
('ESP32S3-003', 'ESP32-S3 网关 3', 'HTTP', @endpoint, '0', 'admin', NOW())
ON DUPLICATE KEY UPDATE gateway_name = VALUES(gateway_name), protocol = VALUES(protocol),
                        endpoint = VALUES(endpoint), status = '0';

-- 如果设备编码尚不存在，网关仍会显示为“未绑定”，下面的 INSERT 不会伪造设备。
INSERT INTO vpp_gateway_device (gateway_id, device_id, point_code, status, create_time)
SELECT g.gateway_id, d.device_id, 'GPIO4-ADC', '0', NOW()
FROM vpp_gateway g JOIN vpp_device d ON d.device_code = @device_code_1 AND d.status = '0'
WHERE g.gateway_code = 'ESP32S3-001'
ON DUPLICATE KEY UPDATE status = '0';

INSERT INTO vpp_gateway_device (gateway_id, device_id, point_code, status, create_time)
SELECT g.gateway_id, d.device_id, 'GPIO4-ADC', '0', NOW()
FROM vpp_gateway g JOIN vpp_device d ON d.device_code = @device_code_2 AND d.status = '0'
WHERE g.gateway_code = 'ESP32S3-002'
ON DUPLICATE KEY UPDATE status = '0';

INSERT INTO vpp_gateway_device (gateway_id, device_id, point_code, status, create_time)
SELECT g.gateway_id, d.device_id, 'GPIO4-ADC', '0', NOW()
FROM vpp_gateway g JOIN vpp_device d ON d.device_code = @device_code_3 AND d.status = '0'
WHERE g.gateway_code = 'ESP32S3-003'
ON DUPLICATE KEY UPDATE status = '0';

SELECT g.gateway_code, g.gateway_name, d.device_code, gd.point_code,
       g.online_status, g.last_heartbeat
FROM vpp_gateway g
LEFT JOIN vpp_gateway_device gd ON gd.gateway_id = g.gateway_id AND gd.status = '0'
LEFT JOIN vpp_device d ON d.device_id = gd.device_id
WHERE g.gateway_code IN ('ESP32S3-001', 'ESP32S3-002', 'ESP32S3-003')
ORDER BY g.gateway_code;

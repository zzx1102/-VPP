package com.ruoyi.web.controller.vpp;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;

/** Read-only status for registered field gateways on the device ledger page. */
@RestController
@RequestMapping("/vpp/gateway")
public class VppGatewayController extends BaseController
{
    private static final long ONLINE_WINDOW_MS = 90_000L;
    private static final String DEMO_QUALITY = "DEMO";
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbcTemplate;

    public VppGatewayController(JdbcTemplate jdbcTemplate)
    {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PreAuthorize("@ss.hasPermi('vpp:device:list') or @ss.hasPermi('vpp:plan:dispatch')")
    @GetMapping("/list")
    public AjaxResult list()
    {
        List<GatewayInfo> gateways = jdbcTemplate.query(
                "SELECT gateway_id, gateway_code, gateway_name, firmware_version, status, last_heartbeat "
                        + "FROM vpp_gateway ORDER BY gateway_code",
                (rs, rowNum) -> new GatewayInfo(rs.getLong("gateway_id"), rs.getString("gateway_code"),
                        rs.getString("gateway_name"), rs.getString("firmware_version"),
                        rs.getString("status"), rs.getTimestamp("last_heartbeat")));

        List<GatewayStatus> result = new ArrayList<>(gateways.size());
        for (GatewayInfo gateway : gateways)
        {
            LatestMetric latest = jdbcTemplate.query(
                    "SELECT d.device_code, d.device_name, d.setpoint_default, d.sim_power_mw, gd.point_code, "
                            + "t.metric_code, t.metric_value, t.metric_text, t.quality, t.receive_time "
                            + "FROM vpp_gateway_device gd "
                            + "JOIN vpp_device d ON d.device_id = gd.device_id "
                            + "LEFT JOIN vpp_device_telemetry t ON t.telemetry_id = ("
                            + "SELECT t2.telemetry_id FROM vpp_device_telemetry t2 "
                            + "WHERE t2.device_id = gd.device_id ORDER BY t2.telemetry_id DESC LIMIT 1) "
                            + "WHERE gd.gateway_id = ? AND gd.status = '0' "
                            + "ORDER BY t.telemetry_id DESC, gd.gateway_device_id LIMIT 1",
                    rs -> rs.next() ? new LatestMetric(rs.getString("device_code"), rs.getString("device_name"),
                            rs.getBigDecimal("setpoint_default"), rs.getBigDecimal("sim_power_mw"),
                            rs.getString("point_code"), rs.getString("metric_code"), rs.getBigDecimal("metric_value"),
                            rs.getString("metric_text"), rs.getString("quality"), rs.getTimestamp("receive_time"))
                            : null,
                    gateway.id());

            Timestamp heartbeat = gateway.lastHeartbeat();
            long elapsed = heartbeat == null ? Long.MAX_VALUE : System.currentTimeMillis() - heartbeat.getTime();
            boolean online = "0".equals(gateway.status()) && elapsed >= 0 && elapsed <= ONLINE_WINDOW_MS;
            boolean demo = latest != null && DEMO_QUALITY.equalsIgnoreCase(latest.quality());
            if (demo && "0".equals(gateway.status()))
            {
                online = true;
                heartbeat = new Timestamp(System.currentTimeMillis());
            }
            String metricCode = latest == null ? null : latest.metricCode();
            BigDecimal metricValue = latest == null ? null : latest.metricValue();
            String metricText = latest == null ? null : latest.metricText();
            if (demo)
            {
                metricCode = "运行MW";
                metricValue = latest.simPowerMw();
                metricText = demoText(latest.setpoint(), latest.simPowerMw());
            }
            result.add(new GatewayStatus(gateway.code(), gateway.name(), gateway.firmwareVersion(), online,
                    formatTime(heartbeat), latest == null ? null : latest.deviceCode(),
                    latest == null ? null : latest.deviceName(), latest == null ? null : latest.pointCode(),
                    metricCode, metricValue, metricText,
                    latest == null ? null : formatTime(latest.receiveTime()), demo));
        }
        return success(result);
    }

    /** Demo rows follow the device ledger. A later GOOD sample from the board replaces them. */
    private String demoText(BigDecimal setpoint, BigDecimal powerMw)
    {
        String power = powerMw == null ? "--" : powerMw.setScale(3, RoundingMode.HALF_UP).toPlainString();
        if (setpoint == null)
        {
            return "运行 " + power + " MW";
        }
        String temp = setpoint.setScale(1, RoundingMode.HALF_UP).toPlainString();
        return "设定 " + temp + "℃ · 运行 " + power + " MW";
    }

    private String formatTime(Timestamp time)
    {
        return time == null ? null : TIME_FORMAT.format(time.toLocalDateTime());
    }

    private record GatewayInfo(Long id, String code, String name, String firmwareVersion,
            String status, Timestamp lastHeartbeat) {}

    private record LatestMetric(String deviceCode, String deviceName, BigDecimal setpoint, BigDecimal simPowerMw,
            String pointCode, String metricCode, BigDecimal metricValue, String metricText, String quality,
            Timestamp receiveTime) {}

    public record GatewayStatus(String gatewayCode, String gatewayName, String firmwareVersion,
            boolean online, String lastHeartbeat, String deviceCode, String deviceName, String pointCode,
            String metricCode, BigDecimal metricValue, String metricText, String latestReceiveTime, boolean demo) {}
}

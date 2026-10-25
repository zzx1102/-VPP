package com.ruoyi.web.controller.iot;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import com.ruoyi.common.annotation.Anonymous;
import com.ruoyi.common.annotation.RateLimiter;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;

/** HTTP telemetry receiver for Wi-Fi enabled field devices such as ESP32-S3. */
@Validated
@RestController
@RequestMapping("/iot/gateway")
public class Esp32TelemetryController extends BaseController
{
    private static final ZoneId DB_ZONE = ZoneId.of("Asia/Shanghai");
    private final JdbcTemplate jdbcTemplate;
    private final String ingestToken;

    public Esp32TelemetryController(JdbcTemplate jdbcTemplate,
            @Value("${vpp.gateway.ingest-token:}") String ingestToken)
    {
        this.jdbcTemplate = jdbcTemplate;
        this.ingestToken = ingestToken;
    }

    @Anonymous
    @RateLimiter(time = 60, count = 300)
    @PostMapping("/telemetry")
    @Transactional(rollbackFor = Exception.class)
    public ResponseEntity<AjaxResult> receive(@RequestHeader(value = "X-Gateway-Token", required = false) String token,
            @Valid @RequestBody TelemetryRequest request)
    {
        if (ingestToken.length() < 32)
        {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Gateway ingest token is not configured securely");
        }
        if (!constantTimeEquals(ingestToken, token))
        {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid gateway token");
        }

        Long gatewayId = jdbcTemplate.query("SELECT gateway_id FROM vpp_gateway WHERE gateway_code = ? AND status = '0'",
                rs -> rs.next() ? rs.getLong(1) : null, request.gatewayCode.trim());
        if (gatewayId == null)
        {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Gateway is not registered or is disabled");
        }

        Timestamp receiveTime = Timestamp.valueOf(LocalDateTime.now(DB_ZONE));
        for (Metric metric : request.metrics)
        {
            if (metric.value == null && metric.text == null)
            {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A metric must include value or text");
            }
            String pointCode = metric.pointCode.trim();
            List<Long> deviceIds = jdbcTemplate.query(
                    "SELECT device_id FROM vpp_gateway_device WHERE gateway_id = ? AND point_code = ? AND status = '0'",
                    (rs, rowNum) -> rs.getLong(1), gatewayId, pointCode);
            if (deviceIds.size() != 1)
            {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Point must map to exactly one device: " + pointCode);
            }

            LocalDateTime collectTime = metric.timestamp == null
                    ? receiveTime.toLocalDateTime()
                    : LocalDateTime.ofInstant(Instant.ofEpochSecond(metric.timestamp), DB_ZONE);
            jdbcTemplate.update("INSERT INTO vpp_device_telemetry "
                    + "(device_id, metric_code, metric_value, metric_text, quality, collect_time, receive_time) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)", deviceIds.get(0), metric.metricCode.trim(), metric.value,
                    metric.text, metric.quality.toUpperCase(Locale.ROOT), Timestamp.valueOf(collectTime), receiveTime);
        }

        jdbcTemplate.update("UPDATE vpp_gateway SET online_status = '1', last_heartbeat = ?, "
                + "firmware_version = COALESCE(?, firmware_version) "
                + "WHERE gateway_id = ?", receiveTime, request.firmwareVersion, gatewayId);
        return ResponseEntity.ok(success("received " + request.metrics.size() + " metric(s)"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<AjaxResult> handleGatewayError(ResponseStatusException exception)
    {
        return ResponseEntity.status(exception.getStatusCode())
                .body(AjaxResult.error(exception.getStatusCode().value(), exception.getReason()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<AjaxResult> handleInvalidRequest(Exception exception)
    {
        return ResponseEntity.badRequest().body(AjaxResult.error(400, "Invalid telemetry request"));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<AjaxResult> handleDatabaseError(DataAccessException exception)
    {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(AjaxResult.error(503, "Gateway database is not ready"));
    }

    private boolean constantTimeEquals(String expected, String actual)
    {
        if (actual == null)
        {
            return false;
        }
        return java.security.MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    public static class TelemetryRequest
    {
        @NotBlank
        @Size(max = 64)
        public String gatewayCode;

        @Size(max = 64)
        public String firmwareVersion;

        @NotEmpty
        @Size(max = 100)
        public List<@Valid Metric> metrics;
    }

    public static class Metric
    {
        @NotBlank
        @Size(max = 100)
        public String pointCode;

        @NotBlank
        @Pattern(regexp = "[A-Za-z0-9_.:-]{1,64}")
        public String metricCode;

        @DecimalMin("-1000000000")
        @DecimalMax("1000000000")
        public BigDecimal value;

        @Size(max = 255)
        public String text;

        @NotBlank
        @Pattern(regexp = "(?i)GOOD|BAD|UNCERTAIN")
        public String quality = "GOOD";

        @Min(0)
        @Max(4102444800L)
        public Long timestamp;
    }
}

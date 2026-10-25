package com.ruoyi.web.controller.iot;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.web.config.VppMqttProperties;
import com.ruoyi.web.service.VppMqttService;
import com.ruoyi.web.service.VppMqttStatusCache;

/** Live MQTT dispatch from the VPP platform to ESP32 demo hardware. */
@Validated
@RestController
@RequestMapping("/iot/dispatch")
public class Esp32DispatchController extends BaseController
{
    private final VppMqttService mqttService;
    private final VppMqttProperties mqttProperties;
    private final VppMqttStatusCache statusCache;

    public Esp32DispatchController(VppMqttService mqttService, VppMqttProperties mqttProperties,
            VppMqttStatusCache statusCache)
    {
        this.mqttService = mqttService;
        this.mqttProperties = mqttProperties;
        this.statusCache = statusCache;
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:dispatch')")
    @GetMapping("/status")
    public AjaxResult status()
    {
        return success("broker=" + mqttProperties.getBroker() + ":" + mqttProperties.getPort()
                + ", topic=" + mqttProperties.getCmdTopic()
                + ", statusTopic=" + mqttProperties.getStatusTopic()
                + ", enabled=" + mqttProperties.isEnabled());
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:dispatch')")
    @GetMapping("/device-status")
    public AjaxResult deviceStatus()
    {
        return success(statusCache.getSnapshot());
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:dispatch')")
    @Log(title = "ESP32 RGB Dispatch", businessType = BusinessType.OTHER)
    @PostMapping("/rgb")
    public AjaxResult dispatchRgb(@Valid @RequestBody RgbDispatchRequest request)
    {
        String command = mqttService.publishRgbCommand(request.color, request.brightness);
        return success("dispatched " + command + " to " + mqttProperties.getCmdTopic());
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:dispatch')")
    @Log(title = "ESP32 Fan Dispatch", businessType = BusinessType.OTHER)
    @PostMapping("/fan")
    public AjaxResult dispatchFan(@Valid @RequestBody FanDispatchRequest request)
    {
        String command = mqttService.publishFanCommand(request.speed);
        return success("dispatched " + command + " to " + mqttProperties.getCmdTopic());
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:dispatch')")
    @Log(title = "ESP32 Relay Dispatch", businessType = BusinessType.OTHER)
    @PostMapping("/relay")
    public AjaxResult dispatchRelay(@Valid @RequestBody RelayDispatchRequest request)
    {
        String command = mqttService.publishRelayCommand(request.on);
        return success("dispatched " + command + " to " + mqttProperties.getCmdTopic());
    }

    public static class RgbDispatchRequest
    {
        @NotBlank
        @Pattern(regexp = "(?i)red|yellow|green|off")
        public String color;

        @Min(0)
        @Max(100)
        public Integer brightness;
    }

    public static class FanDispatchRequest
    {
        @NotNull
        @Min(0)
        @Max(100)
        public Integer speed;
    }

    public static class RelayDispatchRequest
    {
        @NotNull
        public Boolean on;
    }
}

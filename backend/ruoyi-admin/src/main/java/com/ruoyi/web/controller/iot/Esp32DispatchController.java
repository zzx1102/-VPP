package com.ruoyi.web.controller.iot;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
import com.ruoyi.web.service.VppMqttPublisher;

/** Live MQTT dispatch from the VPP platform to ESP32 demo hardware. */
@Validated
@RestController
@RequestMapping("/iot/dispatch")
public class Esp32DispatchController extends BaseController
{
    private final VppMqttPublisher mqttPublisher;
    private final VppMqttProperties mqttProperties;

    public Esp32DispatchController(VppMqttPublisher mqttPublisher, VppMqttProperties mqttProperties)
    {
        this.mqttPublisher = mqttPublisher;
        this.mqttProperties = mqttProperties;
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:dispatch')")
    @GetMapping("/status")
    public AjaxResult status()
    {
        return success("broker=" + mqttProperties.getBroker() + ":" + mqttProperties.getPort()
                + ", topic=" + mqttProperties.getCmdTopic()
                + ", enabled=" + mqttProperties.isEnabled());
    }

    @PreAuthorize("@ss.hasPermi('vpp:plan:dispatch')")
    @Log(title = "ESP32 RGB Dispatch", businessType = BusinessType.OTHER)
    @PostMapping("/rgb")
    public AjaxResult dispatchRgb(@Valid @RequestBody RgbDispatchRequest request)
    {
        String command = mqttPublisher.publishRgbCommand(request.color);
        return success("dispatched " + command + " to " + mqttProperties.getCmdTopic());
    }

    public static class RgbDispatchRequest
    {
        @NotBlank
        @Pattern(regexp = "(?i)red|yellow|green|off")
        public String color;
    }
}

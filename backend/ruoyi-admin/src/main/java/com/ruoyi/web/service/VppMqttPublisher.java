package com.ruoyi.web.service;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import jakarta.annotation.PostConstruct;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import com.ruoyi.web.config.VppMqttProperties;

@Service
public class VppMqttPublisher
{
    private static final Logger log = LoggerFactory.getLogger(VppMqttPublisher.class);
    private static final Set<String> RGB_COMMANDS = Set.of("red", "yellow", "green", "off");

    private final VppMqttProperties properties;
    private final Object clientLock = new Object();
    private MqttClient client;

    public VppMqttPublisher(VppMqttProperties properties)
    {
        this.properties = properties;
    }

    @PostConstruct
    public void logBrokerConfig()
    {
        if (!properties.isEnabled())
        {
            log.warn("VPP MQTT dispatch is disabled");
            return;
        }
        log.info("VPP MQTT dispatch broker={}", buildBrokerUri());
    }

    public String publishRgbCommand(String color)
    {
        String command = normalizeColor(color);
        publish(properties.getCmdTopic(), command);
        return command;
    }

    public String publishFanCommand(int speed)
    {
        if (speed < 0 || speed > 100)
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fan speed must be between 0 and 100");
        }
        String command = "fan:" + speed;
        publish(properties.getCmdTopic(), command);
        return command;
    }

    public String publishRelayCommand(boolean on)
    {
        String command = on ? "relay:on" : "relay:off";
        publish(properties.getCmdTopic(), command);
        return command;
    }

    public void publish(String topic, String payload)
    {
        if (!properties.isEnabled())
        {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "MQTT dispatch is disabled");
        }
        synchronized (clientLock)
        {
            try
            {
                ensureConnected();
                MqttMessage message = new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
                message.setQos(0);
                message.setRetained(false);
                client.publish(topic, message);
                log.info("MQTT published topic={} payload={}", topic, payload);
            }
            catch (MqttException exception)
            {
                disconnectQuietly();
                log.error("MQTT publish failed, broker={}, topic={}, reason={}",
                        buildBrokerUri(), topic, exception.getMessage());
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "MQTT connect failed (" + buildBrokerUri() + "), check EMQX is running and vpp.mqtt config");
            }
        }
    }

    private String normalizeColor(String color)
    {
        if (color == null)
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Color is required");
        }
        String normalized = color.trim().toLowerCase();
        if (!RGB_COMMANDS.contains(normalized))
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Color must be one of: red, yellow, green, off");
        }
        return normalized;
    }

    private void ensureConnected() throws MqttException
    {
        if (client != null && client.isConnected())
        {
            return;
        }
        disconnectQuietly();
        String clientId = "vpp-platform-" + UUID.randomUUID();
        client = new MqttClient(buildBrokerUri(), clientId, new MemoryPersistence());
        MqttConnectOptions options = new MqttConnectOptions();
        options.setAutomaticReconnect(false);
        options.setCleanSession(true);
        options.setConnectionTimeout(properties.getConnectTimeoutSec());
        if (properties.getUsername() != null && !properties.getUsername().isBlank())
        {
            options.setUserName(properties.getUsername());
            options.setPassword(properties.getPassword().toCharArray());
        }
        client.connect(options);
    }

    private String buildBrokerUri()
    {
        return "tcp://" + properties.getBroker() + ":" + properties.getPort();
    }

    private void disconnectQuietly()
    {
        if (client == null)
        {
            return;
        }
        try
        {
            if (client.isConnected())
            {
                client.disconnect();
            }
            client.close();
        }
        catch (MqttException exception)
        {
            log.warn("MQTT disconnect failed: {}", exception.getMessage());
        }
        finally
        {
            client = null;
        }
    }
}

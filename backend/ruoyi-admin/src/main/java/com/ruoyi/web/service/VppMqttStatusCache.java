package com.ruoyi.web.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

@Component
public class VppMqttStatusCache
{
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile DeviceStatusSnapshot snapshot = new DeviceStatusSnapshot();

    public void update(String payload)
    {
        DeviceStatusSnapshot next = new DeviceStatusSnapshot();
        next.raw = payload;
        next.updatedAt = System.currentTimeMillis();
        if (payload == null || payload.isBlank())
        {
            snapshot = next;
            return;
        }
        try
        {
            JsonNode node = objectMapper.readTree(payload);
            if (node.hasNonNull("cmd"))
            {
                next.cmd = node.get("cmd").asText();
            }
            if (node.has("fan"))
            {
                next.fan = node.get("fan").asInt();
            }
            if (node.has("relay"))
            {
                next.relay = node.get("relay").asBoolean();
            }
            if (node.hasNonNull("ip"))
            {
                next.ip = node.get("ip").asText();
            }
        }
        catch (Exception ignored)
        {
            next.cmd = payload.trim();
        }
        snapshot = next;
    }

    public DeviceStatusSnapshot getSnapshot()
    {
        return snapshot;
    }

    public static class DeviceStatusSnapshot
    {
        public String cmd;
        public Integer fan;
        public Boolean relay;
        public String ip;
        public String raw;
        public long updatedAt;
    }
}

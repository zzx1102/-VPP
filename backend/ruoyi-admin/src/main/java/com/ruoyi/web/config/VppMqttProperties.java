package com.ruoyi.web.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "vpp.mqtt")
public class VppMqttProperties
{
    private boolean enabled = true;
    private String broker = "127.0.0.1";
    private int port = 1883;
    private String username = "";
    private String password = "";
    private String cmdTopic = "vpp/cmd";
    private String statusTopic = "vpp/status";
    private int connectTimeoutSec = 10;

    public boolean isEnabled()
    {
        return enabled;
    }

    public void setEnabled(boolean enabled)
    {
        this.enabled = enabled;
    }

    public String getBroker()
    {
        return broker;
    }

    public void setBroker(String broker)
    {
        this.broker = broker;
    }

    public int getPort()
    {
        return port;
    }

    public void setPort(int port)
    {
        this.port = port;
    }

    public String getUsername()
    {
        return username;
    }

    public void setUsername(String username)
    {
        this.username = username;
    }

    public String getPassword()
    {
        return password;
    }

    public void setPassword(String password)
    {
        this.password = password;
    }

    public String getCmdTopic()
    {
        return cmdTopic;
    }

    public void setCmdTopic(String cmdTopic)
    {
        this.cmdTopic = cmdTopic;
    }

    public String getStatusTopic()
    {
        return statusTopic;
    }

    public void setStatusTopic(String statusTopic)
    {
        this.statusTopic = statusTopic;
    }

    public int getConnectTimeoutSec()
    {
        return connectTimeoutSec;
    }

    public void setConnectTimeoutSec(int connectTimeoutSec)
    {
        this.connectTimeoutSec = connectTimeoutSec;
    }
}

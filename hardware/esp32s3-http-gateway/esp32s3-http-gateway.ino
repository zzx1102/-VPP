#include <WiFi.h>
#include <HTTPClient.h>
#include <time.h>

// Fill these values before flashing. Use the computer's LAN IP, not localhost.
const char *WIFI_SSID = "YOUR_WIFI_NAME";
const char *WIFI_PASSWORD = "YOUR_WIFI_PASSWORD";
const char *API_URL = "http://192.168.1.10:8080/iot/gateway/telemetry";
const char *GATEWAY_TOKEN = "REPLACE_WITH_VPP_GATEWAY_INGEST_TOKEN";
const char *GATEWAY_CODE = "ESP32S3-001";
const char *POINT_CODE = "GPIO4-ADC";
const char *FIRMWARE_VERSION = "0.1.0";

const int SENSOR_PIN = 4;
const unsigned long REPORT_INTERVAL_MS = 10000;
unsigned long lastReportAt = 0;

void connectWifi()
{
  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
  Serial.print("Connecting to Wi-Fi");
  while (WiFi.status() != WL_CONNECTED)
  {
    delay(500);
    Serial.print('.');
  }
  Serial.println();
  Serial.print("Wi-Fi connected, IP: ");
  Serial.println(WiFi.localIP());
}

void syncClock()
{
  configTime(8 * 60 * 60, 0, "ntp.aliyun.com", "pool.ntp.org");
}

void postTelemetry()
{
  if (WiFi.status() != WL_CONNECTED)
  {
    connectWifi();
  }

  const time_t collectedAt = time(nullptr);
  const int adcRaw = analogRead(SENSOR_PIN);
  String body = "{\"gatewayCode\":\"" + String(GATEWAY_CODE)
      + "\",\"firmwareVersion\":\"" + String(FIRMWARE_VERSION)
      + "\",\"metrics\":[{\"pointCode\":\"" + String(POINT_CODE)
      + "\",\"metricCode\":\"adc_raw\",\"value\":" + String(adcRaw)
      + ",\"quality\":\"GOOD\"";
  if (collectedAt >= 1700000000)
  {
    body += ",\"timestamp\":" + String((long) collectedAt);
  }
  body += "}]}";

  WiFiClient client;
  HTTPClient http;
  if (!http.begin(client, API_URL))
  {
    Serial.println("Could not initialize HTTP client.");
    return;
  }

  http.addHeader("Content-Type", "application/json");
  http.addHeader("X-Gateway-Token", GATEWAY_TOKEN);
  const int status = http.POST(body);
  Serial.printf("Telemetry HTTP status: %d\n", status);
  if (status < 200 || status >= 300)
  {
    Serial.println(http.getString());
  }
  http.end();
}

void setup()
{
  Serial.begin(115200);
  analogReadResolution(12);
  connectWifi();
  syncClock();
  postTelemetry();
}

void loop()
{
  if (millis() - lastReportAt >= REPORT_INTERVAL_MS)
  {
    lastReportAt = millis();
    postTelemetry();
  }
  delay(20);
}

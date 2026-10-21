/*
 * VPP ���ع̼� + 0.96 �� OLED (I2C 0x3C)
 *
 * �ⰲװ��Arduino IDE �� ���� �� �����⣩��
 *   1. Adafruit GFX Library
 *   2. Adafruit SSD1306
 *
 * ���ߣ�
 *   OLED VCC �� 3V3    OLED GND �� GND
 *   OLED SDA �� GPIO21  OLED SCL �� GPIO22
 *
 * ���� 115200���ɹ�ʱӦ������Telemetry HTTP status: 200
 */

#include <WiFi.h>
#include <HTTPClient.h>
#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <time.h>

// ========== �ĳ�������� ==========
const char *WIFI_SSID = "YOUR_WIFI_NAME";
const char *WIFI_PASSWORD = "YOUR_WIFI_PASSWORD";
const char *API_URL = "http://192.168.1.10:8080/iot/gateway/telemetry";
const char *GATEWAY_TOKEN = "REPLACE_WITH_VPP_GATEWAY_INGEST_TOKEN";
const char *GATEWAY_CODE = "ESP32S3-001";
const char *POINT_CODE = "GPIO4-ADC";
const char *FIRMWARE_VERSION = "0.2.0-oled";

// I2C ���ţ����� ESP32-S3 �����壩
const int I2C_SDA = 21;
const int I2C_SCL = 22;

#define SCREEN_WIDTH 128
#define SCREEN_HEIGHT 64
#define OLED_ADDR 0x3C

const int SENSOR_PIN = 4;
const unsigned long REPORT_INTERVAL_MS = 10000;
unsigned long lastReportAt = 0;

Adafruit_SSD1306 display(SCREEN_WIDTH, SCREEN_HEIGHT, &Wire, -1);

String lastHttpStatus = "--";
int lastAdcRaw = 0;

void showOled(const String &l1, const String &l2 = "", const String &l3 = "", const String &l4 = "")
{
  display.clearDisplay();
  display.setTextSize(1);
  display.setTextColor(SSD1306_WHITE);
  display.setCursor(0, 0);
  display.println(l1);
  if (l2.length())
    display.println(l2);
  if (l3.length())
    display.println(l3);
  if (l4.length())
    display.println(l4);
  display.display();
}

bool initOled()
{
  Wire.begin(I2C_SDA, I2C_SCL);
  if (!display.begin(SSD1306_SWITCHCAPVCC, OLED_ADDR))
  {
    Serial.println("OLED init failed");
    return false;
  }
  display.clearDisplay();
  display.display();
  showOled("VPP Gateway", "OLED OK", GATEWAY_CODE, "Starting...");
  Serial.println("OLED OK, addr 0x3C");
  return true;
}

void connectWifi()
{
  showOled("VPP Gateway", GATEWAY_CODE, "WiFi connecting...");
  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
  Serial.print("Connecting to Wi-Fi");
  int tries = 0;
  while (WiFi.status() != WL_CONNECTED)
  {
    delay(500);
    Serial.print('.');
    tries++;
    if (tries % 4 == 0)
    {
      showOled("VPP Gateway", GATEWAY_CODE, "WiFi connecting", String(tries / 2) + "s");
    }
  }
  Serial.println();
  Serial.print("Wi-Fi connected, IP: ");
  Serial.println(WiFi.localIP());
  showOled("VPP Gateway", GATEWAY_CODE, WiFi.localIP().toString(), "WiFi OK");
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
  lastAdcRaw = analogRead(SENSOR_PIN);

  String body = "{\"gatewayCode\":\"" + String(GATEWAY_CODE)
      + "\",\"firmwareVersion\":\"" + String(FIRMWARE_VERSION)
      + "\",\"metrics\":[{\"pointCode\":\"" + String(POINT_CODE)
      + "\",\"metricCode\":\"adc_raw\",\"value\":" + String(lastAdcRaw)
      + ",\"quality\":\"GOOD\"";
  if (collectedAt >= 1700000000)
  {
    body += ",\"timestamp\":" + String((long)collectedAt);
  }
  body += "}]}";

  WiFiClient client;
  HTTPClient http;
  if (!http.begin(client, API_URL))
  {
    lastHttpStatus = "ERR";
    Serial.println("Could not initialize HTTP client.");
    showOled("VPP Gateway", GATEWAY_CODE, "ADC:" + String(lastAdcRaw), "HTTP init fail");
    return;
  }

  http.addHeader("Content-Type", "application/json");
  http.addHeader("X-Gateway-Token", GATEWAY_TOKEN);
  const int status = http.POST(body);
  lastHttpStatus = String(status);
  Serial.printf("Telemetry HTTP status: %d\n", status);
  if (status < 200 || status >= 300)
  {
    Serial.println(http.getString());
  }
  http.end();

  String statusLine = (status == 200) ? "Online OK" : ("HTTP " + lastHttpStatus);
  showOled("VPP Gateway", GATEWAY_CODE,
           "ADC:" + String(lastAdcRaw) + "  " + statusLine,
           WiFi.localIP().toString());
}

void setup()
{
  Serial.begin(115200);
  delay(500);
  Serial.println();
  Serial.println("VPP gateway + OLED starting");

  analogReadResolution(12);
  initOled();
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

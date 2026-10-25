/*
 * VPP ESP32-S3 演示固件（RGB + 风扇 + 继电器 + 可选 OLED）
 * OLED: SDA 21, SCL 22, 3.3V（ENABLE_OLED 1 时）
 * Arduino IDE: ESP32S3 Dev Module, USB CDC On Boot Enabled, PSRAM Disabled
 */

#include <WiFi.h>
#include <PubSubClient.h>

#define ENABLE_OLED      1  // 接 OLED 且接线正确后改为 1
#define ENABLE_BUTTON    0

#define LED_R 4
#define LED_Y 5
#define LED_G 6
#define LED_PWM_FREQ  5000
#define LED_PWM_BITS  8
#define LED_COMMON_ANODE 0  // 灯不亮时改为 1（共阳模块）

#define FAN_PIN       15
#define FAN_PWM_FREQ  25000
#define FAN_PWM_BITS  8
#define FAN_INVERT    0

#define RELAY_PIN         16
#define RELAY_ACTIVE_LOW  0

#if ENABLE_OLED
#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#define OLED_SDA 9
#define OLED_SCL 8
#define OLED_WIDTH 128
#define OLED_HEIGHT 64
#define OLED_ADDR 0x3C
Adafruit_SSD1306 display(OLED_WIDTH, OLED_HEIGHT, &Wire, -1);
bool oledReady = false;
#endif

const char *wifiSSID = "Xiaomi_D0E9";
const char *wifiPWD  = "15035267995";
const char *mqttBroker   = "103.236.91.136";
const uint16_t mqttPort  = 34743;
const char *mqttSubTopic = "vpp/cmd";
const char *mqttPubTopic = "vpp/status";

WiFiClient espWifiClient;
PubSubClient mqttClient(espWifiClient);

int fanSpeed = 0;
bool relayOn = false;
String lastCommand = "boot";

int toLedPwm(int value)
{
  if (value < 0) value = 0;
  if (value > 255) value = 255;
#if LED_COMMON_ANODE
  return 255 - value;
#else
  return value;
#endif
}

void setColorPwm(int r, int y, int g)
{
  ledcWrite(LED_R, toLedPwm(r));
  ledcWrite(LED_Y, toLedPwm(y));
  ledcWrite(LED_G, toLedPwm(g));
}

void setColor(bool r, bool y, bool g)
{
  setColorPwm(r ? 255 : 0, y ? 255 : 0, g ? 255 : 0);
}

int percentToPwm(int percent)
{
  if (percent < 0) percent = 0;
  if (percent > 100) percent = 100;
  return (percent * 255) / 100;
}

void applyNamedColor(const String &name, int brightnessPercent = 100)
{
  int pwm = percentToPwm(brightnessPercent);
  if (name == "red")
    setColorPwm(pwm, 0, 0);
  else if (name == "yellow")
    setColorPwm(0, pwm, 0);
  else if (name == "green")
    setColorPwm(0, 0, pwm);
  else
    setColorPwm(0, 0, 0);
}

bool parseRgbBrightnessCommand(const String &msg, String &colorOut, int &percentOut)
{
  int sep = msg.indexOf(':');
  if (sep < 0)
    return false;
  String name = msg.substring(0, sep);
  name.toLowerCase();
  if (name != "red" && name != "yellow" && name != "green")
    return false;
  int value = msg.substring(sep + 1).toInt();
  if (value < 0) value = 0;
  if (value > 100) value = 100;
  colorOut = name;
  percentOut = value;
  return true;
}

void blinkStartupLeds()
{
  const bool seq[][3] = {
    {true, false, false},
    {false, true, false},
    {false, false, true},
  };
  for (int i = 0; i < 3; i++)
  {
    setColor(seq[i][0], seq[i][1], seq[i][2]);
    delay(200);
    setColor(false, false, false);
    delay(150);
  }
}

void setFanSpeed(int value)
{
  if (value < 0) value = 0;
  if (value > 255) value = 255;
  fanSpeed = value;
  int pwm = FAN_INVERT ? (255 - value) : value;
  ledcWrite(FAN_PIN, pwm);
}

void setRelay(bool on)
{
  relayOn = on;
  if (RELAY_ACTIVE_LOW)
    digitalWrite(RELAY_PIN, on ? LOW : HIGH);
  else
    digitalWrite(RELAY_PIN, on ? HIGH : LOW);
}

void allOff()
{
  setColor(false, false, false);
  setFanSpeed(0);
  setRelay(false);
}

#if ENABLE_OLED
void showOled()
{
  if (!oledReady) return;
  display.clearDisplay();
  display.setTextSize(1);
  display.setTextColor(SSD1306_WHITE);
  display.setCursor(0, 0);
  display.println(F("VPP ESP32-S3"));
  display.print(F("WiFi: "));
  if (WiFi.status() == WL_CONNECTED)
    display.println(WiFi.localIP());
  else
    display.println(F("..."));
  display.print(F("MQTT: "));
  display.println(mqttClient.connected() ? F("OK") : F("..."));
  display.print(F("Cmd: "));
  if (lastCommand.length() > 18)
    display.println(lastCommand.substring(0, 18));
  else
    display.println(lastCommand);
  display.print(F("Fan: "));
  display.println(fanSpeed);
  display.print(F("Relay: "));
  display.println(relayOn ? F("ON") : F("OFF"));
  display.display();
}

bool initOled()
{
  Wire.begin(OLED_SDA, OLED_SCL);
  if (!display.begin(SSD1306_SWITCHCAPVCC, OLED_ADDR))
  {
    Serial.println("OLED init failed");
    oledReady = false;
    return false;
  }
  oledReady = true;
  showOled();
  Serial.println("OLED ready");
  return true;
}
#endif

void publishStatusJson()
{
  if (!mqttClient.connected())
    return;
  String payload = "{\"cmd\":\"";
  payload += lastCommand;
  payload += "\",\"fan\":";
  payload += fanSpeed;
  payload += ",\"relay\":";
  payload += relayOn ? "true" : "false";
  if (WiFi.status() == WL_CONNECTED)
  {
    payload += ",\"ip\":\"";
    payload += WiFi.localIP().toString();
    payload += "\"";
  }
  payload += "}";
  mqttClient.publish(mqttPubTopic, payload.c_str());
}

bool parseSpeedCommand(const String &msg, int &outVal)
{
  if (msg.startsWith("fan:") || msg.startsWith("led:"))
  {
    int v = msg.substring(4).toInt();
    if (v < 0) v = 0;
    if (v <= 100) outVal = (v * 255) / 100;
    else if (v <= 255) outVal = v;
    else outVal = 255;
    return true;
  }
  return false;
}

void handleCommand(const String &recv)
{
  lastCommand = recv;
  Serial.print("Command: [");
  Serial.print(recv);
  Serial.println("]");

  int speed = 0;
  String rgbColor;
  int rgbPercent = 0;
  if (parseRgbBrightnessCommand(recv, rgbColor, rgbPercent))
  {
    applyNamedColor(rgbColor, rgbPercent);
    Serial.printf("-> status LED %s %d%%\n", rgbColor.c_str(), rgbPercent);
  }
  else if (recv == "red" || recv == "yellow" || recv == "green")
  {
    applyNamedColor(recv, 100);
    Serial.println("-> status LED");
  }
  else if (recv == "off")
  {
    allOff();
    Serial.println("-> all off");
  }
  else if (recv == "fan_off" || recv == "strip_off")
  {
    setFanSpeed(0);
    Serial.println("-> fan off");
  }
  else if (recv == "relay_off")
  {
    setRelay(false);
    Serial.println("-> relay off");
  }
  else if (recv == "fan_on")
  {
    setFanSpeed(255);
    Serial.println("-> fan full");
  }
  else if (recv == "relay:on" || recv == "relay_on")
  {
    setRelay(true);
    Serial.println("-> relay on");
  }
  else if (recv == "relay:off" || recv == "relay_off")
  {
    setRelay(false);
    Serial.println("-> relay off");
  }
  else if (parseSpeedCommand(recv, speed))
  {
    setFanSpeed(speed);
    Serial.printf("-> fan PWM %d\n", speed);
  }
  else
  {
    Serial.println("-> unknown");
    return;
  }
#if ENABLE_OLED
  showOled();
#endif
  publishStatusJson();
}

void mqttCallback(char *topic, byte *payload, unsigned int length)
{
  String msg;
  for (unsigned int i = 0; i < length; i++)
    msg += (char)payload[i];
  msg.trim();
  handleCommand(msg);
}

void connectWiFi()
{
  Serial.print("Connect WiFi: ");
  Serial.println(wifiSSID);
  WiFi.mode(WIFI_STA);
  WiFi.begin(wifiSSID, wifiPWD);
  int t = 0;
  while (WiFi.status() != WL_CONNECTED && t < 40)
  {
    delay(500);
    Serial.print(".");
    t++;
  }
  if (WiFi.status() == WL_CONNECTED)
  {
    Serial.println();
    Serial.print("IP: ");
    Serial.println(WiFi.localIP());
  }
  else
  {
    Serial.println("\nWiFi fail, restart");
    delay(3000);
    ESP.restart();
  }
#if ENABLE_OLED
  showOled();
#endif
}

void connectMQTT()
{
  for (int retry = 0; retry < 10 && !mqttClient.connected(); retry++)
  {
    String id = "ESP32S3_VPP_" + String(random(1000, 9999));
    Serial.print("MQTT connect... ");
    if (mqttClient.connect(id.c_str()))
    {
      Serial.println("OK");
      mqttClient.subscribe(mqttSubTopic, 0);
      Serial.print("Subscribed: ");
      Serial.println(mqttSubTopic);
      lastCommand = "online";
      publishStatusJson();
#if ENABLE_OLED
      showOled();
#endif
      return;
    }
    Serial.print("fail rc=");
    Serial.println(mqttClient.state());
    delay(1000);
  }
}

void setup()
{
  Serial.begin(115200);
  delay(500);
  Serial.println();
  Serial.println("=== VPP boot ===");

  ledcAttach(LED_R, LED_PWM_FREQ, LED_PWM_BITS);
  ledcAttach(LED_Y, LED_PWM_FREQ, LED_PWM_BITS);
  ledcAttach(LED_G, LED_PWM_FREQ, LED_PWM_BITS);
  setColor(false, false, false);
  Serial.println("RGB self-test: red -> yellow -> green");
  blinkStartupLeds();

  pinMode(RELAY_PIN, OUTPUT);
  setRelay(false);

  ledcAttach(FAN_PIN, FAN_PWM_FREQ, FAN_PWM_BITS);
  setFanSpeed(0);

#if ENABLE_OLED
  initOled();
#endif

  mqttClient.setServer(mqttBroker, mqttPort);
  mqttClient.setCallback(mqttCallback);
  mqttClient.setBufferSize(256);

  connectWiFi();
  connectMQTT();

  Serial.println("Ready | RGB 4/5/6 | fan 15 | relay 16"
#if ENABLE_OLED
                 " | OLED 21/22"
#endif
  );
#if ENABLE_OLED
  showOled();
#endif
}

void loop()
{
  if (WiFi.status() != WL_CONNECTED) connectWiFi();
  if (!mqttClient.connected()) connectMQTT();
  mqttClient.loop();
  delay(10);
}

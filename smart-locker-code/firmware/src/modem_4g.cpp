#include "modem_4g.h"
#include <ArduinoJson.h>
#include <stdio.h>
#include <string.h>

void Modem4G::begin() {
  uart_.begin(MODEM_BAUD, SERIAL_8N1, MODEM_RX_PIN, MODEM_TX_PIN);
  online_ = false;
  nextRetryMs_ = 0;
  backoffMs_ = 2000;
}

bool Modem4G::sendAt(const char* cmd, const char* expect, uint32_t timeoutMs, char* outBuf, size_t outSize) {
  while (uart_.available()) uart_.read();
  uart_.println(cmd);

  char resp[256] = {0};
  size_t idx = 0;
  uint32_t start = millis();

  while ((millis() - start) < timeoutMs) {
    while (uart_.available() && idx < sizeof(resp) - 1) {
      resp[idx++] = static_cast<char>(uart_.read());
      resp[idx] = '\0';
    }
    if (strstr(resp, expect) != nullptr) {
      if (outBuf && outSize > 0) {
        strlcpy(outBuf, resp, outSize);
      }
      return true;
    }
    if (strstr(resp, "ERROR") != nullptr) {
      break;
    }
    vTaskDelay(pdMS_TO_TICKS(20));
  }

  if (outBuf && outSize > 0) {
    strlcpy(outBuf, resp, outSize);
  }
  return false;
}

bool Modem4G::ensureConnected(uint32_t nowMs) {
  if (online_) return true;
  if (nowMs < nextRetryMs_) return false;

  bool ok = sendAt("AT", "OK", 1000);
  if (ok) ok = sendAt("AT+CPIN?", "+CPIN: READY", 1500);
  if (ok) {
    char regBuf[128] = {0};
    ok = sendAt("AT+CREG?", "+CREG:", 2000, regBuf, sizeof(regBuf)) &&
         (strstr(regBuf, ",1") != nullptr || strstr(regBuf, ",5") != nullptr);
  }
  if (ok) {
    char apnCmd[96];
    snprintf(apnCmd, sizeof(apnCmd), "AT+CGDCONT=1,\"IP\",\"%s\"", MODEM_APN);
    sendAt(apnCmd, "OK", 1500);
    // Mở mạng dữ liệu (phụ thuộc tập lệnh SIMCOM A7680C / SIM7600)
    ok = sendAt("AT+NETOPEN", "OK", 5000) || sendAt("AT+CGACT=1,1", "OK", 5000);
  }

  if (ok) {
    online_ = true;
    backoffMs_ = 2000;
    Serial.println("[4G] Kết nối mạng dữ liệu thành công.");
    flushOfflineEvents();
    return true;
  }

  online_ = false;
  nextRetryMs_ = nowMs + backoffMs_;
  Serial.printf("[4G] Mất kết nối. Thử lại sau %lu ms.\n", static_cast<unsigned long>(backoffMs_));
  backoffMs_ = (backoffMs_ * 2 > 30000) ? 30000 : (backoffMs_ * 2);
  return false;
}

int Modem4G::readRssiDbm() {
  char buf[96] = {0};
  if (!sendAt("AT+CSQ", "+CSQ:", 1000, buf, sizeof(buf))) return -113;
  const char* p = strstr(buf, "+CSQ:");
  if (!p) return -113;
  int csq = 99;
  sscanf(p, "+CSQ: %d", &csq);
  if (csq == 99 || csq < 0 || csq > 31) return -113;
  return -113 + (csq * 2);
}

void Modem4G::pushOfflineEvent(const DoorEvent& ev) {
  uint8_t tail = (offlineHead_ + offlineCount_) % OFFLINE_EVENT_BUFFER_SIZE;
  offlineBuf_[tail] = ev;
  if (offlineCount_ < OFFLINE_EVENT_BUFFER_SIZE) {
    offlineCount_++;
  } else {
    offlineHead_ = (offlineHead_ + 1) % OFFLINE_EVENT_BUFFER_SIZE;
  }
}

bool Modem4G::sendRawJson(const char* topic, const char* jsonPayload) {
  if (!online_) return false;
  // Điểm nối thực tế với lệnh AT+CMQTTPUB (A7680C) hoặc HTTPS POST tới Backend.
  // Tránh in token bí mật ra log sản xuất.
  Serial.printf("[MQTT-TX] %s => %s\n", topic, jsonPayload);
  return true;
}

bool Modem4G::publishAck(const LockAck& ack) {
  char topic[64];
  snprintf(topic, sizeof(topic), "locker/%s/ack", LOCKER_ID);
  char json[256];
  snprintf(json, sizeof(json),
           "{\"v\":1,\"commandId\":\"%s\",\"compartmentId\":%u,\"result\":\"%s\",\"ts\":%llu}",
           ack.commandId, ack.compartmentIndex + 1, lockResultToStr(ack.result),
           static_cast<unsigned long long>(ack.tsMs));
  return sendRawJson(topic, json);
}

bool Modem4G::publishDoorEvent(const DoorEvent& ev) {
  char topic[64];
  snprintf(topic, sizeof(topic), "locker/%s/event", LOCKER_ID);
  char json[256];
  snprintf(json, sizeof(json),
           "{\"v\":1,\"compartmentId\":%u,\"event\":\"%s\",\"ts\":%llu}",
           ev.compartmentIndex + 1, doorEventToStr(ev.type),
           static_cast<unsigned long long>(ev.tsMs));
  if (!online_ || !sendRawJson(topic, json)) {
    pushOfflineEvent(ev);
    return false;
  }
  return true;
}

void Modem4G::flushOfflineEvents() {
  while (online_ && offlineCount_ > 0) {
    DoorEvent ev = offlineBuf_[offlineHead_];
    char topic[64];
    snprintf(topic, sizeof(topic), "locker/%s/event", LOCKER_ID);
    char json[256];
    snprintf(json, sizeof(json),
             "{\"v\":1,\"compartmentId\":%u,\"event\":\"%s\",\"ts\":%llu,\"buffered\":true}",
             ev.compartmentIndex + 1, doorEventToStr(ev.type),
             static_cast<unsigned long long>(ev.tsMs));
    if (!sendRawJson(topic, json)) break;
    offlineHead_ = (offlineHead_ + 1) % OFFLINE_EVENT_BUFFER_SIZE;
    offlineCount_--;
  }
}

bool Modem4G::publishHeartbeat(uint32_t uptimeSec, int rssiDbm, uint32_t freeHeap,
                               const char* resetReason, const bool doorsOpen[COMPARTMENT_COUNT],
                               const char* lastCmdId) {
  char topic[64];
  snprintf(topic, sizeof(topic), "locker/%s/status", LOCKER_ID);
  char json[320];
  snprintf(json, sizeof(json),
           "{\"v\":1,\"lockerId\":\"%s\",\"uptimeSec\":%lu,\"rssiDbm\":%d,\"freeHeap\":%lu,"
           "\"resetReason\":\"%s\",\"doors\":[\"%s\",\"%s\",\"%s\",\"%s\"],\"lastCmdId\":\"%s\"}",
           LOCKER_ID, static_cast<unsigned long>(uptimeSec), rssiDbm,
           static_cast<unsigned long>(freeHeap), resetReason,
           doorsOpen[0] ? "OPEN" : "CLOSED",
           doorsOpen[1] ? "OPEN" : "CLOSED",
           doorsOpen[2] ? "OPEN" : "CLOSED",
           doorsOpen[3] ? "OPEN" : "CLOSED",
           lastCmdId ? lastCmdId : "");
  return sendRawJson(topic, json);
}

bool Modem4G::pollCommand(LockCommand& outCmd) {
  // Hỗ trợ kiểm thử trực tiếp qua Serial USB (UART0) dạng JSON 1 dòng
  if (!Serial.available()) return false;
  char line[256] = {0};
  size_t len = Serial.readBytesUntil('\n', line, sizeof(line) - 1);
  if (len == 0) return false;

  JsonDocument doc;
  DeserializationError err = deserializeJson(doc, line);
  if (err) return false;

  const char* cmdId = doc["commandId"] | "";
  int compId = doc["compartmentId"] | 0; // 1..4
  if (cmdId[0] == '\0' || compId < 1 || compId > COMPARTMENT_COUNT) return false;

  strlcpy(outCmd.commandId, cmdId, sizeof(outCmd.commandId));
  outCmd.compartmentIndex = static_cast<uint8_t>(compId - 1);
  outCmd.pulseMs = doc["pulseMs"] | PULSE_FIRST_MS;
  outCmd.expiresAtMs = doc["expiresAt"] | 0ULL;
  outCmd.forceUnlock = doc["force"] | false;
  return true;
}

#include "lock_controller.h"
#include <freertos/FreeRTOS.h>
#include <freertos/task.h>
#include <string.h>

void LockController::begin(DoorSensor* sensor) {
  sensor_ = sensor;

  // Khởi tạo an toàn: ghi HIGH trước khi chuyển OUTPUT (Active LOW)
  for (uint8_t i = 0; i < COMPARTMENT_COUNT; i++) {
    digitalWrite(RELAY_PINS[i], HIGH);
    pinMode(RELAY_PINS[i], OUTPUT);
  }

  prefs_.begin("smartlocker", false);
  String savedLast = prefs_.getString("lastCmd", "");
  savedLast.toCharArray(lastCmdId_, sizeof(lastCmdId_));
  if (lastCmdId_[0] != '\0') {
    strlcpy(recentCmds_[0], lastCmdId_, sizeof(recentCmds_[0]));
    ringHead_ = 1 % CMD_RING_SIZE;
  }
}

bool LockController::isDuplicate(const char* cmdId) const {
  if (!cmdId || cmdId[0] == '\0') return false;
  for (uint8_t i = 0; i < CMD_RING_SIZE; i++) {
    if (strcmp(recentCmds_[i], cmdId) == 0) {
      return true;
    }
  }
  return false;
}

void LockController::rememberCmd(const char* cmdId) {
  strlcpy(recentCmds_[ringHead_], cmdId, sizeof(recentCmds_[ringHead_]));
  ringHead_ = (ringHead_ + 1) % CMD_RING_SIZE;
  strlcpy(lastCmdId_, cmdId, sizeof(lastCmdId_));
  prefs_.putString("lastCmd", lastCmdId_);
}

void LockController::pulseRelay(uint8_t compIndex, uint32_t pulseMs) {
  uint32_t safeMs = pulseMs;
  if (safeMs < PULSE_MIN_MS) safeMs = PULSE_MIN_MS;
  if (safeMs > PULSE_MAX_MS) safeMs = PULSE_MAX_MS;

  // Khóa liên động: đảm bảo 3 kênh còn lại luôn HIGH (nhả)
  for (uint8_t i = 0; i < COMPARTMENT_COUNT; i++) {
    if (i != compIndex) digitalWrite(RELAY_PINS[i], HIGH);
  }

  digitalWrite(RELAY_PINS[compIndex], LOW);
  vTaskDelay(pdMS_TO_TICKS(safeMs));
  digitalWrite(RELAY_PINS[compIndex], HIGH);
}

LockResult LockController::executeCommand(const LockCommand& cmd, uint64_t nowEpochMs, uint32_t nowMs) {
  if (cmd.compartmentIndex >= COMPARTMENT_COUNT) {
    return LockResult::INVALID_COMPARTMENT;
  }
  if (nowEpochMs > 0 && cmd.expiresAtMs > 0 && nowEpochMs > cmd.expiresAtMs) {
    return LockResult::EXPIRED;
  }
  if (isDuplicate(cmd.commandId)) {
    return LockResult::DUPLICATE_ACK;
  }

  rememberCmd(cmd.commandId);
  if (sensor_) {
    sensor_->markAuthorizedUnlock(cmd.compartmentIndex, nowMs);
  }

  // Lần kích 1
  pulseRelay(cmd.compartmentIndex, cmd.pulseMs > 0 ? cmd.pulseMs : PULSE_FIRST_MS);
  vTaskDelay(pdMS_TO_TICKS(PULSE_VERIFY_WAIT_MS));
  if (sensor_ && sensor_->isOpen(cmd.compartmentIndex)) {
    return LockResult::OPENED;
  }

  // Nghỉ hồi áp nguồn tổ ong 12V trước khi kích lại lần 2
  vTaskDelay(pdMS_TO_TICKS(RETRY_COOL_DOWN_MS));
  pulseRelay(cmd.compartmentIndex, PULSE_RETRY_MS);
  vTaskDelay(pdMS_TO_TICKS(PULSE_VERIFY_WAIT_MS));
  if (sensor_ && sensor_->isOpen(cmd.compartmentIndex)) {
    return LockResult::OPENED;
  }

  return LockResult::JAMMED;
}

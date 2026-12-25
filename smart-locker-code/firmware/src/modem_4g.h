#pragma once

#include <Arduino.h>
#include "config.h"
#include "types.h"

class Modem4G {
public:
  void begin();
  bool ensureConnected(uint32_t nowMs);
  bool isOnline() const { return online_; }
  int readRssiDbm();
  bool publishAck(const LockAck& ack);
  bool publishDoorEvent(const DoorEvent& ev);
  bool publishHeartbeat(uint32_t uptimeSec, int rssiDbm, uint32_t freeHeap,
                        const char* resetReason, const bool doorsOpen[COMPARTMENT_COUNT],
                        const char* lastCmdId);
  void flushOfflineEvents();
  bool pollCommand(LockCommand& outCmd);

private:
  bool sendAt(const char* cmd, const char* expect, uint32_t timeoutMs, char* outBuf = nullptr, size_t outSize = 0);
  void pushOfflineEvent(const DoorEvent& ev);
  bool sendRawJson(const char* topic, const char* jsonPayload);

  HardwareSerial uart_{2};
  bool online_ = false;
  uint32_t nextRetryMs_ = 0;
  uint32_t backoffMs_ = 2000;

  DoorEvent offlineBuf_[OFFLINE_EVENT_BUFFER_SIZE] = {};
  uint8_t offlineHead_ = 0;
  uint8_t offlineCount_ = 0;
};

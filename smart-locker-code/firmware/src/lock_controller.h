#pragma once

#include <Arduino.h>
#include <Preferences.h>
#include "config.h"
#include "types.h"
#include "door_sensor.h"

class LockController {
public:
  void begin(DoorSensor* sensor);
  LockResult executeCommand(const LockCommand& cmd, uint64_t nowEpochMs, uint32_t nowMs);
  const char* lastCommandId() const { return lastCmdId_; }

private:
  bool isDuplicate(const char* cmdId) const;
  void rememberCmd(const char* cmdId);
  void pulseRelay(uint8_t compIndex, uint32_t pulseMs);

  DoorSensor* sensor_ = nullptr;
  Preferences prefs_;
  char recentCmds_[CMD_RING_SIZE][40] = {{0}};
  uint8_t ringHead_ = 0;
  char lastCmdId_[40] = "";
};

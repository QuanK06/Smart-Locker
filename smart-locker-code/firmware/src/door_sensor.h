#pragma once

#include <Arduino.h>
#include <freertos/FreeRTOS.h>
#include <freertos/queue.h>
#include "config.h"
#include "types.h"

class DoorSensor {
public:
  void begin();
  void tick(uint32_t nowMs, uint64_t epochMs, QueueHandle_t eventQueue);
  void markAuthorizedUnlock(uint8_t compIndex, uint32_t nowMs);
  bool isOpen(uint8_t compIndex) const;
  void getAllDoorStates(bool outOpen[COMPARTMENT_COUNT]) const;

private:
  bool stableOpen_[COMPARTMENT_COUNT] = {false, false, false, false};
  uint8_t debounceCnt_[COMPARTMENT_COUNT] = {0, 0, 0, 0};
  uint32_t openedAtMs_[COMPARTMENT_COUNT] = {0, 0, 0, 0};
  uint32_t lastAuthorizedUnlockMs_[COMPARTMENT_COUNT] = {0, 0, 0, 0};
  bool warnedLeftOpen_[COMPARTMENT_COUNT] = {false, false, false, false};
};

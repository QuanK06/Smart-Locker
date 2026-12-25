#include "door_sensor.h"

void DoorSensor::begin() {
  for (uint8_t i = 0; i < COMPARTMENT_COUNT; i++) {
    pinMode(DOOR_PINS[i], INPUT_PULLUP);
    stableOpen_[i] = (digitalRead(DOOR_PINS[i]) == HIGH);
    debounceCnt_[i] = 0;
    openedAtMs_[i] = stableOpen_[i] ? millis() : 0;
    lastAuthorizedUnlockMs_[i] = 0;
    warnedLeftOpen_[i] = false;
  }
}

void DoorSensor::markAuthorizedUnlock(uint8_t compIndex, uint32_t nowMs) {
  if (compIndex < COMPARTMENT_COUNT) {
    lastAuthorizedUnlockMs_[compIndex] = nowMs;
  }
}

bool DoorSensor::isOpen(uint8_t compIndex) const {
  if (compIndex >= COMPARTMENT_COUNT) return false;
  return digitalRead(DOOR_PINS[compIndex]) == HIGH;
}

void DoorSensor::getAllDoorStates(bool outOpen[COMPARTMENT_COUNT]) const {
  for (uint8_t i = 0; i < COMPARTMENT_COUNT; i++) {
    outOpen[i] = stableOpen_[i];
  }
}

void DoorSensor::tick(uint32_t nowMs, uint64_t epochMs, QueueHandle_t eventQueue) {
  for (uint8_t i = 0; i < COMPARTMENT_COUNT; i++) {
    bool rawOpen = (digitalRead(DOOR_PINS[i]) == HIGH); // INPUT_PULLUP: LOW = đóng chặt
    if (rawOpen != stableOpen_[i]) {
      debounceCnt_[i]++;
      if (debounceCnt_[i] >= DEBOUNCE_CONSECUTIVE) {
        stableOpen_[i] = rawOpen;
        debounceCnt_[i] = 0;
        openedAtMs_[i] = rawOpen ? nowMs : 0;
        warnedLeftOpen_[i] = false;

        DoorEvent ev{};
        ev.compartmentIndex = i;
        ev.tsMs = epochMs;

        if (rawOpen) {
          uint32_t sinceUnlock = nowMs - lastAuthorizedUnlockMs_[i];
          if (lastAuthorizedUnlockMs_[i] == 0 || sinceUnlock > TAMPER_WINDOW_MS) {
            ev.type = DoorEventType::TAMPER;
          } else {
            ev.type = DoorEventType::DOOR_OPEN;
          }
        } else {
          ev.type = DoorEventType::DOOR_CLOSED;
        }
        xQueueSend(eventQueue, &ev, 0);
      }
    } else {
      debounceCnt_[i] = 0;
      if (stableOpen_[i] && !warnedLeftOpen_[i]) {
        if ((nowMs - openedAtMs_[i]) >= DOOR_LEFT_OPEN_WARN_MS) {
          warnedLeftOpen_[i] = true;
          DoorEvent warn{i, DoorEventType::DOOR_LEFT_OPEN, epochMs};
          xQueueSend(eventQueue, &warn, 0);
        }
      }
    }
  }
}

#pragma once

#include <Arduino.h>

enum class LockResult : uint8_t {
  OPENED,
  JAMMED,
  EXPIRED,
  DUPLICATE_ACK,
  INVALID_COMPARTMENT
};

inline const char* lockResultToStr(LockResult r) {
  switch (r) {
    case LockResult::OPENED: return "OPENED";
    case LockResult::JAMMED: return "JAMMED";
    case LockResult::EXPIRED: return "EXPIRED";
    case LockResult::DUPLICATE_ACK: return "DUPLICATE_ACK";
    default: return "INVALID";
  }
}

enum class DoorEventType : uint8_t {
  DOOR_OPEN,
  DOOR_CLOSED,
  DOOR_LEFT_OPEN,
  TAMPER
};

inline const char* doorEventToStr(DoorEventType t) {
  switch (t) {
    case DoorEventType::DOOR_OPEN: return "DOOR_OPEN";
    case DoorEventType::DOOR_CLOSED: return "DOOR_CLOSED";
    case DoorEventType::DOOR_LEFT_OPEN: return "DOOR_LEFT_OPEN";
    case DoorEventType::TAMPER: return "TAMPER";
    default: return "UNKNOWN";
  }
}

struct LockCommand {
  char commandId[40];
  uint8_t compartmentIndex; // 0..3
  uint32_t pulseMs;
  uint64_t expiresAtMs;
  bool forceUnlock;
};

struct LockAck {
  char commandId[40];
  uint8_t compartmentIndex;
  LockResult result;
  uint64_t tsMs;
};

struct DoorEvent {
  uint8_t compartmentIndex;
  DoorEventType type;
  uint64_t tsMs;
};

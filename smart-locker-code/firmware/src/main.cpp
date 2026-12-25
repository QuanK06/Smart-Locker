#include <Arduino.h>
#include <esp_system.h>
#include <esp_task_wdt.h>
#include <freertos/FreeRTOS.h>
#include <freertos/queue.h>
#include <freertos/task.h>

#include "config.h"
#include "types.h"
#include "door_sensor.h"
#include "lock_controller.h"
#include "modem_4g.h"

static DoorSensor gSensor;
static LockController gLock;
static Modem4G gModem;

static QueueHandle_t gCmdQueue = nullptr;
static QueueHandle_t gAckQueue = nullptr;
static QueueHandle_t gEventQueue = nullptr;

static const char* resetReasonToStr(esp_reset_reason_t reason) {
  switch (reason) {
    case ESP_RST_POWERON: return "POWERON";
    case ESP_RST_BROWNOUT: return "BROWNOUT";
    case ESP_RST_TASK_WDT: return "TASK_WDT";
    case ESP_RST_PANIC: return "PANIC";
    case ESP_RST_SW: return "SOFTWARE";
    default: return "OTHER";
  }
}

static uint64_t approxEpochMs() {
  return static_cast<uint64_t>(millis());
}

// Core 1 — điều khiển relay/solenoid tuần tự an toàn
static void taskLockController(void*) {
  esp_task_wdt_add(nullptr);
  LockCommand cmd{};
  for (;;) {
    esp_task_wdt_reset();
    if (xQueueReceive(gCmdQueue, &cmd, pdMS_TO_TICKS(500)) == pdTRUE) {
      LockResult res = gLock.executeCommand(cmd, approxEpochMs(), millis());
      LockAck ack{};
      strlcpy(ack.commandId, cmd.commandId, sizeof(ack.commandId));
      ack.compartmentIndex = cmd.compartmentIndex;
      ack.result = res;
      ack.tsMs = approxEpochMs();
      xQueueSend(gAckQueue, &ack, 0);
    }
  }
}

// Core 1 — quét 4 công tắc hành trình mỗi 20 ms
static void taskSensorDebounce(void*) {
  esp_task_wdt_add(nullptr);
  TickType_t lastWake = xTaskGetTickCount();
  for (;;) {
    esp_task_wdt_reset();
    gSensor.tick(millis(), approxEpochMs(), gEventQueue);
    vTaskDelayUntil(&lastWake, pdMS_TO_TICKS(SENSOR_SCAN_INTERVAL_MS));
  }
}

// Core 0 — quản lý 4G, nhận lệnh, gửi ACK/event/heartbeat
static void taskModem4G(void*) {
  esp_task_wdt_add(nullptr);
  const char* resetStr = resetReasonToStr(esp_reset_reason());
  uint32_t lastHeartbeatMs = 0;

  for (;;) {
    esp_task_wdt_reset();
    uint32_t now = millis();
    bool online = gModem.ensureConnected(now);
    digitalWrite(STATUS_LED_PIN, online ? ((now / 1000) % 2) : ((now / 200) % 2));

    LockCommand incoming{};
    if (gModem.pollCommand(incoming)) {
      xQueueSend(gCmdQueue, &incoming, 0);
    }

    LockAck ack{};
    while (xQueueReceive(gAckQueue, &ack, 0) == pdTRUE) {
      gModem.publishAck(ack);
    }

    DoorEvent ev{};
    while (xQueueReceive(gEventQueue, &ev, 0) == pdTRUE) {
      gModem.publishDoorEvent(ev);
    }

    if ((now - lastHeartbeatMs) >= HEARTBEAT_INTERVAL_MS) {
      lastHeartbeatMs = now;
      bool doors[COMPARTMENT_COUNT] = {false};
      gSensor.getAllDoorStates(doors);
      gModem.publishHeartbeat(now / 1000, gModem.readRssiDbm(),
                              esp_get_free_heap_size(), resetStr,
                              doors, gLock.lastCommandId());
    }

    vTaskDelay(pdMS_TO_TICKS(50));
  }
}

void setup() {
  Serial.begin(115200);
  delay(200);

  pinMode(STATUS_LED_PIN, OUTPUT);
  digitalWrite(STATUS_LED_PIN, LOW);

  // Boot Diagnostics (POST)
  Serial.printf("\n[BOOT] Locker=%s ResetReason=%s FreeHeap=%lu\n",
                LOCKER_ID, resetReasonToStr(esp_reset_reason()),
                static_cast<unsigned long>(esp_get_free_heap_size()));

  gSensor.begin();
  gLock.begin(&gSensor);
  gModem.begin();

  gCmdQueue = xQueueCreate(8, sizeof(LockCommand));
  gAckQueue = xQueueCreate(8, sizeof(LockAck));
  gEventQueue = xQueueCreate(16, sizeof(DoorEvent));

  esp_task_wdt_init(WDT_TIMEOUT_SEC, true);

  xTaskCreatePinnedToCore(taskLockController, "LockCtrl", 4096, nullptr, 4, nullptr, 1);
  xTaskCreatePinnedToCore(taskSensorDebounce, "SensorDeb", 3072, nullptr, 3, nullptr, 1);
  xTaskCreatePinnedToCore(taskModem4G, "Modem4G", 8192, nullptr, 2, nullptr, 0);
}

void loop() {
  vTaskDelay(pdMS_TO_TICKS(1000));
}

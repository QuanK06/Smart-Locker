#pragma once

#include <Arduino.h>

// Định danh cụm tủ
#ifndef LOCKER_ID
#define LOCKER_ID "LOCKER_01"
#endif

constexpr uint8_t COMPARTMENT_COUNT = 4;

// Chân Relay 4 kênh (Active LOW, tránh strapping pins)
constexpr uint8_t RELAY_PINS[COMPARTMENT_COUNT] = {18, 19, 21, 22};

// Chân công tắc hành trình (INPUT_PULLUP, LOW = cửa đóng chặt)
constexpr uint8_t DOOR_PINS[COMPARTMENT_COUNT] = {25, 26, 27, 32};

// UART2 giao tiếp module 4G LTE (SIMCOM A7680C / tương đương)
constexpr uint8_t MODEM_RX_PIN = 16;
constexpr uint8_t MODEM_TX_PIN = 17;
constexpr uint32_t MODEM_BAUD = 115200;

// LED trạng thái hệ thống
constexpr uint8_t STATUS_LED_PIN = 23;

// Thông số thời gian an toàn cơ điện & mạng
constexpr uint32_t PULSE_FIRST_MS = 500;
constexpr uint32_t PULSE_VERIFY_WAIT_MS = 600;
constexpr uint32_t RETRY_COOL_DOWN_MS = 800;
constexpr uint32_t PULSE_RETRY_MS = 700;
constexpr uint32_t PULSE_MIN_MS = 300;
constexpr uint32_t PULSE_MAX_MS = 800;

constexpr uint32_t SENSOR_SCAN_INTERVAL_MS = 20;
constexpr uint8_t DEBOUNCE_CONSECUTIVE = 4;          // 4 * 20 ms = 80 ms
constexpr uint32_t DOOR_LEFT_OPEN_WARN_MS = 60000;   // 60 giây
constexpr uint32_t TAMPER_WINDOW_MS = 15000;         // 15 giây sau lệnh hợp lệ
constexpr uint32_t HEARTBEAT_INTERVAL_MS = 30000;    // 30 giây
constexpr uint32_t WDT_TIMEOUT_SEC = 15;             // Task Watchdog 15 giây

// APN & MQTT Broker (cấu hình thực tế khi nạp mạch)
constexpr const char* MODEM_APN = "v-internet";
constexpr const char* MQTT_HOST = "broker.example.com";
constexpr uint16_t MQTT_PORT = 8883;
constexpr const char* MQTT_USER = "locker_01";
constexpr const char* MQTT_PASS = "CHANGE_ME_DEVICE_TOKEN";

constexpr uint8_t CMD_RING_SIZE = 16;
constexpr uint8_t OFFLINE_EVENT_BUFFER_SIZE = 16;

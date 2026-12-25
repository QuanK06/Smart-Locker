# Smart Locker 4 ngăn — Mã nguồn tích hợp

Dự án gồm 3 phân hệ bám sát thiết kế 3 chương:

1. **`firmware/`** — ESP32-WROOM-32 (PlatformIO + Arduino-ESP32 + FreeRTOS 2 nhân)
   - `include/config.h`: Chân Relay `18, 19, 21, 22` (Active LOW), công tắc hành trình `25, 26, 27, 32` (`INPUT_PULLUP`), UART2 `16/17` cho module 4G, LED trạng thái `23`.
   - `src/lock_controller.*`: Khởi tạo an toàn `HIGH` trước `OUTPUT`, khóa liên động 1 chốt/lần, thử lại 500 ms / 700 ms phát hiện `JAMMED`, ring-buffer chống trùng `commandId` lưu NVS, kiểm tra `expiresAt`.
   - `src/door_sensor.*`: Quét 20 ms, debounce 80 ms, cảnh báo `DOOR_LEFT_OPEN` (60s) và `TAMPER`.
   - `src/modem_4g.*`: Chu trình AT, reconnect backoff `2s → 30s`, bộ đệm ngoại tuyến 16 sự kiện, heartbeat 30s và nhận lệnh test trực tiếp qua Serial USB dạng JSON 1 dòng.

2. **`backend/`** — Cloudflare Workers (Webhook SePay) + Firebase Security Rules & Indexes
   - `src/worker.js`: Xác thực `Apikey` bằng so sánh hằng thời gian, chống cộng trùng theo `payments/{txId}`, tách mã đơn `SL[A-Z0-9]{6,12}`, ghi `UNDERPAID` / `UNMATCHED` / `LATE_PAYMENT` vào `payment_exceptions`, cập nhật `orders/{orderId}.status = "PAID"` và gửi FCM.
   - `firestore.rules`: Phân quyền RBAC (`customer`, `shipper`, `admin`), bảo vệ `face_templates` có `consentAt`, khóa `payments` chỉ server ghi, `access_logs` append-only.
   - `firestore.indexes.json`: Composite indexes cho truy vấn đơn hàng, ngoại lệ và nhật ký.

3. **`android/`** — Ứng dụng Android (Kotlin, Jetpack Compose, Material 3, MVVM)
   - Hỗ trợ đủ 3 vai trò: **Khách hàng** (giữ chỗ Transaction chống trùng, VietQR động, hủy đơn, mở tủ App/Khuôn mặt, xóa dữ liệu khuôn mặt), **Shipper** (tạo đơn giao hàng và bỏ hàng), **Admin** (theo dõi 4G RSSI/`freeHeap`, mở cưỡng bức bắt buộc lý do ≥ 10 ký tự, reset `FAULT`, xử lý `payment_exceptions`, xem `access_logs`).
   - `util/FaceMath.kt`: Chuẩn hóa L2 và tính độ tương đồng cosine cho vector SFace 128 chiều (ưu tiên giảm FAR).
   - `repository/AssistantRepository.kt`: Gọi Gemini API với system prompt giới hạn an toàn (zero execution privilege) kèm câu trả lời FAQ dự phòng khi mất mạng.

## Hướng dẫn chạy nhanh

- **Firmware ESP32:** Mở `firmware/` bằng VS Code + PlatformIO → cấu hình `MQTT_HOST`, `MQTT_PASS`, `MODEM_APN` trong `include/config.h` → `pio run -t upload`. Có thể gửi lệnh test trực tiếp qua Serial Monitor:
  ```json
  {"commandId":"CMD_TEST_01","compartmentId":1,"pulseMs":500,"expiresAt":999999999999}
  ```
- **Backend:**
  - `cd backend`
  - Cấu hình `FIREBASE_PROJECT_ID` trong `wrangler.toml`.
  - Thiết lập secrets: `npx wrangler secret put SEPAY_WEBHOOK_KEY`, `npx wrangler secret put FIREBASE_SERVICE_TOKEN`, `npx wrangler secret put FCM_SERVER_KEY`.
  - Triển khai: `npx wrangler deploy`.
  - Deploy rules/indexes: `firebase deploy --only firestore:rules,firestore:indexes`.
- **Android:** Mở `android/` bằng Android Studio → thêm `google-services.json` vào `android/app/` → điền `GEMINI_API_KEY`, `VIETQR_ACCOUNT_NO`, `VIETQR_BANK_BIN` trong `app/build.gradle.kts` → Build & Run.

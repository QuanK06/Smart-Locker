# LỜI MỞ ĐẦU

Việc giao nhận hàng và gửi đồ tại ký túc xá, chung cư hay văn phòng thường gặp bất tiện khi người gửi và người nhận không có mặt cùng lúc. Gửi nhờ quầy bảo vệ khó kiểm soát tài sản, còn tủ dùng chìa cơ hay mã số cố định dễ mất chìa và lộ mã.

Đề tài **"Xây dựng hệ thống tủ giao nhận hàng và gửi đồ thông minh (Smart Locker)"** xây dựng mô hình tủ mẫu 4 ngăn hoạt động tự động 24/7, phục vụ hai nhu cầu: giao nhận hàng cho shipper và gửi đồ tạm thời tính phí qua VietQR. Hệ thống gồm phần cứng tủ dùng ESP32, module 4G, Relay 4 kênh, khóa Solenoid 12V và công tắc hành trình; phía cloud dùng Firebase và Cloudflare Workers đối soát webhook SePay; ứng dụng Android (Jetpack Compose, MVVM) tích hợp nhận diện khuôn mặt YuNet + SFace và trợ lý hướng dẫn Gemini.

Báo cáo gồm 3 chương:

- **Chương 1:** Tổng quan đề tài và cơ sở lý thuyết.
- **Chương 2:** Phân tích yêu cầu và thiết kế hệ thống.
- **Chương 3:** Thi công, triển khai và kiểm thử thực nghiệm.

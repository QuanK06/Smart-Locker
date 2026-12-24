# CHƯƠNG 1. TỔNG QUAN ĐỀ TÀI VÀ CƠ SỞ LÝ THUYẾT

## Phần mở đầu và xác định phạm vi đề tài

### Bối cảnh bài toán giao nhận chặng cuối và nhu cầu gửi đồ tự động

Trong chuỗi logistics đô thị tại Việt Nam, khâu giao hàng chặng cuối (last-mile delivery) thường chiếm từ 35% đến 50% tổng chi phí vận chuyển của một đơn hàng thương mại điện tử. Tại các khu chung cư, ký túc xá sinh viên và tòa nhà văn phòng, điểm nghẽn dễ thấy nhất không nằm ở tốc độ trung chuyển giữa các kho vùng mà nằm ở thời điểm bàn giao trực tiếp giữa người giao hàng và người nhận. Khi người nhận đi học, đi làm hoặc không nghe điện thoại, shipper phải chờ đợi tại sảnh, gọi lại nhiều lần, gửi nhờ bảo vệ hoặc hoàn đơn về kho trung chuyển. Mỗi lần giao lại làm phát sinh thêm chi phí nhiên liệu, thời gian di chuyển và rủi ro hư hỏng hoặc thất lạc kiện hàng.

Giải pháp gửi đồ nhờ quầy lễ tân hay khu vực bàn để hàng tự do ở sảnh chung cư chỉ giải quyết được một phần vấn đề về thời gian, nhưng lại mở ra lỗ hổng về kiểm soát tài sản. Khi không có khóa cơ điện riêng biệt và không có nhật ký đối chiếu thời điểm mở ngăn, người nhận nhầm hoặc người ngoài có thể lấy đi kiện hàng có giá trị. Trong trường hợp phát sinh khiếu nại, ban quản lý cũng không có dữ liệu định danh rõ ràng để truy vết ai là người đã tiếp xúc với bưu phẩm.

Ngoài nhu cầu nhận hàng thương mại điện tử, sinh viên và cư dân đô thị còn có nhu cầu gửi đồ tạm thời trong vài giờ, chẳng hạn gửi ba lô, tài liệu, chìa khóa hoặc đồ cá nhân cho người thân đến lấy sau. Các tủ khóa cơ dùng chìa truyền thống hoặc khóa số cố định khó quản lý khi đổi người dùng liên tục: chìa dễ thất lạc hoặc sao chép, còn mã số tĩnh dễ bị lộ nếu không đặt lại sau mỗi lượt thuê. Vì vậy, bài toán đặt ra là xây dựng một hệ thống tủ giao nhận hàng và gửi đồ có thể hoạt động tự động 24/7, quản lý trạng thái từng ngăn theo thời gian thực, hỗ trợ thanh toán phí gửi không tiền mặt và cung cấp thêm phương thức mở tủ không phụ thuộc vào việc nhớ mã PIN.

### Lý do chọn đề tài và cách tiếp cận kiến trúc

Đề tài **"Xây dựng hệ thống tủ giao nhận hàng và gửi đồ thông minh (Smart Locker)"** được thực hiện nhằm giải quyết đồng thời hai luồng nghiệp vụ chính trên cùng một phần cứng mẫu 4 ngăn: luồng giao nhận hàng hóa (shipper đặt hàng vào ngăn trống, khách nhận hàng) và luồng gửi đồ tạm thời theo thời gian (khách thuê ngăn, thanh toán qua VietQR rồi mở tủ nhận lại hoặc chia sẻ quyền nhận).

Cách tiếp cận của đồ án ưu tiên các thành phần phổ biến, dễ tiếp cận linh kiện tại thị trường Việt Nam nhưng vẫn đảm bảo tính thực thi của một hệ thống IoT hoàn chỉnh từ lớp vật lý đến lớp đám mây. Cụ thể, ở lớp phần cứng tủ, thay vì sử dụng máy tính nhúng công nghiệp chạy Linux có chi phí cao và khó tối ưu điện năng ở quy mô thử nghiệm, hệ thống dùng vi điều khiển ESP32 kết hợp module 4G LTE để không phụ thuộc vào hạ tầng Wi-Fi công cộng vốn thiếu ổn định tại sảnh hoặc tầng hầm. Ở lớp dịch vụ đám mây, Firebase (Auth, Firestore/Realtime Database, Cloud Messaging) đảm nhận định danh, lưu trữ trạng thái thời gian thực và gửi thông báo đẩy; Cloudflare Workers đảm nhận đầu mối nhận webhook thanh toán từ SePay nhằm tách biệt logic kiểm tra chữ ký/mã giao dịch khỏi ứng dụng di động. Trên thiết bị di động Android viết bằng Kotlin, Jetpack Compose và kiến trúc MVVM, hệ thống tích hợp bộ mô hình nhận diện khuôn mặt YuNet kết hợp SFace để phục vụ mở tủ không cần nhập mã PIN, đồng thời sử dụng mô hình ngôn ngữ Gemini để hỗ trợ hướng dẫn thao tác bằng giọng nói hoặc hội thoại cho người dùng lần đầu sử dụng.

Sự kết hợp này tạo ra nhiều bài toán kỹ thuật thực tế cần phân tích và cân bằng (trade-off), thay vì chỉ ghép nối các linh kiện rời rạc. Thứ nhất là bài toán độ trễ và độ tin cậy khi điều khiển khóa chốt điện từ Solenoid 12V qua kết nối di động 4G có nguy cơ rớt mạng tạm thời. Thứ hai là bài toán đồng bộ trạng thái giữa giao dịch ngân hàng VietQR (xảy ra ngoài hệ thống) và trạng thái ngăn tủ (nằm ở biên vật lý) sao cho không mở tủ khi chưa thanh toán xong, nhưng cũng không treo đơn khi webhook đến trễ hoặc gửi lặp. Thứ ba là bài toán dung hòa giữa trải nghiệm mở khóa nhanh bằng khuôn mặt và yêu cầu tránh nhận diện sai khi điều kiện ánh sáng thay đổi tại khu vực đặt tủ.

### Mục tiêu nghiên cứu và chỉ tiêu kỹ thuật định lượng

Để tránh đánh giá kết quả theo cảm tính, đồ án đặt ra các mục tiêu kỹ thuật có thể đo đạc và kiểm chứng trên mô hình thực nghiệm 4 ngăn. Các mục tiêu được chia theo từng lớp hệ thống thay vì gộp thành một tuyên bố chung:

| Lớp hệ thống | Mục tiêu cụ thể | Chỉ tiêu định lượng kỳ vọng | Phương pháp kiểm chứng |
| :--- | :--- | :--- | :--- |
| Phần cứng tủ 4 ngăn | Đóng mở độc lập 4 chốt Solenoid 12V, phát hiện đóng/mở cửa thật qua công tắc hành trình | Thời gian cấp xung mở chốt 300–800 ms; phản hồi trạng thái cửa lên MCU < 100 ms; không kích hoạt đồng thời quá 2 chốt để tránh sụt áp nguồn 12V | Đo dòng/áp bằng đồng hồ vạn năng và log sự kiện trên Serial Monitor của ESP32 |
| Truyền thông 4G (HTTPs/MQTT) | Kết nối ổn định với backend khi không có Wi-Fi, tự khôi phục khi mất sóng tạm thời | Độ trễ nhận lệnh mở tủ trung bình ≤ 2,5 giây trong điều kiện sóng 4G ổn định; tự kết nối lại ≤ 30 giây sau khi ngắt mạng giả lập | Kiểm thử rút/cắm ăng-ten hoặc chặn gói tin trên mạng thử nghiệm, đo timestamp gửi và nhận |
| Thanh toán VietQR & SePay | Đối soát tự động giao dịch chuyển khoản qua Cloudflare Workers | Thời gian từ lúc ngân hàng báo có đến lúc đơn chuyển trạng thái `PAID` ≤ 5 giây; xử lý idempotent không cộng tiền hoặc mở khóa trùng khi webhook gửi lại 2–3 lần | Giả lập webhook trùng mã giao dịch và giao dịch thật mệnh giá nhỏ qua tài khoản ngân hàng thử nghiệm |
| Ứng dụng Android (MVVM) | Phục vụ tách biệt 3 vai trò Khách hàng, Shipper và Admin trên cùng bộ mã nguồn | Thời gian khởi động nguội (cold start) ≤ 3 giây trên thiết bị Android tầm trung; cập nhật trạng thái ngăn qua listener thời gian thực ≤ 1,5 giây | Android Profiler và kiểm thử luồng đồng thời trên 2 thiết bị thật |
| AI nhận diện khuôn mặt | Hỗ trợ đăng ký và xác thực khuôn mặt để mở tủ không cần mã PIN | Chạy quy trình phát hiện (YuNet) và trích xuất vector (SFace) ổn định ở khoảng cách 0,4–0,8 m trong ánh sáng trong nhà; ngưỡng cosine được hiệu chỉnh từ tập ảnh thật để ưu tiên giảm tỉ lệ nhận nhầm người lạ (FAR thấp) | Kiểm thử chéo với tập ảnh cùng người/khác người trong nhiều điều kiện ánh sáng |
| Trợ lý hướng dẫn Gemini | Hướng dẫn từng bước khi người dùng thao tác gửi, nhận hoặc gặp sự cố cơ bản | Phản hồi nội dung hướng dẫn đúng ngữ cảnh luồng màn hình trong ≤ 4 giây với điều kiện mạng 4G/Wi-Fi bình thường | Kịch bản kiểm thử hộp đen trên 10 tình huống hỏi đáp nghiệp vụ thực tế |

Các chỉ tiêu trên là mục tiêu thiết kế để dẫn dắt quá trình chọn linh kiện, viết thuật toán và xây dựng kịch bản kiểm thử ở Chương 3. Trong trường hợp điều kiện thực nghiệm (như chất lượng sóng 4G tại vị trí đặt mô hình hoặc tốc độ phản hồi của API ngân hàng) làm sai lệch số liệu, báo cáo sẽ ghi nhận kết quả đo thực tế kèm nguyên nhân thay vì điều chỉnh số liệu cho đẹp.

### Phạm vi thực hiện và ranh giới hệ thống

Sơ đồ dưới đây mô tả ranh giới giữa các thành phần nằm trong phạm vi thiết kế, thi công của đồ án và các thành phần bên ngoài mà hệ thống chỉ giao tiếp thông qua giao thức chuẩn.

Tham chiếu sơ đồ: [diagrams/c1_pham_vi_he_thong.drawio](../../diagrams/c1_pham_vi_he_thong.drawio)

![Sơ đồ phạm vi và ranh giới hệ thống Smart Locker 4 ngăn](../../diagrams/c1_pham_vi_he_thong.drawio)

*Phân tích luồng và ranh giới trên Hình 1.1:* Ba nhóm tác nhân (Khách hàng, Shipper và Admin) không tương tác trực tiếp với vi điều khiển ESP32 qua kết nối cục bộ mà đi qua ứng dụng Android (phân quyền bằng Firebase Auth). Mọi dữ liệu nghiệp vụ, trạng thái 4 ngăn và nhật ký thao tác tập trung tại Firestore/Realtime Database, đồng thời đẩy thông báo ngược lại thiết bị di động qua FCM. Riêng luồng tiền tệ nằm ngoài phạm vi kiểm soát trực tiếp của app: ứng dụng chỉ tạo/hiển thị mã VietQR, người dùng chuyển khoản qua ứng dụng ngân hàng của họ, SePay bắt biến động số dư và gọi webhook HTTPS vào Cloudflare Workers để xác thực trước khi cập nhật trạng thái đơn sang đã thanh toán. Về phía vật lý, ESP32 chỉ nhận lệnh mở chốt và báo trạng thái cửa thông qua module 4G, không lưu khóa bí mật thanh toán hay dữ liệu ảnh khuôn mặt người dùng.

Để giữ khối lượng đồ án vừa sức với thời gian thực hiện nhưng vẫn đủ chiều sâu kỹ thuật ở từng thành phần, phạm vi được phân tách rõ giữa những gì **có thực hiện** và những gì **không thực hiện**:

| Hạng mục | Trong phạm vi đồ án | Ngoài phạm vi đồ án |
| :--- | :--- | :--- |
| Quy mô tủ mẫu | 1 cụm tủ mẫu gồm 4 ngăn độc lập (mỗi ngăn có 1 Solenoid 12V và 1 công tắc hành trình) | Sản xuất công nghiệp nhiều cụm tủ ngoài trời, chuẩn chống nước/bụi IP65, khóa cơ khí chống cạy phá chuyên dụng |
| Mạng & giao tiếp | Module 4G LTE chạy HTTPs/MQTT, cơ chế thử lại khi mất mạng tạm thời | Triển khai hạ tầng APN riêng của nhà mạng hoặc chuyển mạch dự phòng hai SIM |
| Thanh toán | Tạo mã VietQR động theo mã đơn, tiếp nhận và đối soát webhook SePay qua Cloudflare Workers | Tích hợp trực tiếp với Core Banking của ngân hàng, hoàn tiền tự động (auto-refund) qua API ngân hàng, xuất hóa đơn điện tử thuế |
| Sinh trắc học | Đăng ký mẫu khuôn mặt, phát hiện bằng YuNet, trích xuất đặc trưng bằng SFace, so khớp khoảng cách/độ tương đồng cosine để mở khóa | Chống giả mạo 3D bằng camera chiều sâu (depth camera/IR liveness), chứng nhận tiêu chuẩn bảo mật sinh trắc học ngân hàng |
| Quản trị hệ thống | Quản trị trên ứng dụng Android theo vai trò Admin: giám sát 4 ngăn, mở khóa cưỡng bức, xử lý đơn quá hạn, xem nhật ký sự kiện | Cổng Web Dashboard đa chi nhánh cho doanh nghiệp, phân tích dữ liệu lớn (BI) hay tối ưu định tuyến xe giao hàng |

Ranh giới này đặc biệt quan trọng khi thiết kế cơ sở dữ liệu và kịch bản kiểm thử ngoại lệ ở Chương 2 và Chương 3. Ví dụ, vì không có hoàn tiền tự động qua API ngân hàng, khi khách đã thanh toán VietQR thành công nhưng chốt Solenoid bị kẹt cơ khí không mở được cửa, hệ thống phải chuyển đơn sang trạng thái lỗi cần Admin can thiệp hoặc hoàn tiền thủ công kèm nhật ký đối soát, thay vì tự động giả lập một luồng hoàn tiền không có thật.

### Phương pháp nghiên cứu và quy trình triển khai

Đồ án kết hợp bốn phương pháp làm việc xuyên suốt ba chương:

1. **Nghiên cứu tài liệu và phân tích kỹ thuật (Desk research):** Tổng hợp tài liệu datasheet của ESP32, module 4G, Relay 4 kênh, khóa Solenoid 12V; tài liệu giao thức MQTT/HTTPs; quy cách mã VietQR của NAPAS và cơ chế webhook của SePay; tài liệu chính thức của Firebase, Cloudflare Workers, Jetpack Compose và hai mô hình mã nguồn mở YuNet/SFace. Từ đó lập bảng so sánh và giải thích lý do chọn linh kiện/công nghệ dựa trên thông số thay vì thói quen.
2. **Phân tích và thiết kế hướng đối tượng kết hợp thiết kế hệ thống nhúng:** Sử dụng biểu đồ Use Case, Activity, Sequence, Class, ERD và lưu đồ thuật toán firmware (vẽ bằng chuẩn draw.io) để mô hình hóa cả luồng chuẩn lẫn các luồng ngoại lệ như mất 4G, webhook đến lệch thời gian, kẹt chốt Solenoid hoặc nhận diện khuôn mặt dưới ngưỡng.
3. **Thi công mẫu thử nghiệm (Prototyping) và tích hợp từng lớp:** Lắp ráp và đo kiểm phần cứng 4 ngăn độc lập trước khi gắn firmware 4G; triển khai Cloudflare Workers và quy tắc Firestore trước khi nối với ứng dụng Android; kiểm thử từng module AI (YuNet/SFace và Gemini) riêng biệt rồi mới ghép vào luồng mở tủ thực tế.
4. **Kiểm thử thực nghiệm và đo lường lỗi:** Áp dụng cả kiểm thử chức năng (hộp đen) theo từng mã Use Case và kiểm thử chịu lỗi có kiểm soát (chặn mạng 4G, giữ cửa không cho chốt đóng, gửi lặp payload webhook, thay đổi ánh sáng trước camera) để thu thập số liệu đánh giá trung thực cho kết luận.

### Bố cục báo cáo 3 chương

Báo cáo được tổ chức đúng 3 chương, đi từ nền tảng lý thuyết đến thiết kế chi tiết và cuối cùng là triển khai, kiểm thử thực nghiệm:

- **Chương 1. Tổng quan đề tài và cơ sở lý thuyết:** Trình bày bối cảnh thực tế, mục tiêu, phạm vi (phần này), khảo sát thị trường Smart Locker và các tiêu chuẩn liên quan; sau đó đi sâu vào cơ sở kỹ thuật của từng khối gồm ESP32 và so sánh vi điều khiển, cơ cấu chấp hành Solenoid 12V/Relay/cảm biến/nguồn tổ ong, truyền thông 4G (HTTPs/MQTT và bảo mật), luồng VietQR/SePay/Cloudflare Workers, nền tảng Android (Jetpack Compose, MVVM, Firebase) và pipeline AI (YuNet, SFace, Gemini).
- **Chương 2. Phân tích yêu cầu và thiết kế hệ thống:** Khảo sát nghiệp vụ và 3 vai trò người dùng; đặc tả yêu cầu chức năng, phi chức năng; mổ xẻ chi tiết các Use Case theo nhóm tác nhân và nhóm ngoại lệ (kèm payload, quy tắc nghiệp vụ, liên kết CSDL); thiết kế kiến trúc tổng thể, lược đồ ERD chuẩn hóa và bảng dữ liệu chi tiết; thiết kế sơ đồ chân GPIO/nguồn, lưu đồ thuật toán firmware ESP32 và luồng màn hình UI/UX trên Android.
- **Chương 3. Thi công, triển khai và kiểm thử thực nghiệm:** Mô tả quá trình lắp ráp tủ mẫu 4 ngăn và xử lý nhiễu/sụt áp thực tế; xây dựng firmware ESP32; triển khai Cloudflare Workers và Firebase; phát triển ứng dụng Android MVVM kèm luồng thanh toán VietQR và tích hợp AI (YuNet/SFace, Gemini); xây dựng kịch bản kiểm thử thực nghiệm, phân tích kết quả đo lường, hạn chế còn tồn tại và hướng phát triển tiếp theo.

### Tóm tắt phân ranh giới trách nhiệm giữa các phân hệ

Trước khi đi vào khảo sát chi tiết thị trường Smart Locker ở mục 1.1, bảng dưới đây chốt lại nguyên tắc phân trách nhiệm để giữ nhất quán giữa cả ba chương:

| Phân hệ | Trách nhiệm chính | Dữ liệu đầu vào | Dữ liệu đầu ra | Quy tắc an toàn / nhất quán |
| :--- | :--- | :--- | :--- | :--- |
| Tủ mẫu 4 ngăn (ESP32 + 4G) | Nhận lệnh mở ngăn hợp lệ, kích xung Relay điều khiển Solenoid 12V, đọc trạng thái cửa thật, gửi heartbeat định kỳ | Lệnh JSON có `orderId`, `compartmentId`, `commandId`, chữ ký/mã xác thực thiết bị | Trạng thái cửa (`OPEN`/`CLOSED`), kết quả thực thi lệnh (`ACK`/`TIMEOUT`/`JAMMED`), RSSI 4G | Chỉ kích xung tối đa 800 ms/lần; bỏ qua `commandId` đã xử lý (chống phát lại); không tự mở ngăn khi mất mạng nếu chưa có cơ chế ngoại tuyến được cấp phép |
| Cloudflare Workers | Tiếp nhận webhook thanh toán từ SePay, kiểm tra tính xác thực, đối soát số tiền và nội dung chuyển khoản | HTTPS POST payload từ SePay kèm API Key/header xác thực | Cập nhật trạng thái đơn trên Firebase (`PAID`/`MISMATCH`), mã HTTP 200 cho SePay | Kiểm tra khóa idempotency theo mã giao dịch ngân hàng (`transactionId`); luôn ghi log giao dịch lệch tiền hoặc sai nội dung để Admin tra cứu |
| Firebase (Auth, DB, FCM) | Định danh 3 vai trò, lưu trữ trạng thái thời gian thực của 4 ngăn và đơn hàng, phân phối thông báo đẩy | Yêu cầu đọc/ghi đã xác thực từ Android App, cập nhật từ Cloudflare Workers và ESP32 | Dữ liệu snapshot thời gian thực, push notification tới người dùng liên quan | Áp dụng quy tắc phân quyền nghiêm ngặt theo vai trò; tách biệt dữ liệu vector khuôn mặt và lịch sử đơn hàng; ghi dấu thời gian server (`serverTimestamp`) |
| Ứng dụng Android (Compose, MVVM) | Hiển thị giao diện đúng vai trò, tạo yêu cầu gửi/nhận, hiển thị mã VietQR, thực thi YuNet/SFace và gọi trợ lý Gemini | Thao tác người dùng, ảnh từ camera thiết bị, snapshot trạng thái từ Firebase | Yêu cầu tạo đơn, vector khuôn mặt hoặc yêu cầu mở khóa, truy vấn ngữ cảnh gửi Gemini | Không giữ khóa bí mật SePay hay quyền ghi trực tiếp trạng thái `PAID` trên client; giải phóng camera ngay khi hoàn tất nhận diện |

Việc xác lập rõ mục tiêu, phạm vi và ranh giới ngay từ đầu giúp tránh tình trạng chồng chéo trách nhiệm giữa ứng dụng di động, webhook server và firmware vi điều khiển khi bước vào giai đoạn phân tích chi tiết ở Chương 2 và lập trình ở Chương 3.

package vn.edu.smartlocker.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import vn.edu.smartlocker.BuildConfig
import java.util.concurrent.TimeUnit

class AssistantRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val systemPrompt = """
        Bạn là trợ lý hướng dẫn sử dụng hệ thống Tủ giao nhận hàng và gửi đồ thông minh (Smart Locker 4 ngăn).
        Quy tắc bắt buộc:
        1. Chỉ trả lời ngắn gọn (2-4 câu) bằng tiếng Việt dễ hiểu để phù hợp đọc bằng giọng nói (TTS).
        2. Chỉ hướng dẫn thao tác dựa trên ngữ cảnh vai trò, màn hình và trạng thái ngăn được cung cấp.
        3. Không hứa tự mở khóa tủ, không tự xác nhận đã nhận tiền thanh toán, không hứa hoàn tiền tự động.
        4. Khi gặp kẹt chốt, mất 4G, chuyển sai tiền hoặc thử khuôn mặt sai 3 lần, hãy hướng dẫn dùng nút dự phòng hoặc liên hệ Admin kèm mã đơn.
    """.trimIndent()

    suspend fun ask(question: String, role: String, screen: String, lockerOnline: Boolean): String =
        withContext(Dispatchers.IO) {
            val apiKey = BuildConfig.GEMINI_API_KEY
            if (apiKey.isBlank()) {
                return@withContext localFallbackAnswer(question, lockerOnline)
            }
            try {
                val contextText = "Ngữ cảnh ẩn danh: role=$role, screen=$screen, lockerOnline=$lockerOnline.\nCâu hỏi: $question"
                val payload = JSONObject().apply {
                    put("system_instruction", JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                    })
                    put("contents", JSONArray().put(
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", contextText)))
                    ))
                }
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey")
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext localFallbackAnswer(question, lockerOnline)
                    val json = JSONObject(res.body?.string().orEmpty())
                    json.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        ?.takeIf { it.isNotBlank() }
                        ?: localFallbackAnswer(question, lockerOnline)
                }
            } catch (_: Exception) {
                localFallbackAnswer(question, lockerOnline)
            }
        }

    private fun localFallbackAnswer(q: String, lockerOnline: Boolean): String {
        val low = q.lowercase()
        return when {
            !lockerOnline -> "Tủ hiện đang mất kết nối 4G nên tạm khóa đặt mới. Vui lòng thử lại sau hoặc báo Admin."
            "tiền" in low || "vietqr" in low || "chuyển khoản" in low ->
                "Hệ thống đối soát tự động qua SePay trong khoảng 3–5 giây. Kiểm tra đúng mã SL và số tiền; nếu sai nội dung hãy giữ mã tham chiếu để Admin tra soát."
            "mặt" in low || "face" in low || "camera" in low ->
                "Hãy đưa mặt vào giữa khung, tránh ngược sáng và giữ 1 người duy nhất. Nếu thử sai 3 lần, bạn có thể bấm mở bằng tài khoản/PIN dự phòng."
            "mở" in low || "kẹt" in low ->
                "Tôi không thể tự mở khóa thay bạn. Hãy bấm nút Mở tủ trong chi tiết đơn; nếu báo lỗi kẹt chốt FAULT, vui lòng liên hệ Admin."
            else -> "Bạn có thể chọn ngăn trống, thanh toán VietQR đúng mã SL, mở bằng ứng dụng hoặc khuôn mặt và đóng khít cửa sau khi thao tác."
        }
    }
}

package vn.edu.smartlocker.model

import androidx.compose.runtime.Immutable

enum class UserRole(val key: String, val label: String) {
    CUSTOMER("customer", "Khách hàng"),
    SHIPPER("shipper", "Shipper"),
    ADMIN("admin", "Quản trị viên");

    companion object {
        fun from(value: String?): UserRole = entries.firstOrNull { it.key == value } ?: CUSTOMER
    }
}

enum class CompartmentStatus(val key: String, val label: String) {
    AVAILABLE("AVAILABLE", "Trống"),
    RESERVED("RESERVED", "Đang giữ"),
    OCCUPIED("OCCUPIED", "Có đồ"),
    OVERDUE("OVERDUE", "Quá hạn"),
    FAULT("FAULT", "Lỗi chốt");

    companion object {
        fun from(value: String?): CompartmentStatus = entries.firstOrNull { it.key == value } ?: AVAILABLE
    }
}

@Immutable
data class UserProfile(
    val uid: String = "",
    val email: String = "",
    val fullName: String = "",
    val phone: String = "",
    val role: UserRole = UserRole.CUSTOMER,
    val fcmToken: String = ""
)

@Immutable
data class Locker(
    val lockerId: String = "LOCKER_01",
    val name: String = "Tủ mẫu 4 ngăn",
    val location: String = "Sảnh thử nghiệm",
    val networkState: String = "ONLINE",
    val rssiDbm: Int = -75,
    val freeHeap: Long = 0,
    val lastSeenAt: Long = 0
) {
    fun isOnline(nowMs: Long = System.currentTimeMillis()): Boolean =
        networkState == "ONLINE" && (lastSeenAt == 0L || (nowMs - lastSeenAt) <= 90_000L)
}

@Immutable
data class Compartment(
    val compartmentId: String = "",
    val lockerId: String = "LOCKER_01",
    val index: Int = 1,
    val status: CompartmentStatus = CompartmentStatus.AVAILABLE,
    val doorState: String = "CLOSED",
    val activeOrderId: String? = null
)

@Immutable
data class Order(
    val orderId: String = "",
    val type: String = "SELF_STORAGE",
    val userId: String = "",
    val shipperId: String? = null,
    val lockerId: String = "LOCKER_01",
    val compartmentId: String = "",
    val compartmentIndex: Int = 1,
    val paymentCode: String = "",
    val trackingCode: String = "",
    val expectedAmount: Long = 0,
    val durationHours: Int = 2,
    val status: String = "PENDING_PAYMENT",
    val holdExpiresAt: Long = 0,
    val createdAt: Long = 0
)

@Immutable
data class PaymentException(
    val excId: String = "",
    val txId: String = "",
    val reason: String = "",
    val rawContent: String = "",
    val amount: Long = 0,
    val referenceCode: String = "",
    val status: String = "OPEN",
    val createdAt: Long = 0
)

@Immutable
data class AccessLog(
    val logId: String = "",
    val orderId: String? = null,
    val compartmentId: String = "",
    val actorUid: String = "",
    val actorRole: String = "",
    val method: String = "",
    val event: String = "",
    val reason: String = "",
    val createdAt: Long = 0
)

@Immutable
data class FaceTemplate(
    val templateId: String = "",
    val uid: String = "",
    val embedding: List<Float> = emptyList(),
    val modelVersion: String = "sface_2021dec",
    val consentAt: Long = 0,
    val isActive: Boolean = true
)

package vn.edu.smartlocker.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import vn.edu.smartlocker.model.*
import java.util.UUID

class LockerRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    val currentUid: String? get() = auth.currentUser?.uid

    suspend fun signIn(email: String, password: String): Result<UserProfile> = runCatching {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        val uid = auth.currentUser?.uid ?: error("Không lấy được UID")
        fetchOrCreateProfile(uid, email.trim())
    }

    suspend fun register(email: String, password: String, fullName: String, phone: String): Result<UserProfile> =
        runCatching {
            auth.createUserWithEmailAndPassword(email.trim(), password).await()
            val uid = auth.currentUser?.uid ?: error("Không lấy được UID")
            val profile = UserProfile(
                uid = uid,
                email = email.trim(),
                fullName = fullName.trim(),
                phone = phone.trim(),
                role = UserRole.CUSTOMER
            )
            db.collection("users").document(uid).set(
                mapOf(
                    "uid" to uid,
                    "email" to profile.email,
                    "fullName" to profile.fullName,
                    "phone" to profile.phone,
                    "role" to UserRole.CUSTOMER.key,
                    "createdAt" to System.currentTimeMillis()
                )
            ).await()
            profile
        }

    fun signOut() = auth.signOut()

    suspend fun fetchOrCreateProfile(uid: String, fallbackEmail: String = ""): UserProfile {
        val snap = db.collection("users").document(uid).get().await()
        return if (snap.exists()) {
            UserProfile(
                uid = uid,
                email = snap.getString("email") ?: fallbackEmail,
                fullName = snap.getString("fullName") ?: "",
                phone = snap.getString("phone") ?: "",
                role = UserRole.from(snap.getString("role")),
                fcmToken = snap.getString("fcmToken") ?: ""
            )
        } else {
            val profile = UserProfile(uid = uid, email = fallbackEmail, role = UserRole.CUSTOMER)
            db.collection("users").document(uid).set(
                mapOf(
                    "uid" to uid,
                    "email" to fallbackEmail,
                    "fullName" to "",
                    "phone" to "",
                    "role" to UserRole.CUSTOMER.key,
                    "createdAt" to System.currentTimeMillis()
                )
            ).await()
            profile
        }
    }

    fun observeLocker(lockerId: String = "LOCKER_01"): Flow<Locker> = callbackFlow {
        val reg = db.collection("lockers").document(lockerId).addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                trySend(
                    Locker(
                        lockerId = snap.getString("lockerId") ?: lockerId,
                        name = snap.getString("name") ?: "Tủ mẫu 4 ngăn",
                        location = snap.getString("location") ?: "Sảnh thử nghiệm",
                        networkState = snap.getString("networkState") ?: "ONLINE",
                        rssiDbm = (snap.getLong("rssiDbm") ?: -75L).toInt(),
                        freeHeap = snap.getLong("freeHeap") ?: 0L,
                        lastSeenAt = snap.getLong("lastSeenAt") ?: 0L
                    )
                )
            }
        }
        awaitClose { reg.remove() }
    }

    fun observeCompartments(lockerId: String = "LOCKER_01"): Flow<List<Compartment>> = callbackFlow {
        val reg = db.collection("compartments")
            .whereEqualTo("lockerId", lockerId)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    Compartment(
                        compartmentId = doc.getString("compartmentId") ?: doc.id,
                        lockerId = doc.getString("lockerId") ?: lockerId,
                        index = (doc.getLong("index") ?: 1L).toInt(),
                        status = CompartmentStatus.from(doc.getString("status")),
                        doorState = doc.getString("doorState") ?: "CLOSED",
                        activeOrderId = doc.getString("activeOrderId")
                    )
                }?.sortedBy { it.index }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeOrdersForUser(uid: String, role: UserRole): Flow<List<Order>> = callbackFlow {
        val base = db.collection("orders")
        val query = when (role) {
            UserRole.ADMIN -> base.orderBy("createdAt", Query.Direction.DESCENDING).limit(30)
            UserRole.SHIPPER -> base.whereEqualTo("shipperId", uid).orderBy("createdAt", Query.Direction.DESCENDING).limit(20)
            UserRole.CUSTOMER -> base.whereEqualTo("userId", uid).orderBy("createdAt", Query.Direction.DESCENDING).limit(20)
        }
        val reg = query.addSnapshotListener { snap, _ ->
            val list = snap?.documents?.map { doc ->
                Order(
                    orderId = doc.getString("orderId") ?: doc.id,
                    type = doc.getString("type") ?: "SELF_STORAGE",
                    userId = doc.getString("userId") ?: "",
                    shipperId = doc.getString("shipperId"),
                    lockerId = doc.getString("lockerId") ?: "LOCKER_01",
                    compartmentId = doc.getString("compartmentId") ?: "",
                    compartmentIndex = (doc.getLong("compartmentIndex") ?: 1L).toInt(),
                    paymentCode = doc.getString("paymentCode") ?: "",
                    trackingCode = doc.getString("trackingCode") ?: "",
                    expectedAmount = doc.getLong("expectedAmount") ?: 0L,
                    durationHours = (doc.getLong("durationHours") ?: 2L).toInt(),
                    status = doc.getString("status") ?: "PENDING_PAYMENT",
                    holdExpiresAt = doc.getLong("holdExpiresAt") ?: 0L,
                    createdAt = doc.getLong("createdAt") ?: 0L
                )
            }.orEmpty()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observePaymentExceptions(): Flow<List<PaymentException>> = callbackFlow {
        val reg = db.collection("payment_exceptions")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(20)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    PaymentException(
                        excId = doc.getString("excId") ?: doc.id,
                        txId = doc.getString("txId") ?: "",
                        reason = doc.getString("reason") ?: "",
                        rawContent = doc.getString("rawContent") ?: "",
                        amount = doc.getLong("amount") ?: 0L,
                        referenceCode = doc.getString("referenceCode") ?: "",
                        status = doc.getString("status") ?: "OPEN",
                        createdAt = doc.getLong("createdAt") ?: 0L
                    )
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAccessLogs(): Flow<List<AccessLog>> = callbackFlow {
        val reg = db.collection("access_logs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(20)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { doc ->
                    AccessLog(
                        logId = doc.getString("logId") ?: doc.id,
                        orderId = doc.getString("orderId"),
                        compartmentId = doc.getString("compartmentId") ?: "",
                        actorUid = doc.getString("actorUid") ?: "",
                        actorRole = doc.getString("actorRole") ?: "",
                        method = doc.getString("method") ?: "",
                        event = doc.getString("event") ?: "",
                        reason = doc.getString("reason") ?: "",
                        createdAt = doc.getLong("createdAt") ?: 0L
                    )
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /** Đặt ngăn gửi đồ tạm thời bằng Firestore Transaction chống đặt trùng */
    suspend fun reserveCompartment(
        userId: String,
        lockerId: String,
        compartmentIndex: Int,
        durationHours: Int
    ): Result<String> = runCatching {
        val compId = "${lockerId}_C$compartmentIndex"
        val compRef = db.collection("compartments").document(compId)
        val orderId = "ORD" + UUID.randomUUID().toString().replace("-", "").take(8).uppercase()
        val paymentCode = "SL" + UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
        val expectedAmount = durationHours * 5_000L
        val now = System.currentTimeMillis()
        val orderRef = db.collection("orders").document(orderId)

        db.runTransaction { tx ->
            val snap = tx.get(compRef)
            val currentStatus = snap.getString("status") ?: "AVAILABLE"
            if (currentStatus != "AVAILABLE") {
                throw IllegalStateException("Ngăn $compartmentIndex vừa có người đặt. Vui lòng chọn ngăn khác.")
            }
            tx.update(
                compRef, mapOf(
                    "status" to "RESERVED",
                    "activeOrderId" to orderId,
                    "updatedAt" to now
                )
            )
            tx.set(
                orderRef, mapOf(
                    "orderId" to orderId,
                    "type" to "SELF_STORAGE",
                    "userId" to userId,
                    "shipperId" to null,
                    "lockerId" to lockerId,
                    "compartmentId" to compId,
                    "compartmentIndex" to compartmentIndex,
                    "paymentCode" to paymentCode,
                    "expectedAmount" to expectedAmount,
                    "durationHours" to durationHours,
                    "status" to "PENDING_PAYMENT",
                    "holdExpiresAt" to (now + 300_000L),
                    "createdAt" to now
                )
            )
        }.await()
        orderId
    }

    suspend fun cancelPendingOrder(order: Order): Result<Unit> = runCatching {
        val compRef = db.collection("compartments").document(order.compartmentId)
        val orderRef = db.collection("orders").document(order.orderId)
        db.runTransaction { tx ->
            val ordSnap = tx.get(orderRef)
            if (ordSnap.getString("status") != "PENDING_PAYMENT") {
                throw IllegalStateException("Chỉ hủy được đơn chưa thanh toán.")
            }
            tx.update(orderRef, "status", "CANCELLED")
            tx.update(compRef, mapOf("status" to "AVAILABLE", "activeOrderId" to null))
        }.await()
    }

    /** Shipper tạo đơn giao hàng và gửi lệnh mở ngăn */
    suspend fun shipperCreateDelivery(
        shipperId: String,
        lockerId: String,
        compartmentIndex: Int,
        trackingCode: String,
        receiverPhone: String
    ): Result<String> = runCatching {
        val compId = "${lockerId}_C$compartmentIndex"
        val compRef = db.collection("compartments").document(compId)
        val orderId = "DLV" + UUID.randomUUID().toString().replace("-", "").take(8).uppercase()
        val now = System.currentTimeMillis()
        val orderRef = db.collection("orders").document(orderId)

        db.runTransaction { tx ->
            val snap = tx.get(compRef)
            if ((snap.getString("status") ?: "AVAILABLE") != "AVAILABLE") {
                throw IllegalStateException("Ngăn $compartmentIndex hiện không trống.")
            }
            tx.update(compRef, mapOf("status" to "RESERVED", "activeOrderId" to orderId, "updatedAt" to now))
            tx.set(
                orderRef, mapOf(
                    "orderId" to orderId,
                    "type" to "DELIVERY",
                    "userId" to receiverPhone.trim(),
                    "shipperId" to shipperId,
                    "lockerId" to lockerId,
                    "compartmentId" to compId,
                    "compartmentIndex" to compartmentIndex,
                    "trackingCode" to trackingCode.trim(),
                    "paymentCode" to "",
                    "expectedAmount" to 0L,
                    "status" to "DEPOSIT_WAIT",
                    "createdAt" to now
                )
            )
        }.await()

        sendUnlockCommand(
            lockerId = lockerId,
            compartmentIndex = compartmentIndex,
            actorUid = shipperId,
            actorRole = UserRole.SHIPPER.key,
            orderId = orderId,
            method = "APP",
            force = false,
            reason = "Shipper bỏ hàng"
        ).getOrThrow()
        orderId
    }

    suspend fun sendUnlockCommand(
        lockerId: String,
        compartmentIndex: Int,
        actorUid: String,
        actorRole: String,
        orderId: String?,
        method: String,
        force: Boolean,
        reason: String
    ): Result<String> = runCatching {
        if (force && reason.trim().length < 10) {
            throw IllegalArgumentException("Mở cưỡng bức bắt buộc nhập lý do tối thiểu 10 ký tự.")
        }
        val cmdId = "CMD_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val now = System.currentTimeMillis()
        val compId = "${lockerId}_C$compartmentIndex"

        db.collection("commands").document(cmdId).set(
            mapOf(
                "commandId" to cmdId,
                "lockerId" to lockerId,
                "compartmentId" to compId,
                "compartmentIndex" to compartmentIndex,
                "action" to if (force) "FORCE_UNLOCK" else "UNLOCK",
                "pulseMs" to if (force) 600 else 500,
                "expiresAt" to (now + 45_000L),
                "result" to "PENDING",
                "actorUid" to actorUid,
                "reason" to reason.trim(),
                "createdAt" to now
            )
        ).await()

        db.collection("access_logs").add(
            mapOf(
                "orderId" to orderId,
                "compartmentId" to compId,
                "actorUid" to actorUid,
                "actorRole" to actorRole,
                "method" to method,
                "event" to if (force) "FORCE_UNLOCK_REQUEST" else "UNLOCK_REQUEST",
                "reason" to reason.trim(),
                "createdAt" to now
            )
        ).await()

        cmdId
    }

    suspend fun resetFaultCompartment(compId: String, targetStatus: CompartmentStatus, adminUid: String): Result<Unit> =
        runCatching {
            val now = System.currentTimeMillis()
            db.collection("compartments").document(compId).update(
                mapOf("status" to targetStatus.key, "updatedAt" to now)
            ).await()
            db.collection("access_logs").add(
                mapOf(
                    "compartmentId" to compId,
                    "actorUid" to adminUid,
                    "actorRole" to UserRole.ADMIN.key,
                    "method" to "ADMIN",
                    "event" to "RESET_FAULT",
                    "reason" to "Chuyển trạng thái về ${targetStatus.key}",
                    "createdAt" to now
                )
            ).await()
        }

    suspend fun resolvePaymentException(excId: String, adminUid: String, note: String): Result<Unit> = runCatching {
        db.collection("payment_exceptions").document(excId).update(
            mapOf(
                "status" to "RESOLVED",
                "resolvedBy" to adminUid,
                "resolutionNote" to note.trim(),
                "resolvedAt" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun saveFaceTemplate(uid: String, normalizedEmbedding: FloatArray): Result<Unit> = runCatching {
        require(normalizedEmbedding.size == 128) { "Embedding phải đúng 128 chiều" }
        val now = System.currentTimeMillis()
        db.collection("face_templates").document("ft_$uid").set(
            mapOf(
                "templateId" to "ft_$uid",
                "uid" to uid,
                "embedding" to normalizedEmbedding.toList(),
                "modelVersion" to "sface_2021dec",
                "consentAt" to now,
                "isActive" to true
            )
        ).await()
    }

    suspend fun deleteFaceTemplate(uid: String): Result<Unit> = runCatching {
        db.collection("face_templates").document("ft_$uid").delete().await()
    }

    suspend fun getFaceTemplate(uid: String): FaceTemplate? {
        val snap = db.collection("face_templates").document("ft_$uid").get().await()
        if (!snap.exists()) return null
        @Suppress("UNCHECKED_CAST")
        val rawList = (snap.get("embedding") as? List<Number>)?.map { it.toFloat() } ?: emptyList()
        return FaceTemplate(
            templateId = snap.getString("templateId") ?: snap.id,
            uid = snap.getString("uid") ?: uid,
            embedding = rawList,
            modelVersion = snap.getString("modelVersion") ?: "sface_2021dec",
            consentAt = snap.getLong("consentAt") ?: 0L,
            isActive = snap.getBoolean("isActive") ?: false
        )
    }
}

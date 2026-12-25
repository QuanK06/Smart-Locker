package vn.edu.smartlocker.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import vn.edu.smartlocker.model.*
import vn.edu.smartlocker.repository.AssistantRepository
import vn.edu.smartlocker.repository.LockerRepository

data class SmartLockerUiState(
    val user: UserProfile? = null,
    val locker: Locker = Locker(),
    val compartments: List<Compartment> = emptyList(),
    val orders: List<Order> = emptyList(),
    val paymentExceptions: List<PaymentException> = emptyList(),
    val accessLogs: List<AccessLog> = emptyList(),
    val isSubmitting: Boolean = false,
    val selectedOrder: Order? = null,
    val assistantReply: String = "",
    val assistantLoading: Boolean = false,
    val faceAttemptsLeft: Int = 3
)

class SmartLockerViewModel(
    private val repo: LockerRepository = LockerRepository(),
    private val assistantRepo: AssistantRepository = AssistantRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(SmartLockerUiState())
    val uiState: StateFlow<SmartLockerUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun signIn(email: String, password: String) = viewModelScope.launch {
        _uiState.update { it.copy(isSubmitting = true) }
        repo.signIn(email, password)
            .onSuccess { profile ->
                _uiState.update { it.copy(user = profile, isSubmitting = false) }
                startObservers(profile)
            }
            .onFailure { e ->
                _uiState.update { it.copy(isSubmitting = false) }
                _messages.emit(e.message ?: "Đăng nhập thất bại")
            }
    }

    fun register(email: String, password: String, fullName: String, phone: String) = viewModelScope.launch {
        _uiState.update { it.copy(isSubmitting = true) }
        repo.register(email, password, fullName, phone)
            .onSuccess { profile ->
                _uiState.update { it.copy(user = profile, isSubmitting = false) }
                startObservers(profile)
            }
            .onFailure { e ->
                _uiState.update { it.copy(isSubmitting = false) }
                _messages.emit(e.message ?: "Đăng ký thất bại")
            }
    }

    fun signOut() {
        repo.signOut()
        _uiState.value = SmartLockerUiState()
    }

    private fun startObservers(profile: UserProfile) {
        viewModelScope.launch {
            repo.observeLocker().collect { locker ->
                _uiState.update { it.copy(locker = locker) }
            }
        }
        viewModelScope.launch {
            repo.observeCompartments().collect { list ->
                _uiState.update { it.copy(compartments = list) }
            }
        }
        viewModelScope.launch {
            repo.observeOrdersForUser(profile.uid, profile.role).collect { list ->
                _uiState.update { state ->
                    val updatedSelected = state.selectedOrder?.let { sel -> list.find { it.orderId == sel.orderId } }
                    state.copy(orders = list, selectedOrder = updatedSelected)
                }
            }
        }
        if (profile.role == UserRole.ADMIN) {
            viewModelScope.launch {
                repo.observePaymentExceptions().collect { list ->
                    _uiState.update { it.copy(paymentExceptions = list) }
                }
            }
            viewModelScope.launch {
                repo.observeAccessLogs().collect { list ->
                    _uiState.update { it.copy(accessLogs = list) }
                }
            }
        }
    }

    fun reserveCompartment(index: Int, durationHours: Int = 2) = viewModelScope.launch {
        val state = _uiState.value
        val user = state.user ?: return@launch
        if (!state.locker.isOnline()) {
            _messages.emit("Tủ đang mất kết nối 4G, tạm khóa đặt ngăn mới.")
            return@launch
        }
        if (state.isSubmitting) return@launch
        _uiState.update { it.copy(isSubmitting = true) }
        repo.reserveCompartment(user.uid, state.locker.lockerId, index, durationHours)
            .onSuccess { _messages.emit("Đã giữ ngăn $index trong 5 phút. Vui lòng quét VietQR.") }
            .onFailure { e -> _messages.emit(e.message ?: "Không thể giữ ngăn.") }
        _uiState.update { it.copy(isSubmitting = false) }
    }

    fun cancelOrder(order: Order) = viewModelScope.launch {
        repo.cancelPendingOrder(order)
            .onSuccess { _messages.emit("Đã hủy giữ chỗ ngăn ${order.compartmentIndex}.") }
            .onFailure { e -> _messages.emit(e.message ?: "Không thể hủy đơn.") }
    }

    fun shipperDeposit(index: Int, trackingCode: String, receiverPhone: String) = viewModelScope.launch {
        val state = _uiState.value
        val user = state.user ?: return@launch
        if (trackingCode.isBlank() || receiverPhone.isBlank()) {
            _messages.emit("Vui lòng nhập mã vận đơn và số điện thoại người nhận.")
            return@launch
        }
        _uiState.update { it.copy(isSubmitting = true) }
        repo.shipperCreateDelivery(user.uid, state.locker.lockerId, index, trackingCode, receiverPhone)
            .onSuccess { _messages.emit("Đã gửi lệnh mở ngăn $index. Bỏ hàng và đóng khít cửa.") }
            .onFailure { e -> _messages.emit(e.message ?: "Lỗi tạo đơn giao hàng.") }
        _uiState.update { it.copy(isSubmitting = false) }
    }

    fun unlockOrder(order: Order, method: String = "APP") = viewModelScope.launch {
        val user = _uiState.value.user ?: return@launch
        if (_uiState.value.isSubmitting) return@launch
        _uiState.update { it.copy(isSubmitting = true) }
        repo.sendUnlockCommand(
            lockerId = order.lockerId,
            compartmentIndex = order.compartmentIndex,
            actorUid = user.uid,
            actorRole = user.role.key,
            orderId = order.orderId,
            method = method,
            force = false,
            reason = "Mở ngăn theo đơn ${order.orderId}"
        ).onSuccess {
            _messages.emit("Đã gửi lệnh mở ngăn ${order.compartmentIndex} qua 4G.")
        }.onFailure { e ->
            _messages.emit(e.message ?: "Không thể gửi lệnh mở tủ.")
        }
        _uiState.update { it.copy(isSubmitting = false) }
    }

    fun adminForceUnlock(compartmentIndex: Int, reason: String) = viewModelScope.launch {
        val state = _uiState.value
        val user = state.user ?: return@launch
        repo.sendUnlockCommand(
            lockerId = state.locker.lockerId,
            compartmentIndex = compartmentIndex,
            actorUid = user.uid,
            actorRole = UserRole.ADMIN.key,
            orderId = null,
            method = "FORCE",
            force = true,
            reason = reason
        ).onSuccess {
            _messages.emit("Đã gửi lệnh mở cưỡng bức ngăn $compartmentIndex.")
        }.onFailure { e ->
            _messages.emit(e.message ?: "Lỗi mở cưỡng bức.")
        }
    }

    fun resetFault(compId: String) = viewModelScope.launch {
        val user = _uiState.value.user ?: return@launch
        repo.resetFaultCompartment(compId, CompartmentStatus.AVAILABLE, user.uid)
            .onSuccess { _messages.emit("Đã đặt lại trạng thái ngăn về Trống.") }
            .onFailure { e -> _messages.emit(e.message ?: "Lỗi đặt lại ngăn.") }
    }

    fun resolveException(excId: String, note: String) = viewModelScope.launch {
        val user = _uiState.value.user ?: return@launch
        repo.resolvePaymentException(excId, user.uid, note)
            .onSuccess { _messages.emit("Đã đánh dấu xử lý ngoại lệ thanh toán.") }
            .onFailure { e -> _messages.emit(e.message ?: "Lỗi cập nhật ngoại lệ.") }
    }

    fun deleteFaceData() = viewModelScope.launch {
        val uid = _uiState.value.user?.uid ?: return@launch
        repo.deleteFaceTemplate(uid)
            .onSuccess { _messages.emit("Đã xóa dữ liệu khuôn mặt.") }
            .onFailure { e -> _messages.emit(e.message ?: "Lỗi xóa dữ liệu.") }
    }

    fun askAssistant(question: String, screen: String) = viewModelScope.launch {
        val state = _uiState.value
        val role = state.user?.role?.key ?: "guest"
        _uiState.update { it.copy(assistantLoading = true) }
        val reply = assistantRepo.ask(question, role, screen, state.locker.isOnline())
        _uiState.update { it.copy(assistantReply = reply, assistantLoading = false) }
    }
}

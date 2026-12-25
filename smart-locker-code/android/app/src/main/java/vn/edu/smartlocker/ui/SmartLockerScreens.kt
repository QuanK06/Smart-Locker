package vn.edu.smartlocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import vn.edu.smartlocker.model.*
import vn.edu.smartlocker.util.VietQrBuilder
import vn.edu.smartlocker.viewmodel.SmartLockerUiState
import vn.edu.smartlocker.viewmodel.SmartLockerViewModel

@Composable
fun SmartLockerAppRoot(vm: SmartLockerViewModel) {
    val state by vm.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAssistant by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.messages.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (state.user != null) {
                ExtendedFloatingActionButton(
                    onClick = { showAssistant = true },
                    icon = { Icon(Icons.Default.SupportAgent, contentDescription = null) },
                    text = { Text("Trợ lý AI") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            val user = state.user
            when {
                user == null -> AuthScreen(state.isSubmitting, vm::signIn, vm::register)
                user.role == UserRole.CUSTOMER -> CustomerHomeScreen(state, vm)
                user.role == UserRole.SHIPPER -> ShipperHomeScreen(state, vm)
                user.role == UserRole.ADMIN -> AdminDashboardScreen(state, vm)
            }
        }

        if (showAssistant && state.user != null) {
            AssistantDialog(
                reply = state.assistantReply,
                loading = state.assistantLoading,
                onAsk = { q -> vm.askAssistant(q, state.user!!.role.key) },
                onDismiss = { showAssistant = false }
            )
        }
    }
}

@Composable
private fun AuthScreen(
    isSubmitting: Boolean,
    onSignIn: (String, String) -> Unit,
    onRegister: (String, String, String, String) -> Unit
) {
    var isRegister by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Smart Locker 4 ngăn", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))

        if (isRegister) {
            OutlinedTextField(fullName, { fullName = it }, label = { Text("Họ và tên") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(phone, { phone = it }, label = { Text("Số điện thoại") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }
        OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            password, { password = it },
            label = { Text("Mật khẩu") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                if (isRegister) onRegister(email, password, fullName, phone)
                else onSignIn(email, password)
            },
            enabled = !isSubmitting && email.isNotBlank() && password.length >= 6,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(if (isRegister) "Đăng ký khách hàng" else "Đăng nhập")
        }
        TextButton(onClick = { isRegister = !isRegister }) {
            Text(if (isRegister) "Đã có tài khoản? Đăng nhập" else "Chưa có tài khoản? Đăng ký")
        }
    }
}

@Composable
private fun TopBarHeader(title: String, online: Boolean, onSignOut: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                text = if (online) "Trạng thái tủ: TRỰC TUYẾN (4G)" else "Trạng thái tủ: MẤT KẾT NỐI 4G",
                color = if (online) Color(0xFF15803D) else Color(0xFFB91C1C),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        IconButton(onClick = onSignOut) {
            Icon(Icons.Default.Logout, contentDescription = "Đăng xuất")
        }
    }
}

@Composable
private fun CompartmentGrid(
    compartments: List<Compartment>,
    selectableForAvailable: Boolean,
    onSelect: (Compartment) -> Unit
) {
    val display = if (compartments.isNotEmpty()) compartments else (1..4).map {
        Compartment(compartmentId = "LOCKER_01_C$it", index = it, status = CompartmentStatus.AVAILABLE)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in display.chunked(2)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (comp in row) {
                    val bg = when (comp.status) {
                        CompartmentStatus.AVAILABLE -> Color(0xFFDCFCE7)
                        CompartmentStatus.RESERVED -> Color(0xFFFEF3C7)
                        CompartmentStatus.OCCUPIED -> Color(0xFFDBEAFE)
                        CompartmentStatus.OVERDUE -> Color(0xFFFFEDD5)
                        CompartmentStatus.FAULT -> Color(0xFFFEE2E2)
                    }
                    val enabled = !selectableForAvailable || comp.status == CompartmentStatus.AVAILABLE
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(86.dp)
                            .background(bg, RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF94A3B8), RoundedCornerShape(12.dp))
                            .clickable(enabled = enabled) { onSelect(comp) }
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxSize()) {
                            Text("Ngăn ${comp.index}", fontWeight = FontWeight.Bold)
                            Text("${comp.status.label} • Cửa: ${if (comp.doorState == "OPEN") "Mở" else "Đóng"}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerHomeScreen(state: SmartLockerUiState, vm: SmartLockerViewModel) {
    val clipboard = LocalClipboardManager.current
    var selectedHours by remember { mutableIntStateOf(2) }
    val online = state.locker.isOnline()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { TopBarHeader("Khách hàng", online, vm::signOut) }
        item {
            Text("Chọn thời lượng gửi đồ tạm thời (5.000đ / giờ):", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 4, 8).forEach { h ->
                    FilterChip(selected = selectedHours == h, onClick = { selectedHours = h }, label = { Text("${h}h") })
                }
            }
        }
        item {
            Text("Chạm vào ngăn Trống để giữ chỗ (5 phút):", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            CompartmentGrid(state.compartments, selectableForAvailable = online) { comp ->
                vm.reserveCompartment(comp.index, selectedHours)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::deleteFaceData) { Text("Xóa dữ liệu khuôn mặt") }
            }
        }
        item { Text("Đơn hàng của bạn", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(state.orders, key = { it.orderId }) { order ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${order.orderId} — Ngăn ${order.compartmentIndex} (${order.status})", fontWeight = FontWeight.Bold)
                    if (order.status == "PENDING_PAYMENT") {
                        Text("Số tiền: ${order.expectedAmount} VNĐ | Nội dung CK: ${order.paymentCode}")
                        val qrUrl = VietQrBuilder.buildQuickLinkUrl(order.expectedAmount, order.paymentCode)
                        Text("VietQR: $qrUrl", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(order.paymentCode)) }) {
                                Text("Sao chép mã")
                            }
                            TextButton(onClick = { vm.cancelOrder(order) }) { Text("Hủy giữ chỗ") }
                        }
                    } else if (order.status in listOf("PAID", "STORED")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.unlockOrder(order, "APP") }, enabled = !state.isSubmitting) {
                                Text("Mở tủ (App)")
                            }
                            OutlinedButton(onClick = { vm.unlockOrder(order, "FACE") }, enabled = !state.isSubmitting) {
                                Text("Mở (Khuôn mặt)")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShipperHomeScreen(state: SmartLockerUiState, vm: SmartLockerViewModel) {
    var trackingCode by remember { mutableStateOf("") }
    var receiverPhone by remember { mutableStateOf("") }
    var selectedComp by remember { mutableIntStateOf(1) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { TopBarHeader("Shipper giao hàng", state.locker.isOnline(), vm::signOut) }
        item {
            CompartmentGrid(state.compartments, selectableForAvailable = true) { selectedComp = it.index }
        }
        item {
            OutlinedTextField(trackingCode, { trackingCode = it }, label = { Text("Mã vận đơn") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(receiverPhone, { receiverPhone = it }, label = { Text("SĐT người nhận") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { vm.shipperDeposit(selectedComp, trackingCode, receiverPhone) },
                enabled = !state.isSubmitting && state.locker.isOnline(),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Mở ngăn $selectedComp để bỏ hàng")
            }
        }
        item { Text("Đơn đã giao vào tủ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(state.orders, key = { it.orderId }) { order ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("${order.trackingCode.ifBlank { order.orderId }} — Ngăn ${order.compartmentIndex}", fontWeight = FontWeight.Bold)
                    Text("Trạng thái: ${order.status} | Người nhận: ${order.userId}")
                }
            }
        }
    }
}

@Composable
private fun AdminDashboardScreen(state: SmartLockerUiState, vm: SmartLockerViewModel) {
    var reason by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { TopBarHeader("Quản trị viên (Admin)", state.locker.isOnline(), vm::signOut) }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Chẩn đoán phần cứng 4G", fontWeight = FontWeight.Bold)
                    Text("RSSI: ${state.locker.rssiDbm} dBm | FreeHeap: ${state.locker.freeHeap} bytes")
                }
            }
        }
        item {
            OutlinedTextField(
                reason, { reason = it },
                label = { Text("Lý do mở cưỡng bức (tối thiểu 10 ký tự)") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            CompartmentGrid(state.compartments, selectableForAvailable = false) { comp ->
                if (comp.status == CompartmentStatus.FAULT) vm.resetFault(comp.compartmentId)
                else vm.adminForceUnlock(comp.index, reason)
            }
            Text("Chạm ngăn bình thường để mở cưỡng bức; chạm ngăn Lỗi chốt để reset về Trống.",
                style = MaterialTheme.typography.bodySmall)
        }
        item { Text("Ngoại lệ thanh toán (${state.paymentExceptions.size})", fontWeight = FontWeight.Bold) }
        items(state.paymentExceptions, key = { it.excId }) { exc ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("${exc.reason} — ${exc.amount} VNĐ (${exc.status})", fontWeight = FontWeight.Bold)
                    Text("Nội dung: ${exc.rawContent} | Ref: ${exc.referenceCode}", style = MaterialTheme.typography.bodySmall)
                    if (exc.status == "OPEN") {
                        TextButton(onClick = { vm.resolveException(exc.excId, "Đã tra soát sao kê và xử lý thủ công") }) {
                            Text("Đánh dấu đã xử lý")
                        }
                    }
                }
            }
        }
        item { Text("Nhật ký truy cập gần đây (${state.accessLogs.size})", fontWeight = FontWeight.Bold) }
        items(state.accessLogs, key = { it.logId.ifBlank { it.createdAt.toString() } }) { log ->
            Text("• ${log.compartmentId} | ${log.actorRole} | ${log.method} | ${log.event} — ${log.reason}",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AssistantDialog(
    reply: String,
    loading: Boolean,
    onAsk: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var question by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trợ lý hướng dẫn Gemini") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(question, { question = it }, label = { Text("Nhập câu hỏi của bạn") })
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (reply.isNotBlank()) Text(reply, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            Button(onClick = { if (question.isNotBlank()) onAsk(question) }) { Text("Gửi") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

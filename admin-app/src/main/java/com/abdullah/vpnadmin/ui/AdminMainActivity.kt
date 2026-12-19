package com.abdullah.vpnadmin.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.abdullah.vpnadmin.data.AdminClientItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AdminMainActivity : ComponentActivity() {
    private val viewModel: AdminMainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AdminRootScreen(viewModel)
                }
            }
        }
    }
}

@Composable
fun AdminRootScreen(viewModel: AdminMainViewModel) {
    val adminUid by viewModel.adminUid.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        if (toastMessage.isNotEmpty()) {
            snackbarHostState.showSnackbar(toastMessage)
            viewModel.clearMessage()
        }
    }

    if (adminUid == null) {
        AdminLoginScreen(viewModel, snackbarHostState)
    } else {
        AdminDashboardScreen(viewModel, snackbarHostState)
    }
}

@Composable
fun AdminLoginScreen(
    viewModel: AdminMainViewModel,
    snackbarHostState: SnackbarHostState
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val isLoggingIn by viewModel.isLoggingIn.collectAsState()

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "دخول لوحة تحكم الأدمن",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("البريد الإلكتروني") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoggingIn
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("كلمة المرور") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoggingIn
                    )

                    Button(
                        onClick = { viewModel.signIn(email, password) },
                        enabled = !isLoggingIn,
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        if (isLoggingIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("تسجيل الدخول")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    viewModel: AdminMainViewModel,
    snackbarHostState: SnackbarHostState
) {
    val clients by viewModel.filteredClients.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val pendingCount by viewModel.pendingCount.collectAsState()

    var targetClientForDialog by remember { mutableStateOf<AdminClientItem?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("لوحة تحكم الأدمن (VPN)") },
                actions = {
                    if (pendingCount > 0) {
                        Badge(containerColor = MaterialTheme.colorScheme.error) {
                            Text("$pendingCount")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    TextButton(onClick = { viewModel.signOut() }) {
                        Text("خروج")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val filters = listOf(
                    "all" to "الكل",
                    "pending" to "معلّق ($pendingCount)",
                    "approved" to "مفعّل",
                    "revoked" to "موقوف"
                )
                filters.forEach { (key, label) ->
                    FilterChip(
                        selected = selectedFilter == key,
                        onClick = { viewModel.selectedFilter.value = key },
                        label = { Text(label) }
                    )
                }
            }

            if (clients.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("لا توجد طلبات أو أجهزة في هذا القسم حالياً.")
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(clients, key = { it.deviceId }) { client ->
                        ClientAdminCard(
                            client = client,
                            onApproveOrUpdate = { targetClientForDialog = client },
                            onRevoke = { viewModel.revokeClient(client.deviceId) },
                            onDelete = { viewModel.deleteClient(client.deviceId) }
                        )
                    }
                }
            }
        }
    }

    targetClientForDialog?.let { client ->
        ApproveVlessDialog(
            client = client,
            onDismiss = { targetClientForDialog = null },
            onConfirm = { vlessUri, days, note ->
                viewModel.approveClient(client.deviceId, vlessUri, days, note)
                targetClientForDialog = null
            }
        )
    }
}

@Composable
fun ClientAdminCard(
    client: AdminClientItem,
    onApproveOrUpdate: () -> Unit,
    onRevoke: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (client.status) {
        "approved" -> Color(0xFF1B8E3E)
        "pending" -> Color(0xFFD97706)
        else -> MaterialTheme.colorScheme.error
    }

    val statusText = when (client.status) {
        "approved" -> "مفعّل"
        "pending" -> "بانتظار الموافقة"
        "expired" -> "منتهي الصلاحية"
        else -> "موقوف"
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = client.userName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = statusText,
                    color = statusColor,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text("الجهاز: ${client.deviceModel} (Android ${client.androidVersion})", style = MaterialTheme.typography.bodySmall)
            Text("المعرّف: ${client.deviceId}", style = MaterialTheme.typography.bodySmall)

            if (client.expiresAt > 0L) {
                val formatted = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(client.expiresAt))
                Text("ينتهي في: $formatted", style = MaterialTheme.typography.bodySmall)
            }
            if (client.note.isNotEmpty()) {
                Text("ملاحظة: ${client.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onApproveOrUpdate,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (client.status == "approved") Icons.Default.Send else Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (client.status == "approved") "تحديث الرابط" else "موافقة وإرسال")
                }

                if (client.status == "approved") {
                    OutlinedButton(
                        onClick = onRevoke,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("إيقاف")
                    }
                } else {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
fun ApproveVlessDialog(
    client: AdminClientItem,
    onDismiss: () -> Unit,
    onConfirm: (vlessUri: String, validDays: Int, note: String) -> Unit
) {
    var vlessUri by remember { mutableStateOf("") }
    var daysText by remember { mutableStateOf("30") }
    var noteText by remember { mutableStateOf(client.note) }
    var errorText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تفعيل وتشفير رابط لـ ${client.userName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("سيُشفّر الرابط بمفتاح خاص بالمعرّف: ${client.deviceId}", style = MaterialTheme.typography.bodySmall)

                OutlinedTextField(
                    value = vlessUri,
                    onValueChange = {
                        vlessUri = it
                        errorText = ""
                    },
                    label = { Text("رابط عقدة VLESS (vless://...)") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = daysText,
                    onValueChange = { daysText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("مدة الصلاحية بالأيام (0 = مفتوح)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("ملاحظة داخلية (مثلاً: Oracle Frankfurt #1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorText.isNotEmpty()) {
                    Text(errorText, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!vlessUri.trim().startsWith("vless://")) {
                        errorText = "يجب إدخال رابط يبدأ بـ vless://"
                    } else {
                        val days = daysText.toIntOrNull() ?: 30
                        onConfirm(vlessUri.trim(), days, noteText)
                    }
                }
            ) {
                Text("تشفير وإرسال")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

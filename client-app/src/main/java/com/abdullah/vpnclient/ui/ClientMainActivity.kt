package com.abdullah.vpnclient.ui

import android.Manifest
import android.app.Activity
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ClientMainActivity : ComponentActivity() {
    private val viewModel: ClientMainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ClientHomeScreen(viewModel)
                }
            }
        }
    }
}

@Composable
fun ClientHomeScreen(viewModel: ClientMainViewModel) {
    val accessState by viewModel.accessState.collectAsState()
    val isConnected by viewModel.isVpnConnected.collectAsState()
    val localIp by viewModel.localSessionIp.collectAsState()
    val identity by viewModel.externalIdentity.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val uiMessage by viewModel.uiMessage.collectAsState()

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var userNameInput by remember { mutableStateOf("") }

    // طلب إذن الـ VPN من النظام
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.startVpn()
        }
    }

    // طلب إذن الإشعارات (أندرويد 13+) قبل بدء الخدمة الأمامية
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            viewModel.startVpn()
        }
    }

    fun requestVpnAndConnect() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                viewModel.startVpn()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Abdullah Clean VPN",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))

        // بطاقة معرّف الجهاز
        AssistChip(
            onClick = { clipboard.setText(AnnotatedString(viewModel.deviceId)) },
            label = { Text("معرّف الجهاز (اضغط للنسخ): ${viewModel.deviceId}") }
        )

        Spacer(modifier = Modifier.height(16.dp))

        when (accessState.status) {
            "loading" -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("جاري الاتصال الآمن بالخادم...")
                    }
                }
            }

            "unregistered" -> {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "تفعيل الاتصال لأول مرة",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "أدخل اسمك وأرسل طلب التفعيل للإدارة، وسيتم فتح الاتصال تلقائياً فور الموافقة.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = userNameInput,
                            onValueChange = { userNameInput = it },
                            label = { Text("الاسم أو اللقب") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { viewModel.submitAccessRequest(userNameInput) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text("إرسال طلب التفعيل")
                        }
                    }
                }
            }

            "pending" -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "طلبك قيد المراجعة لدى الإدارة",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "أرسل معرّف جهازك (${viewModel.deviceId}) للأدمن، وسيعمل التطبيق تلقائياً فور التفعيل.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            "revoked", "expired" -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (accessState.status == "expired") "انتهت صلاحية الاشتراك" else "تم إيقاف هذا الجهاز من الإدارة",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("تواصل مع الأدمن لتجديد التفعيل باستخدام المعرّف: ${viewModel.deviceId}")
                    }
                }
            }

            "approved" -> {
                // زر الاتصال الرئيسي
                Button(
                    onClick = {
                        if (isConnected) viewModel.stopVpn() else requestVpnAndConnect()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConnected) MaterialTheme.colorScheme.error else Color(0xFF1B8E3E)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isConnected) "إيقاف النفق وتطهير الجلسة" else "بدء اتصال VPN نظيف",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // بطاقة تفاصيل الهوية النشطة
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "حالة الجلسة والهوية:",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (isConnected) {
                                IconButton(
                                    onClick = { viewModel.verifyExternalIdentity() },
                                    enabled = !identity.isChecking
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "تحديث الفحص")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text("الـ IP الخارجي: ${identity.ip}")
                        Text("الدولة / المركز: ${identity.country} (${identity.datacenter})")
                        Text("بروتوكول التشفير: ${identity.tls}")
                        Text("IPv4 الجلسة الداخلي: ${localIp.ifEmpty { "---" }}")
                        Text("خادم DNS النفق: 8.8.8.8 / 8.8.4.4")

                        if (accessState.expiresAt > 0L) {
                            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                .format(Date(accessState.expiresAt))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "صالح حتى: $dateStr",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }

        if (uiMessage.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                uiMessage,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // السجلات الحية
        Text(
            "سجل الجلسة المباشر:",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(Color.Black.copy(alpha = 0.05f))
                .padding(8.dp)
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(logs) { log ->
                    Text(
                        text = log,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (log.contains("❌") || log.contains("⛔")) Color.Red else Color.DarkGray,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
        }
    }
}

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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ─────────────────────────────────────────────────────────────
//  لوحة الألوان — هوية داكنة فاخرة
// ─────────────────────────────────────────────────────────────
private val BgTop = Color(0xFF0D1220)
private val BgBottom = Color(0xFF070A13)
private val SurfaceCard = Color(0xFF151C31)
private val StrokeColor = Color(0xFF27304E)
private val Accent = Color(0xFF00E5A0)
private val AccentDeep = Color(0xFF008F68)
private val Danger = Color(0xFFFF5C7A)
private val Amber = Color(0xFFFFC24B)
private val InfoBlue = Color(0xFF6E9BFF)
private val TextPrimary = Color(0xFFEDF1FB)
private val TextSecondary = Color(0xFF8A93B2)

private val VpnDarkScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF003325),
    secondary = InfoBlue,
    background = BgTop,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFF1A2340),
    onSurfaceVariant = TextSecondary,
    error = Danger,
    errorContainer = Color(0xFF2A0F1A),
    onErrorContainer = Color(0xFFFFB9C8),
    secondaryContainer = Color(0xFF16223C),
    onSecondaryContainer = Color(0xFFBFD0FF),
    outline = StrokeColor
)

@Composable
fun AbdullahVpnTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = VpnDarkScheme, content = content)
}

class ClientMainActivity : ComponentActivity() {
    private val viewModel: ClientMainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AbdullahVpnTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Color.Transparent) {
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
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var userNameInput by remember { mutableStateOf("") }

    // طلب إذن الـ VPN من النظام
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.startVpn()
    }

    // طلب إذن الإشعارات (أندرويد 13+) قبل بدء الخدمة الأمامية
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) vpnPermissionLauncher.launch(prepareIntent)
        else viewModel.startVpn()
    }

    fun requestVpnAndConnect() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) vpnPermissionLauncher.launch(prepareIntent)
            else viewModel.startVpn()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BgTop, BgBottom)))
    ) {
        // توهج محيطي ديكوري أعلى الشاشة
        Box(
            modifier = Modifier
                .size(430.dp)
                .align(Alignment.TopCenter)
                .graphicsLayer { alpha = 0.13f }
                .background(Brush.radialGradient(listOf(Accent, Color.Transparent)))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(28.dp))
            LogoMark()
            Spacer(Modifier.height(18.dp))

            DeviceIdBar(
                deviceId = viewModel.deviceId,
                onCopy = {
                    clipboard.setText(AnnotatedString(viewModel.deviceId))
                    scope.launch { snackbarHostState.showSnackbar("تم نسخ معرّف الجهاز ✓") }
                }
            )
            Spacer(Modifier.height(22.dp))

            // ── المحتوى حسب حالة الوصول مع انتقال سلس ──
            AnimatedContent(
                targetState = accessState.status,
                transitionSpec = {
                    (fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 10 })
                        .togetherWith(fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 10 })
                },
                label = "access-state",
                modifier = Modifier.fillMaxWidth()
            ) { status ->
                when (status) {
                    "loading" -> LoadingPanel()

                    "unregistered" -> ActivationCard(
                        userNameInput = userNameInput,
                        onNameChange = { userNameInput = it },
                        onSubmit = { viewModel.submitAccessRequest(userNameInput) }
                    )

                    "pending" -> PendingCard(deviceId = viewModel.deviceId)

                    "revoked", "expired" -> BlockedCard(
                        expired = status == "expired",
                        deviceId = viewModel.deviceId
                    )

                    "approved" -> ApprovedSection(
                        isConnected = isConnected,
                        ip = identity.ip,
                        country = identity.country,
                        datacenter = identity.datacenter,
                        tls = identity.tls,
                        isCheckingIdentity = identity.isChecking,
                        localIp = localIp,
                        expiresAt = accessState.expiresAt,
                        onToggle = { if (isConnected) viewModel.stopVpn() else requestVpnAndConnect() },
                        onRefresh = { viewModel.verifyExternalIdentity() }
                    )

                    else -> LoadingPanel()
                }
            }

            AnimatedVisibility(visible = uiMessage.isNotEmpty()) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    MessageBanner(uiMessage)
                }
            }

            Spacer(Modifier.height(20.dp))
            LogsPanel(logs)
            Spacer(Modifier.height(28.dp))
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

// ─────────────────────────────────────────────────────────────
//  الشعار
// ─────────────────────────────────────────────────────────────
@Composable
private fun LogoMark() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Accent, Color(0xFF0088FF)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Shield, null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Abdullah Clean VPN",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary,
            letterSpacing = 0.5.sp
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "خصوصية نظيفة • تشفير كامل • جلسة موثّقة",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

// ─────────────────────────────────────────────────────────────
//  شريط معرّف الجهاز (اضغط للنسخ)
// ─────────────────────────────────────────────────────────────
@Composable
private fun DeviceIdBar(deviceId: String, onCopy: () -> Unit) {
    Surface(
        onClick = onCopy,
        shape = RoundedCornerShape(50),
        color = SurfaceCard,
        border = BorderStroke(1.dp, StrokeColor)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.VpnKey, null, tint = Accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("معرّف الجهاز", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Spacer(Modifier.width(8.dp))
            Text(
                deviceId,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.ContentCopy, "نسخ المعرّف", tint = Accent, modifier = Modifier.size(13.dp))
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  حالة التحميل
// ─────────────────────────────────────────────────────────────
@Composable
private fun LoadingPanel() {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, StrokeColor, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 42.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(color = Accent, strokeWidth = 3.dp, modifier = Modifier.size(42.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                "جاري الاتصال الآمن بالخادم...",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text("يتم التحقق من هوية جهازك الآن", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  بطاقة التفعيل لأول مرة
// ─────────────────────────────────────────────────────────────
@Composable
private fun ActivationCard(
    userNameInput: String,
    onNameChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, StrokeColor, RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            IconBadge(Icons.Filled.PersonAddAlt1, tint = InfoBlue, bg = InfoBlue.copy(alpha = 0.14f))
            Spacer(Modifier.height(14.dp))
            Text(
                "تفعيل الاتصال لأول مرة",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "أدخل اسمك وأرسل طلب التفعيل للإدارة، وسيتم فتح الاتصال تلقائياً فور الموافقة.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                lineHeight = 21.sp
            )
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = userNameInput,
                onValueChange = onNameChange,
                label = { Text("الاسم أو اللقب") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Accent,
                    focusedLabelColor = Accent,
                    cursorColor = Accent
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onSubmit,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = Color(0xFF00291E)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(Icons.Filled.Send, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("إرسال طلب التفعيل", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  حالة الانتظار (قيد المراجعة)
// ─────────────────────────────────────────────────────────────
@Composable
private fun PendingCard(deviceId: String) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF18203A)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, StrokeColor, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = InfoBlue, strokeWidth = 3.dp, modifier = Modifier.size(56.dp))
                Icon(Icons.Filled.HourglassTop, null, tint = InfoBlue, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "طلبك قيد المراجعة",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "أرسل معرّف جهازك للأدمن وسيعمل التطبيق تلقائياً فور التفعيل",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF111627)) {
                Text(
                    deviceId,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                    color = InfoBlue,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  حالة الحجب / انتهاء الصلاحية
// ─────────────────────────────────────────────────────────────
@Composable
private fun BlockedCard(expired: Boolean, deviceId: String) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF241322)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Danger.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconBadge(
                icon = if (expired) Icons.Filled.EventBusy else Icons.Filled.GppBad,
                tint = Danger,
                bg = Danger.copy(alpha = 0.15f),
                size = 52
            )
            Spacer(Modifier.height(14.dp))
            Text(
                if (expired) "انتهت صلاحية الاشتراك" else "تم إيقاف هذا الجهاز",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Danger
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "تواصل مع الإدارة لتجديد التفعيل باستخدام المعرّف التالي:",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF1A0F19)) {
                Text(
                    deviceId,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Danger,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  القسم الرئيسي بعد الموافقة: زر الاتصال الدائري + الهوية
// ─────────────────────────────────────────────────────────────
@Composable
private fun ApprovedSection(
    isConnected: Boolean,
    ip: String,
    country: String,
    datacenter: String,
    tls: String,
    isCheckingIdentity: Boolean,
    localIp: String,
    expiresAt: Long,
    onToggle: () -> Unit,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ConnectionOrb(isConnected = isConnected, onToggle = onToggle)
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (isConnected) "النفق نشط — هويتك مخفية الآن" else "اضغط على الدرع لبدء اتصال نظيف",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (isConnected) Accent else TextSecondary
        )
        Spacer(Modifier.height(18.dp))
        SessionDetailsCard(
            isConnected = isConnected,
            ip = ip,
            country = country,
            datacenter = datacenter,
            tls = tls,
            isChecking = isCheckingIdentity,
            localIp = localIp,
            expiresAt = expiresAt,
            onRefresh = onRefresh
        )
    }
}

// ─────────────────────────────────────────────────────────────
//  زر الاتصال الدائري مع نبض متحرك
// ─────────────────────────────────────────────────────────────
@Composable
private fun ConnectionOrb(isConnected: Boolean, onToggle: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = EaseOutSine)),
        label = "pulse"
    )
    val scale by animateFloatAsState(
        targetValue = if (isConnected) 1f else 0.96f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "orbScale"
    )
    val accent = if (isConnected) Accent else Color(0xFF4A5573)

    Box(modifier = Modifier.size(230.dp), contentAlignment = Alignment.Center) {
        // حلقات النبض المتوسعة عند الاتصال
        if (isConnected) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val base = size.minDimension / 2f
                drawCircle(
                    color = Accent.copy(alpha = (1f - pulse) * 0.30f),
                    radius = base * (0.62f + pulse * 0.38f),
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = Accent.copy(alpha = (1f - pulse) * 0.15f),
                    radius = base * (0.50f + pulse * 0.45f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        // توهج خارجي ناعم يتنفس مع النبض
        Box(
            modifier = Modifier
                .size(190.dp)
                .graphicsLayer {
                    val glow = if (isConnected) 1f + pulse * 0.06f else 1f
                    scaleX = glow
                    scaleY = glow
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(listOf(accent.copy(alpha = 0.28f), Color.Transparent))
                )
        )

        // الزر الرئيسي
        Surface(
            onClick = onToggle,
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier
                .size(168.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(
                        if (isConnected)
                            Brush.linearGradient(listOf(Color(0xFF00D492), AccentDeep))
                        else
                            Brush.linearGradient(listOf(Color(0xFF20294A), Color(0xFF141B33)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Shield,
                        contentDescription = null,
                        tint = if (isConnected) Color(0xFF032B20) else TextSecondary,
                        modifier = Modifier.size(46.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (isConnected) "محمي" else "غير محمي",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isConnected) Color(0xFF032B20) else TextSecondary
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  بطاقة تفاصيل هوية الجلسة
// ─────────────────────────────────────────────────────────────
@Composable
private fun SessionDetailsCard(
    isConnected: Boolean,
    ip: String,
    country: String,
    datacenter: String,
    tls: String,
    isChecking: Boolean,
    localIp: String,
    expiresAt: Long,
    onRefresh: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, StrokeColor, RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "هوية الجلسة",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isConnected) {
                        PulsingDot()
                        Spacer(Modifier.width(8.dp))
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = isConnected && !isChecking,
                        modifier = Modifier.size(34.dp)
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                                color = Accent
                            )
                        } else {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = "تحديث الفحص",
                                tint = if (isConnected) Accent else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(StrokeColor))
            Spacer(Modifier.height(8.dp))

            InfoRow(Icons.Filled.Public, "عنوان IP الخارجي", ip.ifEmpty { "---" })
            InfoRow(
                Icons.Filled.Place,
                "الدولة / مركز البيانات",
                if (country.isEmpty()) "---" else "$country • $datacenter"
            )
            InfoRow(Icons.Filled.Lock, "بروتوكول التشفير", tls.ifEmpty { "---" })
            InfoRow(Icons.Filled.Lan, "IPv4 الجلسة الداخلي", localIp.ifEmpty { "---" })
            InfoRow(Icons.Filled.Dns, "خادم DNS النفق", "8.8.8.8 / 8.8.4.4")

            if (expiresAt > 0L) {
                val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(expiresAt))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(StrokeColor))
                Spacer(Modifier.height(6.dp))
                InfoRow(Icons.Filled.Event, "صالح حتى", dateStr, tint = Amber)
            }
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String, tint: Color = Accent) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  سجل الجلسة بأسلوب الطرفية (Terminal)
// ─────────────────────────────────────────────────────────────
@Composable
private fun LogsPanel(logs: List<String>) {
    val listState = rememberLazyListState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) listState.animateScrollToItem(logs.lastIndex)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF080C16))
            .border(1.dp, StrokeColor, RoundedCornerShape(18.dp))
    ) {
        // رأس بأسلوب نافذة طرفية
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E1424))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFFF5F57)))
            Spacer(Modifier.width(5.dp))
            Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFFEBC2E)))
            Spacer(Modifier.width(5.dp))
            Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF28C840)))
            Spacer(Modifier.width(12.dp))
            Text("سجل الجلسة المباشر", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Spacer(Modifier.weight(1f))
            PulsingDot()
            Spacer(Modifier.width(6.dp))
            Text("LIVE", style = MaterialTheme.typography.labelSmall, color = Accent, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            items(logs) { log ->
                Text(
                    text = log,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    color = when {
                        log.contains("❌") || log.contains("⛔") -> Danger
                        log.contains("✅") -> Accent
                        else -> Color(0xFF97A0BE)
                    },
                    modifier = Modifier.padding(vertical = 1.dp)
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  عناصر مساعدة
// ─────────────────────────────────────────────────────────────
@Composable
private fun IconBadge(icon: ImageVector, tint: Color, bg: Color, size: Int = 44) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size / 3.2).dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size((size * 0.45).dp))
    }
}

@Composable
private fun PulsingDot(color: Color = Accent) {
    val transition = rememberInfiniteTransition(label = "dot")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "dotAlpha"
    )
    Box(
        modifier = Modifier
            .size(8.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
private fun MessageBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Accent.copy(alpha = 0.10f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Info, null, tint = Accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(10.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
        }
    }
}

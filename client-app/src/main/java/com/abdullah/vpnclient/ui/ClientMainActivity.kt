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
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================================
// نظام الألوان الاحترافي (Cyber Security Dark Palette)
// ============================================================================
private object VpnPalette {
    val Background = Color(0xFF070B14)
    val SurfaceCard = Color(0xFF111827)
    val SurfaceElevated = Color(0xFF1E293B)
    val TerminalBg = Color(0xFF04070D)
    val BorderSubtle = Color(0xFF1F2937)

    val EmeraldPrimary = Color(0xFF10B981)
    val EmeraldGlow = Color(0xFF059669)
    val CyberBlue = Color(0xFF3B82F6)
    val CyberIndigo = Color(0xFF6366F1)
    val AmberWarning = Color(0xFFF59E0B)
    val CrimsonError = Color(0xFFEF4444)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val ProfessionalVpnColorScheme = darkColorScheme(
    primary = VpnPalette.CyberBlue,
    secondary = VpnPalette.EmeraldPrimary,
    background = VpnPalette.Background,
    surface = VpnPalette.SurfaceCard,
    surfaceVariant = VpnPalette.SurfaceElevated,
    error = VpnPalette.CrimsonError,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = VpnPalette.TextPrimary,
    onSurface = VpnPalette.TextPrimary,
    onSurfaceVariant = VpnPalette.TextSecondary
)

// ============================================================================
// النشاط الرئيسي (Main Activity)
// ============================================================================
class ClientMainActivity : ComponentActivity() {
    private val viewModel: ClientMainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as Activity).window
                    window.statusBarColor = VpnPalette.Background.toArgb()
                    window.navigationBarColor = VpnPalette.Background.toArgb()
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = false
                        isAppearanceLightNavigationBars = false
                    }
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = ProfessionalVpnColorScheme) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        ClientHomeScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

// ============================================================================
// الشاشة الرئيسية (Main Screen)
// ============================================================================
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
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var isLogsExpanded by remember { mutableStateOf(false) }

    val copyDeviceId: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        clipboard.setText(AnnotatedString(viewModel.deviceId))
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = "تم نسخ معرّف الجهاز إلى الحافظة بنجاح",
                duration = SnackbarDuration.Short
            )
        }
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.startVpn()
        }
    }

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

    val requestVpnAndConnect: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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

    val ambientGlowColor by animateColorAsState(
        targetValue = when {
            isConnected -> VpnPalette.EmeraldPrimary.copy(alpha = 0.16f)
            accessState.status == "revoked" || accessState.status == "expired" -> VpnPalette.CrimsonError.copy(alpha = 0.14f)
            accessState.status == "pending" -> VpnPalette.AmberWarning.copy(alpha = 0.12f)
            else -> VpnPalette.CyberBlue.copy(alpha = 0.12f)
        },
        animationSpec = tween(durationMillis = 800),
        label = "AmbientGlow"
    )

    Scaffold(
        containerColor = VpnPalette.Background,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = VpnPalette.SurfaceElevated,
                    contentColor = VpnPalette.TextPrimary,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.radialGradient(
                        colors = listOf(ambientGlowColor, VpnPalette.Background),
                        center = Offset(500f, 300f),
                        radius = 1100f
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. الشريط العلوي الاحترافي
                TopBrandHeader(
                    status = accessState.status,
                    isConnected = isConnected
                )

                Spacer(modifier = Modifier.height(14.dp))

                // 2. شريحة معرّف الجهاز التفاعلية
                DeviceIdBadge(
                    deviceId = viewModel.deviceId,
                    onCopyClick = copyDeviceId
                )

                Spacer(modifier = Modifier.height(22.dp))

                // 3. رسالة النظام العائمة (إن وجدت)
                AnimatedVisibility(
                    visible = uiMessage.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        SystemAlertBanner(message = uiMessage)
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }

                // 4. محتوى الحالة الديناميكي بانتقال سلس
                AnimatedContent(
                    targetState = accessState.status,
                    transitionSpec = {
                        (fadeIn(tween(350)) + scaleIn(initialScale = 0.96f))
                            .togetherWith(fadeOut(tween(250)))
                    },
                    label = "AccessStateTransition"
                ) { status ->
                    when (status) {
                        "loading" -> LoadingConnectionCard()

                        "unregistered" -> RegistrationOnboardingCard(
                            onSubmit = { name ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.submitAccessRequest(name)
                            }
                        )

                        "pending" -> PendingApprovalCard(
                            deviceId = viewModel.deviceId,
                            onCopyId = copyDeviceId
                        )

                        "revoked", "expired" -> AccessBlockedCard(
                            isExpired = status == "expired",
                            deviceId = viewModel.deviceId,
                            onCopyId = copyDeviceId
                        )

                        "approved" -> ApprovedVpnDashboard(
                            isConnected = isConnected,
                            localIp = localIp,
                            expiresAt = accessState.expiresAt,
                            externalIp = identity.ip,
                            country = identity.country,
                            datacenter = identity.datacenter,
                            tlsProtocol = identity.tls,
                            isCheckingIdentity = identity.isChecking,
                            onToggleVpn = {
                                if (isConnected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.stopVpn()
                                } else {
                                    requestVpnAndConnect()
                                }
                            },
                            onRefreshIdentity = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.verifyExternalIdentity()
                            }
                        )

                        else -> LoadingConnectionCard()
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // 5. وحدة السجلات الحية بتصميم Terminal احترافي
                LiveTerminalConsole(
                    logs = logs,
                    isExpanded = isLogsExpanded,
                    onToggleExpand = { isLogsExpanded = !isLogsExpanded },
                    onCopyLogs = {
                        if (logs.isNotEmpty()) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            clipboard.setText(AnnotatedString(logs.joinToString("\n")))
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar("تم نسخ سجل الجلسة بالكامل")
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

// ============================================================================
// المكونات البصرية الفرعية (Modular UI Components)
// ============================================================================

@Composable
private fun TopBrandHeader(status: String, isConnected: Boolean) {
    val badgeColor = when {
        isConnected -> VpnPalette.EmeraldPrimary
        status == "approved" -> VpnPalette.CyberBlue
        status == "pending" -> VpnPalette.AmberWarning
        status == "revoked" || status == "expired" -> VpnPalette.CrimsonError
        else -> VpnPalette.TextMuted
    }

    val badgeText = when {
        isConnected -> "متصل ومحمـي"
        status == "approved" -> "جاهز للاتصال"
        status == "pending" -> "بانتظار التفعيل"
        status == "expired" -> "اشتراك منتهي"
        status == "revoked" -> "محظور إدارياً"
        status == "unregistered" -> "جهاز جديد"
        else -> "جاري الفحص..."
    }

    val infiniteTransition = rememberInfiniteTransition(label = "HeaderDotPulse")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "DotAlpha"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(VpnPalette.CyberBlue, VpnPalette.CyberIndigo)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column {
                Text(
                    text = "Abdullah Clean VPN",
                    color = VpnPalette.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "نفق مشفّر وهوية نظيفة",
                    color = VpnPalette.TextSecondary,
                    fontSize = 12.sp
                )
            }
        }

        // شارة الحالة الحية
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(badgeColor.copy(alpha = 0.14f))
                .border(1.dp, badgeColor.copy(alpha = 0.38f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (isConnected || status == "pending") badgeColor.copy(alpha = dotAlpha)
                        else badgeColor
                    )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = badgeText,
                color = badgeColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun DeviceIdBadge(deviceId: String, onCopyClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onCopyClick),
        shape = RoundedCornerShape(14.dp),
        color = VpnPalette.SurfaceCard.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, VpnPalette.BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(VpnPalette.SurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = VpnPalette.CyberBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "معرّف الجهاز الفريد",
                        color = VpnPalette.TextMuted,
                        fontSize = 11.sp
                    )
                    Text(
                        text = deviceId,
                        color = VpnPalette.TextPrimary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(VpnPalette.CyberBlue.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CopyVectorIcon(
                    tint = VpnPalette.CyberBlue,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "نسخ",
                    color = VpnPalette.CyberBlue,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SystemAlertBanner(message: String) {
    val isError = message.contains("تعذر") || message.contains("فشل") || message.contains("خطأ")
    val accent = if (isError) VpnPalette.CrimsonError else VpnPalette.CyberBlue

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.Warning else Icons.Default.Info,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                color = VpnPalette.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun LoadingConnectionCard() {
    val infiniteTransition = rememberInfiniteTransition(label = "LoadingRing")
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing)
        ),
        label = "SpinAngle"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = VpnPalette.SurfaceCard,
        border = BorderStroke(1.dp, VpnPalette.BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 42.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(72.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(angle)
                ) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color.Transparent,
                                VpnPalette.CyberBlue,
                                VpnPalette.EmeraldPrimary
                            )
                        ),
                        startAngle = 0f,
                        sweepAngle = 280f,
                        useCenter = false,
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = VpnPalette.CyberBlue,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "جاري المصادقة والاتصال بالخادم الآمن...",
                color = VpnPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "يتم التحقق من حالة ترخيص الجهاز ومفاتيح التشفير",
                color = VpnPalette.TextSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun RegistrationOnboardingCard(onSubmit: (String) -> Unit) {
    var userNameInput by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = VpnPalette.SurfaceCard,
        border = BorderStroke(1.dp, VpnPalette.CyberBlue.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(VpnPalette.CyberBlue.copy(alpha = 0.14f))
                    .border(1.dp, VpnPalette.CyberBlue.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = VpnPalette.CyberBlue,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "تفعيل الجهاز لأول مرة",
                color = VpnPalette.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "أدخل اسمك لإرسال طلب التفعيل إلى الإدارة، وسيتم فتح النفق تلقائياً فور الموافقة.",
                color = VpnPalette.TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = userNameInput,
                onValueChange = { userNameInput = it },
                label = { Text("الاسم أو اللقب") },
                placeholder = { Text("مثال: عبدالله التميمي", color = VpnPalette.TextMuted) },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = VpnPalette.TextSecondary
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        if (userNameInput.isNotBlank()) {
                            onSubmit(userNameInput.trim())
                        }
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = VpnPalette.CyberBlue,
                    unfocusedBorderColor = VpnPalette.BorderSubtle,
                    focusedLabelColor = VpnPalette.CyberBlue,
                    unfocusedLabelColor = VpnPalette.TextSecondary,
                    cursorColor = VpnPalette.CyberBlue,
                    focusedTextColor = VpnPalette.TextPrimary,
                    unfocusedTextColor = VpnPalette.TextPrimary,
                    focusedContainerColor = VpnPalette.Background.copy(alpha = 0.6f),
                    unfocusedContainerColor = VpnPalette.Background.copy(alpha = 0.6f)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSubmit(userNameInput.trim())
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = VpnPalette.CyberBlue,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "إرسال طلب التفعيل",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun PendingApprovalCard(deviceId: String, onCopyId: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "PendingPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseScale"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = VpnPalette.SurfaceCard,
        border = BorderStroke(1.dp, VpnPalette.AmberWarning.copy(alpha = 0.38f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(VpnPalette.AmberWarning.copy(alpha = 0.14f))
                    .border(1.5.dp, VpnPalette.AmberWarning.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(34.dp),
                    color = VpnPalette.AmberWarning,
                    strokeWidth = 3.dp
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "طلبك قيد المراجعة لدى الإدارة",
                color = VpnPalette.AmberWarning,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "أرسل معرّف جهازك إلى الأدمن لتسريع التفعيل، وسيفتح الاتصال أمامك تلقائياً دون الحاجة لإعادة تشغيل التطبيق.",
                color = VpnPalette.TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedButton(
                onClick = onCopyId,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, VpnPalette.AmberWarning.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = VpnPalette.AmberWarning)
            ) {
                CopyVectorIcon(tint = VpnPalette.AmberWarning, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "نسخ المعرّف: $deviceId",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun AccessBlockedCard(
    isExpired: Boolean,
    deviceId: String,
    onCopyId: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = VpnPalette.SurfaceCard,
        border = BorderStroke(1.dp, VpnPalette.CrimsonError.copy(alpha = 0.42f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(VpnPalette.CrimsonError.copy(alpha = 0.14f))
                    .border(1.5.dp, VpnPalette.CrimsonError.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = VpnPalette.CrimsonError,
                    modifier = Modifier.size(30.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (isExpired) "انتهت صلاحية الاشتراك" else "تم إيقاف هذا الجهاز إدارياً",
                color = VpnPalette.CrimsonError,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isExpired) {
                    "انتهت المدة المخصصة لحسابك. تواصل مع الأدمن لتجديد التفعيل باستخدام معرّف جهازك."
                } else {
                    "تم سحب صلاحية الاتصال لهذا الجهاز من لوحة التحكم. راجع الإدارة لإعادة التفعيل."
                },
                color = VpnPalette.TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedButton(
                onClick = onCopyId,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, VpnPalette.CrimsonError.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = VpnPalette.CrimsonError)
            ) {
                CopyVectorIcon(tint = VpnPalette.CrimsonError, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "نسخ المعرّف: $deviceId",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun ApprovedVpnDashboard(
    isConnected: Boolean,
    localIp: String,
    expiresAt: Long,
    externalIp: String,
    country: String,
    datacenter: String,
    tlsProtocol: String,
    isCheckingIdentity: Boolean,
    onToggleVpn: () -> Unit,
    onRefreshIdentity: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. زر الطاقة الدائري التفاعلي (Cyber Power Core)
        CyberPowerButton(
            isConnected = isConnected,
            onClick = onToggleVpn
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = if (isConnected) "النفق المشفّر يعمل بكامل الحماية" else "اضغط لبدء اتصال VPN نظيف",
            color = if (isConnected) VpnPalette.EmeraldPrimary else VpnPalette.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isConnected) "اضغط مجدداً للإيقاف وتطهير الجلسة" else "تشفير شامل للنظام وتوجيه DNS آمن",
            color = VpnPalette.TextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        // 2. بطاقة تفاصيل الهوية والاتصال (Identity Telemetry Card)
        val refreshRotation by rememberInfiniteTransition(label = "RefreshSpin").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(850, easing = LinearEasing)
            ),
            label = "RefreshAngle"
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = VpnPalette.SurfaceCard,
            border = BorderStroke(
                1.dp,
                if (isConnected) VpnPalette.EmeraldPrimary.copy(alpha = 0.35f)
                else VpnPalette.BorderSubtle
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    (if (isConnected) VpnPalette.EmeraldPrimary else VpnPalette.CyberBlue)
                                        .copy(alpha = 0.14f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = if (isConnected) VpnPalette.EmeraldPrimary else VpnPalette.CyberBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "حالة الجلسة والهوية",
                                color = VpnPalette.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isCheckingIdentity) "جاري فحص الهوية الخارجية..." else "بيانات النفق النشط",
                                color = VpnPalette.TextMuted,
                                fontSize = 11.sp
                            )
                        }
                    }

                    if (isConnected) {
                        IconButton(
                            onClick = onRefreshIdentity,
                            enabled = !isCheckingIdentity,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(VpnPalette.SurfaceElevated)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "تحديث الفحص",
                                tint = VpnPalette.EmeraldPrimary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .rotate(if (isCheckingIdentity) refreshRotation else 0f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = VpnPalette.BorderSubtle, thickness = 1.dp)
                Spacer(modifier = Modifier.height(12.dp))

                TelemetryInfoRow(
                    label = "الـ IP الخارجي",
                    value = externalIp.ifBlank { "---" },
                    valueColor = if (isConnected && externalIp.isNotBlank() && externalIp != "---") {
                        VpnPalette.EmeraldPrimary
                    } else VpnPalette.TextPrimary,
                    isMonospace = true
                )

                TelemetryInfoRow(
                    label = "الدولة / المركز",
                    value = "$country ($datacenter)"
                )

                TelemetryInfoRow(
                    label = "بروتوكول التشفير",
                    value = tlsProtocol.ifBlank { "---" },
                    isMonospace = true
                )

                TelemetryInfoRow(
                    label = "IPv4 الجلسة الداخلي",
                    value = localIp.ifEmpty { "---" },
                    isMonospace = true
                )

                TelemetryInfoRow(
                    label = "خادم DNS النفق",
                    value = "8.8.8.8 / 8.8.4.4",
                    isMonospace = true
                )

                if (expiresAt > 0L) {
                    val dateStr = remember(expiresAt) {
                        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(expiresAt))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(VpnPalette.SurfaceElevated.copy(alpha = 0.7f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = null,
                                tint = VpnPalette.CyberBlue,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "صلاحية الاشتراك حتى",
                                color = VpnPalette.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = dateStr,
                            color = VpnPalette.TextPrimary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CyberPowerButton(
    isConnected: Boolean,
    onClick: () -> Unit
) {
    val primaryColor by animateColorAsState(
        targetValue = if (isConnected) VpnPalette.EmeraldPrimary else VpnPalette.CyberBlue,
        animationSpec = tween(500),
        label = "PowerColor"
    )
    val secondaryColor by animateColorAsState(
        targetValue = if (isConnected) VpnPalette.EmeraldGlow else VpnPalette.CyberIndigo,
        animationSpec = tween(500),
        label = "PowerSecondaryColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "RadarPulse")
    val radarProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "RadarProgress"
    )
    val breatheScale by infiniteTransition.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "BreatheScale"
    )

    Box(
        modifier = Modifier
            .size(190.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // حلقات الرادار النابضة أثناء الاتصال
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.34f

            if (isConnected) {
                val maxExpand = size.minDimension * 0.16f
                val r1 = baseRadius + maxExpand * radarProgress
                val a1 = (1f - radarProgress) * 0.45f
                drawCircle(
                    color = primaryColor.copy(alpha = a1),
                    radius = r1,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )

                val p2 = (radarProgress + 0.5f) % 1f
                val r2 = baseRadius + maxExpand * p2
                val a2 = (1f - p2) * 0.45f
                drawCircle(
                    color = primaryColor.copy(alpha = a2),
                    radius = r2,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            } else {
                drawCircle(
                    color = primaryColor.copy(alpha = 0.18f),
                    radius = baseRadius + 14.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }

        // القرص الدائري الرئيسي
        Box(
            modifier = Modifier
                .size(128.dp)
                .scale(if (isConnected) breatheScale else 1f)
                .shadow(
                    elevation = if (isConnected) 22.dp else 12.dp,
                    shape = CircleShape,
                    ambientColor = primaryColor,
                    spotColor = primaryColor
                )
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(primaryColor, secondaryColor)
                    )
                )
                .border(
                    width = 2.5.dp,
                    color = Color.White.copy(alpha = 0.25f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            // أيقونة زر الطاقة (Power Symbol) مرسومة بدقة متجهة
            Canvas(modifier = Modifier.size(46.dp)) {
                val strokeWidth = 4.2.dp.toPx()
                val arcSize = size.minDimension * 0.78f
                val topLeft = Offset(
                    (size.width - arcSize) / 2f,
                    (size.height - arcSize) / 2f + 2.dp.toPx()
                )
                drawArc(
                    color = Color.White,
                    startAngle = -50f,
                    sweepAngle = 280f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(arcSize, arcSize),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawLine(
                    color = Color.White,
                    start = Offset(size.width / 2f, size.height * 0.08f),
                    end = Offset(size.width / 2f, size.height * 0.48f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun TelemetryInfoRow(
    label: String,
    value: String,
    valueColor: Color = VpnPalette.TextPrimary,
    isMonospace: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = VpnPalette.TextSecondary,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.sp,
            fontFamily = if (isMonospace) FontFamily.Monospace else FontFamily.Default,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun LiveTerminalConsole(
    logs: List<String>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCopyLogs: () -> Unit
) {
    val listState = rememberLazyListState()
    val terminalHeight by animateDpAsState(
        targetValue = if (isExpanded) 340.dp else 175.dp,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "TerminalHeight"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = VpnPalette.TerminalBg,
        border = BorderStroke(1.dp, VpnPalette.BorderSubtle)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // شريط عنوان الطرفية
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(VpnPalette.SurfaceCard)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // نقاط الطرفية التجميلية
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(VpnPalette.EmeraldPrimary)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(VpnPalette.AmberWarning)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(VpnPalette.CrimsonError)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "سجل النفق المباشر",
                        color = VpnPalette.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "(${logs.size})",
                        color = VpnPalette.TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onCopyLogs,
                        modifier = Modifier.size(30.dp)
                    ) {
                        CopyVectorIcon(
                            tint = VpnPalette.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = if (isExpanded) "تصغير السجل" else "توسيع السجل",
                            tint = VpnPalette.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = VpnPalette.BorderSubtle, thickness = 1.dp)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(terminalHeight)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (logs.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "> بانتظار بدء الجلسة وتسجيل الأحداث...",
                            color = VpnPalette.TextMuted,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        items(logs) { log ->
                            val logColor = when {
                                log.contains("❌") || log.contains("⛔") -> VpnPalette.CrimsonError
                                log.contains("⚠️") -> VpnPalette.AmberWarning
                                log.contains("🟢") || log.contains("✅") -> VpnPalette.EmeraldPrimary
                                log.contains("🔎") || log.contains("🌐") || log.contains("🧬") -> VpnPalette.CyberBlue
                                else -> VpnPalette.TextSecondary
                            }
                            Text(
                                text = log,
                                color = logColor,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}

/** أيقونة نسخ متجهة مرسومة بـ Canvas لتفادي الحاجة لمكتبة material-icons-extended */
@Composable
private fun CopyVectorIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = 1.6.dp.toPx())
        val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        // المربع الخلفي
        drawRoundRect(
            color = tint.copy(alpha = 0.7f),
            topLeft = Offset(size.width * 0.1f, size.height * 0.08f),
            size = Size(size.width * 0.58f, size.height * 0.64f),
            cornerRadius = radius,
            style = stroke
        )
        // المربع الأمامي
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width * 0.32f, size.height * 0.28f),
            size = Size(size.width * 0.58f, size.height * 0.64f),
            cornerRadius = radius,
            style = stroke
        )
    }
}

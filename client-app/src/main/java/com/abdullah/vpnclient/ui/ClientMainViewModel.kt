package com.abdullah.vpnclient.ui

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.abdullah.vpnclient.core.CleanVpnService
import com.abdullah.vpnclient.data.ClientAccessState
import com.abdullah.vpnclient.data.ClientFirebaseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

data class ExternalIdentityInfo(
    val ip: String = "---",
    val country: String = "---",
    val datacenter: String = "---",
    val tls: String = "---",
    val isChecking: Boolean = false
)

class ClientMainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = ClientFirebaseRepository(appContext)

    val deviceId: String = repository.getDeviceId()

    private val _accessState = MutableStateFlow(ClientAccessState())
    val accessState: StateFlow<ClientAccessState> = _accessState

    val isVpnConnected: StateFlow<Boolean> = CleanVpnService.vpnState
    val localSessionIp: StateFlow<String> = CleanVpnService.sessionLocalIp
    val logs: StateFlow<List<String>> = CleanVpnService.sessionLogs

    private val _externalIdentity = MutableStateFlow(ExternalIdentityInfo())
    val externalIdentity: StateFlow<ExternalIdentityInfo> = _externalIdentity

    private val _uiMessage = MutableStateFlow("")
    val uiMessage: StateFlow<String> = _uiMessage

    init {
        // 1. مراقبة حالة الصلاحية لحظياً من Firebase وتفعيل Kill-Switch عند الإيقاف
        viewModelScope.launch {
            repository.observeAccessState().collect { state ->
                _accessState.value = state
                if (state.status != "approved" && CleanVpnService.vpnState.value) {
                    CleanVpnService.pushLog("⛔ تم سحب الصلاحية أو انتهاء المدة — إيقاف النفق فوراً.")
                    stopVpn()
                }
            }
        }

        // 2. فحص الـ IP الخارجي تلقائياً فور نجاح اتصال الـ VPN
        viewModelScope.launch {
            CleanVpnService.vpnState.collect { connected ->
                if (connected) {
                    delay(1200)
                    verifyExternalIdentity()
                } else {
                    _externalIdentity.value = ExternalIdentityInfo()
                }
            }
        }
    }

    fun submitAccessRequest(userName: String) {
        repository.requestAccess(userName) { _, message ->
            _uiMessage.value = message
            CleanVpnService.pushLog("📩 $message")
        }
    }

    fun startVpn() {
        val state = _accessState.value
        val vlessUri = state.decryptedVless
        if (state.status != "approved" || vlessUri.isNullOrBlank()) {
            _uiMessage.value = "الحساب غير مفعّل أو لم يتم استلام رابط صالح من الأدمن."
            return
        }

        val intent = Intent(appContext, CleanVpnService::class.java).apply {
            action = CleanVpnService.ACTION_START
            putExtra(CleanVpnService.EXTRA_DECRYPTED_VLESS, vlessUri)
        }
        ContextCompat.startForegroundService(appContext, intent)
    }

    fun stopVpn() {
        val intent = Intent(appContext, CleanVpnService::class.java).apply {
            action = CleanVpnService.ACTION_STOP
        }
        appContext.startService(intent)
    }

    /** فحص الـ IP الخارجي والدولة عبر منفذ SOCKS5 المحلي لنواة Xray */
    fun verifyExternalIdentity() {
        val socksPort = CleanVpnService.activeSocksPort.value
        if (socksPort <= 0) return

        viewModelScope.launch {
            _externalIdentity.value = _externalIdentity.value.copy(isChecking = true)
            CleanVpnService.pushLog("🔍 جاري فحص هوية النفق عبر المنفذ 127.0.0.1:$socksPort...")

            val result = withContext(Dispatchers.IO) {
                try {
                    val socksProxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", socksPort))
                    val url = URL("https://www.cloudflare.com/cdn-cgi/trace")
                    val conn = (url.openConnection(socksProxy) as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 9000
                        readTimeout = 9000
                        useCaches = false
                    }

                    if (conn.responseCode == 200) {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val map = body.lines().mapNotNull { line ->
                            val parts = line.split("=", limit = 2)
                            if (parts.size == 2) parts[0].trim() to parts[1].trim() else null
                        }.toMap()
                        conn.disconnect()

                        ExternalIdentityInfo(
                            ip = map["ip"] ?: "غير معروف",
                            country = map["loc"] ?: "--",
                            datacenter = map["colo"] ?: "--",
                            tls = map["tls"] ?: "--",
                            isChecking = false
                        )
                    } else {
                        conn.disconnect()
                        null
                    }
                } catch (e: Exception) {
                    CleanVpnService.pushLog("⚠️ تعذر فحص الهوية عبر SOCKS5: ${e.message}")
                    null
                }
            }

            if (result != null) {
                _externalIdentity.value = result
                CleanVpnService.pushLog(
                    "🌍 الهوية النشطة: IP [${result.ip}] | الدولة [${result.country}] | المركز [${result.datacenter}] | [${result.tls}]"
                )
            } else {
                _externalIdentity.value = _externalIdentity.value.copy(isChecking = false)
            }
        }
    }
}

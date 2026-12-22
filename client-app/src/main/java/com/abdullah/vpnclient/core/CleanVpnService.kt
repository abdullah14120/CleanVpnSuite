package com.abdullah.vpnclient.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import hev.htproxy.TProxyService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import kotlin.random.Random

class CleanVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var vpnInterface: ParcelFileDescriptor? = null
    private var coreController: CoreController? = null
    private var tunConfigFile: File? = null

    companion object {
        const val ACTION_START = "com.abdullah.vpnclient.ACTION_START"
        const val ACTION_STOP = "com.abdullah.vpnclient.ACTION_STOP"
        const val EXTRA_DECRYPTED_VLESS = "extra_vless"

        private const val CHANNEL_ID = "clean_vpn_channel"
        private const val NOTIFICATION_ID = 1001

        private val _vpnState = MutableStateFlow(false)
        val vpnState: StateFlow<Boolean> = _vpnState

        private val _activeSocksPort = MutableStateFlow(0)
        val activeSocksPort: StateFlow<Int> = _activeSocksPort

        private val _sessionLocalIp = MutableStateFlow("")
        val sessionLocalIp: StateFlow<String> = _sessionLocalIp

        private val _sessionLogs = MutableStateFlow<List<String>>(emptyList())
        val sessionLogs: StateFlow<List<String>> = _sessionLogs

        fun pushLog(msg: String) {
            val list = _sessionLogs.value.toMutableList()
            list.add(0, msg)
            if (list.size > 80) list.removeLast()
            _sessionLogs.value = list
        }
    }

    override fun onCreate() {
        super.onCreate()
        Libv2ray.initCoreEnv(filesDir.absolutePath, "")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpnTunnel()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val vlessUri = intent.getStringExtra(EXTRA_DECRYPTED_VLESS)
                if (vlessUri.isNullOrBlank()) {
                    pushLog("❌ لا يوجد رابط نفق صالح للتشغيل.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForeground(NOTIFICATION_ID, buildNotification("جاري تهيئة النفق الآمن..."))
                serviceScope.launch { startVpnTunnel(vlessUri) }
            }
        }
        return START_STICKY
    }

    /** تحليل نطاق السيرفر عبر DNS أندرويد الأصلي قبل بدء الـ VPN لتفادي تعليق Go DNS */
    private fun resolveServerIps(host: String): List<String> {
        val ipv4Regex = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
        if (ipv4Regex.matches(host) || host.contains(":")) {
            return emptyList()
        }
        return try {
            val addresses = InetAddress.getAllByName(host)
            val ipv4List = addresses.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }.distinct()
            ipv4List.ifEmpty { addresses.mapNotNull { it.hostAddress }.distinct() }
        } catch (e: Exception) {
            pushLog("⚠️ تعذر تحليل نطاق السيرفر مسبقاً: ${e.message}")
            emptyList()
        }
    }

    private fun startVpnTunnel(vlessUri: String) {
        try {
            cleanupTunnelResources()

            val parsed = VlessParser.parseUri(vlessUri) ?: run {
                pushLog("❌ فشل تحليل إعدادات السيرفر.")
                stopVpnTunnel()
                return
            }

            // 1. تحليل نطاق السيرفر مسبقاً (مثل v2rayNG) قبل إنشاء واجهة TUN
            val resolvedIps = resolveServerIps(parsed.address)
            if (resolvedIps.isNotEmpty()) {
                pushLog("🔎 تم تحليل السيرفر: ${resolvedIps.joinToString(", ")}")
            }

            // 2. توليد منفذ SOCKS5 محلي عشوائي وعنوان IPv4 داخلي جديد لكل جلسة
            val localSocksPort = Random.nextInt(15000, 35000)
            val sessionLocalIpv4 = "10.${Random.nextInt(16, 250)}.${Random.nextInt(1, 250)}.1"

            val (xrayJson, fingerprint) = XrayVpnConfigGenerator.generate(
                baseConfig = parsed,
                socksPort = localSocksPort,
                resolvedServerIps = resolvedIps,
                rotateFingerprint = true
            )

            pushLog("🧬 جلسة جديدة: بصمة التشفير [$fingerprint] | منفذ داخلي [$localSocksPort]")

            // 3. تشغيل نواة Xray داخل الذاكرة مباشرة
            coreController = Libv2ray.newCoreController(object : CoreCallbackHandler {
                override fun startup(): Long = 0L
                override fun shutdown(): Long = 0L
                override fun onEmitStatus(code: Long, status: String?): Long {
                    if (!status.isNullOrBlank()) {
                        pushLog("⚡ Xray: $status")
                    }
                    return 0L
                }
            })
            coreController?.startLoop(xrayJson, 0)

            // 4. بناء واجهة TUN وسحب كافة التطبيقات مع استثناء تطبيقنا لمنع الحلقة المفرغة
            val builder = Builder()
                .setSession("Abdullah Clean VPN")
                .setMtu(1500)
                .addAddress(sessionLocalIpv4, 30)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("8.8.8.8")
                .addDnsServer("8.8.4.4")
                .addDisallowedApplication(packageName)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            vpnInterface = builder.establish() ?: throw IllegalStateException("تعذر إنشاء واجهة TUN")
            val tunFd = vpnInterface!!.fd

            // 5. تشغيل جسر hev-socks5-tunnel
            val tunYaml = """
                tunnel:
                  mtu: 1500
                  ipv4: $sessionLocalIpv4
                socks5:
                  port: $localSocksPort
                  address: 127.0.0.1
                  udp: 'udp'
                misc:
                  task-stack-size: 81920
                  connect-timeout: 5000
                  read-write-timeout: 60000
                  log-level: warn
            """.trimIndent()

            tunConfigFile = File(filesDir, "session_tun.yaml").apply {
                if (exists()) delete()
                writeText(tunYaml)
            }

            val tunStarted = TProxyService.TProxyStartService(tunConfigFile!!.absolutePath, tunFd)
            if (!tunStarted) {
                throw IllegalStateException("فشل تشغيل محرك hev-socks5-tunnel")
            }

            _activeSocksPort.value = localSocksPort
            _sessionLocalIp.value = sessionLocalIpv4
            _vpnState.value = true

            updateNotification("متصل بنفق مشفر ونظيف (IP: $sessionLocalIpv4)")
            pushLog("🌐 عنوان الجلسة الداخلي: [$sessionLocalIpv4] | DNS: [8.8.8.8]")
            pushLog("🟢 تم تفعيل الـ VPN المحلي الشامل بنجاح.")

        } catch (e: Exception) {
            pushLog("❌ فشل تشغيل النفق: ${e.message}")
            stopVpnTunnel()
        }
    }

    private fun cleanupTunnelResources() {
        try {
            if (TProxyService.TProxyIsRunning()) {
                TProxyService.TProxyStopService()
            }
        } catch (_: Exception) {}

        try {
            if (coreController?.isRunning == true) {
                coreController?.stopLoop()
            }
            coreController = null
        } catch (_: Exception) {}

        try {
            vpnInterface?.close()
            vpnInterface = null
        } catch (_: Exception) {}

        tunConfigFile?.delete()
        tunConfigFile = null
    }

    private fun stopVpnTunnel() {
        cleanupTunnelResources()
        _activeSocksPort.value = 0
        _sessionLocalIp.value = ""
        _vpnState.value = false
        pushLog("🛑 تم قطع الـ VPN وتطهير موارد الجلسة.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopVpnTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        cleanupTunnelResources()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(text: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "حالة النفق الآمن",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Abdullah Clean VPN")
            .setContentText(text)
            .setSmallIcon(com.abdullah.vpnclient.R.drawable.ic_vpn_notification)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(text))
    }
}

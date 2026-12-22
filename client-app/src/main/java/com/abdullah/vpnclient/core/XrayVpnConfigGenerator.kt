package com.abdullah.vpnclient.core

import org.json.JSONArray
import org.json.JSONObject

object XrayVpnConfigGenerator {

    private val fingerprints = listOf("chrome", "firefox", "safari", "edge")

    fun generate(
        baseConfig: VlessConfig,
        socksPort: Int,
        rotateFingerprint: Boolean = true
    ): Pair<String, String> {

        val selectedFp = if (rotateFingerprint) {
            fingerprints.random()
        } else {
            baseConfig.fp.ifBlank { "chrome" }
        }

        // 1. بوابة SOCKS5 المحلية مع تفعيل UDP لتمرير DNS من hev-socks5-tunnel
        val socksInbound = JSONObject().apply {
            put("tag", "socks-in")
            put("listen", "127.0.0.1")
            put("port", socksPort)
            put("protocol", "socks")
            put("settings", JSONObject().apply {
                put("auth", "noauth")
                put("udp", true)
                put("ip", "127.0.0.1")
            })
            put("sniffing", JSONObject().apply {
                put("enabled", true)
                put("destOverride", JSONArray(listOf("http", "tls", "quic")))
                put("routeOnly", false)
            })
        }

        // 2. إعدادات المستخدم داخل بوابة VLESS
        val userObj = JSONObject().apply {
            put("id", baseConfig.uuid)
            put("encryption", baseConfig.encryption.ifBlank { "none" })
            // يُضاف flow فقط مع TCP (مثل xtls-rprx-vision) ولا يُستخدم مع WebSocket
            if (baseConfig.flow.isNotBlank() && baseConfig.network == "tcp") {
                put("flow", baseConfig.flow)
            }
        }

        val vnextObj = JSONObject().apply {
            put("address", baseConfig.address)
            put("port", baseConfig.port)
            put("users", JSONArray().put(userObj))
        }

        // 3. إعدادات النقل والتشفير (مع إجبار ALPN http/1.1 عند استخدام WebSocket)
        val streamSettings = JSONObject().apply {
            put("network", baseConfig.network)
            put("security", baseConfig.security)

            when (baseConfig.security) {
                "reality" -> {
                    put("realitySettings", JSONObject().apply {
                        put("serverName", baseConfig.sni)
                        put("fingerprint", selectedFp)
                        put("publicKey", baseConfig.pbk)
                        put("shortId", baseConfig.sid)
                        put("spiderX", "")
                    })
                }
                "tls" -> {
                    put("tlsSettings", JSONObject().apply {
                        put("serverName", baseConfig.sni)
                        put("fingerprint", selectedFp)
                        put("allowInsecure", false)
                        if (baseConfig.network == "ws") {
                            put("alpn", JSONArray(listOf("http/1.1")))
                        }
                    })
                }
            }

            if (baseConfig.network == "ws") {
                put("wsSettings", JSONObject().apply {
                    put("path", baseConfig.path.ifBlank { "/" })
                    put("host", baseConfig.host.ifBlank { baseConfig.sni })
                    put("headers", JSONObject().apply {
                        put("Host", baseConfig.host.ifBlank { baseConfig.sni })
                    })
                })
            }
        }

        val proxyOutbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "vless")
            put("settings", JSONObject().apply {
                put("vnext", JSONArray().put(vnextObj))
            })
            put("streamSettings", streamSettings)
        }

        val directOutbound = JSONObject().apply {
            put("tag", "direct")
            put("protocol", "freedom")
        }

        val blockOutbound = JSONObject().apply {
            put("tag", "block")
            put("protocol", "blackhole")
        }

        // 4. ملف الإعداد الكامل بدون أي قواعد geoip/geosite غير مضمّنة
        val rootConfig = JSONObject().apply {
            put("log", JSONObject().apply {
                put("loglevel", "warning")
            })
            put("dns", JSONObject().apply {
                put("servers", JSONArray(listOf("8.8.8.8", "8.8.4.4")))
                put("queryStrategy", "UseIPv4")
            })
            put("inbounds", JSONArray().put(socksInbound))
            put("outbounds", JSONArray().apply {
                put(proxyOutbound)
                put(directOutbound)
                put(blockOutbound)
            })
        }

        return Pair(rootConfig.toString(), selectedFp)
    }
}

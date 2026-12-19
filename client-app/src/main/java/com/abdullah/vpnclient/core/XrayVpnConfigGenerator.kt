package com.abdullah.vpnclient.core

import org.json.JSONArray
import org.json.JSONObject

class XrayVpnConfigGenerator {

    companion object {
        private val sessionFingerprints = listOf("chrome", "firefox", "safari", "ios", "edge")

        fun generate(
            baseConfig: VlessConfig,
            socksPort: Int,
            rotateFingerprint: Boolean = true
        ): Pair<String, String> {
            val activeFp = if (rotateFingerprint) sessionFingerprints.random() else baseConfig.fp
            val root = JSONObject()

            root.put("log", JSONObject().apply {
                put("loglevel", "warning")
            })

            // 1. إعداد DNS داخلي يخرج حصراً عبر نفق VLESS (منع تسرب DNS نهائياً)
            root.put("dns", JSONObject().apply {
                put("servers", JSONArray().apply {
                    put("1.1.1.1")
                    put("8.8.8.8")
                })
                put("queryStrategy", "UseIPv4")
            })

            // 2. بوابة SOCKS5 + UDP محلية يتصل بها محرك tun2socks
            val socksInbound = JSONObject().apply {
                put("tag", "socks-in")
                put("port", socksPort)
                put("listen", "127.0.0.1")
                put("protocol", "socks")
                put("settings", JSONObject().apply {
                    put("auth", "noauth")
                    put("udp", true)
                })
                put("sniffing", JSONObject().apply {
                    put("enabled", true)
                    put("destOverride", JSONArray().put("http").put("tls").put("quic"))
                    put("routeOnly", true)
                })
            }
            root.put("inbounds", JSONArray().put(socksInbound))

            // 3. البوابة الخارجية (VLESS Reality أو WS+TLS)
            val vlessOutbound = JSONObject().apply {
                put("tag", "proxy")
                put("protocol", "vless")
                put("settings", JSONObject().apply {
                    val user = JSONObject().apply {
                        put("id", baseConfig.uuid)
                        put("encryption", baseConfig.encryption)
                        if (baseConfig.flow.isNotEmpty() && baseConfig.security == "reality") {
                            put("flow", baseConfig.flow)
                        }
                    }
                    val vnext = JSONObject().apply {
                        put("address", baseConfig.address)
                        put("port", baseConfig.port)
                        put("users", JSONArray().put(user))
                    }
                    put("vnext", JSONArray().put(vnext))
                })

                put("streamSettings", JSONObject().apply {
                    put("network", baseConfig.network)
                    put("security", baseConfig.security)

                    when (baseConfig.security) {
                        "reality" -> put("realitySettings", JSONObject().apply {
                            put("serverName", baseConfig.sni)
                            put("publicKey", baseConfig.pbk)
                            put("shortId", baseConfig.sid)
                            put("fingerprint", activeFp)
                        })
                        "tls" -> put("tlsSettings", JSONObject().apply {
                            put("serverName", baseConfig.sni)
                            put("fingerprint", activeFp)
                            put("allowInsecure", false)
                        })
                    }

                    if (baseConfig.network == "ws") {
                        put("wsSettings", JSONObject().apply {
                            put("path", baseConfig.path)
                            put("headers", JSONObject().apply {
                                put("Host", baseConfig.host)
                            })
                        })
                    }
                })
            }

            val blockOutbound = JSONObject().apply {
                put("tag", "block")
                put("protocol", "blackhole")
            }

            root.put("outbounds", JSONArray().put(vlessOutbound).put(blockOutbound))

            // 4. قواعد التوجيه: حجب WebRTC/STUN وتمرير كل TCP/UDP عبر النفق
            root.put("routing", JSONObject().apply {
                put("domainStrategy", "AsIs")
                put("rules", JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "field")
                        put("port", "3478,5349,19302-19309")
                        put("outboundTag", "block")
                    })
                    put(JSONObject().apply {
                        put("type", "field")
                        put("network", "tcp,udp")
                        put("outboundTag", "proxy")
                    })
                })
            })

            return Pair(root.toString(2), activeFp)
        }
    }
}

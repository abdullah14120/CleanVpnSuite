package com.abdullah.vpnclient.core

import org.json.JSONArray
import org.json.JSONObject

object XrayVpnConfigGenerator {

    private val fingerprints = listOf("chrome", "firefox", "safari", "edge")

    fun generate(
        baseConfig: VlessConfig,
        socksPort: Int,
        resolvedServerIps: List<String> = emptyList(),
        rotateFingerprint: Boolean = true
    ): Pair<String, String> {

        val selectedFp = if (rotateFingerprint) {
            fingerprints.random()
        } else {
            baseConfig.fp.ifBlank { "chrome" }
        }

        // 1. حقن عناوين IP السيرفر المحلولة مسبقاً + خوادم Google DNS لمنع تعليق Go DNS في أندرويد
        val dnsHosts = JSONObject().apply {
            put("dns.google", JSONArray(listOf("8.8.8.8", "8.8.4.4")))
            if (resolvedServerIps.isNotEmpty()) {
                put(baseConfig.address, JSONArray(resolvedServerIps))
            }
        }

        val dnsConfig = JSONObject().apply {
            put("hosts", dnsHosts)
            put("servers", JSONArray(listOf("https://dns.google/dns-query", "8.8.8.8", "8.8.4.4")))
            put("queryStrategy", "UseIPv4")
            put("tag", "dns-module")
        }

        // 2. بوابة SOCKS5 المحلية مطابقة تماماً لإعداد v2rayNG
        val socksInbound = JSONObject().apply {
            put("tag", "socks")
            put("listen", "127.0.0.1")
            put("port", socksPort)
            put("protocol", "socks")
            put("settings", JSONObject().apply {
                put("auth", "noauth")
                put("udp", true)
                put("userLevel", 8)
            })
            put("sniffing", JSONObject().apply {
                put("enabled", true)
                put("destOverride", JSONArray(listOf("http", "tls", "quic")))
                put("routeOnly", false)
            })
        }

        // 3. إعدادات VLESS Outbound
        val userObj = JSONObject().apply {
            put("id", baseConfig.uuid)
            put("encryption", baseConfig.encryption.ifBlank { "none" })
            put("level", 8)
            if (baseConfig.flow.isNotBlank() && baseConfig.network == "tcp") {
                put("flow", baseConfig.flow)
            }
        }

        val vnextObj = JSONObject().apply {
            put("address", baseConfig.address)
            put("port", baseConfig.port)
            put("users", JSONArray().put(userObj))
        }

        val sockoptObj = JSONObject().apply {
            put("domainStrategy", "UseIP")
            put("happyEyeballs", JSONObject().apply {
                put("interleave", 2)
                put("maxConcurrentTry", 4)
                put("prioritizeIPv6", false)
                put("tryDelayMs", 250)
            })
        }

        val streamSettings = JSONObject().apply {
            put("network", baseConfig.network)
            put("security", baseConfig.security)
            put("sockopt", sockoptObj)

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
                        put("allowInsecure", false)
                        put("fingerprint", selectedFp)
                        put("serverName", baseConfig.sni)
                    })
                }
            }

            if (baseConfig.network == "ws") {
                put("wsSettings", JSONObject().apply {
                    put("host", baseConfig.host.ifBlank { baseConfig.sni })
                    put("path", baseConfig.path.ifBlank { "/" })
                })
            }
        }

        val proxyOutbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "vless")
            put("mux", JSONObject().apply {
                put("concurrency", -1)
                put("enabled", false)
            })
            put("settings", JSONObject().apply {
                put("vnext", JSONArray().put(vnextObj))
            })
            put("streamSettings", streamSettings)
        }

        val directOutbound = JSONObject().apply {
            put("tag", "direct")
            put("protocol", "freedom")
            put("streamSettings", JSONObject().apply {
                put("network", "tcp")
                put("sockopt", JSONObject().apply {
                    put("domainStrategy", "UseIP")
                })
            })
        }

        val blockOutbound = JSONObject().apply {
            put("tag", "block")
            put("protocol", "blackhole")
            put("settings", JSONObject())
        }

        // 4. سياسات الاتصال وقواعد التوجيه (حظر QUIC UDP 443 + تمرير DNS عبر النفق)
        val policyConfig = JSONObject().apply {
            put("levels", JSONObject().apply {
                put("8", JSONObject().apply {
                    put("connIdle", 300)
                    put("downlinkOnly", 1)
                    put("handshake", 4)
                    put("uplinkOnly", 1)
                })
            })
        }

        val routingConfig = JSONObject().apply {
            put("domainStrategy", "AsIs")
            put("rules", JSONArray().apply {
                // منع QUIC (UDP 443) لتفادي تعليق المتصفحات على نفق WebSocket
                put(JSONObject().apply {
                    put("type", "field")
                    put("network", "udp")
                    put("port", "443")
                    put("outboundTag", "block")
                })
                // تمرير استعلامات DNS الداخلية عبر النفق المشفر
                put(JSONObject().apply {
                    put("type", "field")
                    put("inboundTag", JSONArray(listOf("dns-module")))
                    put("outboundTag", "proxy")
                })
            })
        }

        val rootConfig = JSONObject().apply {
            put("log", JSONObject().apply { put("loglevel", "warning") })
            put("dns", dnsConfig)
            put("inbounds", JSONArray().put(socksInbound))
            put("outbounds", JSONArray().apply {
                put(proxyOutbound)
                put(directOutbound)
                put(blockOutbound)
            })
            put("policy", policyConfig)
            put("routing", routingConfig)
        }

        return Pair(rootConfig.toString(), selectedFp)
    }
}

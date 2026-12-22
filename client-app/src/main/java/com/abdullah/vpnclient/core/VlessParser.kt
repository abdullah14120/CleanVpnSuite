package com.abdullah.vpnclient.core

import java.net.URI
import java.net.URLDecoder

data class VlessConfig(
    val uuid: String,
    val address: String,
    val port: Int,
    val encryption: String,
    val network: String,
    val security: String,
    val sni: String,
    val host: String,
    val path: String,
    val flow: String,
    val pbk: String,
    val sid: String,
    val fp: String,
    val remark: String
)

class VlessParser {
    companion object {
        private fun decodeParam(value: String): String {
            return URLDecoder.decode(value.replace("+", "%2B"), "UTF-8").trim()
        }

        fun parseUri(vlessUri: String): VlessConfig? {
            val cleanUri = vlessUri.trim().replace(Regex("/+(:\\d+)"), "$1")
            if (!cleanUri.startsWith("vless://")) return null

            return try {
                val uri = URI(cleanUri)
                val uuid = uri.userInfo?.trim()?.takeIf { it.isNotEmpty() } ?: return null
                val address = uri.host?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return null
                val port = if (uri.port != -1) uri.port else 443

                val queryParams = uri.rawQuery?.split("&")?.mapNotNull { param ->
                    val parts = param.split("=", limit = 2)
                    if (parts.size == 2) {
                        val key = decodeParam(parts[0]).lowercase()
                        val value = decodeParam(parts[1])
                        key to value
                    } else null
                }?.toMap() ?: emptyMap()

                val remark = uri.rawFragment?.let { decodeParam(it) }?.ifEmpty { "VLESS_Node" } ?: "VLESS_Node"
                val hostHeader = (queryParams["host"] ?: "").trim().trimEnd('/')
                val rawSni = (queryParams["sni"] ?: "").trim().trimEnd('/')
                val sniValue = rawSni.ifEmpty { hostHeader.ifEmpty { address } }

                val rawPath = queryParams["path"]?.trim().orEmpty()
                val normalizedPath = when {
                    rawPath.isEmpty() -> "/"
                    rawPath.startsWith("/") -> rawPath
                    else -> "/$rawPath"
                }

                VlessConfig(
                    uuid = uuid,
                    address = address,
                    port = port,
                    encryption = queryParams["encryption"]?.lowercase()?.ifEmpty { "none" } ?: "none",
                    network = queryParams["type"]?.lowercase()?.ifEmpty { "tcp" } ?: "tcp",
                    security = queryParams["security"]?.lowercase()?.ifEmpty { "reality" } ?: "reality",
                    sni = sniValue,
                    host = hostHeader.ifEmpty { sniValue },
                    path = normalizedPath,
                    flow = queryParams["flow"] ?: "",
                    pbk = queryParams["pbk"] ?: "",
                    sid = queryParams["sid"] ?: "",
                    fp = queryParams["fp"]?.lowercase()?.ifEmpty { "chrome" } ?: "chrome",
                    remark = remark
                )
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }
}

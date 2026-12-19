package com.abdullah.vpnclient.security

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object CryptoHelper {

    // غيّر هذا المفتاح السري لقيمة طويلة خاصة بك وطابقه تماماً في تطبيق الأدمن
    private const val APP_MASTER_SECRET = "AB_VPN_ORACLE_2026_S3CR3T_K3Y_#9912"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_LENGTH = 128

    private fun deriveDeviceKey(deviceId: String): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-256")
        val keyBytes = digest.digest("$APP_MASTER_SECRET:$deviceId".toByteArray(Charsets.UTF_8))
        return SecretKeySpec(keyBytes, "AES")
    }

    /** تُستخدم في تطبيق الأدمن لتشفير رابط VLESS قبل رفعه إلى Firebase */
    fun encryptForDevice(plainVlessUri: String, deviceId: String): String {
        val iv = ByteArray(GCM_IV_LENGTH).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveDeviceKey(deviceId), GCMParameterSpec(GCM_TAG_LENGTH, iv))

        val cipherText = cipher.doFinal(plainVlessUri.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherText.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)

        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    /** تُستخدم في تطبيق المستخدم لفك التشفير في الذاكرة فقط وقت الاتصال */
    fun decryptForDevice(encryptedBase64: String, deviceId: String): String? {
        return try {
            val combined = Base64.decode(encryptedBase64.trim(), Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return null

            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val cipherText = combined.copyOfRange(GCM_IV_LENGTH, combined.size)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveDeviceKey(deviceId), GCMParameterSpec(GCM_TAG_LENGTH, iv))

            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }
}

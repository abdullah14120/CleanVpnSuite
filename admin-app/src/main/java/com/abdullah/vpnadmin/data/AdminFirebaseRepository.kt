package com.abdullah.vpnadmin.data

import com.abdullah.vpnadmin.security.CryptoHelper
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class AdminClientItem(
    val deviceId: String = "",
    val userName: String = "",
    val deviceModel: String = "",
    val androidVersion: String = "",
    val status: String = "pending",
    val hasEncryptedLink: Boolean = false,
    val expiresAt: Long = 0L,
    val requestedAt: Long = 0L,
    val updatedAt: Long = 0L,
    val note: String = ""
)

class AdminFirebaseRepository {

    private val clientsRef = FirebaseDatabase.getInstance().reference.child("vpn_clients")

    /** مراقبة جميع الأجهزة والطلبات الجديدة لحظياً */
    fun observeAllClients(): Flow<List<AdminClientItem>> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<AdminClientItem>()
                for (child in snapshot.children) {
                    val deviceId = child.key ?: continue
                    val rawStatus = child.child("status").getValue(String::class.java) ?: "pending"
                    val expiresAt = child.child("expiresAt").getValue(Long::class.java) ?: 0L
                    val isExpired = rawStatus == "approved" && expiresAt > 0L && System.currentTimeMillis() > expiresAt

                    list.add(
                        AdminClientItem(
                            deviceId = deviceId,
                            userName = child.child("userName").getValue(String::class.java) ?: "بدون اسم",
                            deviceModel = child.child("deviceModel").getValue(String::class.java) ?: "غير معروف",
                            androidVersion = child.child("androidVersion").getValue(String::class.java) ?: "-",
                            status = if (isExpired) "expired" else rawStatus,
                            hasEncryptedLink = !child.child("encryptedVless").getValue(String::class.java).isNullOrBlank(),
                            expiresAt = expiresAt,
                            requestedAt = child.child("requestedAt").getValue(Long::class.java) ?: 0L,
                            updatedAt = child.child("updatedAt").getValue(Long::class.java) ?: 0L,
                            note = child.child("note").getValue(String::class.java) ?: ""
                        )
                    )
                }

                // ترتيب الطلبات الجديدة (pending) في الأعلى ثم الأحدث طلباً
                val sorted = list.sortedWith(
                    compareBy<AdminClientItem> { it.status != "pending" }
                        .thenByDescending { it.requestedAt }
                )
                trySend(sorted)
            }

            override fun onCancelled(error: DatabaseError) {
                // تجاهل الإلغاء المؤقت للحفاظ على الاستقرار
            }
        }

        clientsRef.addValueEventListener(listener)
        awaitClose { clientsRef.removeEventListener(listener) }
    }

    /** الموافقة على جهاز وتشفير رابط VLESS خاص به وإرساله فورياً */
    fun approveAndSendLink(
        deviceId: String,
        plainVlessUri: String,
        validDays: Int,
        note: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val cleanUri = plainVlessUri.trim()
        if (!cleanUri.startsWith("vless://")) {
            onResult(false, "رابط غير صالح — يجب أن يبدأ بـ vless://")
            return
        }

        try {
            val encrypted = CryptoHelper.encryptForDevice(cleanUri, deviceId)
            val now = System.currentTimeMillis()
            val expiresAt = if (validDays > 0) now + (validDays * 86_400_000L) else 0L

            val updates = mapOf<String, Any>(
                "status" to "approved",
                "encryptedVless" to encrypted,
                "expiresAt" to expiresAt,
                "note" to note.trim(),
                "updatedAt" to now
            )

            clientsRef.child(deviceId).updateChildren(updates)
                .addOnSuccessListener { onResult(true, "تم التشفير وتفعيل الجهاز بنجاح.") }
                .addOnFailureListener { e -> onResult(false, "فشل التحديث: ${e.message}") }
        } catch (e: Exception) {
            onResult(false, "خطأ في التشفير: ${e.message}")
        }
    }

    /** إيقاف فوري (Kill-Switch) يقطع اتصال المستخدم ويمسح الرابط من السحابة */
    fun revokeClient(deviceId: String, onResult: (Boolean, String) -> Unit) {
        val updates = mapOf<String, Any>(
            "status" to "revoked",
            "encryptedVless" to "",
            "updatedAt" to System.currentTimeMillis()
        )
        clientsRef.child(deviceId).updateChildren(updates)
            .addOnSuccessListener { onResult(true, "تم إيقاف الجهاز وسحب الصلاحية فوراً.") }
            .addOnFailureListener { e -> onResult(false, "فشل الإيقاف: ${e.message}") }
    }

    /** حذف سجل الجهاز نهائياً */
    fun deleteClient(deviceId: String, onResult: (Boolean, String) -> Unit) {
        clientsRef.child(deviceId).removeValue()
            .addOnSuccessListener { onResult(true, "تم حذف الجهاز.") }
            .addOnFailureListener { e -> onResult(false, "فشل الحذف: ${e.message}") }
    }
}

package com.abdullah.vpnclient.data

import android.content.Context
import android.os.Build
import com.abdullah.vpnclient.core.CleanVpnService
import com.abdullah.vpnclient.security.CryptoHelper
import com.abdullah.vpnclient.security.DeviceIdentity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class ClientAccessState(
    val status: String = "loading", // loading, unregistered, pending, approved, revoked, expired
    val decryptedVless: String? = null,
    val expiresAt: Long = 0L,
    val note: String = ""
)

class ClientFirebaseRepository(private val context: Context) {

    private val auth = FirebaseAuth.getInstance()
    private val deviceId = DeviceIdentity.getUniqueDeviceId(context)
    private val clientRef = FirebaseDatabase.getInstance()
        .reference.child("vpn_clients").child(deviceId)

    fun getDeviceId(): String = deviceId

    /** ضمان تسجيل الدخول المجهول قبل أي عملية قراءة أو كتابة */
    private fun ensureAnonymousAuth(
        onSuccess: (String) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val currentUser = auth.currentUser
        if (currentUser != null) {
            onSuccess(currentUser.uid)
            return
        }

        auth.signInAnonymously()
            .addOnSuccessListener { result ->
                val uid = result.user?.uid
                if (uid != null) {
                    onSuccess(uid)
                } else {
                    onFailure("تعذر الحصول على معرّف الجلسة.")
                }
            }
            .addOnFailureListener { e ->
                onFailure("فشل المصادقة المجهولة: ${e.message}")
            }
    }

    /** إرسال طلب تفعيل للأدمن عند الدخول لأول مرة */
    fun requestAccess(userName: String, onResult: (Boolean, String) -> Unit) {
        ensureAnonymousAuth(
            onSuccess = { uid ->
                val requestData = mapOf(
                    "deviceId" to deviceId,
                    "authUid" to uid,
                    "userName" to userName.ifBlank { "مستخدم جديد" },
                    "deviceModel" to DeviceIdentity.getDeviceModelName(),
                    "androidVersion" to Build.VERSION.RELEASE,
                    "status" to "pending",
                    "requestedAt" to System.currentTimeMillis()
                )
                clientRef.setValue(requestData)
                    .addOnSuccessListener { onResult(true, "تم إرسال طلبك للأدمن، بانتظار التفعيل.") }
                    .addOnFailureListener { e -> onResult(false, "تعذر إرسال الطلب: ${e.message}") }
            },
            onFailure = { err ->
                onResult(false, err)
            }
        )
    }

    /** الاستماع اللحظي بعد اكتمال المصادقة المجهولة تلقائياً */
    fun observeAccessState(): Flow<ClientAccessState> = callbackFlow {
        var activeListener: ValueEventListener? = null

        ensureAnonymousAuth(
            onSuccess = {
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        if (!snapshot.exists()) {
                            trySend(ClientAccessState(status = "unregistered"))
                            return
                        }

                        val rawStatus = snapshot.child("status").getValue(String::class.java) ?: "pending"
                        val encrypted = snapshot.child("encryptedVless").getValue(String::class.java) ?: ""
                        val expiresAt = snapshot.child("expiresAt").getValue(Long::class.java) ?: 0L
                        val note = snapshot.child("note").getValue(String::class.java) ?: ""

                        val isExpired = expiresAt > 0L && System.currentTimeMillis() > expiresAt
                        val finalStatus = if (rawStatus == "approved" && isExpired) "expired" else rawStatus

                        val decrypted = if (finalStatus == "approved" && encrypted.isNotEmpty()) {
                            CryptoHelper.decryptForDevice(encrypted, deviceId)
                        } else null

                        trySend(
                            ClientAccessState(
                                status = finalStatus,
                                decryptedVless = decrypted,
                                expiresAt = expiresAt,
                                note = note
                            )
                        )
                    }

                    override fun onCancelled(error: DatabaseError) {
                        CleanVpnService.pushLog("❌ خطأ صلاحيات Firebase: ${error.message}")
                    }
                }

                activeListener = listener
                clientRef.addValueEventListener(listener)
            },
            onFailure = { err ->
                CleanVpnService.pushLog("❌ $err")
                trySend(ClientAccessState(status = "unregistered"))
            }
        )

        awaitClose {
            activeListener?.let { clientRef.removeEventListener(it) }
        }
    }
}

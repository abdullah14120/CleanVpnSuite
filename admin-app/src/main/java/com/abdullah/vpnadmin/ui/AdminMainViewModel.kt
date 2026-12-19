package com.abdullah.vpnadmin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abdullah.vpnadmin.data.AdminClientItem
import com.abdullah.vpnadmin.data.AdminFirebaseRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class AdminMainViewModel : ViewModel() {

    private val repository = AdminFirebaseRepository()

    val adminUid: StateFlow<String?> = repository.observeAdminUid()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _isLoggingIn = MutableStateFlow(false)
    val isLoggingIn: StateFlow<Boolean> = _isLoggingIn

    private val _toastMessage = MutableStateFlow("")
    val toastMessage: StateFlow<String> = _toastMessage

    val selectedFilter = MutableStateFlow("all")

    private val allClients: StateFlow<List<AdminClientItem>> = adminUid
        .flatMapLatest { uid ->
            if (uid == null) {
                flowOf(emptyList())
            } else {
                repository.observeAllClients { err -> _toastMessage.value = err }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredClients: StateFlow<List<AdminClientItem>> = combine(
        allClients,
        selectedFilter
    ) { list, filter ->
        when (filter) {
            "pending" -> list.filter { it.status == "pending" }
            "approved" -> list.filter { it.status == "approved" }
            "revoked" -> list.filter { it.status == "revoked" || it.status == "expired" }
            else -> list
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingCount: StateFlow<Int> = combine(allClients, selectedFilter) { list, _ ->
        list.count { it.status == "pending" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun signIn(email: String, password: String) {
        _isLoggingIn.value = true
        repository.signInAdmin(email, password) { _, msg ->
            _isLoggingIn.value = false
            _toastMessage.value = msg
        }
    }

    fun signOut() {
        repository.signOutAdmin()
        _toastMessage.value = "تم تسجيل الخروج."
    }

    fun clearMessage() {
        _toastMessage.value = ""
    }

    fun approveClient(deviceId: String, vlessUri: String, validDays: Int, note: String) {
        repository.approveAndSendLink(deviceId, vlessUri, validDays, note) { _, msg ->
            _toastMessage.value = msg
        }
    }

    fun revokeClient(deviceId: String) {
        repository.revokeClient(deviceId) { _, msg ->
            _toastMessage.value = msg
        }
    }

    fun deleteClient(deviceId: String) {
        repository.deleteClient(deviceId) { _, msg ->
            _toastMessage.value = msg
        }
    }
}

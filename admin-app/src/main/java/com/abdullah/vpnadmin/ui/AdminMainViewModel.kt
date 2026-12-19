package com.abdullah.vpnadmin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abdullah.vpnadmin.data.AdminClientItem
import com.abdullah.vpnadmin.data.AdminFirebaseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class AdminMainViewModel : ViewModel() {

    private val repository = AdminFirebaseRepository()

    val selectedFilter = MutableStateFlow("all") // all, pending, approved, revoked

    private val allClients: StateFlow<List<AdminClientItem>> = repository
        .observeAllClients()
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

    private val _toastMessage = MutableStateFlow("")
    val toastMessage: StateFlow<String> = _toastMessage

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

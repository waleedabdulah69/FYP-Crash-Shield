package com.example.crash_shield.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.crash_shield.data.model.User
import com.example.crash_shield.data.repository.AuthRepository
import com.example.crash_shield.data.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class DashboardState(
    val user: User? = null,
    val emergencyContactsCount: Int = 0,
    val isLoading: Boolean = false,
    val error: String? = null
)

class DashboardViewModel : ViewModel() {
    private val authRepository = AuthRepository()
    private val userRepository = UserRepository()

    private val _state = MutableStateFlow(DashboardState())
    val state: StateFlow<DashboardState> = _state

    init {
        loadUserData()
        observeEmergencyContacts()
    }

    private fun loadUserData() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            val result = userRepository.getUser()
            result.fold(
                onSuccess = { user ->
                    _state.value = _state.value.copy(
                        user = user,
                        isLoading = false,
                        error = null
                    )
                },
                onFailure = { error ->
                    _state.value = _state.value.copy(
                        isLoading = false,
                        error = error.message
                    )
                }
            )
        }
    }

    private fun observeEmergencyContacts() {
        viewModelScope.launch {
            userRepository.getEmergencyContacts().collect { contacts ->
                _state.value = _state.value.copy(emergencyContactsCount = contacts.size)
            }
        }
    }

    fun signOut() {
        authRepository.signOut()
    }
}

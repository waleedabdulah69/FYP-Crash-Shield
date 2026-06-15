package com.example.crash_shield.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.crash_shield.data.model.RideSettings
import com.example.crash_shield.data.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class SettingsState(
    val settings: RideSettings = RideSettings(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
)

class SettingsViewModel : ViewModel() {
    private val userRepository = UserRepository()

    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state

    init {
        loadSettings()
    }

    private fun loadSettings() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            val result = userRepository.getRideSettings()
            result.fold(
                onSuccess = { settings ->
                    _state.value = _state.value.copy(
                        settings = settings,
                        isLoading = false,
                        error = null
                    )
                },
                onFailure = { error ->
                    _state.value = _state.value.copy(
                        isLoading = false,
                        error = error.message ?: "Failed to load settings"
                    )
                }
            )
        }
    }

    fun updateSettings(settings: RideSettings) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isSaving = true, error = null)
            val result = userRepository.updateRideSettings(settings)
            result.fold(
                onSuccess = {
                    _state.value = _state.value.copy(
                        settings = settings,
                        isSaving = false,
                        successMessage = "Settings saved successfully"
                    )
                },
                onFailure = { error ->
                    _state.value = _state.value.copy(
                        isSaving = false,
                        error = error.message ?: "Failed to save settings"
                    )
                }
            )
        }
    }

    fun clearMessages() {
        _state.value = _state.value.copy(error = null, successMessage = null)
    }
}

package com.example.crash_shield.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.crash_shield.data.model.EmergencyContact
import com.example.crash_shield.data.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class ContactsState(
    val contacts: List<EmergencyContact> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
)

class ContactsViewModel : ViewModel() {
    private val userRepository = UserRepository()

    private val _state = MutableStateFlow(ContactsState())
    val state: StateFlow<ContactsState> = _state

    init {
        loadContacts()
    }

    private fun loadContacts() {
        viewModelScope.launch {
            userRepository.getEmergencyContacts().collect { contacts ->
                _state.value = _state.value.copy(contacts = contacts)
            }
        }
    }

    fun addContact(name: String, phoneNumber: String, relation: String, contactType: String = "WHATSAPP") {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)

            val contact = EmergencyContact(
                name = name,
                phoneNumber = phoneNumber,
                relation = relation,
                contactType = contactType
            )

            val result = userRepository.addEmergencyContact(contact)
            result.fold(
                onSuccess = {
                    _state.value = _state.value.copy(
                        isLoading = false,
                        successMessage = "Contact added successfully",
                        error = null
                    )
                },
                onFailure = { error ->
                    _state.value = _state.value.copy(
                        isLoading = false,
                        error = error.message ?: "Failed to add contact"
                    )
                }
            )
        }
    }

    fun deleteContact(contactId: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            val result = userRepository.deleteEmergencyContact(contactId)
            result.fold(
                onSuccess = {
                    _state.value = _state.value.copy(
                        isLoading = false,
                        successMessage = "Contact deleted successfully"
                    )
                },
                onFailure = { error ->
                    _state.value = _state.value.copy(
                        isLoading = false,
                        error = error.message ?: "Failed to delete contact"
                    )
                }
            )
        }
    }

    fun clearMessages() {
        _state.value = _state.value.copy(error = null, successMessage = null)
    }
}

package com.example.crash_shield.data.service

import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import com.example.crash_shield.data.model.EmergencyContact

class EmergencyAlertService(private val context: Context) {

    fun sendEmergencyAlert(
        contacts: List<EmergencyContact>,
        message: String,
        location: Location?
    ): Result<Unit> {
        return try {
            if (contacts.isEmpty()) throw Exception("No emergency contacts available")

            val locationString = location?.let {
                "\n\n${LocationService.getLocationString(it)}"
            } ?: "\n\nLocation unavailable"

            val fullMessage = "$message$locationString"

            contacts.forEach { contact ->
                when (contact.contactType) {
                    "SMS" -> sendSmsMessage(contact.phoneNumber, fullMessage)
                    else -> sendWhatsAppMessage(contact.phoneNumber, fullMessage)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun sendWhatsAppMessage(phoneNumber: String, message: String) {
        try {
            val formatted = phoneNumber.replace(Regex("[^0-9+]"), "")
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://api.whatsapp.com/send?phone=$formatted&text=${Uri.encode(message)}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            throw Exception("Failed to send WhatsApp message: ${e.message}")
        }
    }

    fun sendSmsMessage(phoneNumber: String, message: String) {
        try {
            val formatted = phoneNumber.replace(Regex("[^0-9+]"), "")
            val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            // divideMessage handles the 160-char SMS limit automatically
            val parts = smsManager.divideMessage(message)
            smsManager.sendMultipartTextMessage(formatted, null, parts, null, null)
        } catch (e: Exception) {
            throw Exception("Failed to send SMS: ${e.message}")
        }
    }

    fun sendTestAlert(contact: EmergencyContact, message: String): Result<Unit> {
        return try {
            when (contact.contactType) {
                "SMS" -> sendSmsMessage(contact.phoneNumber, message)
                else -> sendWhatsAppMessage(contact.phoneNumber, message)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

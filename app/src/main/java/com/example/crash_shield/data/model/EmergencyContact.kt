package com.example.crash_shield.data.model

data class EmergencyContact(
    val id: String = "",
    val name: String = "",
    val phoneNumber: String = "",
    val relation: String = "",
    val contactType: String = "WHATSAPP",  // "WHATSAPP" or "SMS"
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toMap(): Map<String, Any> {
        return mapOf(
            "id" to id,
            "name" to name,
            "phoneNumber" to phoneNumber,
            "relation" to relation,
            "contactType" to contactType,
            "createdAt" to createdAt
        )
    }

    companion object {
        fun fromMap(map: Map<String, Any>): EmergencyContact {
            return EmergencyContact(
                id = map["id"] as? String ?: "",
                name = map["name"] as? String ?: "",
                phoneNumber = map["phoneNumber"] as? String ?: "",
                relation = map["relation"] as? String ?: "",
                contactType = map["contactType"] as? String ?: "WHATSAPP",
                createdAt = map["createdAt"] as? Long ?: System.currentTimeMillis()
            )
        }
    }
}

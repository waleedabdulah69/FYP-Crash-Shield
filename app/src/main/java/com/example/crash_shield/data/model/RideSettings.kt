package com.example.crash_shield.data.model

data class RideSettings(
    val maxTemperature: Float = 45.0f, // Celsius (for Pakistan climate)
    val maxRideDuration: Long = 30, // Minutes
    val customMessage: String = "🚨 EMERGENCY ALERT 🚨\nI've been in an accident while riding. Please check on me immediately!\n\nMy Location:",
    val temperatureCheckInterval: Long = 30000, // 30 seconds
    val fallDetectionEnabled: Boolean = true
) {
    fun toMap(): Map<String, Any> {
        return mapOf(
            "maxTemperature" to maxTemperature,
            "maxRideDuration" to maxRideDuration,
            "customMessage" to customMessage,
            "temperatureCheckInterval" to temperatureCheckInterval,
            "fallDetectionEnabled" to fallDetectionEnabled
        )
    }

    companion object {
        fun fromMap(map: Map<String, Any>): RideSettings {
            return RideSettings(
                maxTemperature = (map["maxTemperature"] as? Number)?.toFloat() ?: 45.0f,
                maxRideDuration = (map["maxRideDuration"] as? Number)?.toLong() ?: 30,
                customMessage = map["customMessage"] as? String ?: "Emergency! I need help. My location:",
                temperatureCheckInterval = (map["temperatureCheckInterval"] as? Number)?.toLong() ?: 30000,
                fallDetectionEnabled = map["fallDetectionEnabled"] as? Boolean ?: true
            )
        }
    }
}

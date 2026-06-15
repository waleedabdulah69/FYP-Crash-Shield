package com.example.crash_shield.data.model

data class RideSession(
    val id: String = "",
    val userId: String = "",
    val startTime: Long = System.currentTimeMillis(),
    val endTime: Long? = null,
    val startLocation: LocationData? = null,
    val endLocation: LocationData? = null,
    val maxTemperatureRecorded: Float = 0f,
    val totalDuration: Long = 0, // In milliseconds
    val fallDetected: Boolean = false,
    val emergencyTriggered: Boolean = false
) {
    fun toMap(): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "id" to id,
            "userId" to userId,
            "startTime" to startTime,
            "maxTemperatureRecorded" to maxTemperatureRecorded,
            "totalDuration" to totalDuration,
            "fallDetected" to fallDetected,
            "emergencyTriggered" to emergencyTriggered
        )
        endTime?.let { map["endTime"] = it }
        startLocation?.let { map["startLocation"] = it.toMap() }
        endLocation?.let { map["endLocation"] = it.toMap() }
        return map
    }

    companion object {
        fun fromMap(map: Map<String, Any>): RideSession {
            return RideSession(
                id = map["id"] as? String ?: "",
                userId = map["userId"] as? String ?: "",
                startTime = map["startTime"] as? Long ?: System.currentTimeMillis(),
                endTime = map["endTime"] as? Long,
                startLocation = (map["startLocation"] as? Map<String, Any>)?.let { LocationData.fromMap(it) },
                endLocation = (map["endLocation"] as? Map<String, Any>)?.let { LocationData.fromMap(it) },
                maxTemperatureRecorded = (map["maxTemperatureRecorded"] as? Number)?.toFloat() ?: 0f,
                totalDuration = (map["totalDuration"] as? Number)?.toLong() ?: 0,
                fallDetected = map["fallDetected"] as? Boolean ?: false,
                emergencyTriggered = map["emergencyTriggered"] as? Boolean ?: false
            )
        }
    }
}

data class LocationData(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toMap(): Map<String, Any> {
        return mapOf(
            "latitude" to latitude,
            "longitude" to longitude,
            "timestamp" to timestamp
        )
    }

    companion object {
        fun fromMap(map: Map<String, Any>): LocationData {
            return LocationData(
                latitude = (map["latitude"] as? Number)?.toDouble() ?: 0.0,
                longitude = (map["longitude"] as? Number)?.toDouble() ?: 0.0,
                timestamp = map["timestamp"] as? Long ?: System.currentTimeMillis()
            )
        }
    }
}

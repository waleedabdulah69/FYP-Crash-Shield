package com.example.crash_shield.data.repository

import com.example.crash_shield.data.model.EmergencyContact
import com.example.crash_shield.data.model.RideSettings
import com.example.crash_shield.data.model.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class UserRepository {
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()

    private val currentUserId: String?
        get() = auth.currentUser?.uid

    suspend fun getUser(): Result<User?> {
        return try {
            val userId = currentUserId ?: throw Exception("User not logged in")
            val doc = firestore.collection("users").document(userId).get().await()
            if (doc.exists()) {
                Result.success(User.fromMap(doc.data ?: emptyMap()))
            } else {
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateUser(user: User): Result<Unit> {
        return try {
            val userId = currentUserId ?: throw Exception("User not logged in")
            firestore.collection("users").document(userId).set(user.toMap()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Emergency Contacts
    fun getEmergencyContacts(): Flow<List<EmergencyContact>> = callbackFlow {
        val userId = currentUserId ?: run {
            close()
            return@callbackFlow
        }

        val listener = firestore.collection("users")
            .document(userId)
            .collection("emergencyContacts")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }

                val contacts = snapshot?.documents?.mapNotNull { doc ->
                    EmergencyContact.fromMap(doc.data ?: emptyMap())
                } ?: emptyList()

                trySend(contacts)
            }

        awaitClose { listener.remove() }
    }

    suspend fun addEmergencyContact(contact: EmergencyContact): Result<Unit> {
        return try {
            val userId = currentUserId ?: throw Exception("User not logged in")
            val contactWithId = contact.copy(id = UUID.randomUUID().toString())

            firestore.collection("users")
                .document(userId)
                .collection("emergencyContacts")
                .document(contactWithId.id)
                .set(contactWithId.toMap())
                .await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteEmergencyContact(contactId: String): Result<Unit> {
        return try {
            val userId = currentUserId ?: throw Exception("User not logged in")
            firestore.collection("users")
                .document(userId)
                .collection("emergencyContacts")
                .document(contactId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Ride Settings
    suspend fun getRideSettings(): Result<RideSettings> {
        return try {
            val userId = currentUserId ?: throw Exception("User not logged in")
            val doc = firestore.collection("users")
                .document(userId)
                .collection("settings")
                .document("rideSettings")
                .get()
                .await()

            val settings = if (doc.exists()) {
                RideSettings.fromMap(doc.data ?: emptyMap())
            } else {
                RideSettings()
            }

            Result.success(settings)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateRideSettings(settings: RideSettings): Result<Unit> {
        return try {
            val userId = currentUserId ?: throw Exception("User not logged in")
            firestore.collection("users")
                .document(userId)
                .collection("settings")
                .document("rideSettings")
                .set(settings.toMap())
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

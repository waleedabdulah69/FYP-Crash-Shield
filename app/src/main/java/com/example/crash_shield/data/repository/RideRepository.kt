package com.example.crash_shield.data.repository

import com.example.crash_shield.data.model.RideSession
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class RideRepository {
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()

    private val currentUserId: String?
        get() = auth.currentUser?.uid

    suspend fun startRide(session: RideSession): Result<String> {
        return try {
            val userId = currentUserId ?: throw Exception("User not logged in")
            val sessionWithUserId = session.copy(userId = userId)

            val docRef = firestore.collection("rideSessions")
                .add(sessionWithUserId.toMap())
                .await()

            Result.success(docRef.id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateRide(sessionId: String, session: RideSession): Result<Unit> {
        return try {
            firestore.collection("rideSessions")
                .document(sessionId)
                .set(session.toMap())
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun endRide(sessionId: String, session: RideSession): Result<Unit> {
        return try {
            val endedSession = session.copy(
                endTime = System.currentTimeMillis(),
                totalDuration = System.currentTimeMillis() - session.startTime
            )

            firestore.collection("rideSessions")
                .document(sessionId)
                .set(endedSession.toMap())
                .await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getRideSessions(): Result<List<RideSession>> {
        return try {
            val userId = currentUserId ?: throw Exception("User not logged in")
            val snapshot = firestore.collection("rideSessions")
                .whereEqualTo("userId", userId)
                .get()
                .await()

            val sessions = snapshot.documents.mapNotNull { doc ->
                RideSession.fromMap(doc.data ?: emptyMap()).copy(id = doc.id)
            }

            Result.success(sessions)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Manages the signed-in user's mandatory account username in `/userProfiles/{uid}`.
 * Username validation mirrors `isValidUsername()` in `firestore.rules`.
 */
class UserProfileRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    fun observeUserProfile(uid: String): Flow<UserProfileEntity?> = callbackFlow {
        if (uid.isBlank()) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val docPath = "$COL_USER_PROFILES/$uid"
        val registration = db.collection(COL_USER_PROFILES)
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser != null &&
                        error.code != FirebaseFirestoreException.Code.PERMISSION_DENIED
                    ) {
                        handleFirestoreError(error, OperationType.GET, docPath)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot == null || !snapshot.exists()) {
                    trySend(null)
                } else {
                    val entity = snapshot.toObject(
                        UserProfileEntity::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    trySend(entity)
                }
            }
        awaitClose { registration.remove() }
    }

    suspend fun saveUsername(rawUsername: String): Result<String> {
        val cleaned = normalizeUsername(rawUsername)
        if (!isValidUsername(cleaned)) {
            return Result.failure(
                IllegalArgumentException(
                    "Username must be $MIN_USERNAME_LENGTH–$MAX_USERNAME_LENGTH characters (letters, numbers, spaces, '.', '_', or '-')"
                )
            )
        }
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("User must be signed in"))
        val email = AdminRepository.normalizeEmail(user.email.orEmpty())
        if (!AdminRepository.isValidEmail(email)) {
            return Result.failure(IllegalStateException("Verified email is required"))
        }

        val docRef = db.collection(COL_USER_PROFILES).document(user.uid)
        val docPath = "$COL_USER_PROFILES/${user.uid}"
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "username" to cleaned,
                        "usernameLower" to cleaned.lowercase(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "uid" to user.uid,
                        "email" to email,
                        "username" to cleaned,
                        "usernameLower" to cleaned.lowercase(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(cleaned)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val COL_USER_PROFILES = "userProfiles"
        const val MIN_USERNAME_LENGTH = 3
        const val MAX_USERNAME_LENGTH = 30

        private val USERNAME_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._ \\-]{1,28}[a-zA-Z0-9]$")
        private val MULTI_SPACE_REGEX = Regex("\\s+")

        fun normalizeUsername(raw: String): String =
            raw.trim().replace(MULTI_SPACE_REGEX, " ")

        fun isValidUsername(raw: String): Boolean {
            val normalized = normalizeUsername(raw)
            return normalized.length in MIN_USERNAME_LENGTH..MAX_USERNAME_LENGTH &&
                USERNAME_REGEX.matches(normalized)
        }
    }
}

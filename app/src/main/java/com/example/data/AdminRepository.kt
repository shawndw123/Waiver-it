package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AdminCodeUpdateResult {
    data object Success : AdminCodeUpdateResult
    data object InvalidNewCode : AdminCodeUpdateResult
    data object IncorrectCurrentCode : AdminCodeUpdateResult
    data class Error(val message: String) : AdminCodeUpdateResult
}

sealed interface AdminManageResult {
    data object Success : AdminManageResult
    data object InvalidEmail : AdminManageResult
    data object AlreadyAdmin : AdminManageResult
    data object CannotRemoveLastAdmin : AdminManageResult
    data object CannotTransferToSelf : AdminManageResult
    data class Error(val message: String) : AdminManageResult
}

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireVerifiedEmail(): String {
        val email = auth.currentUser?.email?.trim()?.lowercase()
        if (email.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with a verified Google account.")
        }
        return email
    }

    fun observeEnterpriseStatus(): Flow<EnterpriseStatus?> {
        val path = "$COL_ENTERPRISE/$DOC_STATUS"
        return db.collection(COL_ENTERPRISE)
            .document(DOC_STATUS)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) {
                    null
                } else {
                    snapshot.toObject(
                        EnterpriseStatus::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
            .catch { error ->
                logIfStillSignedIn(error, OperationType.GET, path)
                throw error
            }
    }

    fun observeIsAdmin(emailLower: String): Flow<Boolean> {
        val normalized = normalizeEmail(emailLower)
        val path = "$COL_ADMINS/$normalized"
        return db.collection(COL_ADMINS)
            .document(normalized)
            .snapshots()
            .map { snapshot -> snapshot.exists() }
            .catch { error ->
                logIfStillSignedIn(error, OperationType.GET, path)
                throw error
            }
    }

    fun observeAdmins(): Flow<List<AdminAccount>> {
        val path = COL_ADMINS
        return db.collection(COL_ADMINS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    AdminAccount::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<AdminAccount> { it.primaryAdmin }
                        .thenBy { it.email }
                )
            }
            .catch { error ->
                logIfStillSignedIn(error, OperationType.LIST, path)
                throw error
            }
    }

    suspend fun bootstrapEnterpriseAdmin(
        displayName: String,
        adminAccessCode: String
    ): Result<Unit> {
        val trimmedCode = adminAccessCode.trim()
        if (trimmedCode.length < MIN_ADMIN_CODE_LENGTH) {
            return Result.failure(IllegalArgumentException("Admin access code must be at least $MIN_ADMIN_CODE_LENGTH characters"))
        }
        val path = "$COL_ENTERPRISE/$DOC_STATUS"
        return try {
            val email = requireVerifiedEmail()
            if (!isValidEmail(email)) {
                return Result.failure(IllegalArgumentException("Signed-in account does not have a valid email"))
            }
            val hashed = withContext(Dispatchers.Default) {
                PasscodeHasher.hash(trimmedCode)
            }
            val cleanName = displayName.trim().take(100)

            val batch = db.batch()
            val statusRef = db.collection(COL_ENTERPRISE).document(DOC_STATUS)
            val securityRef = db.collection(COL_ENTERPRISE).document(DOC_ADMIN_SECURITY)
            val adminRef = db.collection(COL_ADMINS).document(email)

            batch.set(
                statusRef,
                mapOf(
                    "configured" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                securityRef,
                mapOf(
                    "accessCodeHash" to hashed.hashHex,
                    "accessCodeSalt" to hashed.saltHex,
                    "updatedByEmail" to email,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val adminPayload = buildMap<String, Any> {
                put("email", email)
                if (cleanName.isNotEmpty()) {
                    put("displayName", cleanName)
                }
                put("primaryAdmin", true)
                put("addedByEmail", email)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(adminRef, adminPayload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyAdminAccessCode(candidateCode: String): Result<Boolean> {
        val trimmed = candidateCode.trim()
        if (trimmed.isEmpty()) return Result.success(false)
        val path = "$COL_ENTERPRISE/$DOC_ADMIN_SECURITY"
        return try {
            requireVerifiedEmail()
            val doc = db.collection(COL_ENTERPRISE)
                .document(DOC_ADMIN_SECURITY)
                .get()
                .await()
            val config = doc.toObject(
                AdminSecurityConfig::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.success(false)
            val valid = withContext(Dispatchers.Default) {
                PasscodeHasher.verify(trimmed, config.accessCodeHash, config.accessCodeSalt)
            }
            Result.success(valid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun updateAdminAccessCode(
        currentCode: String,
        newCode: String
    ): AdminCodeUpdateResult {
        val trimmedCurrent = currentCode.trim()
        val trimmedNew = newCode.trim()
        if (trimmedNew.length < MIN_ADMIN_CODE_LENGTH) {
            return AdminCodeUpdateResult.InvalidNewCode
        }
        val path = "$COL_ENTERPRISE/$DOC_ADMIN_SECURITY"
        return try {
            val actorEmail = requireVerifiedEmail()
            val verified = verifyAdminAccessCode(trimmedCurrent).getOrElse { err ->
                return AdminCodeUpdateResult.Error(err.localizedMessage ?: "Failed to verify current access code")
            }
            if (!verified) {
                return AdminCodeUpdateResult.IncorrectCurrentCode
            }
            val hashed = withContext(Dispatchers.Default) {
                PasscodeHasher.hash(trimmedNew)
            }
            db.collection(COL_ENTERPRISE)
                .document(DOC_ADMIN_SECURITY)
                .update(
                    mapOf(
                        "accessCodeHash" to hashed.hashHex,
                        "accessCodeSalt" to hashed.saltHex,
                        "updatedByEmail" to actorEmail,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            AdminCodeUpdateResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            AdminCodeUpdateResult.Error(e.localizedMessage ?: "Failed to update access code")
        }
    }

    suspend fun addAdmin(
        targetEmailRaw: String,
        displayName: String = ""
    ): AdminManageResult {
        val normalizedTarget = normalizeEmail(targetEmailRaw)
        if (!isValidEmail(normalizedTarget)) {
            return AdminManageResult.InvalidEmail
        }
        val path = "$COL_ADMINS/$normalizedTarget"
        return try {
            val actorEmail = requireVerifiedEmail()
            val targetRef = db.collection(COL_ADMINS).document(normalizedTarget)
            val existing = targetRef.get().await()
            if (existing.exists()) {
                return AdminManageResult.AlreadyAdmin
            }
            val cleanName = displayName.trim().take(100)
            val payload = buildMap<String, Any> {
                put("email", normalizedTarget)
                if (cleanName.isNotEmpty()) {
                    put("displayName", cleanName)
                }
                put("primaryAdmin", false)
                put("addedByEmail", actorEmail)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            targetRef.set(payload).await()
            AdminManageResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            AdminManageResult.Error(e.localizedMessage ?: "Failed to add admin")
        }
    }

    suspend fun removeAdmin(targetEmailRaw: String): AdminManageResult {
        val normalizedTarget = normalizeEmail(targetEmailRaw)
        if (!isValidEmail(normalizedTarget)) {
            return AdminManageResult.InvalidEmail
        }
        val path = "$COL_ADMINS/$normalizedTarget"
        return try {
            requireVerifiedEmail()
            val allAdmins = db.collection(COL_ADMINS).get().await().documents
            if (allAdmins.size <= 1) {
                return AdminManageResult.CannotRemoveLastAdmin
            }
            db.collection(COL_ADMINS).document(normalizedTarget).delete().await()
            AdminManageResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            AdminManageResult.Error(e.localizedMessage ?: "Failed to remove admin")
        }
    }

    suspend fun transferAdminTo(
        newAdminEmailRaw: String,
        newDisplayName: String = ""
    ): AdminManageResult {
        val normalizedNew = normalizeEmail(newAdminEmailRaw)
        if (!isValidEmail(normalizedNew)) {
            return AdminManageResult.InvalidEmail
        }
        val path = "$COL_ADMINS/$normalizedNew"
        return try {
            val currentEmail = requireVerifiedEmail()
            if (normalizedNew == currentEmail) {
                return AdminManageResult.CannotTransferToSelf
            }
            val newRef = db.collection(COL_ADMINS).document(normalizedNew)
            val currentRef = db.collection(COL_ADMINS).document(currentEmail)
            val existingNew = newRef.get().await()
            val cleanName = newDisplayName.trim().take(100)

            val batch = db.batch()
            if (existingNew.exists()) {
                val updates = buildMap<String, Any> {
                    put("primaryAdmin", true)
                    if (cleanName.isNotEmpty()) {
                        put("displayName", cleanName)
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.update(newRef, updates)
            } else {
                val payload = buildMap<String, Any> {
                    put("email", normalizedNew)
                    if (cleanName.isNotEmpty()) {
                        put("displayName", cleanName)
                    }
                    put("primaryAdmin", true)
                    put("addedByEmail", currentEmail)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(newRef, payload)
            }
            batch.delete(currentRef)
            batch.commit().await()
            AdminManageResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            AdminManageResult.Error(e.localizedMessage ?: "Failed to transfer admin role")
        }
    }

    private fun logIfStillSignedIn(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        if (auth.currentUser != null) {
            handleFirestoreError(firestoreError ?: error, op, path)
        }
    }

    companion object {
        const val MIN_ADMIN_CODE_LENGTH = 6
        const val COL_ENTERPRISE = "enterprise"
        const val DOC_STATUS = "status"
        const val DOC_ADMIN_SECURITY = "admin_security"
        const val COL_ADMINS = "admins"

        private val EMAIL_REGEX = Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$")

        fun normalizeEmail(raw: String): String = raw.trim().lowercase()

        fun isValidEmail(raw: String): Boolean {
            val normalized = normalizeEmail(raw)
            return normalized.length in 3..254 && EMAIL_REGEX.matches(normalized)
        }
    }
}

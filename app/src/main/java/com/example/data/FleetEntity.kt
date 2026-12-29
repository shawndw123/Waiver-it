package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FleetEntity(
    @DocumentId val id: String = "",
    val name: String = "",
    val nameLower: String = "",
    val passcodeHash: String = "",
    val passcodeSalt: String = "",
    val assignedEmails: List<String> = emptyList(),
    val fleetAdminEmails: List<String> = emptyList(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val hasPasscode: Boolean
        get() = passcodeHash.isNotBlank() && passcodeSalt.isNotBlank()

    fun hasFleetAdmin(email: String): Boolean {
        val normalized = AdminRepository.normalizeEmail(email)
        return normalized.isNotBlank() &&
            fleetAdminEmails.any { it.equals(normalized, ignoreCase = true) }
    }
}

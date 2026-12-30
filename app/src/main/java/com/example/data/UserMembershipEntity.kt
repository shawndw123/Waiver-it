package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

/**
 * Firestore document under `/userMemberships/{email}` tracking a Google account's assigned
 * fleets and Fleet Admin fleets to enforce role-based fleet caps (1 fleet max for regular
 * members, 3 fleets max for Fleet Admins, unlimited for Enterprise Admins).
 */
@Keep
@IgnoreExtraProperties
data class UserMembershipEntity(
    @DocumentId val id: String = "",
    val email: String = "",
    val memberFleetIds: List<String> = emptyList(),
    val adminFleetIds: List<String> = emptyList(),
    val updatedAt: Timestamp? = null
)

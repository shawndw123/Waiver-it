package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WaiverCategory(val storageKey: String) {
    MINOR_DENT("MINOR_DENT"),
    PAINT_SCUFF("PAINT_SCUFF"),
    INTERIOR_WEAR("INTERIOR_WEAR"),
    GLASS_CHIP("GLASS_CHIP"),
    TRIM_DECAL("TRIM_DECAL"),
    OTHER("OTHER");

    companion object {
        fun fromKey(key: String): WaiverCategory =
            entries.firstOrNull { it.storageKey == key } ?: OTHER
    }
}

@Keep
@IgnoreExtraProperties
data class WaiverItemEntity(
    @DocumentId val id: String = "",
    val vehicleId: String = "",
    val fleetId: String = "",
    val assignedEmails: List<String> = emptyList(),
    val category: String = WaiverCategory.MINOR_DENT.storageKey,
    val areaLocation: String = "",
    val description: String = "",
    val safetyVerified: Boolean = true,
    val resolved: Boolean = false,
    val createdByUid: String = "",
    val createdByUsername: String = "",
    @ServerTimestamp val recordedAt: Timestamp? = null,
    val resolvedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val isResolved: Boolean
        get() = resolved

    @get:Exclude
    val recordedAtMillis: Long
        get() = recordedAt?.toDate()?.time ?: System.currentTimeMillis()

    @get:Exclude
    val resolvedAtMillis: Long?
        get() = resolvedAt?.toDate()?.time
}

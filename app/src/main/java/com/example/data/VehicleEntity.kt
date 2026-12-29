package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class VehicleEntity(
    @DocumentId val id: String = "",
    val fleetId: String = "",
    val assignedEmails: List<String> = emptyList(),
    val registrationNumber: String = "",
    val serialNumber: String = "",
    val make: String = "",
    val model: String = "",
    val year: Long = 2024L,
    val qrCode: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val yearInt: Int
        get() = year.toInt()
}

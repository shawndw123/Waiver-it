package com.example.data

import com.google.firebase.Timestamp

data class VehicleWithWaivers(
    val vehicle: VehicleEntity,
    val waiverItems: List<WaiverItemEntity>
) {
    val activeWaivers: List<WaiverItemEntity>
        get() = waiverItems
            .filter { !it.resolved }
            .sortedByDescending { it.recordedAt ?: Timestamp(0, 0) }

    val resolvedWaivers: List<WaiverItemEntity>
        get() = waiverItems
            .filter { it.resolved }
            .sortedByDescending { it.resolvedAt ?: it.recordedAt ?: Timestamp(0, 0) }

    val activeWaiverCount: Int
        get() = waiverItems.count { !it.resolved }

    val resolvedWaiverCount: Int
        get() = waiverItems.count { it.resolved }

    val latestActiveWaiver: WaiverItemEntity?
        get() = activeWaivers.firstOrNull()
}

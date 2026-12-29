package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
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

sealed interface FleetSaveResult {
    data class Success(val fleetId: String) : FleetSaveResult
    data object DuplicateName : FleetSaveResult
    data object InvalidPasscode : FleetSaveResult
    data object IncorrectCurrentPasscode : FleetSaveResult
    data class Error(val message: String) : FleetSaveResult
}

sealed interface VehicleSaveResult {
    data class Success(val vehicleId: String) : VehicleSaveResult
    data object DuplicateRegistration : VehicleSaveResult
    data object DuplicateQrCode : VehicleSaveResult
    data object FleetLocked : VehicleSaveResult
    data class Error(val message: String) : VehicleSaveResult
}

data class SeedExampleResult(
    val fleetsAdded: Int,
    val vehiclesAdded: Int,
    val waiversAdded: Int
) {
    val totalAdded: Int
        get() = fleetsAdded + vehiclesAdded + waiversAdded
}

class FleetRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeFleets(
        userEmailLower: String,
        includeAllForAdmin: Boolean
    ): Flow<List<FleetEntity>> {
        val query = if (includeAllForAdmin) {
            db.collection(COL_FLEETS)
        } else {
            db.collection(COL_FLEETS)
                .whereArrayContains("assignedEmails", AdminRepository.normalizeEmail(userEmailLower))
        }
        return query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FleetEntity::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.name.lowercase() }
            }
            .catch { error ->
                logIfStillSignedIn(error, OperationType.LIST, COL_FLEETS)
                throw error
            }
    }

    fun observeVehicles(
        userEmailLower: String,
        includeAllForAdmin: Boolean
    ): Flow<List<VehicleEntity>> {
        val query = if (includeAllForAdmin) {
            db.collection(COL_VEHICLES)
        } else {
            db.collection(COL_VEHICLES)
                .whereArrayContains("assignedEmails", AdminRepository.normalizeEmail(userEmailLower))
        }
        return query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    VehicleEntity::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.registrationNumber }
            }
            .catch { error ->
                logIfStillSignedIn(error, OperationType.LIST, COL_VEHICLES)
                throw error
            }
    }

    fun observeWaiverItems(
        userEmailLower: String,
        includeAllForAdmin: Boolean
    ): Flow<List<WaiverItemEntity>> {
        val query = if (includeAllForAdmin) {
            db.collection(COL_WAIVER_ITEMS)
        } else {
            db.collection(COL_WAIVER_ITEMS)
                .whereArrayContains("assignedEmails", AdminRepository.normalizeEmail(userEmailLower))
        }
        return query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    WaiverItemEntity::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                logIfStillSignedIn(error, OperationType.LIST, COL_WAIVER_ITEMS)
                throw error
            }
    }

    suspend fun verifyFleetPasscode(fleet: FleetEntity, candidatePasscode: String): Boolean {
        if (!fleet.hasPasscode) return true
        return withContext(Dispatchers.Default) {
            PasscodeHasher.verify(
                passcode = candidatePasscode.trim(),
                expectedHashHex = fleet.passcodeHash,
                saltHex = fleet.passcodeSalt
            )
        }
    }

    suspend fun createFleet(
        name: String,
        passcode: String,
        assignedEmails: List<String>,
        fleetAdminEmails: List<String> = emptyList(),
        existingFleets: List<FleetEntity>
    ): FleetSaveResult {
        val trimmedName = name.trim().take(80)
        val trimmedPasscode = passcode.trim()
        if (trimmedName.isEmpty()) return FleetSaveResult.DuplicateName
        if (trimmedPasscode.length < MIN_PASSCODE_LENGTH) return FleetSaveResult.InvalidPasscode

        val lowerName = trimmedName.lowercase()
        if (existingFleets.any { it.nameLower == lowerName || it.name.equals(trimmedName, ignoreCase = true) }) {
            return FleetSaveResult.DuplicateName
        }

        val (normalizedMembers, normalizedFleetAdmins) = mergeMembersAndFleetAdmins(
            assignedEmails = assignedEmails,
            fleetAdminEmails = fleetAdminEmails
        )
        var docPath = COL_FLEETS
        return try {
            val uid = requireUserId()
            val hashed = withContext(Dispatchers.Default) {
                PasscodeHasher.hash(trimmedPasscode)
            }
            val docRef = db.collection(COL_FLEETS).document()
            docPath = docRef.path
            val payload = mapOf(
                "name" to trimmedName,
                "nameLower" to lowerName,
                "passcodeHash" to hashed.hashHex,
                "passcodeSalt" to hashed.saltHex,
                "assignedEmails" to normalizedMembers,
                "fleetAdminEmails" to normalizedFleetAdmins,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            FleetSaveResult.Success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            FleetSaveResult.Error(e.localizedMessage ?: "Failed to create fleet")
        }
    }

    suspend fun updateFleet(
        existingFleet: FleetEntity,
        newName: String,
        currentPasscode: String?,
        newPasscode: String?,
        newAssignedEmails: List<String>?,
        newFleetAdminEmails: List<String>? = null,
        isAdminUnlocked: Boolean,
        callerEmailLower: String,
        existingFleets: List<FleetEntity>
    ): FleetSaveResult {
        val trimmedName = newName.trim().take(80)
        if (trimmedName.isEmpty()) return FleetSaveResult.DuplicateName

        val lowerName = trimmedName.lowercase()
        val duplicate = existingFleets.any {
            it.id != existingFleet.id &&
                (it.nameLower == lowerName || it.name.equals(trimmedName, ignoreCase = true))
        }
        if (duplicate) return FleetSaveResult.DuplicateName

        var nextHash = existingFleet.passcodeHash
        var nextSalt = existingFleet.passcodeSalt
        val trimmedNewPasscode = newPasscode?.trim().orEmpty()
        var passcodeChanged = false

        if (trimmedNewPasscode.isNotEmpty()) {
            if (trimmedNewPasscode.length < MIN_PASSCODE_LENGTH) {
                return FleetSaveResult.InvalidPasscode
            }
            if (existingFleet.hasPasscode && !isAdminUnlocked) {
                val verified = withContext(Dispatchers.Default) {
                    PasscodeHasher.verify(
                        passcode = currentPasscode?.trim().orEmpty(),
                        expectedHashHex = existingFleet.passcodeHash,
                        saltHex = existingFleet.passcodeSalt
                    )
                }
                if (!verified) {
                    return FleetSaveResult.IncorrectCurrentPasscode
                }
            } else if (existingFleet.hasPasscode && !currentPasscode.isNullOrBlank()) {
                val verified = withContext(Dispatchers.Default) {
                    PasscodeHasher.verify(
                        passcode = currentPasscode.trim(),
                        expectedHashHex = existingFleet.passcodeHash,
                        saltHex = existingFleet.passcodeSalt
                    )
                }
                if (!verified) {
                    return FleetSaveResult.IncorrectCurrentPasscode
                }
            }
            val hashed = withContext(Dispatchers.Default) {
                PasscodeHasher.hash(trimmedNewPasscode)
            }
            nextHash = hashed.hashHex
            nextSalt = hashed.saltHex
            passcodeChanged = true
        }

        val docPath = "$COL_FLEETS/${existingFleet.id}"
        return try {
            requireUserId()
            val mergedPair = if (isAdminUnlocked && (newAssignedEmails != null || newFleetAdminEmails != null)) {
                mergeMembersAndFleetAdmins(
                    assignedEmails = newAssignedEmails ?: existingFleet.assignedEmails,
                    fleetAdminEmails = newFleetAdminEmails ?: existingFleet.fleetAdminEmails
                )
            } else {
                null
            }
            val finalMembers = mergedPair?.first
            val finalFleetAdmins = mergedPair?.second
            val assignmentsChanged = finalMembers != null && finalMembers != existingFleet.assignedEmails
            val fleetAdminsChanged = finalFleetAdmins != null && finalFleetAdmins != existingFleet.fleetAdminEmails

            val fleetUpdates = buildMap<String, Any> {
                put("name", trimmedName)
                put("nameLower", lowerName)
                if (passcodeChanged) {
                    put("passcodeHash", nextHash)
                    put("passcodeSalt", nextSalt)
                }
                if (assignmentsChanged && finalMembers != null) {
                    put("assignedEmails", finalMembers)
                }
                if (fleetAdminsChanged && finalFleetAdmins != null) {
                    put("fleetAdminEmails", finalFleetAdmins)
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }

            if (assignmentsChanged && finalMembers != null) {
                syncFleetAndChildrenAssignments(
                    fleetId = existingFleet.id,
                    fleetUpdates = fleetUpdates,
                    assignedEmails = finalMembers,
                    isEnterpriseAdmin = isAdminUnlocked,
                    callerEmailLower = callerEmailLower
                )
            } else {
                db.collection(COL_FLEETS)
                    .document(existingFleet.id)
                    .update(fleetUpdates)
                    .await()
            }

            FleetSaveResult.Success(existingFleet.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            FleetSaveResult.Error(e.localizedMessage ?: "Failed to update fleet")
        }
    }

    suspend fun updateFleetMembers(
        fleet: FleetEntity,
        assignedEmails: List<String>,
        fleetAdminEmails: List<String>?,
        isEnterpriseAdmin: Boolean,
        callerEmailLower: String
    ): Result<Unit> {
        val docPath = "$COL_FLEETS/${fleet.id}"
        return try {
            requireUserId()
            val effectiveFleetAdmins = if (isEnterpriseAdmin && fleetAdminEmails != null) {
                fleetAdminEmails
            } else {
                fleet.fleetAdminEmails
            }
            val (finalMembers, finalFleetAdmins) = mergeMembersAndFleetAdmins(
                assignedEmails = assignedEmails,
                fleetAdminEmails = effectiveFleetAdmins
            )

            val fleetUpdates = buildMap<String, Any> {
                put("assignedEmails", finalMembers)
                if (isEnterpriseAdmin && fleetAdminEmails != null) {
                    put("fleetAdminEmails", finalFleetAdmins)
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }

            syncFleetAndChildrenAssignments(
                fleetId = fleet.id,
                fleetUpdates = fleetUpdates,
                assignedEmails = finalMembers,
                isEnterpriseAdmin = isEnterpriseAdmin,
                callerEmailLower = callerEmailLower
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun syncFleetAndChildrenAssignments(
        fleetId: String,
        fleetUpdates: Map<String, Any>,
        assignedEmails: List<String>,
        isEnterpriseAdmin: Boolean,
        callerEmailLower: String
    ) {
        val normalizedCaller = AdminRepository.normalizeEmail(callerEmailLower)
        // Use single-field queries only (no composite indexes required):
        // - Enterprise Admins query by fleetId (allowed by isAdmin())
        // - Fleet Admins query by assignedEmails array-contains (allowed by membership rule) and filter fleetId in Kotlin
        val vehicleDocs = if (isEnterpriseAdmin) {
            db.collection(COL_VEHICLES)
                .whereEqualTo("fleetId", fleetId)
                .get()
                .await()
                .documents
        } else {
            db.collection(COL_VEHICLES)
                .whereArrayContains("assignedEmails", normalizedCaller)
                .get()
                .await()
                .documents
                .filter { it.getString("fleetId") == fleetId }
        }

        val waiverDocs = if (isEnterpriseAdmin) {
            db.collection(COL_WAIVER_ITEMS)
                .whereEqualTo("fleetId", fleetId)
                .get()
                .await()
                .documents
        } else {
            db.collection(COL_WAIVER_ITEMS)
                .whereArrayContains("assignedEmails", normalizedCaller)
                .get()
                .await()
                .documents
                .filter { it.getString("fleetId") == fleetId }
        }

        val ops = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
        ops.add(db.collection(COL_FLEETS).document(fleetId) to fleetUpdates)
        val childUpdate = mapOf(
            "assignedEmails" to assignedEmails,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        vehicleDocs.forEach { ops.add(it.reference to childUpdate) }
        waiverDocs.forEach { ops.add(it.reference to childUpdate) }

        ops.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (ref, payload) -> batch.update(ref, payload) }
            batch.commit().await()
        }
    }

    suspend fun deleteFleet(fleetId: String): Result<Unit> {
        val docPath = "$COL_FLEETS/$fleetId"
        return try {
            requireUserId()
            val vehicleDocs = db.collection(COL_VEHICLES)
                .whereEqualTo("fleetId", fleetId)
                .get()
                .await()
                .documents
            val waiverDocs = db.collection(COL_WAIVER_ITEMS)
                .whereEqualTo("fleetId", fleetId)
                .get()
                .await()
                .documents

            val refsToDelete = buildList {
                waiverDocs.forEach { add(it.reference) }
                vehicleDocs.forEach { add(it.reference) }
                add(db.collection(COL_FLEETS).document(fleetId))
            }

            refsToDelete.chunked(BATCH_LIMIT).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addVehicle(
        fleetId: String,
        registrationNumber: String,
        serialNumber: String,
        make: String,
        model: String,
        year: Int,
        qrCode: String = "",
        visibleVehicles: List<VehicleEntity>
    ): VehicleSaveResult {
        val normalizedReg = registrationNumber.trim().uppercase().take(32)
        val normalizedSerial = serialNumber.trim().uppercase().take(64)
        val trimmedMake = make.trim().take(60)
        val trimmedModel = model.trim().take(60)
        val normalizedQr = qrCode.trim().take(128).ifEmpty {
            defaultQrCodeForRegistration(normalizedReg)
        }

        if (visibleVehicles.any { it.registrationNumber.equals(normalizedReg, ignoreCase = true) }) {
            return VehicleSaveResult.DuplicateRegistration
        }
        if (visibleVehicles.any { it.qrCode.equals(normalizedQr, ignoreCase = true) }) {
            return VehicleSaveResult.DuplicateQrCode
        }

        var docPath = COL_VEHICLES
        return try {
            val uid = requireUserId()
            val fleetDoc = db.collection(COL_FLEETS).document(fleetId).get().await()
            val fleet = fleetDoc.toObject(
                FleetEntity::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return VehicleSaveResult.Error("Fleet no longer exists")

            val docRef = db.collection(COL_VEHICLES).document()
            docPath = docRef.path
            val payload = mapOf(
                "fleetId" to fleetId,
                "assignedEmails" to fleet.assignedEmails,
                "registrationNumber" to normalizedReg,
                "serialNumber" to normalizedSerial,
                "make" to trimmedMake,
                "model" to trimmedModel,
                "year" to year.toLong(),
                "qrCode" to normalizedQr,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            VehicleSaveResult.Success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            VehicleSaveResult.Error(e.localizedMessage ?: "Failed to register vehicle")
        }
    }

    suspend fun updateVehicle(
        existingVehicle: VehicleEntity,
        registrationNumber: String,
        serialNumber: String,
        make: String,
        model: String,
        year: Int,
        qrCode: String = existingVehicle.qrCode,
        visibleVehicles: List<VehicleEntity>
    ): VehicleSaveResult {
        val normalizedReg = registrationNumber.trim().uppercase().take(32)
        val normalizedSerial = serialNumber.trim().uppercase().take(64)
        val trimmedMake = make.trim().take(60)
        val trimmedModel = model.trim().take(60)
        val normalizedQr = qrCode.trim().take(128).ifEmpty {
            defaultQrCodeForRegistration(normalizedReg)
        }

        if (visibleVehicles.any {
                it.id != existingVehicle.id &&
                    it.registrationNumber.equals(normalizedReg, ignoreCase = true)
            }
        ) {
            return VehicleSaveResult.DuplicateRegistration
        }
        if (visibleVehicles.any {
                it.id != existingVehicle.id &&
                    it.qrCode.equals(normalizedQr, ignoreCase = true)
            }
        ) {
            return VehicleSaveResult.DuplicateQrCode
        }

        val docPath = "$COL_VEHICLES/${existingVehicle.id}"
        return try {
            requireUserId()
            db.collection(COL_VEHICLES)
                .document(existingVehicle.id)
                .update(
                    mapOf(
                        "registrationNumber" to normalizedReg,
                        "serialNumber" to normalizedSerial,
                        "make" to trimmedMake,
                        "model" to trimmedModel,
                        "year" to year.toLong(),
                        "qrCode" to normalizedQr,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            VehicleSaveResult.Success(existingVehicle.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            VehicleSaveResult.Error(e.localizedMessage ?: "Failed to update vehicle")
        }
    }

    suspend fun updateVehicleQrCode(
        vehicle: VehicleEntity,
        rawQrCode: String,
        visibleVehicles: List<VehicleEntity>
    ): VehicleSaveResult {
        val normalizedQr = rawQrCode.trim().take(128).ifEmpty {
            defaultQrCodeForRegistration(vehicle.registrationNumber)
        }
        if (visibleVehicles.any {
                it.id != vehicle.id &&
                    it.qrCode.equals(normalizedQr, ignoreCase = true)
            }
        ) {
            return VehicleSaveResult.DuplicateQrCode
        }
        val docPath = "$COL_VEHICLES/${vehicle.id}"
        return try {
            requireUserId()
            db.collection(COL_VEHICLES)
                .document(vehicle.id)
                .update(
                    mapOf(
                        "qrCode" to normalizedQr,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            VehicleSaveResult.Success(vehicle.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            VehicleSaveResult.Error(e.localizedMessage ?: "Failed to update QR code")
        }
    }

    suspend fun deleteVehicle(vehicleId: String, waiverIds: List<String>): Result<Unit> {
        val docPath = "$COL_VEHICLES/$vehicleId"
        return try {
            requireUserId()
            val refsToDelete = buildList {
                waiverIds.forEach { wId ->
                    add(db.collection(COL_WAIVER_ITEMS).document(wId))
                }
                add(db.collection(COL_VEHICLES).document(vehicleId))
            }
            refsToDelete.chunked(BATCH_LIMIT).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addWaiverItem(
        vehicle: VehicleEntity,
        category: WaiverCategory,
        areaLocation: String,
        description: String,
        safetyVerified: Boolean
    ): Result<String> {
        if (!safetyVerified) {
            return Result.failure(IllegalArgumentException("Waiver item must be confirmed non-safety"))
        }
        var docPath = COL_WAIVER_ITEMS
        return try {
            val uid = requireUserId()
            val liveVehicleDoc = db.collection(COL_VEHICLES).document(vehicle.id).get().await()
            val liveVehicle = liveVehicleDoc.toObject(
                VehicleEntity::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Vehicle no longer exists"))

            val docRef = db.collection(COL_WAIVER_ITEMS).document()
            docPath = docRef.path
            val payload = mapOf(
                "vehicleId" to liveVehicle.id,
                "fleetId" to liveVehicle.fleetId,
                "assignedEmails" to liveVehicle.assignedEmails,
                "category" to category.storageKey,
                "areaLocation" to areaLocation.trim().take(120),
                "description" to description.trim().take(500),
                "safetyVerified" to true,
                "resolved" to false,
                "createdByUid" to uid,
                "recordedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateWaiverItem(
        existingItem: WaiverItemEntity,
        category: WaiverCategory,
        areaLocation: String,
        description: String,
        safetyVerified: Boolean
    ): Result<Unit> {
        if (!safetyVerified) {
            return Result.failure(IllegalArgumentException("Waiver item must be confirmed non-safety"))
        }
        val docPath = "$COL_WAIVER_ITEMS/${existingItem.id}"
        return try {
            requireUserId()
            db.collection(COL_WAIVER_ITEMS)
                .document(existingItem.id)
                .update(
                    mapOf(
                        "category" to category.storageKey,
                        "areaLocation" to areaLocation.trim().take(120),
                        "description" to description.trim().take(500),
                        "safetyVerified" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleWaiverResolved(item: WaiverItemEntity): Result<Unit> {
        val docPath = "$COL_WAIVER_ITEMS/${item.id}"
        return try {
            requireUserId()
            val nextResolved = !item.resolved
            val payload = if (nextResolved) {
                mapOf(
                    "resolved" to true,
                    "resolvedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "resolved" to false,
                    "resolvedAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            db.collection(COL_WAIVER_ITEMS)
                .document(item.id)
                .update(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWaiverItem(item: WaiverItemEntity): Result<Unit> {
        val docPath = "$COL_WAIVER_ITEMS/${item.id}"
        return try {
            requireUserId()
            db.collection(COL_WAIVER_ITEMS).document(item.id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Seeds the 3 example enterprise fleets (3 vehicles each, 1–2 non-safety waiver items per
     * vehicle) into Firestore using deterministic document IDs across 3 sequential batches
     * (fleets -> vehicles -> waiverItems) so parent-gate security rules always see live parents.
     */
    suspend fun seedExampleFleets(
        seederEmail: String,
        onlyIfWorkspaceEmpty: Boolean
    ): Result<SeedExampleResult> {
        var currentPath = COL_FLEETS
        return try {
            val uid = requireUserId()
            val normalizedEmail = AdminRepository.normalizeEmail(seederEmail)

            if (onlyIfWorkspaceEmpty) {
                val existing = db.collection(COL_FLEETS).limit(1).get().await()
                if (!existing.isEmpty) {
                    return Result.success(SeedExampleResult(0, 0, 0))
                }
            }

            // Precompute salted PBKDF2 hashes off the main thread
            val fleetHashes = withContext(Dispatchers.Default) {
                SampleFleetCatalog.fleets.associate { spec ->
                    spec.id to PasscodeHasher.hash(spec.passcode)
                }
            }

            // Phase 1: Create any missing sample fleets
            val fleetAssignedEmails = mutableMapOf<String, List<String>>()
            val fleetBatch = db.batch()
            var fleetsAdded = 0
            for (fleetSpec in SampleFleetCatalog.fleets) {
                val fleetRef = db.collection(COL_FLEETS).document(fleetSpec.id)
                val existingDoc = fleetRef.get().await()
                if (existingDoc.exists()) {
                    val existingFleet = existingDoc.toObject(
                        FleetEntity::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    fleetAssignedEmails[fleetSpec.id] = existingFleet?.assignedEmails.orEmpty()
                } else {
                    val assigned = if (fleetSpec.assignToSeederEmail && AdminRepository.isValidEmail(normalizedEmail)) {
                        listOf(normalizedEmail)
                    } else {
                        emptyList()
                    }
                    fleetAssignedEmails[fleetSpec.id] = assigned
                    val hashed = fleetHashes.getValue(fleetSpec.id)
                    fleetBatch.set(
                        fleetRef,
                        mapOf(
                            "name" to fleetSpec.name,
                            "nameLower" to fleetSpec.name.lowercase(),
                            "passcodeHash" to hashed.hashHex,
                            "passcodeSalt" to hashed.saltHex,
                            "assignedEmails" to assigned,
                            "fleetAdminEmails" to emptyList<String>(),
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    fleetsAdded++
                }
            }
            if (fleetsAdded > 0) {
                currentPath = COL_FLEETS
                fleetBatch.commit().await()
            }

            // Phase 2: Create any missing sample vehicles (parents now exist in Firestore)
            val vehicleAssignedEmails = mutableMapOf<String, List<String>>()
            val vehicleBatch = db.batch()
            var vehiclesAdded = 0
            for (fleetSpec in SampleFleetCatalog.fleets) {
                val parentAssigned = fleetAssignedEmails[fleetSpec.id].orEmpty()
                for (vehicleSpec in fleetSpec.vehicles) {
                    val vehRef = db.collection(COL_VEHICLES).document(vehicleSpec.id)
                    val existingDoc = vehRef.get().await()
                    if (existingDoc.exists()) {
                        val existingVehicle = existingDoc.toObject(
                            VehicleEntity::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        vehicleAssignedEmails[vehicleSpec.id] = existingVehicle?.assignedEmails.orEmpty()
                    } else {
                        vehicleAssignedEmails[vehicleSpec.id] = parentAssigned
                        vehicleBatch.set(
                            vehRef,
                            mapOf(
                                "fleetId" to fleetSpec.id,
                                "assignedEmails" to parentAssigned,
                                "registrationNumber" to vehicleSpec.registrationNumber,
                                "serialNumber" to vehicleSpec.serialNumber,
                                "make" to vehicleSpec.make,
                                "model" to vehicleSpec.model,
                                "year" to vehicleSpec.year.toLong(),
                                "qrCode" to vehicleSpec.qrCode,
                                "createdByUid" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        vehiclesAdded++
                    }
                }
            }
            if (vehiclesAdded > 0) {
                currentPath = COL_VEHICLES
                vehicleBatch.commit().await()
            }

            // Phase 3: Create any missing sample waiver items (parent vehicles now exist)
            val waiverBatch = db.batch()
            var waiversAdded = 0
            for (fleetSpec in SampleFleetCatalog.fleets) {
                for (vehicleSpec in fleetSpec.vehicles) {
                    val parentAssigned = vehicleAssignedEmails[vehicleSpec.id].orEmpty()
                    for (waiverSpec in vehicleSpec.waivers) {
                        val waiverRef = db.collection(COL_WAIVER_ITEMS).document(waiverSpec.id)
                        val existingDoc = waiverRef.get().await()
                        if (!existingDoc.exists()) {
                            waiverBatch.set(
                                waiverRef,
                                mapOf(
                                    "vehicleId" to vehicleSpec.id,
                                    "fleetId" to fleetSpec.id,
                                    "assignedEmails" to parentAssigned,
                                    "category" to waiverSpec.category.storageKey,
                                    "areaLocation" to waiverSpec.areaLocation,
                                    "description" to waiverSpec.description,
                                    "safetyVerified" to true,
                                    "resolved" to false,
                                    "createdByUid" to uid,
                                    "recordedAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            waiversAdded++
                        }
                    }
                }
            }
            if (waiversAdded > 0) {
                currentPath = COL_WAIVER_ITEMS
                waiverBatch.commit().await()
            }

            Result.success(
                SeedExampleResult(
                    fleetsAdded = fleetsAdded,
                    vehiclesAdded = vehiclesAdded,
                    waiversAdded = waiversAdded
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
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
        const val MIN_PASSCODE_LENGTH = 4
        const val MAX_ASSIGNED_EMAILS = 100
        private const val BATCH_LIMIT = 450

        const val COL_FLEETS = "fleets"
        const val COL_VEHICLES = "vehicles"
        const val COL_WAIVER_ITEMS = "waiverItems"

        fun defaultQrCodeForRegistration(registrationNumber: String): String {
            val clean = registrationNumber.trim().uppercase().replace(Regex("[^A-Z0-9-]"), "")
            return if (clean.isEmpty()) "WIT-UNIT" else "WIT-$clean"
        }

        fun sanitizeAssignedEmails(emails: List<String>): List<String> {
            return emails
                .map { AdminRepository.normalizeEmail(it) }
                .filter { AdminRepository.isValidEmail(it) }
                .distinct()
                .take(MAX_ASSIGNED_EMAILS)
        }

        /**
         * Ensures every Fleet Admin is also present in assignedEmails (capped at MAX_ASSIGNED_EMAILS)
         * so Firestore security rules and array-contains queries stay 100% consistent.
         */
        fun mergeMembersAndFleetAdmins(
            assignedEmails: List<String>,
            fleetAdminEmails: List<String>
        ): Pair<List<String>, List<String>> {
            val cleanAdmins = sanitizeAssignedEmails(fleetAdminEmails)
            val cleanMembers = (cleanAdmins + sanitizeAssignedEmails(assignedEmails))
                .distinct()
                .take(MAX_ASSIGNED_EMAILS)
            val validAdmins = cleanAdmins.filter { it in cleanMembers }
            return cleanMembers to validAdmins
        }
    }
}

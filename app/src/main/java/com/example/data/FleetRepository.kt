package com.example.data

import android.content.Context
import com.example.R
import com.example.qr.VehicleDeepLink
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

data class UserMembershipSnapshot(
    val email: String,
    val existsInFirestore: Boolean,
    val isEnterpriseAdmin: Boolean,
    val memberFleetIds: List<String>,
    val adminFleetIds: List<String>
)

data class MembershipWritePlan(
    val email: String,
    val existsInFirestore: Boolean,
    val nextMemberFleetIds: List<String>,
    val nextAdminFleetIds: List<String>
)

sealed interface MembershipValidationResult {
    data class Valid(val plans: List<MembershipWritePlan>) : MembershipValidationResult
    data class Violated(val message: String) : MembershipValidationResult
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
            val docRef = db.collection(COL_FLEETS).document()
            docPath = docRef.path

            val snapshots = fetchMembershipSnapshots(
                emails = normalizedMembers,
                isEnterpriseAdmin = true,
                callerEmailLower = AdminRepository.normalizeEmail(auth.currentUser?.email.orEmpty())
            )
            val validation = validateMembershipAssignments(
                fleetId = docRef.id,
                previousMembers = emptyList(),
                previousFleetAdmins = emptyList(),
                nextMembers = normalizedMembers,
                nextFleetAdmins = normalizedFleetAdmins,
                currentSnapshots = snapshots
            )
            if (validation is MembershipValidationResult.Violated) {
                return FleetSaveResult.Error(validation.message)
            }
            val membershipPlans = (validation as MembershipValidationResult.Valid).plans

            val hashed = withContext(Dispatchers.Default) {
                PasscodeHasher.hash(trimmedPasscode)
            }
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

            val batch = db.batch()
            batch.set(docRef, payload)
            applyMembershipPlansToBatch(batch, membershipPlans)
            batch.commit().await()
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

            val membershipPlans = if (isAdminUnlocked && (assignmentsChanged || fleetAdminsChanged) && finalMembers != null && finalFleetAdmins != null) {
                val affectedEmails = (existingFleet.assignedEmails + existingFleet.fleetAdminEmails + finalMembers + finalFleetAdmins)
                    .map { AdminRepository.normalizeEmail(it) }
                    .distinct()
                val snapshots = fetchMembershipSnapshots(
                    emails = affectedEmails,
                    isEnterpriseAdmin = true,
                    callerEmailLower = callerEmailLower
                )
                val validation = validateMembershipAssignments(
                    fleetId = existingFleet.id,
                    previousMembers = existingFleet.assignedEmails,
                    previousFleetAdmins = existingFleet.fleetAdminEmails,
                    nextMembers = finalMembers,
                    nextFleetAdmins = finalFleetAdmins,
                    currentSnapshots = snapshots
                )
                if (validation is MembershipValidationResult.Violated) {
                    return FleetSaveResult.Error(validation.message)
                }
                (validation as MembershipValidationResult.Valid).plans
            } else {
                emptyList()
            }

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
                    membershipPlans = membershipPlans,
                    isEnterpriseAdmin = isAdminUnlocked,
                    callerEmailLower = callerEmailLower
                )
            } else if (membershipPlans.isNotEmpty()) {
                val batch = db.batch()
                batch.update(db.collection(COL_FLEETS).document(existingFleet.id), fleetUpdates)
                applyMembershipPlansToBatch(batch, membershipPlans)
                batch.commit().await()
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

            val affectedEmails = (fleet.assignedEmails + fleet.fleetAdminEmails + finalMembers + finalFleetAdmins)
                .map { AdminRepository.normalizeEmail(it) }
                .distinct()
            val snapshots = fetchMembershipSnapshots(
                emails = affectedEmails,
                isEnterpriseAdmin = isEnterpriseAdmin,
                callerEmailLower = callerEmailLower
            )
            val validation = validateMembershipAssignments(
                fleetId = fleet.id,
                previousMembers = fleet.assignedEmails,
                previousFleetAdmins = fleet.fleetAdminEmails,
                nextMembers = finalMembers,
                nextFleetAdmins = finalFleetAdmins,
                currentSnapshots = snapshots
            )
            if (validation is MembershipValidationResult.Violated) {
                return Result.failure(IllegalArgumentException(validation.message))
            }
            val allPlans = (validation as MembershipValidationResult.Valid).plans
            val plansByEmail = allPlans.associateBy { it.email }

            if (!isEnterpriseAdmin) {
                // Step large Fleet Admin member edits in chunks of <= 3 additions and <= 3 removals
                // so every batch stays strictly within Firestore security-rule delta bounds.
                val added = finalMembers.filter { it !in fleet.assignedEmails }
                val removed = fleet.assignedEmails.filter { it !in finalMembers }
                if (added.size > MAX_FLEET_ADMIN_BATCH_DELTA || removed.size > MAX_FLEET_ADMIN_BATCH_DELTA) {
                    val runningMembers = fleet.assignedEmails.toMutableList()
                    val addChunks = added.chunked(MAX_FLEET_ADMIN_BATCH_DELTA)
                    val removeChunks = removed.chunked(MAX_FLEET_ADMIN_BATCH_DELTA)
                    val stepCount = maxOf(addChunks.size, removeChunks.size)

                    for (step in 0 until stepCount) {
                        val stepAdded = addChunks.getOrElse(step) { emptyList() }
                        val stepRemoved = removeChunks.getOrElse(step) { emptyList() }
                        runningMembers.addAll(stepAdded)
                        runningMembers.removeAll(stepRemoved.toSet())
                        val stepMembers = runningMembers.distinct()
                        val stepPlans = (stepAdded + stepRemoved).mapNotNull { plansByEmail[it] }
                        val stepUpdates = mapOf(
                            "assignedEmails" to stepMembers,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (step == stepCount - 1) {
                            syncFleetAndChildrenAssignments(
                                fleetId = fleet.id,
                                fleetUpdates = stepUpdates,
                                assignedEmails = stepMembers,
                                membershipPlans = stepPlans,
                                isEnterpriseAdmin = false,
                                callerEmailLower = callerEmailLower
                            )
                        } else {
                            val batch = db.batch()
                            batch.update(db.collection(COL_FLEETS).document(fleet.id), stepUpdates)
                            applyMembershipPlansToBatch(batch, stepPlans)
                            batch.commit().await()
                        }
                    }
                    return Result.success(Unit)
                }
            }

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
                membershipPlans = allPlans,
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

    /**
     * Allows any assigned member or Fleet Admin to remove ONLY themselves from a fleet,
     * atomically updating the fleet, their `/userMemberships/{email}` index, and all vehicles
     * and waiver items in that fleet.
     */
    suspend fun leaveFleet(
        fleet: FleetEntity,
        callerEmailLower: String
    ): Result<Unit> {
        val normalizedCaller = AdminRepository.normalizeEmail(callerEmailLower)
        val docPath = "$COL_FLEETS/${fleet.id}"
        return try {
            requireUserId()
            if (fleet.assignedEmails.none { it.equals(normalizedCaller, ignoreCase = true) }) {
                return Result.failure(IllegalStateException("You are not currently assigned to this fleet."))
            }

            val nextMembers = fleet.assignedEmails.filterNot { it.equals(normalizedCaller, ignoreCase = true) }
            val nextFleetAdmins = fleet.fleetAdminEmails.filterNot { it.equals(normalizedCaller, ignoreCase = true) }

            val snapshots = fetchMembershipSnapshots(
                emails = listOf(normalizedCaller),
                isEnterpriseAdmin = false,
                callerEmailLower = normalizedCaller
            )
            val validation = validateMembershipAssignments(
                fleetId = fleet.id,
                previousMembers = fleet.assignedEmails,
                previousFleetAdmins = fleet.fleetAdminEmails,
                nextMembers = nextMembers,
                nextFleetAdmins = nextFleetAdmins,
                currentSnapshots = snapshots
            )
            if (validation is MembershipValidationResult.Violated) {
                return Result.failure(
                    IllegalStateException(
                        "Leave your other fleet(s) first before leaving your last Fleet Admin fleet (regular members can only belong to 1 fleet)."
                    )
                )
            }
            val membershipPlans = (validation as MembershipValidationResult.Valid)
                .plans
                .filter { it.existsInFirestore }

            val fleetUpdates = mapOf(
                "assignedEmails" to nextMembers,
                "fleetAdminEmails" to nextFleetAdmins,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            syncFleetAndChildrenAssignments(
                fleetId = fleet.id,
                fleetUpdates = fleetUpdates,
                assignedEmails = nextMembers,
                membershipPlans = membershipPlans,
                isEnterpriseAdmin = false,
                callerEmailLower = normalizedCaller
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Reconciles `/userMemberships/{email}` documents from the authoritative fleet list when
     * an Enterprise Admin unlocks Admin Mode so legacy fleets stay fully in sync with role caps.
     */
    suspend fun reconcileUserMemberships(
        fleets: List<FleetEntity>,
        enterpriseAdminEmails: Set<String>
    ) {
        if (fleets.isEmpty()) return
        try {
            requireUserId()
            val membersByEmail = mutableMapOf<String, MutableSet<String>>()
            val adminsByEmail = mutableMapOf<String, MutableSet<String>>()

            fleets.forEach { fleet ->
                fleet.assignedEmails.forEach { raw ->
                    val email = AdminRepository.normalizeEmail(raw)
                    if (AdminRepository.isValidEmail(email)) {
                        membersByEmail.getOrPut(email) { linkedSetOf() }.add(fleet.id)
                    }
                }
                fleet.fleetAdminEmails.forEach { raw ->
                    val email = AdminRepository.normalizeEmail(raw)
                    if (AdminRepository.isValidEmail(email)) {
                        membersByEmail.getOrPut(email) { linkedSetOf() }.add(fleet.id)
                        adminsByEmail.getOrPut(email) { linkedSetOf() }.add(fleet.id)
                    }
                }
            }

            val existingDocs = db.collection(COL_USER_MEMBERSHIPS).get().await().documents
            val existingByEmail = existingDocs.associate { doc ->
                val entity = doc.toObject(
                    UserMembershipEntity::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                doc.id to entity
            }

            val allEmails = (membersByEmail.keys + existingByEmail.keys).distinct()
            val plans = mutableListOf<MembershipWritePlan>()
            for (email in allEmails) {
                if (!AdminRepository.isValidEmail(email)) continue
                val expectedMembers = membersByEmail[email]?.toList().orEmpty()
                val expectedAdmins = adminsByEmail[email]?.toList().orEmpty()
                val isEnterprise = email in enterpriseAdminEmails
                val withinCap = isEnterprise ||
                    (expectedAdmins.isNotEmpty() && expectedMembers.size <= MAX_FLEET_ADMIN_FLEETS && expectedAdmins.size <= MAX_FLEET_ADMIN_FLEETS) ||
                    (expectedAdmins.isEmpty() && expectedMembers.size <= MAX_MEMBER_FLEETS)
                if (!withinCap) continue

                val existing = existingByEmail[email]
                val needsWrite = existing == null ||
                    existing.memberFleetIds.toSet() != expectedMembers.toSet() ||
                    existing.adminFleetIds.toSet() != expectedAdmins.toSet()
                if (needsWrite && (existing != null || expectedMembers.isNotEmpty())) {
                    plans.add(
                        MembershipWritePlan(
                            email = email,
                            existsInFirestore = existing != null,
                            nextMemberFleetIds = expectedMembers,
                            nextAdminFleetIds = expectedAdmins
                        )
                    )
                }
            }

            plans.chunked(BATCH_LIMIT).forEach { chunk ->
                val batch = db.batch()
                applyMembershipPlansToBatch(batch, chunk)
                batch.commit().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Non-fatal background reconciliation; individual writes enforce caps strictly.
        }
    }

    private suspend fun fetchMembershipSnapshots(
        emails: List<String>,
        isEnterpriseAdmin: Boolean,
        callerEmailLower: String
    ): Map<String, UserMembershipSnapshot> {
        val normalizedCaller = AdminRepository.normalizeEmail(callerEmailLower)
        val result = mutableMapOf<String, UserMembershipSnapshot>()
        for (rawEmail in emails) {
            val email = AdminRepository.normalizeEmail(rawEmail)
            if (!AdminRepository.isValidEmail(email)) continue

            val doc = db.collection(COL_USER_MEMBERSHIPS).document(email).get().await()
            val entity = if (doc.exists()) {
                doc.toObject(
                    UserMembershipEntity::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }
            val memberIds = entity?.memberFleetIds.orEmpty()
            val adminIds = entity?.adminFleetIds.orEmpty()

            val targetIsEnterpriseAdmin = when {
                isEnterpriseAdmin || email == normalizedCaller -> {
                    db.collection(COL_ADMINS).document(email).get().await().exists()
                }
                else -> {
                    // Non-enterprise callers cannot read another user's /admins doc;
                    // infer if existing membership already exceeds non-enterprise caps.
                    (adminIds.isEmpty() && memberIds.size > MAX_MEMBER_FLEETS) ||
                        memberIds.size > MAX_FLEET_ADMIN_FLEETS
                }
            }

            result[email] = UserMembershipSnapshot(
                email = email,
                existsInFirestore = doc.exists(),
                isEnterpriseAdmin = targetIsEnterpriseAdmin,
                memberFleetIds = memberIds,
                adminFleetIds = adminIds
            )
        }
        return result
    }

    private fun applyMembershipPlansToBatch(
        batch: com.google.firebase.firestore.WriteBatch,
        plans: List<MembershipWritePlan>
    ) {
        for (plan in plans) {
            val ref = db.collection(COL_USER_MEMBERSHIPS).document(plan.email)
            if (plan.existsInFirestore) {
                batch.update(
                    ref,
                    mapOf(
                        "memberFleetIds" to plan.nextMemberFleetIds,
                        "adminFleetIds" to plan.nextAdminFleetIds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    ref,
                    mapOf(
                        "email" to plan.email,
                        "memberFleetIds" to plan.nextMemberFleetIds,
                        "adminFleetIds" to plan.nextAdminFleetIds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }
    }

    private suspend fun syncFleetAndChildrenAssignments(
        fleetId: String,
        fleetUpdates: Map<String, Any>,
        assignedEmails: List<String>,
        membershipPlans: List<MembershipWritePlan>,
        isEnterpriseAdmin: Boolean,
        callerEmailLower: String
    ) {
        val normalizedCaller = AdminRepository.normalizeEmail(callerEmailLower)
        // Use single-field queries only (no composite indexes required):
        // - Enterprise Admins query by fleetId (allowed by isAdmin())
        // - Fleet Admins / Self-Leavers query by assignedEmails array-contains and filter fleetId in Kotlin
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

        val childUpdate = mapOf(
            "assignedEmails" to assignedEmails,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val childOps = buildList<Pair<DocumentReference, Map<String, Any>>> {
            vehicleDocs.forEach { add(it.reference to childUpdate) }
            waiverDocs.forEach { add(it.reference to childUpdate) }
        }

        // Put fleet + all userMemberships writes together in the FIRST atomic batch so
        // getAfter() checks in Firestore security rules always see both simultaneously.
        val firstBatchCapacity = (BATCH_LIMIT - 1 - membershipPlans.size).coerceAtLeast(0)
        val firstChunkChildren = childOps.take(firstBatchCapacity)
        val remainingChildren = childOps.drop(firstBatchCapacity)

        val firstBatch = db.batch()
        firstBatch.update(db.collection(COL_FLEETS).document(fleetId), fleetUpdates)
        applyMembershipPlansToBatch(firstBatch, membershipPlans)
        firstChunkChildren.forEach { (ref, payload) -> firstBatch.update(ref, payload) }
        firstBatch.commit().await()

        remainingChildren.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (ref, payload) -> batch.update(ref, payload) }
            batch.commit().await()
        }
    }

    suspend fun deleteFleet(fleet: FleetEntity): Result<Unit> {
        val fleetId = fleet.id
        val docPath = "$COL_FLEETS/$fleetId"
        return try {
            requireUserId()
            val affectedEmails = (fleet.assignedEmails + fleet.fleetAdminEmails)
                .map { AdminRepository.normalizeEmail(it) }
                .distinct()
            val snapshots = fetchMembershipSnapshots(
                emails = affectedEmails,
                isEnterpriseAdmin = true,
                callerEmailLower = AdminRepository.normalizeEmail(auth.currentUser?.email.orEmpty())
            )
            val validation = validateMembershipAssignments(
                fleetId = fleetId,
                previousMembers = fleet.assignedEmails,
                previousFleetAdmins = fleet.fleetAdminEmails,
                nextMembers = emptyList(),
                nextFleetAdmins = emptyList(),
                currentSnapshots = snapshots
            )
            if (validation is MembershipValidationResult.Violated) {
                return Result.failure(IllegalStateException(validation.message))
            }
            val membershipPlans = (validation as MembershipValidationResult.Valid)
                .plans
                .filter { it.existsInFirestore }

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

            membershipPlans.chunked(BATCH_LIMIT).forEach { chunk ->
                val batch = db.batch()
                applyMembershipPlansToBatch(batch, chunk)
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
        val normalizedQr = if (qrCode.isBlank()) {
            defaultQrCodeForRegistration(normalizedReg)
        } else {
            VehicleDeepLink.extractCode(qrCode).ifEmpty {
                return VehicleSaveResult.Error("Unsupported QR code format. Clear the field to auto-generate one.")
            }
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
        val normalizedQr = if (qrCode.isBlank()) {
            defaultQrCodeForRegistration(normalizedReg)
        } else {
            VehicleDeepLink.extractCode(qrCode).ifEmpty {
                return VehicleSaveResult.Error("Unsupported QR code format. Clear the field to auto-generate one.")
            }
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
        val normalizedQr = if (rawQrCode.isBlank()) {
            defaultQrCodeForRegistration(vehicle.registrationNumber)
        } else {
            VehicleDeepLink.extractCode(rawQrCode).ifEmpty {
                return VehicleSaveResult.Error("Unsupported QR code format. Scan a valid vehicle sticker or tap Reset Auto QR.")
            }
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
        safetyVerified: Boolean,
        createdByUsername: String
    ): Result<String> {
        if (!safetyVerified) {
            return Result.failure(IllegalArgumentException("Waiver item must be confirmed non-safety"))
        }
        val cleanUsername = UserProfileRepository.normalizeUsername(createdByUsername)
        if (!UserProfileRepository.isValidUsername(cleanUsername)) {
            return Result.failure(IllegalStateException("Account username must be set before logging waiver items"))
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
                "createdByUsername" to cleanUsername,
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
        seederUsername: String,
        onlyIfWorkspaceEmpty: Boolean
    ): Result<SeedExampleResult> {
        val cleanSeederUsername = UserProfileRepository.normalizeUsername(seederUsername)
        if (!UserProfileRepository.isValidUsername(cleanSeederUsername)) {
            return Result.failure(IllegalStateException("Account username must be configured before loading example fleets"))
        }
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
                if (AdminRepository.isValidEmail(normalizedEmail)) {
                    val seederDocRef = db.collection(COL_USER_MEMBERSHIPS).document(normalizedEmail)
                    val seederDoc = seederDocRef.get().await()
                    val existingEntity = if (seederDoc.exists()) {
                        seederDoc.toObject(
                            UserMembershipEntity::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                    val seededForCaller = fleetAssignedEmails
                        .filterValues { normalizedEmail in it }
                        .keys
                        .toList()
                    if (seededForCaller.isNotEmpty()) {
                        val mergedMemberIds = (existingEntity?.memberFleetIds.orEmpty() + seededForCaller).distinct()
                        val mergedAdminIds = existingEntity?.adminFleetIds.orEmpty()
                        if (seederDoc.exists()) {
                            fleetBatch.update(
                                seederDocRef,
                                mapOf(
                                    "memberFleetIds" to mergedMemberIds,
                                    "adminFleetIds" to mergedAdminIds,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            fleetBatch.set(
                                seederDocRef,
                                mapOf(
                                    "email" to normalizedEmail,
                                    "memberFleetIds" to mergedMemberIds,
                                    "adminFleetIds" to mergedAdminIds,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }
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
                                    "createdByUsername" to cleanSeederUsername,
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
        const val MAX_MEMBER_FLEETS = 1
        const val MAX_FLEET_ADMIN_FLEETS = 3
        private const val MAX_FLEET_ADMIN_BATCH_DELTA = 3
        private const val BATCH_LIMIT = 450

        const val COL_FLEETS = "fleets"
        const val COL_VEHICLES = "vehicles"
        const val COL_WAIVER_ITEMS = "waiverItems"
        const val COL_USER_MEMBERSHIPS = "userMemberships"
        const val COL_ADMINS = "admins"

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

        /**
         * Pure validation of role-based fleet membership caps:
         * - Enterprise Admins: unlimited fleets
         * - Fleet Admins (admin on >= 1 fleet): max 3 separate fleets total
         * - Regular Members (not Fleet Admin, not Enterprise Admin): max 1 fleet
         */
        fun validateMembershipAssignments(
            fleetId: String,
            previousMembers: List<String>,
            previousFleetAdmins: List<String>,
            nextMembers: List<String>,
            nextFleetAdmins: List<String>,
            currentSnapshots: Map<String, UserMembershipSnapshot>
        ): MembershipValidationResult {
            val prevMemberSet = previousMembers.map { AdminRepository.normalizeEmail(it) }.toSet()
            val prevAdminSet = previousFleetAdmins.map { AdminRepository.normalizeEmail(it) }.toSet()
            val nextMemberSet = nextMembers.map { AdminRepository.normalizeEmail(it) }.toSet()
            val nextAdminSet = nextFleetAdmins.map { AdminRepository.normalizeEmail(it) }.toSet()

            val affected = (prevMemberSet + prevAdminSet + nextMemberSet + nextAdminSet)
                .filter { AdminRepository.isValidEmail(it) }
                .distinct()

            val plans = mutableListOf<MembershipWritePlan>()
            for (email in affected) {
                val snap = currentSnapshots[email] ?: UserMembershipSnapshot(
                    email = email,
                    existsInFirestore = false,
                    isEnterpriseAdmin = false,
                    memberFleetIds = emptyList(),
                    adminFleetIds = emptyList()
                )
                val nextMemberIds = snap.memberFleetIds.toMutableList().apply {
                    if (email in nextMemberSet) {
                        if (fleetId !in this) add(fleetId)
                    } else {
                        removeAll { it == fleetId }
                    }
                }.distinct()

                val nextAdminIds = snap.adminFleetIds.toMutableList().apply {
                    if (email in nextAdminSet) {
                        if (fleetId !in this) add(fleetId)
                    } else {
                        removeAll { it == fleetId }
                    }
                }.filter { it in nextMemberIds }.distinct()

                if (!snap.isEnterpriseAdmin) {
                    if (nextAdminIds.isNotEmpty()) {
                        if (nextMemberIds.size > MAX_FLEET_ADMIN_FLEETS || nextAdminIds.size > MAX_FLEET_ADMIN_FLEETS) {
                            return MembershipValidationResult.Violated(
                                "$email already has access to $MAX_FLEET_ADMIN_FLEETS fleets (maximum for a Fleet Admin)."
                            )
                        }
                    } else if (nextMemberIds.size > MAX_MEMBER_FLEETS) {
                        val wasDemotedFromFleetAdmin = email in prevAdminSet && email !in nextAdminSet
                        return MembershipValidationResult.Violated(
                            if (wasDemotedFromFleetAdmin) {
                                "Remove $email from extra fleets before removing their Fleet Admin role (members can only belong to 1 fleet)."
                            } else {
                                "$email already has member-level access to another fleet (regular members can only belong to 1 fleet)."
                            }
                        )
                    }
                }

                val changed = nextMemberIds != snap.memberFleetIds || nextAdminIds != snap.adminFleetIds
                if ((!snap.existsInFirestore && nextMemberIds.isNotEmpty()) || (snap.existsInFirestore && changed)) {
                    plans.add(
                        MembershipWritePlan(
                            email = email,
                            existsInFirestore = snap.existsInFirestore,
                            nextMemberFleetIds = nextMemberIds,
                            nextAdminFleetIds = nextAdminIds
                        )
                    )
                }
            }

            return MembershipValidationResult.Valid(plans)
        }
    }
}

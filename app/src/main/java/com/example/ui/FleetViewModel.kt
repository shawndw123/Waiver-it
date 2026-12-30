package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminAccount
import com.example.data.AdminCodeUpdateResult
import com.example.data.AdminManageResult
import com.example.data.AdminRepository
import com.example.data.EnterpriseStatus
import com.example.data.FleetEntity
import com.example.data.FleetRepository
import com.example.data.FleetSaveResult
import com.example.data.UserProfileEntity
import com.example.data.UserProfileRepository
import com.example.data.VehicleEntity
import com.example.data.VehicleSaveResult
import com.example.data.VehicleWithWaivers
import com.example.data.WaiverCategory
import com.example.data.WaiverItemEntity
import com.example.qr.VehicleDeepLink
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppSection {
    FLEETS,
    ENTERPRISE,
    ADMIN
}

enum class FleetFilter {
    ALL,
    WITH_WAIVERS,
    CLEAR
}

enum class WaiverFilter {
    ACTIVE,
    RESOLVED,
    ALL
}

sealed interface EnterpriseBootstrapState {
    data object Loading : EnterpriseBootstrapState
    data object NeedsSetup : EnterpriseBootstrapState
    data object Ready : EnterpriseBootstrapState
    data class Error(val message: String) : EnterpriseBootstrapState
}

sealed interface UserProfileState {
    data object Loading : UserProfileState
    data object NeedsUsername : UserProfileState
    data class Ready(val profile: UserProfileEntity) : UserProfileState
    data class Error(val message: String) : UserProfileState
}

data class FleetGroupUi(
    val fleet: FleetEntity,
    val vehicles: List<VehicleWithWaivers>,
    val isFleetAdmin: Boolean,
    val canManageMembers: Boolean,
    val canManageVehicles: Boolean,
    val hasDirectAccess: Boolean,
    val canLeaveFleet: Boolean
) {
    val vehicleCount: Int get() = vehicles.size
    val activeWaiverCount: Int get() = vehicles.sumOf { it.activeWaiverCount }
    val clearVehicleCount: Int get() = vehicles.count { it.activeWaiverCount == 0 }
}

sealed interface FleetFeedbackEvent {
    data class UsernameSaved(val username: String) : FleetFeedbackEvent
    data object AdminUnlocked : FleetFeedbackEvent
    data object AdminLocked : FleetFeedbackEvent
    data object AdminBootstrapComplete : FleetFeedbackEvent
    data object AdminAccessCodeUpdated : FleetFeedbackEvent
    data class AdminAdded(val email: String) : FleetFeedbackEvent
    data class AdminRemoved(val email: String) : FleetFeedbackEvent
    data class AdminTransferred(val newAdminEmail: String) : FleetFeedbackEvent
    data class FleetMembersUpdated(val fleetName: String) : FleetFeedbackEvent
    data class FleetCreated(val fleetName: String) : FleetFeedbackEvent
    data class FleetUpdated(val fleetName: String) : FleetFeedbackEvent
    data class FleetDeleted(val fleetName: String) : FleetFeedbackEvent
    data class FleetLeft(val fleetName: String) : FleetFeedbackEvent
    data class FleetAccessed(val fleetName: String) : FleetFeedbackEvent
    data class EditRequiresPasscode(val fleetName: String) : FleetFeedbackEvent
    data class VehicleAdded(val registrationNumber: String) : FleetFeedbackEvent
    data class VehicleUpdated(val registrationNumber: String) : FleetFeedbackEvent
    data class VehicleDeleted(val registrationNumber: String) : FleetFeedbackEvent
    data class VehicleFoundByQr(val registrationNumber: String) : FleetFeedbackEvent
    data class DeepLinkVehicleNotFound(val qrCode: String) : FleetFeedbackEvent
    data class VehicleQrUpdated(val registrationNumber: String) : FleetFeedbackEvent
    data object DuplicateQrCode : FleetFeedbackEvent
    data object WaiverAdded : FleetFeedbackEvent
    data object WaiverUpdated : FleetFeedbackEvent
    data object WaiverResolved : FleetFeedbackEvent
    data object WaiverReopened : FleetFeedbackEvent
    data object WaiverDeleted : FleetFeedbackEvent
    data class ExampleFleetsLoaded(
        val fleetsAdded: Int,
        val vehiclesAdded: Int,
        val waiversAdded: Int
    ) : FleetFeedbackEvent
    data object ExampleFleetsAlreadyLoaded : FleetFeedbackEvent
    data class ErrorMessage(val message: String) : FleetFeedbackEvent
}

data class FleetUiState(
    val isLoading: Boolean = true,
    val isSeedingExamples: Boolean = false,
    val syncError: String? = null,
    val userProfileState: UserProfileState = UserProfileState.Loading,
    val currentUsername: String = "",
    val bootstrapState: EnterpriseBootstrapState = EnterpriseBootstrapState.Loading,
    val currentUserEmail: String = "",
    val currentUserDisplayName: String = "",
    val isAdmin: Boolean = false,
    val isAdminUnlocked: Boolean = false,
    val isAnyFleetAdmin: Boolean = false,
    val admins: List<AdminAccount> = emptyList(),
    val activeSection: AppSection = AppSection.FLEETS,
    val fleets: List<FleetGroupUi> = emptyList(),
    val fleetHubSearchQuery: String = "",
    val filteredFleetsForHub: List<FleetGroupUi> = emptyList(),
    val activeFleetId: String? = null,
    val activeFleet: FleetGroupUi? = null,
    val allVehiclesCount: Int = 0,
    val vehiclesWithWaiversCount: Int = 0,
    val clearVehiclesCount: Int = 0,
    val totalActiveWaivers: Int = 0,
    val searchQuery: String = "",
    val fleetFilter: FleetFilter = FleetFilter.ALL,
    val filteredVehicles: List<VehicleWithWaivers> = emptyList(),
    val enterpriseTotalFleets: Int = 0,
    val enterpriseTotalVehicles: Int = 0,
    val enterpriseVehiclesWithWaiversCount: Int = 0,
    val enterpriseClearVehicles: Int = 0,
    val enterpriseTotalActiveWaivers: Int = 0,
    val enterpriseSearchQuery: String = "",
    val enterpriseStatusFilter: FleetFilter = FleetFilter.ALL,
    val enterpriseFleetFilterId: String? = null,
    val enterpriseGroupedFleets: List<FleetGroupUi> = emptyList(),
    val selectedVehicleId: String? = null,
    val selectedVehicle: VehicleWithWaivers? = null,
    val selectedVehicleFleet: FleetEntity? = null,
    val canEditSelectedVehicle: Boolean = false,
    val canManageSelectedVehicleFleet: Boolean = false,
    val waiverFilter: WaiverFilter = WaiverFilter.ACTIVE
) {
    val isSearchActive: Boolean
        get() = searchQuery.isNotBlank()

    val isEnterpriseSearchActive: Boolean
        get() = enterpriseSearchQuery.isNotBlank()

    val enterpriseMatchedVehicleCount: Int
        get() = enterpriseGroupedFleets.sumOf { it.vehicleCount }
}

private data class FleetNavState(
    val activeSection: AppSection,
    val fleetHubSearchQuery: String,
    val activeFleetId: String?,
    val selectedVehicleId: String?,
    val verifiedVehicleEditId: String?
)

private data class ActiveFleetFilterState(
    val searchQuery: String,
    val fleetFilter: FleetFilter,
    val waiverFilter: WaiverFilter
)

private data class EnterpriseFilterState(
    val searchQuery: String,
    val statusFilter: FleetFilter,
    val fleetFilterId: String?
)

private data class AdminSessionState(
    val userProfileState: UserProfileState,
    val bootstrapState: EnterpriseBootstrapState,
    val isAdmin: Boolean,
    val isAdminUnlocked: Boolean,
    val admins: List<AdminAccount>,
    val isSeedingExamples: Boolean
)

private data class CloudDataBundle(
    val fleets: List<FleetEntity> = emptyList(),
    val vehicles: List<VehicleEntity> = emptyList(),
    val waivers: List<WaiverItemEntity> = emptyList(),
    val loaded: Boolean = false,
    val error: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class FleetViewModel(
    private val fleetRepository: FleetRepository,
    private val adminRepository: AdminRepository,
    private val userProfileRepository: UserProfileRepository,
    private val currentUserId: String,
    currentUserEmail: String,
    private val currentUserDisplayName: String
) : ViewModel() {

    private val userEmailLower = AdminRepository.normalizeEmail(currentUserEmail)

    private val activeSectionFlow = MutableStateFlow(AppSection.FLEETS)
    private val fleetHubSearchQueryFlow = MutableStateFlow("")
    private val activeFleetIdFlow = MutableStateFlow<String?>(null)
    private val selectedVehicleIdFlow = MutableStateFlow<String?>(null)
    private val verifiedVehicleEditIdFlow = MutableStateFlow<String?>(null)
    private val isAdminUnlockedFlow = MutableStateFlow(false)
    private val isSeedingExamplesFlow = MutableStateFlow(false)
    private var hasAutoSeededThisSession = false
    private var hasReconciledMembershipsThisSession = false

    private val searchQueryFlow = MutableStateFlow("")
    private val fleetFilterFlow = MutableStateFlow(FleetFilter.ALL)
    private val waiverFilterFlow = MutableStateFlow(WaiverFilter.ACTIVE)

    private val enterpriseSearchQueryFlow = MutableStateFlow("")
    private val enterpriseStatusFilterFlow = MutableStateFlow(FleetFilter.ALL)
    private val enterpriseFleetFilterIdFlow = MutableStateFlow<String?>(null)

    private val _feedbackEvents = MutableSharedFlow<FleetFeedbackEvent>(extraBufferCapacity = 8)
    val feedbackEvents: SharedFlow<FleetFeedbackEvent> = _feedbackEvents.asSharedFlow()

    private val userProfileStateFlow: StateFlow<UserProfileState> =
        if (currentUserId.isBlank()) {
            MutableStateFlow(UserProfileState.NeedsUsername)
        } else {
            userProfileRepository.observeUserProfile(currentUserId)
                .map<UserProfileEntity?, UserProfileState> { profile ->
                    if (profile != null && UserProfileRepository.isValidUsername(profile.username)) {
                        UserProfileState.Ready(profile)
                    } else {
                        UserProfileState.NeedsUsername
                    }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing user profile", root)
                    emit(UserProfileState.Error(root.localizedMessage ?: "Failed to load user profile"))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = UserProfileState.Loading
                )
        }

    private val bootstrapStateFlow: StateFlow<EnterpriseBootstrapState> =
        adminRepository.observeEnterpriseStatus()
            .map<EnterpriseStatus?, EnterpriseBootstrapState> { status ->
                if (status != null && status.configured) {
                    EnterpriseBootstrapState.Ready
                } else {
                    EnterpriseBootstrapState.NeedsSetup
                }
            }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing enterprise status", root)
                emit(EnterpriseBootstrapState.Error(root.localizedMessage ?: "Failed to load enterprise configuration"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = EnterpriseBootstrapState.Loading
            )

    private val isAdminFlow: StateFlow<Boolean> =
        if (userEmailLower.isBlank()) {
            MutableStateFlow(false)
        } else {
            adminRepository.observeIsAdmin(userEmailLower)
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error checking admin role", root)
                    emit(false)
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = false
                )
        }

    private val canViewAllFleetsFlow: Flow<Boolean> = combine(
        isAdminFlow,
        isAdminUnlockedFlow
    ) { isAdmin, unlocked ->
        isAdmin && unlocked
    }

    private val adminsFlow: Flow<List<AdminAccount>> = canViewAllFleetsFlow.flatMapLatest { unlockedAdmin ->
        if (!unlockedAdmin) {
            flowOf(emptyList())
        } else {
            adminRepository.observeAdmins()
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing admin accounts", root)
                    emit(emptyList())
                }
        }
    }

    private val cloudDataFlow: Flow<CloudDataBundle> = combine(
        bootstrapStateFlow,
        canViewAllFleetsFlow
    ) { bootstrap, includeAll ->
        bootstrap to includeAll
    }.flatMapLatest { (bootstrap, includeAll) ->
        if (bootstrap != EnterpriseBootstrapState.Ready || userEmailLower.isBlank()) {
            flowOf(CloudDataBundle(loaded = bootstrap != EnterpriseBootstrapState.Loading))
        } else {
            combine(
                fleetRepository.observeFleets(userEmailLower, includeAll),
                fleetRepository.observeVehicles(userEmailLower, includeAll),
                fleetRepository.observeWaiverItems(userEmailLower, includeAll)
            ) { fleets, vehicles, waivers ->
                CloudDataBundle(
                    fleets = fleets,
                    vehicles = vehicles,
                    waivers = waivers,
                    loaded = true,
                    error = null
                )
            }.catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing cloud fleet data", root)
                emit(
                    CloudDataBundle(
                        loaded = true,
                        error = root.localizedMessage ?: "Unable to sync fleet records"
                    )
                )
            }
        }
    }

    private val onboardingSessionFlow = combine(
        userProfileStateFlow,
        bootstrapStateFlow
    ) { profileState, bootstrap ->
        profileState to bootstrap
    }

    private val adminSessionFlow = combine(
        onboardingSessionFlow,
        isAdminFlow,
        isAdminUnlockedFlow,
        adminsFlow,
        isSeedingExamplesFlow
    ) { (profileState, bootstrap), isAdmin, unlocked, admins, isSeeding ->
        val effectiveUnlocked = isAdmin && unlocked
        if (!isAdmin && unlocked) {
            isAdminUnlockedFlow.value = false
        }
        AdminSessionState(
            userProfileState = profileState,
            bootstrapState = bootstrap,
            isAdmin = isAdmin,
            isAdminUnlocked = effectiveUnlocked,
            admins = admins,
            isSeedingExamples = isSeeding
        )
    }

    private val navStateFlow = combine(
        activeSectionFlow,
        fleetHubSearchQueryFlow,
        activeFleetIdFlow,
        selectedVehicleIdFlow,
        verifiedVehicleEditIdFlow
    ) { section, hubQuery, activeFleetId, selectedVehicleId, verifiedVehicleEditId ->
        FleetNavState(
            activeSection = section,
            fleetHubSearchQuery = hubQuery,
            activeFleetId = activeFleetId,
            selectedVehicleId = selectedVehicleId,
            verifiedVehicleEditId = verifiedVehicleEditId
        )
    }

    private val activeFleetFilterStateFlow = combine(
        searchQueryFlow,
        fleetFilterFlow,
        waiverFilterFlow
    ) { query, filter, waiverFilter ->
        ActiveFleetFilterState(
            searchQuery = query,
            fleetFilter = filter,
            waiverFilter = waiverFilter
        )
    }

    private val enterpriseFilterStateFlow = combine(
        enterpriseSearchQueryFlow,
        enterpriseStatusFilterFlow,
        enterpriseFleetFilterIdFlow
    ) { query, statusFilter, fleetId ->
        EnterpriseFilterState(
            searchQuery = query,
            statusFilter = statusFilter,
            fleetFilterId = fleetId
        )
    }

    val uiState: StateFlow<FleetUiState> = combine(
        adminSessionFlow,
        cloudDataFlow,
        navStateFlow,
        activeFleetFilterStateFlow,
        enterpriseFilterStateFlow
    ) { adminSession, cloud, nav, activeFilters, enterpriseFilters ->
        // All signed-in users can view FLEETS and ENTERPRISE (scoped to assigned fleets).
        // Only Enterprise Admins can view the ADMIN tab.
        val effectiveSection = if (!adminSession.isAdmin && nav.activeSection == AppSection.ADMIN) {
            AppSection.FLEETS
        } else {
            nav.activeSection
        }

        // Strict defensive visibility scoping (mirrors Firestore rules):
        // Only unlocked Enterprise Admins see all fleets; everyone else sees ONLY fleets assigned to their email.
        val visibleFleets = if (adminSession.isAdminUnlocked) {
            cloud.fleets
        } else {
            cloud.fleets.filter { fleet ->
                fleet.assignedEmails.any { it.equals(userEmailLower, ignoreCase = true) }
            }
        }
        val visibleFleetIds = visibleFleets.map { it.id }.toSet()
        val visibleVehicles = cloud.vehicles.filter { it.fleetId in visibleFleetIds }
        val visibleVehicleIds = visibleVehicles.map { it.id }.toSet()
        val visibleWaivers = cloud.waivers.filter { it.vehicleId in visibleVehicleIds }

        val waiversByVehicle = visibleWaivers.groupBy { it.vehicleId }
        val allVehiclesWithWaivers = visibleVehicles.map { vehicle ->
            VehicleWithWaivers(
                vehicle = vehicle,
                waiverItems = waiversByVehicle[vehicle.id].orEmpty()
            )
        }
        val vehiclesByFleet = allVehiclesWithWaivers.groupBy { it.vehicle.fleetId }
        val fleetMap = visibleFleets.associateBy { it.id }

        val fleetGroups = visibleFleets.map { fleet ->
            val fleetVehicles = vehiclesByFleet[fleet.id].orEmpty()
            val isAssignedToUser = fleet.assignedEmails.any { it.equals(userEmailLower, ignoreCase = true) }
            val isFleetAdmin = fleet.hasFleetAdmin(userEmailLower)
            val isFleetAdminOrHigher = adminSession.isAdminUnlocked || isFleetAdmin
            FleetGroupUi(
                fleet = fleet,
                vehicles = fleetVehicles,
                isFleetAdmin = isFleetAdmin,
                canManageMembers = isFleetAdminOrHigher,
                canManageVehicles = isFleetAdminOrHigher,
                hasDirectAccess = adminSession.isAdminUnlocked || isAssignedToUser || !fleet.hasPasscode,
                canLeaveFleet = isAssignedToUser
            )
        }
        val isAnyFleetAdmin = fleetGroups.any { it.isFleetAdmin }

        val trimmedHubQuery = nav.fleetHubSearchQuery.trim()
        val filteredFleetsForHub = if (trimmedHubQuery.isBlank()) {
            fleetGroups
        } else {
            fleetGroups.filter { group ->
                group.fleet.name.contains(trimmedHubQuery, ignoreCase = true) ||
                    group.fleet.assignedEmails.any { it.contains(trimmedHubQuery, ignoreCase = true) } ||
                    group.fleet.fleetAdminEmails.any { it.contains(trimmedHubQuery, ignoreCase = true) }
            }
        }

        // Active fleet session is strictly transient (clears when user navigates back or switches tabs)
        val activeFleet = nav.activeFleetId?.let { id ->
            fleetGroups.firstOrNull { it.fleet.id == id }
        }

        val activeFleetVehicles = activeFleet?.vehicles.orEmpty()
        val trimmedQuery = activeFilters.searchQuery.trim()
        val activeWithWaiversCount = activeFleetVehicles.count { it.activeWaiverCount > 0 }
        val activeClearCount = activeFleetVehicles.count { it.activeWaiverCount == 0 }
        val activeTotalWaivers = activeFleetVehicles.sumOf { it.activeWaiverCount }

        val registrationMatched = if (trimmedQuery.isBlank()) {
            activeFleetVehicles
        } else {
            activeFleetVehicles.filter { item ->
                item.vehicle.registrationNumber.contains(trimmedQuery, ignoreCase = true) ||
                    item.vehicle.qrCode.contains(trimmedQuery, ignoreCase = true) ||
                    item.vehicle.serialNumber.contains(trimmedQuery, ignoreCase = true)
            }.sortedBy { it.vehicle.registrationNumber }
        }

        val filteredActiveVehicles = when (activeFilters.fleetFilter) {
            FleetFilter.ALL -> registrationMatched
            FleetFilter.WITH_WAIVERS -> registrationMatched.filter { it.activeWaiverCount > 0 }
            FleetFilter.CLEAR -> registrationMatched.filter { it.activeWaiverCount == 0 }
        }

        val enterpriseTotalVehicles = allVehiclesWithWaivers.size
        val enterpriseWithWaiversCount = allVehiclesWithWaivers.count { it.activeWaiverCount > 0 }
        val enterpriseClearCount = allVehiclesWithWaivers.count { it.activeWaiverCount == 0 }
        val enterpriseTotalActiveWaivers = allVehiclesWithWaivers.sumOf { it.activeWaiverCount }

        val entQuery = enterpriseFilters.searchQuery.trim()
        val validEnterpriseFleetFilterId = enterpriseFilters.fleetFilterId?.takeIf { id ->
            fleetMap.containsKey(id)
        }

        val enterpriseGrouped = fleetGroups
            .filter { group ->
                validEnterpriseFleetFilterId == null || group.fleet.id == validEnterpriseFleetFilterId
            }
            .map { group ->
                val fleetNameMatches = entQuery.isNotBlank() &&
                    group.fleet.name.contains(entQuery, ignoreCase = true)

                val matchedVehicles = group.vehicles.filter { item ->
                    val statusOk = when (enterpriseFilters.statusFilter) {
                        FleetFilter.ALL -> true
                        FleetFilter.WITH_WAIVERS -> item.activeWaiverCount > 0
                        FleetFilter.CLEAR -> item.activeWaiverCount == 0
                    }
                    if (!statusOk) return@filter false
                    if (entQuery.isBlank() || fleetNameMatches) return@filter true

                    val v = item.vehicle
                    v.registrationNumber.contains(entQuery, ignoreCase = true) ||
                        v.serialNumber.contains(entQuery, ignoreCase = true) ||
                        v.make.contains(entQuery, ignoreCase = true) ||
                        v.model.contains(entQuery, ignoreCase = true) ||
                        v.year.toString().contains(entQuery, ignoreCase = true) ||
                        v.qrCode.contains(entQuery, ignoreCase = true) ||
                        item.waiverItems.any { w ->
                            w.description.contains(entQuery, ignoreCase = true) ||
                                w.areaLocation.contains(entQuery, ignoreCase = true) ||
                                w.createdByUsername.contains(entQuery, ignoreCase = true)
                        }
                }.sortedBy { it.vehicle.registrationNumber }

                group.copy(vehicles = matchedVehicles)
            }
            .filter { group ->
                val isFiltered = entQuery.isNotBlank() ||
                    enterpriseFilters.statusFilter != FleetFilter.ALL
                !isFiltered || group.vehicles.isNotEmpty()
            }

        val selectedVehicle = nav.selectedVehicleId?.let { id ->
            allVehiclesWithWaivers.firstOrNull { it.vehicle.id == id }
        }
        val selectedVehicleFleet = selectedVehicle?.let { fleetMap[it.vehicle.fleetId] }
        val isAssignedToSelectedFleet = selectedVehicleFleet?.assignedEmails?.any {
            it.equals(userEmailLower, ignoreCase = true)
        } == true
        val canEditSelected = selectedVehicle != null &&
            selectedVehicleFleet != null && (
                adminSession.isAdminUnlocked ||
                    isAssignedToSelectedFleet ||
                    !selectedVehicleFleet.hasPasscode ||
                    activeFleet?.fleet?.id == selectedVehicleFleet.id ||
                    nav.verifiedVehicleEditId == selectedVehicle.vehicle.id
                )

        val canManageSelectedFleet = selectedVehicle != null &&
            selectedVehicleFleet != null &&
            (adminSession.isAdminUnlocked || selectedVehicleFleet.hasFleetAdmin(userEmailLower))
        val resolvedUsername = (adminSession.userProfileState as? UserProfileState.Ready)
            ?.profile
            ?.username
            .orEmpty()

        FleetUiState(
            isLoading = !cloud.loaded ||
                adminSession.userProfileState == UserProfileState.Loading ||
                adminSession.bootstrapState == EnterpriseBootstrapState.Loading,
            isSeedingExamples = adminSession.isSeedingExamples,
            syncError = cloud.error,
            userProfileState = adminSession.userProfileState,
            currentUsername = resolvedUsername,
            bootstrapState = adminSession.bootstrapState,
            currentUserEmail = userEmailLower,
            currentUserDisplayName = currentUserDisplayName,
            isAdmin = adminSession.isAdmin,
            isAdminUnlocked = adminSession.isAdminUnlocked,
            isAnyFleetAdmin = isAnyFleetAdmin,
            admins = adminSession.admins,
            activeSection = effectiveSection,
            fleets = fleetGroups,
            fleetHubSearchQuery = nav.fleetHubSearchQuery,
            filteredFleetsForHub = filteredFleetsForHub,
            activeFleetId = activeFleet?.fleet?.id,
            activeFleet = activeFleet,
            allVehiclesCount = activeFleetVehicles.size,
            vehiclesWithWaiversCount = activeWithWaiversCount,
            clearVehiclesCount = activeClearCount,
            totalActiveWaivers = activeTotalWaivers,
            searchQuery = activeFilters.searchQuery,
            fleetFilter = activeFilters.fleetFilter,
            filteredVehicles = filteredActiveVehicles,
            enterpriseTotalFleets = visibleFleets.size,
            enterpriseTotalVehicles = enterpriseTotalVehicles,
            enterpriseVehiclesWithWaiversCount = enterpriseWithWaiversCount,
            enterpriseClearVehicles = enterpriseClearCount,
            enterpriseTotalActiveWaivers = enterpriseTotalActiveWaivers,
            enterpriseSearchQuery = enterpriseFilters.searchQuery,
            enterpriseStatusFilter = enterpriseFilters.statusFilter,
            enterpriseFleetFilterId = validEnterpriseFleetFilterId,
            enterpriseGroupedFleets = enterpriseGrouped,
            selectedVehicleId = selectedVehicle?.vehicle?.id,
            selectedVehicle = selectedVehicle,
            selectedVehicleFleet = selectedVehicleFleet,
            canEditSelectedVehicle = canEditSelected,
            canManageSelectedVehicleFleet = canManageSelectedFleet,
            waiverFilter = activeFilters.waiverFilter
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = FleetUiState(
            currentUserEmail = userEmailLower,
            currentUserDisplayName = currentUserDisplayName
        )
    )

    init {
        viewModelScope.launch {
            uiState.collect { state ->
                if (!hasReconciledMembershipsThisSession &&
                    state.isAdminUnlocked &&
                    !state.isLoading &&
                    state.fleets.isNotEmpty()
                ) {
                    hasReconciledMembershipsThisSession = true
                    fleetRepository.reconcileUserMemberships(
                        fleets = state.fleets.map { it.fleet },
                        enterpriseAdminEmails = state.admins.map { it.email.lowercase() }.toSet() + userEmailLower
                    )
                }
            }
        }
    }

    // --- User Profile (Mandatory Username) ---

    fun saveUsername(
        rawUsername: String,
        onResult: (Result<String>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = userProfileRepository.saveUsername(rawUsername)
            result.onSuccess { savedName ->
                _feedbackEvents.tryEmit(FleetFeedbackEvent.UsernameSaved(savedName))
            }
            onResult(result)
        }
    }

    // --- Admin Bootstrap, Unlock & Multi-Admin Controls ---

    fun bootstrapEnterpriseAdmin(
        adminAccessCode: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val result = adminRepository.bootstrapEnterpriseAdmin(
                displayName = currentUserDisplayName,
                adminAccessCode = adminAccessCode
            )
            if (result.isSuccess) {
                isAdminUnlockedFlow.value = true
                _feedbackEvents.tryEmit(FleetFeedbackEvent.AdminBootstrapComplete)
                autoSeedExampleFleetsIfEmpty()
            }
            onResult(result)
        }
    }

    fun unlockAdminMode(
        candidateCode: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            val result = adminRepository.verifyAdminAccessCode(candidateCode)
            result.fold(
                onSuccess = { verified ->
                    if (verified) {
                        isAdminUnlockedFlow.value = true
                        _feedbackEvents.tryEmit(FleetFeedbackEvent.AdminUnlocked)
                        autoSeedExampleFleetsIfEmpty()
                    }
                    onResult(verified, null)
                },
                onFailure = { error ->
                    onResult(false, error.localizedMessage ?: "Failed to verify admin access code")
                }
            )
        }
    }

    private fun autoSeedExampleFleetsIfEmpty() {
        val currentUsername = uiState.value.currentUsername
        if (hasAutoSeededThisSession || isSeedingExamplesFlow.value || currentUsername.isBlank()) return
        hasAutoSeededThisSession = true
        viewModelScope.launch {
            isSeedingExamplesFlow.value = true
            try {
                val seedResult = fleetRepository.seedExampleFleets(
                    seederEmail = userEmailLower,
                    seederUsername = currentUsername,
                    onlyIfWorkspaceEmpty = true
                )
                seedResult.onSuccess { counts ->
                    if (counts.totalAdded > 0) {
                        _feedbackEvents.tryEmit(
                            FleetFeedbackEvent.ExampleFleetsLoaded(
                                fleetsAdded = counts.fleetsAdded,
                                vehiclesAdded = counts.vehiclesAdded,
                                waiversAdded = counts.waiversAdded
                            )
                        )
                    }
                }
            } finally {
                isSeedingExamplesFlow.value = false
            }
        }
    }

    fun loadExampleFleets() {
        if (isSeedingExamplesFlow.value) return
        viewModelScope.launch {
            if (!uiState.value.isAdminUnlocked) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage("Unlock Admin Mode to load example fleets")
                )
                return@launch
            }
            val currentUsername = uiState.value.currentUsername
            if (currentUsername.isBlank()) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage("Set your account username first")
                )
                return@launch
            }
            isSeedingExamplesFlow.value = true
            try {
                val seedResult = fleetRepository.seedExampleFleets(
                    seederEmail = userEmailLower,
                    seederUsername = currentUsername,
                    onlyIfWorkspaceEmpty = false
                )
                seedResult.fold(
                    onSuccess = { counts ->
                        if (counts.totalAdded > 0) {
                            _feedbackEvents.tryEmit(
                                FleetFeedbackEvent.ExampleFleetsLoaded(
                                    fleetsAdded = counts.fleetsAdded,
                                    vehiclesAdded = counts.vehiclesAdded,
                                    waiversAdded = counts.waiversAdded
                                )
                            )
                        } else {
                            _feedbackEvents.tryEmit(FleetFeedbackEvent.ExampleFleetsAlreadyLoaded)
                        }
                    },
                    onFailure = { err ->
                        _feedbackEvents.tryEmit(
                            FleetFeedbackEvent.ErrorMessage(
                                err.localizedMessage ?: "Failed to load example fleets"
                            )
                        )
                    }
                )
            } finally {
                isSeedingExamplesFlow.value = false
            }
        }
    }

    fun lockAdminMode() {
        isAdminUnlockedFlow.value = false
        selectedVehicleIdFlow.value = null
        verifiedVehicleEditIdFlow.value = null
        activeFleetIdFlow.value = null
        enterpriseFleetFilterIdFlow.value = null
        if (activeSectionFlow.value == AppSection.ADMIN) {
            activeSectionFlow.value = AppSection.FLEETS
        }
        _feedbackEvents.tryEmit(FleetFeedbackEvent.AdminLocked)
    }

    fun updateAdminAccessCode(
        currentCode: String,
        newCode: String,
        onResult: (AdminCodeUpdateResult) -> Unit
    ) {
        viewModelScope.launch {
            if (!uiState.value.isAdminUnlocked) {
                onResult(AdminCodeUpdateResult.Error("Unlock Admin Mode first"))
                return@launch
            }
            val result = adminRepository.updateAdminAccessCode(currentCode, newCode)
            if (result is AdminCodeUpdateResult.Success) {
                _feedbackEvents.tryEmit(FleetFeedbackEvent.AdminAccessCodeUpdated)
            }
            onResult(result)
        }
    }

    fun addAdmin(
        email: String,
        displayName: String,
        onResult: (AdminManageResult) -> Unit
    ) {
        viewModelScope.launch {
            if (!uiState.value.isAdminUnlocked) {
                onResult(AdminManageResult.Error("Unlock Admin Mode first"))
                return@launch
            }
            val result = adminRepository.addAdmin(email, displayName)
            if (result is AdminManageResult.Success) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.AdminAdded(AdminRepository.normalizeEmail(email))
                )
            }
            onResult(result)
        }
    }

    fun removeAdmin(
        email: String,
        onResult: (AdminManageResult) -> Unit
    ) {
        viewModelScope.launch {
            if (!uiState.value.isAdminUnlocked) {
                onResult(AdminManageResult.Error("Unlock Admin Mode first"))
                return@launch
            }
            val normalized = AdminRepository.normalizeEmail(email)
            val result = adminRepository.removeAdmin(normalized)
            if (result is AdminManageResult.Success) {
                if (normalized == userEmailLower) {
                    isAdminUnlockedFlow.value = false
                    if (activeSectionFlow.value == AppSection.ADMIN) {
                        activeSectionFlow.value = AppSection.FLEETS
                    }
                    activeFleetIdFlow.value = null
                    selectedVehicleIdFlow.value = null
                    verifiedVehicleEditIdFlow.value = null
                }
                _feedbackEvents.tryEmit(FleetFeedbackEvent.AdminRemoved(normalized))
            }
            onResult(result)
        }
    }

    fun transferAdminTo(
        newAdminEmail: String,
        newDisplayName: String,
        onResult: (AdminManageResult) -> Unit
    ) {
        viewModelScope.launch {
            if (!uiState.value.isAdminUnlocked) {
                onResult(AdminManageResult.Error("Unlock Admin Mode first"))
                return@launch
            }
            val normalizedNew = AdminRepository.normalizeEmail(newAdminEmail)
            val result = adminRepository.transferAdminTo(normalizedNew, newDisplayName)
            if (result is AdminManageResult.Success) {
                isAdminUnlockedFlow.value = false
                if (activeSectionFlow.value == AppSection.ADMIN) {
                    activeSectionFlow.value = AppSection.FLEETS
                }
                activeFleetIdFlow.value = null
                selectedVehicleIdFlow.value = null
                verifiedVehicleEditIdFlow.value = null
                _feedbackEvents.tryEmit(FleetFeedbackEvent.AdminTransferred(normalizedNew))
            }
            onResult(result)
        }
    }

    // --- Navigation & Filtering ---

    fun selectSection(section: AppSection) {
        if (!uiState.value.isAdmin && section == AppSection.ADMIN) return
        activeSectionFlow.value = section
        // Leaving a fleet or switching tabs automatically ends per-visit passcode access
        activeFleetIdFlow.value = null
        selectedVehicleIdFlow.value = null
        verifiedVehicleEditIdFlow.value = null
        searchQueryFlow.value = ""
        fleetFilterFlow.value = FleetFilter.ALL
    }

    fun onFleetHubSearchChange(query: String) {
        fleetHubSearchQueryFlow.value = query
    }

    fun clearFleetHubSearch() {
        fleetHubSearchQueryFlow.value = ""
    }

    fun openFleetDirectly(fleet: FleetEntity) {
        val isAssigned = fleet.assignedEmails.any { it.equals(userEmailLower, ignoreCase = true) }
        if (uiState.value.isAdminUnlocked || isAssigned || !fleet.hasPasscode) {
            activeSectionFlow.value = AppSection.FLEETS
            activeFleetIdFlow.value = fleet.id
            selectedVehicleIdFlow.value = null
            verifiedVehicleEditIdFlow.value = null
            searchQueryFlow.value = ""
            fleetFilterFlow.value = FleetFilter.ALL
        }
    }

    fun openNoPasscodeFleet(fleet: FleetEntity) {
        openFleetDirectly(fleet)
    }

    fun exitActiveFleet() {
        activeFleetIdFlow.value = null
        selectedVehicleIdFlow.value = null
        verifiedVehicleEditIdFlow.value = null
        searchQueryFlow.value = ""
        fleetFilterFlow.value = FleetFilter.ALL
    }

    /**
     * Verifies the fleet passcode for a single active visit. Leaving the fleet or switching tabs
     * clears access automatically without any manual lock step.
     */
    fun accessFleetWithPasscode(
        fleet: FleetEntity,
        passcode: String,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val verified = fleetRepository.verifyFleetPasscode(fleet, passcode)
            if (verified) {
                activeSectionFlow.value = AppSection.FLEETS
                activeFleetIdFlow.value = fleet.id
                selectedVehicleIdFlow.value = null
                verifiedVehicleEditIdFlow.value = null
                searchQueryFlow.value = ""
                fleetFilterFlow.value = FleetFilter.ALL
                _feedbackEvents.tryEmit(FleetFeedbackEvent.FleetAccessed(fleet.name))
            }
            onResult(verified)
        }
    }

    /**
     * Grants transient edit permission for a single vehicle inspection from the Enterprise tab.
     * Clears automatically as soon as the user closes or changes the selected vehicle.
     */
    fun verifyPasscodeForVehicleEdit(
        fleet: FleetEntity,
        vehicleId: String,
        passcode: String,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val verified = fleetRepository.verifyFleetPasscode(fleet, passcode)
            if (verified) {
                verifiedVehicleEditIdFlow.value = vehicleId
                _feedbackEvents.tryEmit(FleetFeedbackEvent.FleetAccessed(fleet.name))
            }
            onResult(verified)
        }
    }

    // --- Fleet CRUD, Fleet Admins & Google Account Assignment ---

    fun createFleet(
        name: String,
        passcode: String,
        assignedEmails: List<String>,
        fleetAdminEmails: List<String> = emptyList(),
        onResult: (FleetSaveResult) -> Unit
    ) {
        viewModelScope.launch {
            if (!uiState.value.isAdminUnlocked) {
                onResult(FleetSaveResult.Error("Unlock Admin Mode to create fleets"))
                return@launch
            }
            val result = fleetRepository.createFleet(
                name = name,
                passcode = passcode,
                assignedEmails = assignedEmails,
                fleetAdminEmails = fleetAdminEmails,
                existingFleets = uiState.value.fleets.map { it.fleet }
            )
            if (result is FleetSaveResult.Success) {
                activeSectionFlow.value = AppSection.FLEETS
                activeFleetIdFlow.value = result.fleetId
                selectedVehicleIdFlow.value = null
                verifiedVehicleEditIdFlow.value = null
                searchQueryFlow.value = ""
                fleetFilterFlow.value = FleetFilter.ALL
                _feedbackEvents.tryEmit(FleetFeedbackEvent.FleetCreated(name.trim()))
            }
            onResult(result)
        }
    }

    fun updateFleet(
        existingFleet: FleetEntity,
        newName: String,
        currentPasscode: String?,
        newPasscode: String?,
        newAssignedEmails: List<String>?,
        newFleetAdminEmails: List<String>? = null,
        onResult: (FleetSaveResult) -> Unit
    ) {
        viewModelScope.launch {
            val adminUnlocked = uiState.value.isAdminUnlocked
            if (!adminUnlocked && !isFleetWritable(existingFleet)) {
                _feedbackEvents.tryEmit(FleetFeedbackEvent.EditRequiresPasscode(existingFleet.name))
                onResult(FleetSaveResult.IncorrectCurrentPasscode)
                return@launch
            }
            val result = fleetRepository.updateFleet(
                existingFleet = existingFleet,
                newName = newName,
                currentPasscode = currentPasscode,
                newPasscode = newPasscode,
                newAssignedEmails = if (adminUnlocked) newAssignedEmails else null,
                newFleetAdminEmails = if (adminUnlocked) newFleetAdminEmails else null,
                isAdminUnlocked = adminUnlocked,
                callerEmailLower = userEmailLower,
                existingFleets = uiState.value.fleets.map { it.fleet }
            )
            if (result is FleetSaveResult.Success) {
                _feedbackEvents.tryEmit(FleetFeedbackEvent.FleetUpdated(newName.trim()))
            }
            onResult(result)
        }
    }

    fun updateFleetMembers(
        fleet: FleetEntity,
        assignedEmails: List<String>,
        fleetAdminEmails: List<String>?,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val enterpriseAdmin = uiState.value.isAdminUnlocked
            val fleetAdmin = fleet.hasFleetAdmin(userEmailLower)
            if (!enterpriseAdmin && !fleetAdmin) {
                onResult(
                    Result.failure(
                        IllegalStateException("Only an Enterprise Admin or Fleet Admin for this fleet can manage members")
                    )
                )
                return@launch
            }
            val result = fleetRepository.updateFleetMembers(
                fleet = fleet,
                assignedEmails = assignedEmails,
                fleetAdminEmails = if (enterpriseAdmin) fleetAdminEmails else null,
                isEnterpriseAdmin = enterpriseAdmin,
                callerEmailLower = userEmailLower
            )
            if (result.isSuccess) {
                _feedbackEvents.tryEmit(FleetFeedbackEvent.FleetMembersUpdated(fleet.name))
            }
            onResult(result)
        }
    }

    fun deleteFleet(fleet: FleetEntity) {
        viewModelScope.launch {
            if (!uiState.value.isAdminUnlocked) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage("Only an unlocked Enterprise Admin can delete a fleet")
                )
                return@launch
            }
            if (activeFleetIdFlow.value == fleet.id) {
                activeFleetIdFlow.value = null
            }
            if (uiState.value.selectedVehicle?.vehicle?.fleetId == fleet.id) {
                selectedVehicleIdFlow.value = null
                verifiedVehicleEditIdFlow.value = null
            }
            if (enterpriseFleetFilterIdFlow.value == fleet.id) {
                enterpriseFleetFilterIdFlow.value = null
            }
            val result = fleetRepository.deleteFleet(fleet)
            if (result.isSuccess) {
                _feedbackEvents.tryEmit(FleetFeedbackEvent.FleetDeleted(fleet.name))
            } else {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to delete fleet"
                    )
                )
            }
        }
    }

    fun leaveFleet(
        fleet: FleetEntity,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = fleetRepository.leaveFleet(
                fleet = fleet,
                callerEmailLower = userEmailLower
            )
            if (result.isSuccess) {
                if (activeFleetIdFlow.value == fleet.id) {
                    activeFleetIdFlow.value = null
                }
                if (uiState.value.selectedVehicle?.vehicle?.fleetId == fleet.id) {
                    selectedVehicleIdFlow.value = null
                    verifiedVehicleEditIdFlow.value = null
                }
                if (enterpriseFleetFilterIdFlow.value == fleet.id) {
                    enterpriseFleetFilterIdFlow.value = null
                }
                _feedbackEvents.tryEmit(FleetFeedbackEvent.FleetLeft(fleet.name))
            } else {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to leave fleet"
                    )
                )
            }
            onResult(result)
        }
    }

    // --- Search, Filters & Selection ---

    fun onSearchQueryChange(query: String) {
        searchQueryFlow.value = query
    }

    fun clearSearch() {
        searchQueryFlow.value = ""
    }

    fun onFleetFilterChange(filter: FleetFilter) {
        fleetFilterFlow.value = filter
    }

    fun onEnterpriseSearchQueryChange(query: String) {
        enterpriseSearchQueryFlow.value = query
    }

    fun clearEnterpriseSearch() {
        enterpriseSearchQueryFlow.value = ""
    }

    fun onEnterpriseStatusFilterChange(filter: FleetFilter) {
        enterpriseStatusFilterFlow.value = filter
    }

    fun onEnterpriseFleetFilterChange(fleetId: String?) {
        enterpriseFleetFilterIdFlow.value = fleetId
    }

    fun selectVehicle(vehicleId: String) {
        if (selectedVehicleIdFlow.value != vehicleId) {
            verifiedVehicleEditIdFlow.value = null
        }
        selectedVehicleIdFlow.value = vehicleId
        waiverFilterFlow.value = WaiverFilter.ACTIVE
    }

    fun clearSelection() {
        selectedVehicleIdFlow.value = null
        verifiedVehicleEditIdFlow.value = null
    }

    fun onWaiverFilterChange(filter: WaiverFilter) {
        waiverFilterFlow.value = filter
    }

    // --- QR Lookup & Vehicle / Waiver CRUD ---

    fun lookupVehicleByQrCode(
        rawCode: String,
        onNotFound: (String) -> Unit
    ) {
        val normalized = VehicleDeepLink.extractCode(rawCode)
        if (normalized.isEmpty()) {
            if (rawCode.isNotBlank()) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage("Unsupported QR code format.")
                )
            }
            return
        }

        val visibleVehicles = uiState.value.fleets.flatMap { it.vehicles }.map { it.vehicle }
        val match = visibleVehicles.firstOrNull {
            it.qrCode.equals(normalized, ignoreCase = true) ||
                it.registrationNumber.equals(normalized, ignoreCase = true)
        }
        if (match != null) {
            if (activeFleetIdFlow.value != match.fleetId) {
                verifiedVehicleEditIdFlow.value = null
            }
            val fleetGroup = uiState.value.fleets.firstOrNull { it.fleet.id == match.fleetId }
            if (fleetGroup != null && fleetGroup.hasDirectAccess) {
                activeFleetIdFlow.value = match.fleetId
            }
            selectedVehicleIdFlow.value = match.id
            waiverFilterFlow.value = WaiverFilter.ACTIVE
            _feedbackEvents.tryEmit(FleetFeedbackEvent.VehicleFoundByQr(match.registrationNumber))
        } else {
            onNotFound(normalized)
        }
    }

    /**
     * Resolves an incoming OS camera deep link strictly within
     * the signed-in user's accessible fleets so unauthorized fleets are never exposed.
     */
    fun resolveVehicleDeepLink(rawCode: String) {
        val normalized = VehicleDeepLink.extractCode(rawCode)
        if (normalized.isEmpty()) return

        val visibleVehicles = uiState.value.fleets.flatMap { it.vehicles }.map { it.vehicle }
        val match = visibleVehicles.firstOrNull {
            it.qrCode.equals(normalized, ignoreCase = true) ||
                it.registrationNumber.equals(normalized, ignoreCase = true)
        }
        if (match != null) {
            activeSectionFlow.value = AppSection.FLEETS
            val fleetGroup = uiState.value.fleets.firstOrNull { it.fleet.id == match.fleetId }
            if (fleetGroup != null && fleetGroup.hasDirectAccess) {
                activeFleetIdFlow.value = match.fleetId
            }
            selectedVehicleIdFlow.value = match.id
            waiverFilterFlow.value = WaiverFilter.ACTIVE
            _feedbackEvents.tryEmit(FleetFeedbackEvent.VehicleFoundByQr(match.registrationNumber))
        } else {
            _feedbackEvents.tryEmit(FleetFeedbackEvent.DeepLinkVehicleNotFound(normalized))
        }
    }

    fun updateVehicleQrCode(
        vehicle: VehicleEntity,
        newQrCode: String
    ) {
        viewModelScope.launch {
            val fleet = findVisibleFleet(vehicle.fleetId)
            if (fleet == null || !isFleetWritable(fleet, vehicle.id)) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.EditRequiresPasscode(fleet?.name.orEmpty())
                )
                return@launch
            }
            val visibleVehicles = uiState.value.fleets.flatMap { it.vehicles }.map { it.vehicle }
            val result = fleetRepository.updateVehicleQrCode(vehicle, newQrCode, visibleVehicles)
            when (result) {
                is VehicleSaveResult.Success -> {
                    _feedbackEvents.tryEmit(FleetFeedbackEvent.VehicleQrUpdated(vehicle.registrationNumber))
                }
                VehicleSaveResult.DuplicateQrCode -> {
                    _feedbackEvents.tryEmit(FleetFeedbackEvent.DuplicateQrCode)
                }
                is VehicleSaveResult.Error -> {
                    _feedbackEvents.tryEmit(FleetFeedbackEvent.ErrorMessage(result.message))
                }
                VehicleSaveResult.DuplicateRegistration,
                VehicleSaveResult.FleetLocked -> Unit
            }
        }
    }

    fun saveVehicle(
        targetFleetId: String,
        existingVehicle: VehicleEntity?,
        registrationNumber: String,
        serialNumber: String,
        make: String,
        model: String,
        year: Int,
        qrCode: String = "",
        onResult: (VehicleSaveResult) -> Unit
    ) {
        viewModelScope.launch {
            val effectiveFleetId = existingVehicle?.fleetId ?: targetFleetId
            val fleet = findVisibleFleet(effectiveFleetId)
            if (fleet == null || !isFleetWritable(fleet, existingVehicle?.id)) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.EditRequiresPasscode(fleet?.name.orEmpty())
                )
                onResult(VehicleSaveResult.FleetLocked)
                return@launch
            }
            if (existingVehicle == null && !canManageFleetVehicles(fleet)) {
                val message = "Only a Fleet Admin or Enterprise Admin can add vehicles"
                _feedbackEvents.tryEmit(FleetFeedbackEvent.ErrorMessage(message))
                onResult(VehicleSaveResult.Error(message))
                return@launch
            }
            val visibleVehicles = uiState.value.fleets.flatMap { it.vehicles }.map { it.vehicle }
            val result = if (existingVehicle == null) {
                fleetRepository.addVehicle(
                    fleetId = effectiveFleetId,
                    registrationNumber = registrationNumber,
                    serialNumber = serialNumber,
                    make = make,
                    model = model,
                    year = year,
                    qrCode = qrCode,
                    visibleVehicles = visibleVehicles
                )
            } else {
                fleetRepository.updateVehicle(
                    existingVehicle = existingVehicle,
                    registrationNumber = registrationNumber,
                    serialNumber = serialNumber,
                    make = make,
                    model = model,
                    year = year,
                    qrCode = qrCode,
                    visibleVehicles = visibleVehicles
                )
            }

            if (result is VehicleSaveResult.Success) {
                val normalizedReg = registrationNumber.trim().uppercase()
                if (existingVehicle == null) {
                    selectedVehicleIdFlow.value = result.vehicleId
                    _feedbackEvents.tryEmit(FleetFeedbackEvent.VehicleAdded(normalizedReg))
                } else {
                    _feedbackEvents.tryEmit(FleetFeedbackEvent.VehicleUpdated(normalizedReg))
                }
            } else if (result is VehicleSaveResult.Error) {
                _feedbackEvents.tryEmit(FleetFeedbackEvent.ErrorMessage(result.message))
            }
            onResult(result)
        }
    }

    fun deleteVehicle(vehicle: VehicleEntity) {
        viewModelScope.launch {
            val fleet = findVisibleFleet(vehicle.fleetId)
            if (fleet == null || !isFleetWritable(fleet, vehicle.id)) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.EditRequiresPasscode(fleet?.name.orEmpty())
                )
                return@launch
            }
            if (!canManageFleetVehicles(fleet)) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage(
                        "Only a Fleet Admin or Enterprise Admin can remove vehicles"
                    )
                )
                return@launch
            }
            val waiverIds = uiState.value.fleets
                .flatMap { it.vehicles }
                .firstOrNull { it.vehicle.id == vehicle.id }
                ?.waiverItems
                ?.map { it.id }
                .orEmpty()

            if (selectedVehicleIdFlow.value == vehicle.id) {
                selectedVehicleIdFlow.value = null
                verifiedVehicleEditIdFlow.value = null
            }
            val result = fleetRepository.deleteVehicle(vehicle.id, waiverIds)
            if (result.isSuccess) {
                _feedbackEvents.tryEmit(FleetFeedbackEvent.VehicleDeleted(vehicle.registrationNumber))
            } else {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to delete vehicle"
                    )
                )
            }
        }
    }

    fun saveWaiverItem(
        vehicle: VehicleEntity,
        existingItem: WaiverItemEntity?,
        category: WaiverCategory,
        areaLocation: String,
        description: String,
        safetyVerified: Boolean,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            val fleet = findVisibleFleet(vehicle.fleetId)
            if (fleet == null || !isFleetWritable(fleet, vehicle.id)) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.EditRequiresPasscode(fleet?.name.orEmpty())
                )
                onComplete()
                return@launch
            }
            val result = if (existingItem == null) {
                val creatorUsername = uiState.value.currentUsername
                if (creatorUsername.isBlank()) {
                    _feedbackEvents.tryEmit(
                        FleetFeedbackEvent.ErrorMessage(
                            "Set your account username before adding a waiver item"
                        )
                    )
                    onComplete()
                    return@launch
                }
                fleetRepository.addWaiverItem(
                    vehicle = vehicle,
                    category = category,
                    areaLocation = areaLocation,
                    description = description,
                    safetyVerified = safetyVerified,
                    createdByUsername = creatorUsername
                )
            } else {
                fleetRepository.updateWaiverItem(
                    existingItem = existingItem,
                    category = category,
                    areaLocation = areaLocation,
                    description = description,
                    safetyVerified = safetyVerified
                )
            }
            if (result.isSuccess) {
                if (existingItem == null) {
                    waiverFilterFlow.value = WaiverFilter.ACTIVE
                    _feedbackEvents.tryEmit(FleetFeedbackEvent.WaiverAdded)
                } else {
                    _feedbackEvents.tryEmit(FleetFeedbackEvent.WaiverUpdated)
                }
            } else {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to save waiver item"
                    )
                )
            }
            onComplete()
        }
    }

    fun toggleWaiverResolved(vehicle: VehicleEntity, item: WaiverItemEntity) {
        viewModelScope.launch {
            val fleet = findVisibleFleet(vehicle.fleetId)
            if (fleet == null || !isFleetWritable(fleet, vehicle.id)) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.EditRequiresPasscode(fleet?.name.orEmpty())
                )
                return@launch
            }
            val result = fleetRepository.toggleWaiverResolved(item)
            if (result.isSuccess) {
                if (item.resolved) {
                    _feedbackEvents.tryEmit(FleetFeedbackEvent.WaiverReopened)
                } else {
                    _feedbackEvents.tryEmit(FleetFeedbackEvent.WaiverResolved)
                }
            } else {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to update waiver status"
                    )
                )
            }
        }
    }

    fun deleteWaiverItem(vehicle: VehicleEntity, item: WaiverItemEntity) {
        viewModelScope.launch {
            val fleet = findVisibleFleet(vehicle.fleetId)
            if (fleet == null || !isFleetWritable(fleet, vehicle.id)) {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.EditRequiresPasscode(fleet?.name.orEmpty())
                )
                return@launch
            }
            val result = fleetRepository.deleteWaiverItem(item)
            if (result.isSuccess) {
                _feedbackEvents.tryEmit(FleetFeedbackEvent.WaiverDeleted)
            } else {
                _feedbackEvents.tryEmit(
                    FleetFeedbackEvent.ErrorMessage(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to delete waiver item"
                    )
                )
            }
        }
    }

    private fun findVisibleFleet(fleetId: String): FleetEntity? =
        uiState.value.fleets.firstOrNull { it.fleet.id == fleetId }?.fleet

    private fun canManageFleetVehicles(fleet: FleetEntity): Boolean =
        uiState.value.isAdminUnlocked || fleet.hasFleetAdmin(userEmailLower)

    private fun isFleetWritable(fleet: FleetEntity, forVehicleId: String? = null): Boolean {
        val isAssigned = fleet.assignedEmails.any { it.equals(userEmailLower, ignoreCase = true) }
        return uiState.value.isAdminUnlocked ||
            isAssigned ||
            !fleet.hasPasscode ||
            activeFleetIdFlow.value == fleet.id ||
            (forVehicleId != null && verifiedVehicleEditIdFlow.value == forVehicleId)
    }

    private fun unwrapFirestoreError(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    private companion object {
        const val TAG = "FleetViewModel"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

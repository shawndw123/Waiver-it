package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.authStateFlow
import com.example.auth.signOutWithCredentialClear
import com.example.data.AdminRepository
import com.example.data.FleetEntity
import com.example.data.FleetRepository
import com.example.data.UserProfileRepository
import com.example.data.VehicleEntity
import com.example.data.WaiverItemEntity
import com.example.qr.VehicleDeepLink
import com.example.ui.AppSection
import com.example.ui.EnterpriseBootstrapState
import com.example.ui.FleetFeedbackEvent
import com.example.ui.FleetViewModel
import com.example.ui.UserProfileState
import com.example.ui.components.AccountMenuDialog
import com.example.ui.components.AdminBootstrapScreen
import com.example.ui.components.AdminUnlockDialog
import com.example.ui.components.FleetFormSheet
import com.example.ui.components.FleetMembersSheet
import com.example.ui.components.FleetPasscodeDialog
import com.example.ui.components.QrScanMode
import com.example.ui.components.QrScannerOverlay
import com.example.ui.components.UsernameSetupScreen
import com.example.ui.components.VehicleFormSheet
import com.example.ui.components.VehicleQrSheet
import com.example.ui.components.WaiverFormSheet
import com.example.ui.screens.AdminConsolePane
import com.example.ui.screens.EnterpriseOverviewPane
import com.example.ui.screens.FleetDirectoryPane
import com.example.ui.screens.FleetHubPane
import com.example.ui.screens.VehicleDetailPane
import com.example.ui.theme.FleetTrackerTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private sealed interface ActiveQrScanRequest {
    data object SearchVehicle : ActiveQrScanRequest
    data object AssignToForm : ActiveQrScanRequest
    data class ReassignVehicle(val vehicle: VehicleEntity) : ActiveQrScanRequest
}

private sealed interface PendingPasscodeAction {
    data class EnterFleet(val fleet: FleetEntity) : PendingPasscodeAction
    data class EditVehicle(val fleet: FleetEntity, val vehicleId: String) : PendingPasscodeAction
}

class MainActivity : ComponentActivity() {
    private val pendingDeepLinkCodeFlow = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        VehicleDeepLink.extractFromIntent(intent)?.let { code ->
            pendingDeepLinkCodeFlow.value = code
        }

        setContent {
            FleetTrackerTheme {
                AppContent(
                    pendingDeepLinkCodeFlow = pendingDeepLinkCodeFlow,
                    onConsumeDeepLink = { pendingDeepLinkCodeFlow.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        VehicleDeepLink.extractFromIntent(intent)?.let { code ->
            pendingDeepLinkCodeFlow.value = code
        }
    }
}

@Composable
private fun AppContent(
    pendingDeepLinkCodeFlow: StateFlow<String?>,
    onConsumeDeepLink: () -> Unit
) {
    val auth = remember { Firebase.auth }
    val currentUser by remember(auth) { auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            FleetTrackerWorkspace(
                currentUser = user,
                pendingDeepLinkCodeFlow = pendingDeepLinkCodeFlow,
                onConsumeDeepLink = onConsumeDeepLink
            )
        }
    }
}

@Composable
private fun FleetTrackerWorkspace(
    currentUser: FirebaseUser,
    pendingDeepLinkCodeFlow: StateFlow<String?>,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val fleetViewModel: FleetViewModel = viewModel(
        key = currentUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(
                    app.getString(R.string.firestore_database_id)
                )
                FleetViewModel(
                    fleetRepository = FleetRepository(db),
                    adminRepository = AdminRepository(db),
                    userProfileRepository = UserProfileRepository(db),
                    currentUserId = currentUser.uid,
                    currentUserEmail = currentUser.email.orEmpty(),
                    currentUserDisplayName = currentUser.displayName.orEmpty()
                )
            }
        }
    )

    val handleSignOut: () -> Unit = {
        signOutWithCredentialClear(
            credentialManager = credentialManager,
            scope = scope
        )
    }

    val uiState by fleetViewModel.uiState.collectAsStateWithLifecycle()

    when (val profileState = uiState.userProfileState) {
        UserProfileState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = stringResource(R.string.loading_profile_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        UserProfileState.NeedsUsername -> {
            UsernameSetupScreen(
                userEmail = uiState.currentUserEmail,
                onSaveUsername = fleetViewModel::saveUsername,
                onSignOutClick = handleSignOut
            )
            return
        }

        is UserProfileState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.widthIn(max = 460.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = stringResource(R.string.profile_error_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = profileState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = handleSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_error_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_switch_google_account))
                        }
                    }
                }
            }
            return
        }

        is UserProfileState.Ready -> Unit
    }

    when (val bootstrap = uiState.bootstrapState) {
        EnterpriseBootstrapState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = stringResource(R.string.loading_enterprise_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        EnterpriseBootstrapState.NeedsSetup -> {
            AdminBootstrapScreen(
                userEmail = uiState.currentUserEmail,
                onSetupSubmit = fleetViewModel::bootstrapEnterpriseAdmin,
                onSignOutClick = handleSignOut
            )
        }

        is EnterpriseBootstrapState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.widthIn(max = 460.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = stringResource(R.string.bootstrap_error_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = bootstrap.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = handleSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("bootstrap_error_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_switch_google_account))
                        }
                    }
                }
            }
        }

        EnterpriseBootstrapState.Ready -> {
            FleetTrackerApp(
                fleetViewModel = fleetViewModel,
                pendingDeepLinkCodeFlow = pendingDeepLinkCodeFlow,
                onConsumeDeepLink = onConsumeDeepLink,
                onSignOutClick = handleSignOut
            )
        }
    }
}

@Composable
fun FleetTrackerApp(
    fleetViewModel: FleetViewModel,
    pendingDeepLinkCodeFlow: StateFlow<String?>,
    onConsumeDeepLink: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val uiState by fleetViewModel.uiState.collectAsStateWithLifecycle()
    val pendingDeepLinkCode by pendingDeepLinkCodeFlow.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(pendingDeepLinkCode, uiState.isLoading, uiState.bootstrapState) {
        val code = pendingDeepLinkCode ?: return@LaunchedEffect
        if (uiState.bootstrapState == EnterpriseBootstrapState.Ready && !uiState.isLoading) {
            fleetViewModel.resolveVehicleDeepLink(code)
            onConsumeDeepLink()
        }
    }

    var showAdminUnlockDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var fleetForMembersSheet by remember { mutableStateOf<FleetEntity?>(null) }

    var showFleetSheet by remember { mutableStateOf(false) }
    var fleetBeingEdited by remember { mutableStateOf<FleetEntity?>(null) }
    var editingFleetVehicleCount by remember { mutableStateOf(0) }
    var pendingPasscodeAction by remember { mutableStateOf<PendingPasscodeAction?>(null) }

    var showVehicleSheet by remember { mutableStateOf(false) }
    var vehicleBeingEdited by remember { mutableStateOf<VehicleEntity?>(null) }
    var targetFleetIdForNewVehicle by remember { mutableStateOf<String?>(null) }
    var prefillQrForNewVehicle by remember { mutableStateOf<String?>(null) }
    var scannedQrForForm by remember { mutableStateOf<String?>(null) }

    var showWaiverSheet by remember { mutableStateOf(false) }
    var waiverBeingEdited by remember { mutableStateOf<WaiverItemEntity?>(null) }

    var showVehicleQrSheet by remember { mutableStateOf(false) }
    var activeQrScanRequest by remember { mutableStateOf<ActiveQrScanRequest?>(null) }
    var unmatchedQrCode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(fleetViewModel) {
        fleetViewModel.feedbackEvents.collect { event ->
            val message = when (event) {
                is FleetFeedbackEvent.UsernameSaved ->
                    context.getString(R.string.msg_username_saved, event.username)
                FleetFeedbackEvent.AdminUnlocked ->
                    context.getString(R.string.msg_admin_unlocked)
                FleetFeedbackEvent.AdminLocked ->
                    context.getString(R.string.msg_admin_locked)
                FleetFeedbackEvent.AdminBootstrapComplete ->
                    context.getString(R.string.msg_admin_bootstrap_complete)
                FleetFeedbackEvent.AdminAccessCodeUpdated ->
                    context.getString(R.string.msg_admin_code_updated)
                is FleetFeedbackEvent.AdminAdded ->
                    context.getString(R.string.msg_admin_added, event.email)
                is FleetFeedbackEvent.AdminRemoved ->
                    context.getString(R.string.msg_admin_removed, event.email)
                is FleetFeedbackEvent.AdminTransferred ->
                    context.getString(R.string.msg_admin_transferred, event.newAdminEmail)
                is FleetFeedbackEvent.FleetMembersUpdated ->
                    context.getString(R.string.msg_fleet_members_updated, event.fleetName)
                is FleetFeedbackEvent.FleetCreated ->
                    context.getString(R.string.msg_fleet_created, event.fleetName)
                is FleetFeedbackEvent.FleetUpdated ->
                    context.getString(R.string.msg_fleet_updated, event.fleetName)
                is FleetFeedbackEvent.FleetDeleted ->
                    context.getString(R.string.msg_fleet_deleted, event.fleetName)
                is FleetFeedbackEvent.FleetLeft ->
                    context.getString(R.string.msg_fleet_left, event.fleetName)
                is FleetFeedbackEvent.FleetAccessed ->
                    context.getString(R.string.msg_fleet_accessed, event.fleetName)
                is FleetFeedbackEvent.EditRequiresPasscode ->
                    context.getString(R.string.msg_edit_requires_passcode, event.fleetName)
                is FleetFeedbackEvent.VehicleAdded ->
                    context.getString(R.string.msg_vehicle_added, event.registrationNumber)
                is FleetFeedbackEvent.VehicleUpdated ->
                    context.getString(R.string.msg_vehicle_updated, event.registrationNumber)
                is FleetFeedbackEvent.VehicleDeleted ->
                    context.getString(R.string.msg_vehicle_deleted, event.registrationNumber)
                is FleetFeedbackEvent.VehicleFoundByQr ->
                    context.getString(R.string.msg_vehicle_found_qr, event.registrationNumber)
                is FleetFeedbackEvent.DeepLinkVehicleNotFound ->
                    context.getString(R.string.msg_deep_link_vehicle_not_found, event.qrCode)
                is FleetFeedbackEvent.VehicleQrUpdated ->
                    context.getString(R.string.msg_qr_updated, event.registrationNumber)
                FleetFeedbackEvent.DuplicateQrCode ->
                    context.getString(R.string.msg_qr_duplicate)
                FleetFeedbackEvent.WaiverAdded ->
                    context.getString(R.string.msg_waiver_added)
                FleetFeedbackEvent.WaiverUpdated ->
                    context.getString(R.string.msg_waiver_updated)
                FleetFeedbackEvent.WaiverResolved ->
                    context.getString(R.string.msg_waiver_resolved)
                FleetFeedbackEvent.WaiverReopened ->
                    context.getString(R.string.msg_waiver_reopened)
                FleetFeedbackEvent.WaiverDeleted ->
                    context.getString(R.string.msg_waiver_deleted)
                is FleetFeedbackEvent.ExampleFleetsLoaded ->
                    context.getString(
                        R.string.msg_example_fleets_loaded,
                        event.fleetsAdded,
                        event.vehiclesAdded,
                        event.waiversAdded
                    )
                FleetFeedbackEvent.ExampleFleetsAlreadyLoaded ->
                    context.getString(R.string.msg_example_fleets_already_loaded)
                is FleetFeedbackEvent.ErrorMessage ->
                    event.message
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    val openNewVehicleForm: (String, String?) -> Unit = { fleetId, initialQr ->
        vehicleBeingEdited = null
        targetFleetIdForNewVehicle = fleetId
        prefillQrForNewVehicle = initialQr
        showVehicleSheet = true
    }

    val openCreateFleetForm = {
        fleetBeingEdited = null
        editingFleetVehicleCount = 0
        showFleetSheet = true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoPane = maxWidth >= 840.dp
        val isShowingCompactDetail = !isTwoPane && uiState.selectedVehicle != null
        val activeFleet = uiState.activeFleet

        val showBottomNav = !isTwoPane && !isShowingCompactDetail

        val showNewFleetFab = !isTwoPane &&
            !isShowingCompactDetail &&
            uiState.activeSection == AppSection.FLEETS &&
            activeFleet == null &&
            uiState.isAdminUnlocked &&
            uiState.fleets.isNotEmpty()

        val showAddVehicleFab = !isTwoPane &&
            !isShowingCompactDetail &&
            uiState.activeSection == AppSection.FLEETS &&
            activeFleet != null &&
            activeFleet.canManageVehicles &&
            uiState.allVehiclesCount > 0

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = if (showBottomNav) {
                        Modifier.padding(bottom = 8.dp)
                    } else {
                        Modifier
                            .navigationBarsPadding()
                            .padding(bottom = 8.dp)
                    }
                )
            },
            bottomBar = {
                if (showBottomNav) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        NavigationBarItem(
                            selected = uiState.activeSection == AppSection.FLEETS,
                            onClick = { fleetViewModel.selectSection(AppSection.FLEETS) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeSection == AppSection.FLEETS) {
                                        Icons.Rounded.Groups
                                    } else {
                                        Icons.Outlined.Groups
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_fleets)) },
                            modifier = Modifier.testTag("nav_tab_fleets")
                        )
                        NavigationBarItem(
                            selected = uiState.activeSection == AppSection.ENTERPRISE,
                            onClick = { fleetViewModel.selectSection(AppSection.ENTERPRISE) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeSection == AppSection.ENTERPRISE) {
                                        Icons.Rounded.Apartment
                                    } else {
                                        Icons.Outlined.Apartment
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_enterprise)) },
                            modifier = Modifier.testTag("nav_tab_enterprise")
                        )
                        if (uiState.isAdmin) {
                            NavigationBarItem(
                                selected = uiState.activeSection == AppSection.ADMIN,
                                onClick = { fleetViewModel.selectSection(AppSection.ADMIN) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.activeSection == AppSection.ADMIN) {
                                            Icons.Rounded.AdminPanelSettings
                                        } else {
                                            Icons.Outlined.AdminPanelSettings
                                        },
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_admin)) },
                                modifier = Modifier.testTag("nav_tab_admin")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                when {
                    showNewFleetFab -> {
                        ExtendedFloatingActionButton(
                            onClick = openCreateFleetForm,
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null
                                )
                            },
                            text = { Text(stringResource(R.string.action_new_fleet)) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("new_fleet_fab")
                        )
                    }
                    showAddVehicleFab && activeFleet != null -> {
                        ExtendedFloatingActionButton(
                            onClick = { openNewVehicleForm(activeFleet.fleet.id, null) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null
                                )
                            },
                            text = { Text(stringResource(R.string.action_add_vehicle)) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("add_vehicle_fab")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                if (isTwoPane) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                        ) {
                            NavigationRailItem(
                                selected = uiState.activeSection == AppSection.FLEETS,
                                onClick = { fleetViewModel.selectSection(AppSection.FLEETS) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.activeSection == AppSection.FLEETS) {
                                            Icons.Rounded.Groups
                                        } else {
                                            Icons.Outlined.Groups
                                        },
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_fleets)) },
                                modifier = Modifier.testTag("rail_tab_fleets")
                            )
                            NavigationRailItem(
                                selected = uiState.activeSection == AppSection.ENTERPRISE,
                                onClick = { fleetViewModel.selectSection(AppSection.ENTERPRISE) },
                                icon = {
                                    Icon(
                                        imageVector = if (uiState.activeSection == AppSection.ENTERPRISE) {
                                            Icons.Rounded.Apartment
                                        } else {
                                            Icons.Outlined.Apartment
                                        },
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_enterprise)) },
                                modifier = Modifier.testTag("rail_tab_enterprise")
                            )
                            if (uiState.isAdmin) {
                                NavigationRailItem(
                                    selected = uiState.activeSection == AppSection.ADMIN,
                                    onClick = { fleetViewModel.selectSection(AppSection.ADMIN) },
                                    icon = {
                                        Icon(
                                            imageVector = if (uiState.activeSection == AppSection.ADMIN) {
                                                Icons.Rounded.AdminPanelSettings
                                            } else {
                                                Icons.Outlined.AdminPanelSettings
                                            },
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text(stringResource(R.string.nav_admin)) },
                                    modifier = Modifier.testTag("rail_tab_admin")
                                )
                            }
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        if (uiState.activeSection == AppSection.ADMIN && uiState.isAdmin) {
                            AdminConsolePane(
                                uiState = uiState,
                                onRequestUnlockAdmin = { showAdminUnlockDialog = true },
                                onLockAdmin = fleetViewModel::lockAdminMode,
                                onOpenAccountDialog = { showAccountDialog = true },
                                onCreateFleetClick = openCreateFleetForm,
                                onLoadExampleFleetsClick = fleetViewModel::loadExampleFleets,
                                onManageFleetMembersClick = { fleet -> fleetForMembersSheet = fleet },
                                onAddAdmin = fleetViewModel::addAdmin,
                                onRemoveAdmin = fleetViewModel::removeAdmin,
                                onTransferAdmin = fleetViewModel::transferAdminTo,
                                onUpdateAdminCode = fleetViewModel::updateAdminAccessCode,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        } else {
                            // Left Master Pane
                            Box(
                                modifier = Modifier
                                    .width(410.dp)
                                    .fillMaxHeight()
                            ) {
                                when (uiState.activeSection) {
                                    AppSection.ENTERPRISE -> {
                                        EnterpriseOverviewPane(
                                            uiState = uiState,
                                            isTwoPane = true,
                                            onSearchQueryChange = fleetViewModel::onEnterpriseSearchQueryChange,
                                            onClearSearch = fleetViewModel::clearEnterpriseSearch,
                                            onScanQrClick = {
                                                activeQrScanRequest = ActiveQrScanRequest.SearchVehicle
                                            },
                                            onStatusFilterChange = fleetViewModel::onEnterpriseStatusFilterChange,
                                            onFleetCategoryFilterChange = fleetViewModel::onEnterpriseFleetFilterChange,
                                            onVehicleSelected = fleetViewModel::selectVehicle,
                                            onRequestUnlockAdmin = { showAdminUnlockDialog = true },
                                            onLockAdmin = fleetViewModel::lockAdminMode,
                                            onOpenAccountDialog = { showAccountDialog = true }
                                        )
                                    }
                                    AppSection.FLEETS,
                                    AppSection.ADMIN -> {
                                        if (activeFleet == null) {
                                            FleetHubPane(
                                                uiState = uiState,
                                                isTwoPane = true,
                                                onSearchChange = fleetViewModel::onFleetHubSearchChange,
                                                onClearSearch = fleetViewModel::clearFleetHubSearch,
                                                onScanQrClick = {
                                                    activeQrScanRequest = ActiveQrScanRequest.SearchVehicle
                                                },
                                                onFleetClick = { group ->
                                                    if (group.hasDirectAccess) {
                                                        fleetViewModel.openFleetDirectly(group.fleet)
                                                    } else {
                                                        pendingPasscodeAction = PendingPasscodeAction.EnterFleet(
                                                            fleet = group.fleet
                                                        )
                                                    }
                                                },
                                                onCreateFleetClick = openCreateFleetForm,
                                                onLoadExampleFleetsClick = fleetViewModel::loadExampleFleets,
                                                onManageFleetMembersClick = { fleet -> fleetForMembersSheet = fleet },
                                                onLeaveFleetClick = { fleet -> fleetViewModel.leaveFleet(fleet) },
                                                onRequestUnlockAdmin = { showAdminUnlockDialog = true },
                                                onLockAdmin = fleetViewModel::lockAdminMode,
                                                onOpenAccountDialog = { showAccountDialog = true },
                                                onSignOutClick = onSignOutClick
                                            )
                                        } else {
                                            FleetDirectoryPane(
                                                fleetName = activeFleet.fleet.name,
                                                canManageMembers = activeFleet.canManageMembers,
                                                canManageVehicles = activeFleet.canManageVehicles,
                                                canLeaveFleet = activeFleet.canLeaveFleet,
                                                uiState = uiState,
                                                isTwoPane = true,
                                                onBackToFleets = fleetViewModel::exitActiveFleet,
                                                onManageFleetMembersClick = {
                                                    fleetForMembersSheet = activeFleet.fleet
                                                },
                                                onLeaveFleetClick = {
                                                    fleetViewModel.leaveFleet(activeFleet.fleet)
                                                },
                                                onFleetSettingsClick = {
                                                    fleetBeingEdited = activeFleet.fleet
                                                    editingFleetVehicleCount = activeFleet.vehicleCount
                                                    showFleetSheet = true
                                                },
                                                onSearchQueryChange = fleetViewModel::onSearchQueryChange,
                                                onClearSearch = fleetViewModel::clearSearch,
                                                onScanQrClick = {
                                                    activeQrScanRequest = ActiveQrScanRequest.SearchVehicle
                                                },
                                                onFilterChange = fleetViewModel::onFleetFilterChange,
                                                onVehicleSelected = fleetViewModel::selectVehicle,
                                                onAddVehicleClick = {
                                                    openNewVehicleForm(activeFleet.fleet.id, null)
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Right Detail Pane
                            VehicleDetailPane(
                                vehicleWithWaivers = uiState.selectedVehicle,
                                fleet = uiState.selectedVehicleFleet,
                                canEdit = uiState.canEditSelectedVehicle,
                                canDeleteVehicle = uiState.canManageSelectedVehicleFleet,
                                waiverFilter = uiState.waiverFilter,
                                showBackNavigation = false,
                                onNavigateBack = fleetViewModel::clearSelection,
                                onRequestUnlockFleet = { lockedFleet ->
                                    uiState.selectedVehicle?.vehicle?.id?.let { vehicleId ->
                                        pendingPasscodeAction = PendingPasscodeAction.EditVehicle(
                                            fleet = lockedFleet,
                                            vehicleId = vehicleId
                                        )
                                    }
                                },
                                onViewQrCode = { showVehicleQrSheet = true },
                                onEditVehicle = { vehicle ->
                                    vehicleBeingEdited = vehicle
                                    targetFleetIdForNewVehicle = vehicle.fleetId
                                    prefillQrForNewVehicle = null
                                    showVehicleSheet = true
                                },
                                onDeleteVehicle = fleetViewModel::deleteVehicle,
                                onWaiverFilterChange = fleetViewModel::onWaiverFilterChange,
                                onAddWaiverClick = {
                                    waiverBeingEdited = null
                                    showWaiverSheet = true
                                },
                                onEditWaiverClick = { waiver ->
                                    waiverBeingEdited = waiver
                                    showWaiverSheet = true
                                },
                                onToggleWaiverResolved = { waiver ->
                                    uiState.selectedVehicle?.vehicle?.let { v ->
                                        fleetViewModel.toggleWaiverResolved(v, waiver)
                                    }
                                },
                                onDeleteWaiver = { waiver ->
                                    uiState.selectedVehicle?.vehicle?.let { v ->
                                        fleetViewModel.deleteWaiverItem(v, waiver)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                } else {
                    val compactKey = when {
                        uiState.selectedVehicle != null -> "detail"
                        uiState.activeSection == AppSection.ADMIN && uiState.isAdmin -> "admin"
                        uiState.activeSection == AppSection.ENTERPRISE -> "enterprise"
                        activeFleet != null -> "fleet_${activeFleet.fleet.id}"
                        else -> "hub"
                    }

                    AnimatedContent(
                        targetState = compactKey,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(200)) togetherWith
                                fadeOut(animationSpec = tween(150))
                        },
                        label = "compact_screen_transition"
                    ) { screenKey ->
                        when {
                            screenKey == "detail" -> {
                                VehicleDetailPane(
                                    vehicleWithWaivers = uiState.selectedVehicle,
                                    fleet = uiState.selectedVehicleFleet,
                                    canEdit = uiState.canEditSelectedVehicle,
                                    canDeleteVehicle = uiState.canManageSelectedVehicleFleet,
                                    waiverFilter = uiState.waiverFilter,
                                    showBackNavigation = true,
                                    onNavigateBack = fleetViewModel::clearSelection,
                                    onRequestUnlockFleet = { lockedFleet ->
                                        uiState.selectedVehicle?.vehicle?.id?.let { vehicleId ->
                                            pendingPasscodeAction = PendingPasscodeAction.EditVehicle(
                                                fleet = lockedFleet,
                                                vehicleId = vehicleId
                                            )
                                        }
                                    },
                                    onViewQrCode = { showVehicleQrSheet = true },
                                    onEditVehicle = { vehicle ->
                                        vehicleBeingEdited = vehicle
                                        targetFleetIdForNewVehicle = vehicle.fleetId
                                        prefillQrForNewVehicle = null
                                        showVehicleSheet = true
                                    },
                                    onDeleteVehicle = fleetViewModel::deleteVehicle,
                                    onWaiverFilterChange = fleetViewModel::onWaiverFilterChange,
                                    onAddWaiverClick = {
                                        waiverBeingEdited = null
                                        showWaiverSheet = true
                                    },
                                    onEditWaiverClick = { waiver ->
                                        waiverBeingEdited = waiver
                                        showWaiverSheet = true
                                    },
                                    onToggleWaiverResolved = { waiver ->
                                        uiState.selectedVehicle?.vehicle?.let { v ->
                                            fleetViewModel.toggleWaiverResolved(v, waiver)
                                        }
                                    },
                                    onDeleteWaiver = { waiver ->
                                        uiState.selectedVehicle?.vehicle?.let { v ->
                                            fleetViewModel.deleteWaiverItem(v, waiver)
                                        }
                                    }
                                )
                            }
                            screenKey == "admin" -> {
                                AdminConsolePane(
                                    uiState = uiState,
                                    onRequestUnlockAdmin = { showAdminUnlockDialog = true },
                                    onLockAdmin = fleetViewModel::lockAdminMode,
                                    onOpenAccountDialog = { showAccountDialog = true },
                                    onCreateFleetClick = openCreateFleetForm,
                                    onLoadExampleFleetsClick = fleetViewModel::loadExampleFleets,
                                    onManageFleetMembersClick = { fleet -> fleetForMembersSheet = fleet },
                                    onAddAdmin = fleetViewModel::addAdmin,
                                    onRemoveAdmin = fleetViewModel::removeAdmin,
                                    onTransferAdmin = fleetViewModel::transferAdminTo,
                                    onUpdateAdminCode = fleetViewModel::updateAdminAccessCode
                                )
                            }
                            screenKey == "enterprise" -> {
                                EnterpriseOverviewPane(
                                    uiState = uiState,
                                    isTwoPane = false,
                                    onSearchQueryChange = fleetViewModel::onEnterpriseSearchQueryChange,
                                    onClearSearch = fleetViewModel::clearEnterpriseSearch,
                                    onScanQrClick = {
                                        activeQrScanRequest = ActiveQrScanRequest.SearchVehicle
                                    },
                                    onStatusFilterChange = fleetViewModel::onEnterpriseStatusFilterChange,
                                    onFleetCategoryFilterChange = fleetViewModel::onEnterpriseFleetFilterChange,
                                    onVehicleSelected = fleetViewModel::selectVehicle,
                                    onRequestUnlockAdmin = { showAdminUnlockDialog = true },
                                    onLockAdmin = fleetViewModel::lockAdminMode,
                                    onOpenAccountDialog = { showAccountDialog = true }
                                )
                            }
                            activeFleet != null -> {
                                FleetDirectoryPane(
                                    fleetName = activeFleet.fleet.name,
                                    canManageMembers = activeFleet.canManageMembers,
                                    canManageVehicles = activeFleet.canManageVehicles,
                                    canLeaveFleet = activeFleet.canLeaveFleet,
                                    uiState = uiState,
                                    isTwoPane = false,
                                    onBackToFleets = fleetViewModel::exitActiveFleet,
                                    onManageFleetMembersClick = {
                                        fleetForMembersSheet = activeFleet.fleet
                                    },
                                    onLeaveFleetClick = {
                                        fleetViewModel.leaveFleet(activeFleet.fleet)
                                    },
                                    onFleetSettingsClick = {
                                        fleetBeingEdited = activeFleet.fleet
                                        editingFleetVehicleCount = activeFleet.vehicleCount
                                        showFleetSheet = true
                                    },
                                    onSearchQueryChange = fleetViewModel::onSearchQueryChange,
                                    onClearSearch = fleetViewModel::clearSearch,
                                    onScanQrClick = {
                                        activeQrScanRequest = ActiveQrScanRequest.SearchVehicle
                                    },
                                    onFilterChange = fleetViewModel::onFleetFilterChange,
                                    onVehicleSelected = fleetViewModel::selectVehicle,
                                    onAddVehicleClick = {
                                        openNewVehicleForm(activeFleet.fleet.id, null)
                                    }
                                )
                            }
                            else -> {
                                FleetHubPane(
                                    uiState = uiState,
                                    isTwoPane = false,
                                    onSearchChange = fleetViewModel::onFleetHubSearchChange,
                                    onClearSearch = fleetViewModel::clearFleetHubSearch,
                                    onScanQrClick = {
                                        activeQrScanRequest = ActiveQrScanRequest.SearchVehicle
                                    },
                                    onFleetClick = { group ->
                                        if (group.hasDirectAccess) {
                                            fleetViewModel.openFleetDirectly(group.fleet)
                                        } else {
                                            pendingPasscodeAction = PendingPasscodeAction.EnterFleet(
                                                fleet = group.fleet
                                            )
                                        }
                                    },
                                    onCreateFleetClick = openCreateFleetForm,
                                    onLoadExampleFleetsClick = fleetViewModel::loadExampleFleets,
                                    onManageFleetMembersClick = { fleet -> fleetForMembersSheet = fleet },
                                    onLeaveFleetClick = { fleet -> fleetViewModel.leaveFleet(fleet) },
                                    onRequestUnlockAdmin = { showAdminUnlockDialog = true },
                                    onLockAdmin = fleetViewModel::lockAdminMode,
                                    onOpenAccountDialog = { showAccountDialog = true },
                                    onSignOutClick = onSignOutClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdminUnlockDialog) {
        AdminUnlockDialog(
            onDismiss = { showAdminUnlockDialog = false },
            onUnlockAttempt = fleetViewModel::unlockAdminMode
        )
    }

    if (showAccountDialog) {
        AccountMenuDialog(
            userEmail = uiState.currentUserEmail,
            username = uiState.currentUsername,
            displayName = uiState.currentUserDisplayName,
            isAdmin = uiState.isAdmin,
            isAdminUnlocked = uiState.isAdminUnlocked,
            isAnyFleetAdmin = uiState.isAnyFleetAdmin,
            onDismiss = { showAccountDialog = false },
            onUpdateUsername = fleetViewModel::saveUsername,
            onUnlockAdminClick = { showAdminUnlockDialog = true },
            onLockAdminClick = fleetViewModel::lockAdminMode,
            onSignOutClick = onSignOutClick
        )
    }

    fleetForMembersSheet?.let { targetFleet ->
        val latestFleet = uiState.fleets.firstOrNull { it.fleet.id == targetFleet.id }?.fleet ?: targetFleet
        FleetMembersSheet(
            fleet = latestFleet,
            isEnterpriseAdmin = uiState.isAdminUnlocked,
            onDismiss = { fleetForMembersSheet = null },
            onSaveMembers = fleetViewModel::updateFleetMembers
        )
    }

    if (showFleetSheet) {
        FleetFormSheet(
            editingFleet = fleetBeingEdited,
            editingFleetVehicleCount = editingFleetVehicleCount,
            isAdminUnlocked = uiState.isAdminUnlocked,
            onDismiss = {
                showFleetSheet = false
                fleetBeingEdited = null
            },
            onCreateFleet = { name, passcode, assignedEmails, fleetAdminEmails, onResult ->
                fleetViewModel.createFleet(name, passcode, assignedEmails, fleetAdminEmails, onResult)
            },
            onUpdateFleet = { existing, newName, currentPass, newPass, newAssigned, newFleetAdmins, onResult ->
                fleetViewModel.updateFleet(
                    existingFleet = existing,
                    newName = newName,
                    currentPasscode = currentPass,
                    newPasscode = newPass,
                    newAssignedEmails = newAssigned,
                    newFleetAdminEmails = newFleetAdmins,
                    onResult = onResult
                )
            },
            onDeleteFleet = fleetViewModel::deleteFleet
        )
    }

    pendingPasscodeAction?.let { action ->
        val fleet = when (action) {
            is PendingPasscodeAction.EnterFleet -> action.fleet
            is PendingPasscodeAction.EditVehicle -> action.fleet
        }
        FleetPasscodeDialog(
            fleet = fleet,
            isForVehicleEdit = action is PendingPasscodeAction.EditVehicle,
            onDismiss = { pendingPasscodeAction = null },
            onVerifyAttempt = { passcode, onResult ->
                when (action) {
                    is PendingPasscodeAction.EnterFleet -> {
                        fleetViewModel.accessFleetWithPasscode(
                            fleet = action.fleet,
                            passcode = passcode,
                            onResult = onResult
                        )
                    }
                    is PendingPasscodeAction.EditVehicle -> {
                        fleetViewModel.verifyPasscodeForVehicleEdit(
                            fleet = action.fleet,
                            vehicleId = action.vehicleId,
                            passcode = passcode,
                            onResult = onResult
                        )
                    }
                }
            }
        )
    }

    val effectiveFleetIdForVehicle = vehicleBeingEdited?.fleetId ?: targetFleetIdForNewVehicle
    if (showVehicleSheet && effectiveFleetIdForVehicle != null) {
        VehicleFormSheet(
            editingVehicle = vehicleBeingEdited,
            initialQrCode = prefillQrForNewVehicle,
            scannedQrCode = scannedQrForForm,
            onConsumeScannedQr = { scannedQrForForm = null },
            onScanQrClick = {
                activeQrScanRequest = ActiveQrScanRequest.AssignToForm
            },
            onDismiss = {
                showVehicleSheet = false
                vehicleBeingEdited = null
                targetFleetIdForNewVehicle = null
                prefillQrForNewVehicle = null
                scannedQrForForm = null
            },
            onSave = { reg, serial, make, model, year, qrCode, onResult ->
                fleetViewModel.saveVehicle(
                    targetFleetId = effectiveFleetIdForVehicle,
                    existingVehicle = vehicleBeingEdited,
                    registrationNumber = reg,
                    serialNumber = serial,
                    make = make,
                    model = model,
                    year = year,
                    qrCode = qrCode,
                    onResult = onResult
                )
            }
        )
    }

    val activeVehicle = uiState.selectedVehicle?.vehicle
    if (showWaiverSheet && activeVehicle != null && uiState.canEditSelectedVehicle) {
        WaiverFormSheet(
            editingWaiver = waiverBeingEdited,
            onDismiss = {
                showWaiverSheet = false
                waiverBeingEdited = null
            },
            onSave = { category, area, description, safetyVerified, onComplete ->
                fleetViewModel.saveWaiverItem(
                    vehicle = activeVehicle,
                    existingItem = waiverBeingEdited,
                    category = category,
                    areaLocation = area,
                    description = description,
                    safetyVerified = safetyVerified,
                    onComplete = onComplete
                )
            }
        )
    }

    if (showVehicleQrSheet && activeVehicle != null) {
        VehicleQrSheet(
            vehicle = activeVehicle,
            canEdit = uiState.canEditSelectedVehicle,
            onDismiss = { showVehicleQrSheet = false },
            onScanToReassign = {
                activeQrScanRequest = ActiveQrScanRequest.ReassignVehicle(activeVehicle)
            },
            onResetAutoQr = {
                fleetViewModel.updateVehicleQrCode(activeVehicle, "")
            }
        )
    }

    activeQrScanRequest?.let { request ->
        val scanMode = when (request) {
            ActiveQrScanRequest.SearchVehicle -> QrScanMode.SEARCH
            ActiveQrScanRequest.AssignToForm,
            is ActiveQrScanRequest.ReassignVehicle -> QrScanMode.ASSIGN
        }
        QrScannerOverlay(
            mode = scanMode,
            onCodeScanned = { scannedCode ->
                activeQrScanRequest = null
                when (request) {
                    ActiveQrScanRequest.SearchVehicle -> {
                        fleetViewModel.lookupVehicleByQrCode(
                            rawCode = scannedCode,
                            onNotFound = { unmatched ->
                                unmatchedQrCode = unmatched
                            }
                        )
                    }
                    ActiveQrScanRequest.AssignToForm -> {
                        val extracted = VehicleDeepLink.extractCode(scannedCode)
                        if (extracted.isNotEmpty()) {
                            scannedQrForForm = extracted
                        }
                    }
                    is ActiveQrScanRequest.ReassignVehicle -> {
                        fleetViewModel.updateVehicleQrCode(request.vehicle, scannedCode)
                    }
                }
            },
            onDismiss = {
                activeQrScanRequest = null
            }
        )
    }

    unmatchedQrCode?.let { missingCode ->
        val openFleet = uiState.activeFleet
        val canRegisterHere = openFleet != null && openFleet.canManageVehicles
        val canRegisterAnyFleet = uiState.isAdminUnlocked || uiState.isAnyFleetAdmin
        AlertDialog(
            onDismissRequest = { unmatchedQrCode = null },
            title = { Text(stringResource(R.string.dialog_qr_not_found_title)) },
            text = {
                Text(
                    when {
                        canRegisterHere ->
                            stringResource(R.string.dialog_qr_not_found_body, missingCode)
                        canRegisterAnyFleet ->
                            stringResource(R.string.dialog_qr_not_found_no_fleet_body, missingCode)
                        else ->
                            stringResource(R.string.dialog_qr_not_found_member_body, missingCode)
                    }
                )
            },
            confirmButton = {
                if (canRegisterHere && openFleet != null) {
                    TextButton(
                        onClick = {
                            unmatchedQrCode = null
                            openNewVehicleForm(openFleet.fleet.id, missingCode)
                        },
                        modifier = Modifier.testTag("register_with_unmatched_qr_button")
                    ) {
                        Text(stringResource(R.string.action_register_with_qr))
                    }
                } else {
                    TextButton(
                        onClick = { unmatchedQrCode = null },
                        modifier = Modifier.testTag("close_unmatched_qr_button")
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        unmatchedQrCode = null
                        activeQrScanRequest = ActiveQrScanRequest.SearchVehicle
                    },
                    modifier = Modifier.testTag("rescan_unmatched_qr_button")
                ) {
                    Text(stringResource(R.string.action_scan_again))
                }
            }
        )
    }
}

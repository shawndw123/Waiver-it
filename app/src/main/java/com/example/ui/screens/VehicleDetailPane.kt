package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FleetEntity
import com.example.data.VehicleEntity
import com.example.data.VehicleWithWaivers
import com.example.data.WaiverCategory
import com.example.data.WaiverItemEntity
import com.example.ui.WaiverFilter
import com.example.ui.components.RegistrationPlateBadge
import com.example.ui.components.WaiverStatusBadge
import com.example.ui.components.formatTrackerDate
import com.example.ui.components.icon
import com.example.ui.components.labelRes
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleDetailPane(
    vehicleWithWaivers: VehicleWithWaivers?,
    fleet: FleetEntity?,
    canEdit: Boolean,
    canDeleteVehicle: Boolean,
    waiverFilter: WaiverFilter,
    showBackNavigation: Boolean,
    onNavigateBack: () -> Unit,
    onRequestUnlockFleet: (FleetEntity) -> Unit,
    onViewQrCode: (VehicleEntity) -> Unit,
    onEditVehicle: (VehicleEntity) -> Unit,
    onDeleteVehicle: (VehicleEntity) -> Unit,
    onWaiverFilterChange: (WaiverFilter) -> Unit,
    onAddWaiverClick: () -> Unit,
    onEditWaiverClick: (WaiverItemEntity) -> Unit,
    onToggleWaiverResolved: (WaiverItemEntity) -> Unit,
    onDeleteWaiver: (WaiverItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    if (showBackNavigation) {
        BackHandler(onBack = onNavigateBack)
    }

    if (vehicleWithWaivers == null) {
        EmptyDetailPlaceholder(modifier = modifier)
        return
    }

    val vehicle = vehicleWithWaivers.vehicle
    var showDeleteVehicleDialog by remember(vehicle.id) { mutableStateOf(false) }
    var waiverPendingDeletion by remember(vehicle.id) { mutableStateOf<WaiverItemEntity?>(null) }

    val displayedWaivers = remember(vehicleWithWaivers, waiverFilter) {
        when (waiverFilter) {
            WaiverFilter.ACTIVE -> vehicleWithWaivers.activeWaivers
            WaiverFilter.RESOLVED -> vehicleWithWaivers.resolvedWaivers
            WaiverFilter.ALL -> vehicleWithWaivers.activeWaivers + vehicleWithWaivers.resolvedWaivers
        }
    }

    val isDark = isSystemInDarkTheme()
    val headerBg = if (isDark) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.primary
    val headerContent = if (isDark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = "${vehicle.year} ${vehicle.make} ${vehicle.model}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                if (showBackNavigation) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back)
                        )
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = { onViewQrCode(vehicle) },
                    modifier = Modifier.testTag("view_vehicle_qr_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = stringResource(R.string.cd_view_vehicle_qr)
                    )
                }
                if (canEdit) {
                    IconButton(
                        onClick = { onEditVehicle(vehicle) },
                        modifier = Modifier.testTag("edit_vehicle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.cd_edit_vehicle)
                        )
                    }
                    if (canDeleteVehicle) {
                        IconButton(
                            onClick = { showDeleteVehicleDialog = true },
                            modifier = Modifier.testTag("delete_vehicle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_vehicle)
                            )
                        }
                    }
                } else if (fleet != null) {
                    IconButton(
                        onClick = { onRequestUnlockFleet(fleet) },
                        modifier = Modifier.testTag("topbar_passcode_edit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = stringResource(R.string.action_enter_passcode_to_edit)
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = headerBg,
                titleContentColor = headerContent,
                navigationIconContentColor = headerContent,
                actionIconContentColor = headerContent
            )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("vehicle_detail_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!canEdit && fleet != null) {
                item(key = "readonly_lock_banner") {
                    EnterpriseReadOnlyBanner(
                        fleet = fleet,
                        onUnlockClick = { onRequestUnlockFleet(fleet) }
                    )
                }
            }

            // Vehicle Identification Record Card
            item(key = "vehicle_id_card") {
                VehicleIdentificationCard(
                    vehicleWithWaivers = vehicleWithWaivers,
                    fleetName = fleet?.name,
                    onViewQrCode = { onViewQrCode(vehicle) }
                )
            }

            // Waiver Section Header + Log Action
            item(key = "waiver_section_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.section_waiver_items_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.section_waiver_items_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = waiverFilter == WaiverFilter.ACTIVE,
                                onClick = { onWaiverFilterChange(WaiverFilter.ACTIVE) },
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.waiver_filter_active,
                                            vehicleWithWaivers.activeWaiverCount
                                        )
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("waiver_filter_active")
                            )
                            FilterChip(
                                selected = waiverFilter == WaiverFilter.RESOLVED,
                                onClick = { onWaiverFilterChange(WaiverFilter.RESOLVED) },
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.waiver_filter_resolved,
                                            vehicleWithWaivers.resolvedWaiverCount
                                        )
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("waiver_filter_resolved")
                            )
                            FilterChip(
                                selected = waiverFilter == WaiverFilter.ALL,
                                onClick = { onWaiverFilterChange(WaiverFilter.ALL) },
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.waiver_filter_all,
                                            vehicleWithWaivers.waiverItems.size
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("waiver_filter_all")
                            )
                        }
                    }

                    if (canEdit) {
                        Button(
                            onClick = onAddWaiverClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_waiver_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_add_waiver))
                        }
                    }
                }
            }

            if (displayedWaivers.isEmpty()) {
                item(key = "empty_waivers") {
                    EmptyWaiverListCard(isResolvedTab = waiverFilter == WaiverFilter.RESOLVED)
                }
            } else {
                items(
                    items = displayedWaivers,
                    key = { it.id }
                ) { waiver ->
                    WaiverItemCard(
                        waiver = waiver,
                        canEdit = canEdit,
                        onToggleResolved = { onToggleWaiverResolved(waiver) },
                        onEdit = { onEditWaiverClick(waiver) },
                        onDelete = { waiverPendingDeletion = waiver },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }

    if (showDeleteVehicleDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteVehicleDialog = false },
            title = { Text(stringResource(R.string.dialog_delete_vehicle_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.dialog_delete_vehicle_body,
                        vehicle.registrationNumber,
                        "${vehicle.year} ${vehicle.make} ${vehicle.model}",
                        vehicleWithWaivers.waiverItems.size
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteVehicleDialog = false
                        onDeleteVehicle(vehicle)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("confirm_delete_vehicle_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteVehicleDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    waiverPendingDeletion?.let { target ->
        AlertDialog(
            onDismissRequest = { waiverPendingDeletion = null },
            title = { Text(stringResource(R.string.dialog_delete_waiver_title)) },
            text = { Text(stringResource(R.string.dialog_delete_waiver_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        waiverPendingDeletion = null
                        onDeleteWaiver(target)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("confirm_delete_waiver_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { waiverPendingDeletion = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun EnterpriseReadOnlyBanner(
    fleet: FleetEntity,
    onUnlockClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("enterprise_readonly_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.banner_readonly_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = stringResource(R.string.banner_readonly_body, fleet.name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Button(
                onClick = onUnlockClick,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("detail_enter_passcode_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.LockOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_enter_passcode_to_edit))
            }
        }
    }
}

@Composable
private fun VehicleIdentificationCard(
    vehicleWithWaivers: VehicleWithWaivers,
    fleetName: String?,
    onViewQrCode: () -> Unit
) {
    val vehicle = vehicleWithWaivers.vehicle
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.label_vehicle_identification),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                WaiverStatusBadge(activeCount = vehicleWithWaivers.activeWaiverCount)
            }

            if (!fleetName.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "${stringResource(R.string.label_fleet_badge)}  $fleetName",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            RegistrationPlateBadge(
                registrationNumber = vehicle.registrationNumber,
                large = true
            )

            // Serial Number full-width monospace container
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        text = stringResource(R.string.label_serial_number),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = vehicle.serialNumber,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Make / Model / Year row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IdentificationCell(
                    label = stringResource(R.string.label_make),
                    value = vehicle.make,
                    modifier = Modifier.weight(1f)
                )
                IdentificationCell(
                    label = stringResource(R.string.label_model),
                    value = vehicle.model,
                    modifier = Modifier.weight(1.1f)
                )
                IdentificationCell(
                    label = stringResource(R.string.label_year),
                    value = vehicle.year.toString(),
                    monoValue = true,
                    modifier = Modifier.weight(0.75f)
                )
            }

            // Interactive Assigned QR Code Row
            Surface(
                onClick = onViewQrCode,
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("vehicle_qr_card_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.label_qr_code),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = vehicle.qrCode.ifBlank { "WIT-${vehicle.registrationNumber}" },
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_view_qr_code),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IdentificationCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    monoValue: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = if (monoValue) {
                    MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                } else {
                    MaterialTheme.typography.titleSmall
                },
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WaiverItemCard(
    waiver: WaiverItemEntity,
    canEdit: Boolean,
    onToggleResolved: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val category = WaiverCategory.fromKey(waiver.category)
    val isResolved = waiver.isResolved

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("waiver_card_${waiver.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isResolved) {
                MaterialTheme.colorScheme.outlineVariant
            } else {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = category.icon(),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(category.labelRes()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isResolved) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isResolved) Icons.Rounded.TaskAlt else Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (isResolved) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isResolved) R.string.badge_resolved
                                else R.string.badge_non_safety_waiver
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isResolved) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PinDrop,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.label_area_prefix, waiver.areaLocation),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = waiver.description,
                style = MaterialTheme.typography.bodyMedium.copy(
                    textDecoration = if (isResolved) TextDecoration.LineThrough else TextDecoration.None
                ),
                color = if (isResolved) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(14.dp)
                )
                val resolvedMillis = waiver.resolvedAtMillis
                Text(
                    text = if (isResolved && resolvedMillis != null) {
                        stringResource(R.string.label_resolved_on, formatTrackerDate(resolvedMillis))
                    } else {
                        stringResource(R.string.label_recorded_on, formatTrackerDate(waiver.recordedAtMillis))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (waiver.createdByUsername.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("waiver_creator_${waiver.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.label_logged_by, waiver.createdByUsername),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (canEdit) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilledTonalButton(
                        onClick = onToggleResolved,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_waiver_resolved_${waiver.id}")
                    ) {
                        Icon(
                            imageVector = if (isResolved) Icons.Rounded.Replay else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isResolved) R.string.action_reopen_waiver
                                else R.string.action_mark_resolved
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("edit_waiver_${waiver.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.cd_edit_waiver),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_waiver_${waiver.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_waiver),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyWaiverListCard(isResolvedTab: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = stringResource(
                    if (isResolvedTab) R.string.empty_resolved_waivers_title
                    else R.string.empty_waivers_title
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(
                    if (isResolvedTab) R.string.empty_resolved_waivers_body
                    else R.string.empty_waivers_body
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun EmptyDetailPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.DirectionsCar,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.select_vehicle_prompt_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.select_vehicle_prompt_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

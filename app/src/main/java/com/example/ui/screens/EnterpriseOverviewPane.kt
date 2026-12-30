package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.VehicleWithWaivers
import com.example.data.WaiverCategory
import com.example.ui.FleetFilter
import com.example.ui.FleetGroupUi
import com.example.ui.FleetUiState
import com.example.ui.components.RegistrationPlateBadge
import com.example.ui.components.WaiverStatusBadge
import com.example.ui.components.formatTrackerDate
import com.example.ui.components.icon
import com.example.ui.components.labelRes
import com.example.ui.theme.SerialMonoTextStyle
import com.example.ui.theme.StatNumberTextStyle

@Composable
fun EnterpriseOverviewPane(
    uiState: FleetUiState,
    isTwoPane: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onScanQrClick: () -> Unit,
    onStatusFilterChange: (FleetFilter) -> Unit,
    onFleetCategoryFilterChange: (String?) -> Unit,
    onVehicleSelected: (String) -> Unit,
    onRequestUnlockAdmin: () -> Unit,
    onLockAdmin: () -> Unit,
    onOpenAccountDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val headerTopColor = if (isDark) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.primary
    val headerBottomColor = if (isDark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
    val headerContentColor = if (isDark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary

    val collapsedFleetIds = remember { mutableStateMapOf<String, Boolean>() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Enterprise Architectural Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(headerTopColor, headerBottomColor)
                        )
                    )
                }
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Apartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.enterprise_overview_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = headerContentColor
                        )
                        Text(
                            text = stringResource(
                                if (uiState.isAdminUnlocked) R.string.enterprise_overview_subtitle_admin
                                else R.string.enterprise_overview_subtitle_assigned
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = headerContentColor.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.isAdmin) {
                        IconButton(
                            onClick = {
                                if (uiState.isAdminUnlocked) onLockAdmin() else onRequestUnlockAdmin()
                            },
                            modifier = Modifier.testTag("enterprise_admin_shield_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isAdminUnlocked) {
                                    Icons.Rounded.AdminPanelSettings
                                } else {
                                    Icons.Rounded.Shield
                                },
                                contentDescription = stringResource(
                                    if (uiState.isAdminUnlocked) R.string.cd_lock_admin_mode
                                    else R.string.cd_unlock_admin_mode
                                ),
                                tint = if (uiState.isAdminUnlocked) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    headerContentColor
                                }
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenAccountDialog,
                        modifier = Modifier.testTag("enterprise_account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = stringResource(R.string.cd_account_menu),
                            tint = headerContentColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = uiState.enterpriseSearchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_enterprise_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (uiState.enterpriseSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = onClearSearch,
                                modifier = Modifier.testTag("clear_enterprise_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.clear_search_content_desc),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("enterprise_search_input")
                )

                Surface(
                    onClick = onScanQrClick,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("enterprise_scan_qr_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = stringResource(R.string.cd_scan_qr_search),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        if (uiState.fleets.isEmpty() && !uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apartment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = stringResource(
                            when {
                                uiState.isAdminUnlocked -> R.string.empty_enterprise_title
                                uiState.isAdmin -> R.string.empty_admin_locked_hub_title
                                else -> R.string.empty_enterprise_assigned_title
                            }
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(
                            when {
                                uiState.isAdminUnlocked -> R.string.empty_enterprise_body
                                uiState.isAdmin -> R.string.banner_admin_locked_enterprise_body
                                else -> R.string.empty_enterprise_assigned_body
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (uiState.isAdmin && !uiState.isAdminUnlocked) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = onRequestUnlockAdmin,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("enterprise_empty_unlock_admin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_unlock_admin_mode))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("enterprise_overview_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.isAdmin && !uiState.isAdminUnlocked) {
                    item(key = "enterprise_admin_locked_banner") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_locked_enterprise_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.banner_admin_locked_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = stringResource(R.string.banner_admin_locked_enterprise_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                TextButton(
                                    onClick = onRequestUnlockAdmin,
                                    modifier = Modifier.testTag("enterprise_banner_unlock_admin_button")
                                ) {
                                    Text(stringResource(R.string.action_unlock))
                                }
                            }
                        }
                    }
                }
                // Enterprise-wide Telemetry Strip
                item(key = "enterprise_telemetry") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EnterpriseStatTile(
                            label = stringResource(R.string.stat_total_fleets),
                            value = uiState.enterpriseTotalFleets.toString(),
                            icon = Icons.Rounded.Groups,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        EnterpriseStatTile(
                            label = stringResource(R.string.stat_total_vehicles),
                            value = uiState.enterpriseTotalVehicles.toString(),
                            icon = Icons.Rounded.DirectionsCar,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                        EnterpriseStatTile(
                            label = stringResource(R.string.stat_active_waivers),
                            value = uiState.enterpriseTotalActiveWaivers.toString(),
                            icon = Icons.Rounded.ReportProblem,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Fleet Category Filter Chips
                item(key = "enterprise_fleet_chips") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = uiState.enterpriseFleetFilterId == null,
                            onClick = { onFleetCategoryFilterChange(null) },
                            label = { Text(stringResource(R.string.filter_all_fleets)) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("enterprise_chip_all_fleets")
                        )
                        uiState.fleets.forEach { group ->
                            FilterChip(
                                selected = uiState.enterpriseFleetFilterId == group.fleet.id,
                                onClick = { onFleetCategoryFilterChange(group.fleet.id) },
                                label = { Text("${group.fleet.name} (${group.vehicleCount})") },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("enterprise_chip_fleet_${group.fleet.id}")
                            )
                        }
                    }
                }

                // Status Filter Chips
                item(key = "enterprise_status_chips") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = uiState.enterpriseStatusFilter == FleetFilter.ALL,
                            onClick = { onStatusFilterChange(FleetFilter.ALL) },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.filter_all_vehicles,
                                        uiState.enterpriseTotalVehicles
                                    )
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("enterprise_status_all")
                        )
                        FilterChip(
                            selected = uiState.enterpriseStatusFilter == FleetFilter.WITH_WAIVERS,
                            onClick = { onStatusFilterChange(FleetFilter.WITH_WAIVERS) },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.filter_with_waivers,
                                        uiState.enterpriseVehiclesWithWaiversCount
                                    )
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("enterprise_status_waivers")
                        )
                        FilterChip(
                            selected = uiState.enterpriseStatusFilter == FleetFilter.CLEAR,
                            onClick = { onStatusFilterChange(FleetFilter.CLEAR) },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.filter_clean_vehicles,
                                        uiState.enterpriseClearVehicles
                                    )
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("enterprise_status_clear")
                        )
                    }
                }

                if (uiState.isEnterpriseSearchActive || uiState.enterpriseStatusFilter != FleetFilter.ALL) {
                    item(key = "enterprise_results_banner") {
                        AnimatedVisibility(visible = true) {
                            Text(
                                text = stringResource(
                                    R.string.enterprise_results_banner,
                                    uiState.enterpriseMatchedVehicleCount,
                                    uiState.enterpriseGroupedFleets.size
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }

                if (uiState.enterpriseGroupedFleets.isEmpty()) {
                    item(key = "enterprise_empty_search") {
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
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SearchOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = stringResource(R.string.empty_search_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (uiState.isEnterpriseSearchActive) {
                                        stringResource(
                                            R.string.empty_enterprise_search_body,
                                            uiState.enterpriseSearchQuery.trim()
                                        )
                                    } else {
                                        stringResource(R.string.empty_filter_body)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                OutlinedButton(
                                    onClick = {
                                        onClearSearch()
                                        onStatusFilterChange(FleetFilter.ALL)
                                        onFleetCategoryFilterChange(null)
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(stringResource(R.string.action_show_all))
                                }
                            }
                        }
                    }
                } else {
                    uiState.enterpriseGroupedFleets.forEach { group ->
                        val fleet = group.fleet
                        val isCollapsed = collapsedFleetIds[fleet.id] == true

                        item(key = "fleet_header_${fleet.id}") {
                            EnterpriseFleetCategoryHeader(
                                group = group,
                                isCollapsed = isCollapsed,
                                onToggleExpand = {
                                    collapsedFleetIds[fleet.id] = !isCollapsed
                                }
                            )
                        }

                        if (!isCollapsed) {
                            if (group.vehicles.isEmpty()) {
                                item(key = "fleet_empty_${fleet.id}") {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = stringResource(R.string.empty_enterprise_fleet_vehicles),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                        )
                                    }
                                }
                            } else {
                                items(
                                    items = group.vehicles,
                                    key = { "ent_vehicle_${it.vehicle.id}" }
                                ) { vehicleWithWaivers ->
                                    EnterpriseVehicleSummaryCard(
                                        vehicleWithWaivers = vehicleWithWaivers,
                                        isSelected = isTwoPane && uiState.selectedVehicleId == vehicleWithWaivers.vehicle.id,
                                        onClick = { onVehicleSelected(vehicleWithWaivers.vehicle.id) },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnterpriseFleetCategoryHeader(
    group: FleetGroupUi,
    isCollapsed: Boolean,
    onToggleExpand: () -> Unit
) {
    val fleet = group.fleet
    Surface(
        onClick = onToggleExpand,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("enterprise_fleet_header_${fleet.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = fleet.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        FleetAccessBadge(
                            hasPasscode = fleet.hasPasscode,
                            hasDirectAccess = group.hasDirectAccess
                        )
                        if (group.isFleetAdmin) {
                            FleetAdminBadge()
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val vehicleLabel = if (group.vehicleCount == 1) {
                        stringResource(R.string.fleet_vehicle_count_one)
                    } else {
                        stringResource(R.string.fleet_vehicle_count_many, group.vehicleCount)
                    }
                    val waiverLabel = when (group.activeWaiverCount) {
                        0 -> stringResource(R.string.fleet_clear_short)
                        1 -> stringResource(R.string.fleet_waiver_count_one)
                        else -> stringResource(R.string.fleet_waiver_count_many, group.activeWaiverCount)
                    }
                    Text(
                        text = "$vehicleLabel  ·  $waiverLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Icon(
                imageVector = if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun EnterpriseVehicleSummaryCard(
    vehicleWithWaivers: VehicleWithWaivers,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vehicle = vehicleWithWaivers.vehicle
    val allWaivers = vehicleWithWaivers.activeWaivers + vehicleWithWaivers.resolvedWaivers

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("enterprise_vehicle_card_${vehicle.registrationNumber}"),
        shape = MaterialTheme.shapes.large,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Registration Plate + Active Waiver Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                RegistrationPlateBadge(
                    registrationNumber = vehicle.registrationNumber,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                WaiverStatusBadge(activeCount = vehicleWithWaivers.activeWaiverCount)
            }

            // Year / Make / Model + Serial Number + QR Code
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "${vehicle.year} ${vehicle.make} ${vehicle.model}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${stringResource(R.string.label_serial_short)}  ${vehicle.serialNumber}",
                        style = SerialMonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (vehicle.qrCode.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${stringResource(R.string.label_qr_short)}  ${vehicle.qrCode}",
                                style = SerialMonoTextStyle,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Full Waiverable Items Breakdown (All Active + Resolved Items)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (allWaivers.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.enterprise_no_waivers),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    allWaivers.forEach { waiver ->
                        val category = WaiverCategory.fromKey(waiver.category)
                        val isResolved = waiver.isResolved
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (isResolved) {
                                    MaterialTheme.colorScheme.outlineVariant
                                } else {
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = category.icon(),
                                            contentDescription = null,
                                            tint = if (isResolved) {
                                                MaterialTheme.colorScheme.tertiary
                                            } else {
                                                MaterialTheme.colorScheme.secondary
                                            },
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = stringResource(category.labelRes()),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (isResolved) {
                                                MaterialTheme.colorScheme.tertiaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                if (isResolved) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.TaskAlt,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                }
                                                Text(
                                                    text = stringResource(
                                                        if (isResolved) R.string.badge_waiver_resolved_short
                                                        else R.string.badge_waiver_active_short
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isResolved) {
                                                        MaterialTheme.colorScheme.onTertiaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = formatTrackerDate(
                                            if (isResolved) {
                                                waiver.resolvedAtMillis ?: waiver.recordedAtMillis
                                            } else {
                                                waiver.recordedAtMillis
                                            }
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PinDrop,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = waiver.areaLocation,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                Text(
                                    text = waiver.description,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        textDecoration = if (isResolved) {
                                            TextDecoration.LineThrough
                                        } else {
                                            TextDecoration.None
                                        }
                                    ),
                                    color = if (isResolved) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )

                                if (waiver.createdByUsername.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.label_logged_by_short,
                                                waiver.createdByUsername
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnterpriseStatTile(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = value,
                    style = StatNumberTextStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

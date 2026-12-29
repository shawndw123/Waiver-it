package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AdminAccount
import com.example.data.AdminCodeUpdateResult
import com.example.data.AdminManageResult
import com.example.data.AdminRepository
import com.example.data.FleetEntity
import com.example.ui.FleetUiState
import com.example.ui.components.AdminLockedGateCard
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AdminConsolePane(
    uiState: FleetUiState,
    onRequestUnlockAdmin: () -> Unit,
    onLockAdmin: () -> Unit,
    onOpenAccountDialog: () -> Unit,
    onCreateFleetClick: () -> Unit,
    onLoadExampleFleetsClick: () -> Unit,
    onManageFleetMembersClick: (FleetEntity) -> Unit,
    onAddAdmin: (email: String, displayName: String, onResult: (AdminManageResult) -> Unit) -> Unit,
    onRemoveAdmin: (email: String, onResult: (AdminManageResult) -> Unit) -> Unit,
    onTransferAdmin: (newEmail: String, newDisplayName: String, onResult: (AdminManageResult) -> Unit) -> Unit,
    onUpdateAdminCode: (currentCode: String, newCode: String, onResult: (AdminCodeUpdateResult) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val headerTop = if (isDark) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.primary
    val headerBottom = if (isDark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
    val headerContent = if (isDark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary

    var showAddAdminDialog by remember { mutableStateOf(false) }
    var showTransferAdminDialog by remember { mutableStateOf(false) }
    var showChangeCodeDialog by remember { mutableStateOf(false) }
    var adminPendingRemoval by remember { mutableStateOf<AdminAccount?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(Brush.verticalGradient(listOf(headerTop, headerBottom)))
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
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.admin_console_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = headerContent
                        )
                        Text(
                            text = stringResource(R.string.admin_console_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = headerContent.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.isAdminUnlocked) {
                        IconButton(
                            onClick = onLockAdmin,
                            modifier = Modifier.testTag("admin_console_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = stringResource(R.string.action_lock_admin_mode),
                                tint = headerContent
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenAccountDialog,
                        modifier = Modifier.testTag("admin_console_account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = stringResource(R.string.cd_account_menu),
                            tint = headerContent
                        )
                    }
                }
            }
        }

        if (!uiState.isAdminUnlocked) {
            AdminLockedGateCard(
                title = stringResource(R.string.admin_gate_console_title),
                body = stringResource(R.string.admin_gate_console_body),
                onUnlockClick = onRequestUnlockAdmin
            )
            return
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("admin_console_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section 1: Enterprise Admins Management
            item(key = "admins_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.section_enterprise_admins_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.section_enterprise_admins_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = uiState.admins.size.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        uiState.admins.forEach { admin ->
                            val isSelf = admin.email.equals(uiState.currentUserEmail, ignoreCase = true)
                            val canRemove = uiState.admins.size > 1
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_account_row_${admin.email}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = admin.displayName.ifBlank { admin.email },
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (admin.primaryAdmin) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.badge_primary_admin),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (isSelf) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.badge_you),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = admin.email,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (canRemove) {
                                        IconButton(
                                            onClick = { adminPendingRemoval = admin },
                                            modifier = Modifier.testTag("remove_admin_button_${admin.email}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_remove_admin, admin.email),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showAddAdminDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("add_admin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_add_admin))
                            }

                            OutlinedButton(
                                onClick = { showTransferAdminDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("transfer_admin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_change_admin))
                            }
                        }
                    }
                }
            }

            // Section 2: Admin Access Code Security
            item(key = "admin_security_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.section_admin_code_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.section_admin_code_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { showChangeCodeDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("change_admin_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Key,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_change_admin_code))
                            }

                            OutlinedButton(
                                onClick = onLockAdmin,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("lock_admin_card_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_lock_admin_short))
                            }
                        }
                    }
                }
            }

            // Section 3: Fleet Google Account Assignment Directory
            item(key = "fleet_assignments_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.section_fleet_assignments_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.section_fleet_assignments_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(
                                onClick = onCreateFleetClick,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_create_fleet_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.action_new_fleet))
                            }
                        }

                        if (uiState.fleets.isEmpty()) {
                            Text(
                                text = stringResource(R.string.admin_no_fleets_yet),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            uiState.fleets.forEach { group ->
                                val fleet = group.fleet
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Groups,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = fleet.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            TextButton(
                                                onClick = { onManageFleetMembersClick(fleet) },
                                                modifier = Modifier.testTag("manage_members_button_${fleet.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ManageAccounts,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(stringResource(R.string.action_manage_access))
                                            }
                                        }

                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shield,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (fleet.fleetAdminEmails.isEmpty()) {
                                                    stringResource(R.string.fleet_admins_none)
                                                } else {
                                                    stringResource(
                                                        R.string.label_fleet_admins_prefix,
                                                        fleet.fleetAdminEmails.joinToString("  ·  ")
                                                    )
                                                },
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = if (fleet.fleetAdminEmails.isNotEmpty()) {
                                                        JetBrainsMonoFontFamily
                                                    } else {
                                                        MaterialTheme.typography.bodySmall.fontFamily
                                                    }
                                                ),
                                                color = if (fleet.fleetAdminEmails.isNotEmpty()) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }

                                        Text(
                                            text = if (fleet.assignedEmails.isEmpty()) {
                                                stringResource(R.string.fleet_assigned_none)
                                            } else {
                                                stringResource(
                                                    R.string.label_fleet_members_prefix,
                                                    fleet.assignedEmails.joinToString("  ·  ")
                                                )
                                            },
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = if (fleet.assignedEmails.isNotEmpty()) {
                                                    JetBrainsMonoFontFamily
                                                } else {
                                                    MaterialTheme.typography.bodySmall.fontFamily
                                                }
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        OutlinedButton(
                            enabled = !uiState.isSeedingExamples,
                            onClick = onLoadExampleFleetsClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_load_example_fleets_button")
                        ) {
                            if (uiState.isSeedingExamples) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.loading_example_fleets))
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_load_example_fleets))
                            }
                        }

                        Text(
                            text = stringResource(R.string.helper_example_fleet_passcodes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showAddAdminDialog) {
        AddAdminDialog(
            onDismiss = { showAddAdminDialog = false },
            onAdd = onAddAdmin
        )
    }

    if (showTransferAdminDialog) {
        TransferAdminDialog(
            currentEmail = uiState.currentUserEmail,
            onDismiss = { showTransferAdminDialog = false },
            onTransfer = onTransferAdmin
        )
    }

    if (showChangeCodeDialog) {
        ChangeAdminCodeDialog(
            onDismiss = { showChangeCodeDialog = false },
            onUpdate = onUpdateAdminCode
        )
    }

    adminPendingRemoval?.let { target ->
        AlertDialog(
            onDismissRequest = { adminPendingRemoval = null },
            title = { Text(stringResource(R.string.dialog_remove_admin_title)) },
            text = {
                Text(stringResource(R.string.dialog_remove_admin_body, target.email))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val email = target.email
                        adminPendingRemoval = null
                        onRemoveAdmin(email) { _ -> }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("confirm_remove_admin_button")
                ) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { adminPendingRemoval = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun AddAdminDialog(
    onDismiss: () -> Unit,
    onAdd: (email: String, displayName: String, onResult: (AdminManageResult) -> Unit) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val invalidEmailErr = stringResource(R.string.error_invalid_google_email)
    val alreadyAdminErr = stringResource(R.string.error_already_admin)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null) },
        title = { Text(stringResource(R.string.dialog_add_admin_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.dialog_add_admin_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        errorMsg = null
                    },
                    label = { Text(stringResource(R.string.label_google_account_email)) },
                    placeholder = { Text(stringResource(R.string.placeholder_google_email)) },
                    leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_admin_email_input")
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(stringResource(R.string.label_admin_name_optional)) },
                    placeholder = { Text(stringResource(R.string.placeholder_admin_name)) },
                    leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_admin_name_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving && email.isNotBlank(),
                onClick = {
                    if (!AdminRepository.isValidEmail(email)) {
                        errorMsg = invalidEmailErr
                        return@TextButton
                    }
                    isSaving = true
                    onAdd(email, displayName) { result ->
                        isSaving = false
                        when (result) {
                            AdminManageResult.Success -> onDismiss()
                            AdminManageResult.InvalidEmail -> errorMsg = invalidEmailErr
                            AdminManageResult.AlreadyAdmin -> errorMsg = alreadyAdminErr
                            is AdminManageResult.Error -> errorMsg = result.message
                            else -> Unit
                        }
                    }
                },
                modifier = Modifier.testTag("confirm_add_admin_button")
            ) {
                Text(stringResource(R.string.action_add_admin))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun TransferAdminDialog(
    currentEmail: String,
    onDismiss: () -> Unit,
    onTransfer: (newEmail: String, newDisplayName: String, onResult: (AdminManageResult) -> Unit) -> Unit
) {
    var newEmail by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val invalidEmailErr = stringResource(R.string.error_invalid_google_email)
    val transferSelfErr = stringResource(R.string.error_transfer_self)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null) },
        title = { Text(stringResource(R.string.dialog_transfer_admin_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.dialog_transfer_admin_body, currentEmail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = newEmail,
                    onValueChange = {
                        newEmail = it
                        errorMsg = null
                    },
                    label = { Text(stringResource(R.string.label_new_admin_email)) },
                    placeholder = { Text(stringResource(R.string.placeholder_google_email)) },
                    leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_admin_email_input")
                )
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.label_admin_name_optional)) },
                    placeholder = { Text(stringResource(R.string.placeholder_admin_name)) },
                    leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving && newEmail.isNotBlank(),
                onClick = {
                    if (!AdminRepository.isValidEmail(newEmail)) {
                        errorMsg = invalidEmailErr
                        return@TextButton
                    }
                    isSaving = true
                    onTransfer(newEmail, newName) { result ->
                        isSaving = false
                        when (result) {
                            AdminManageResult.Success -> onDismiss()
                            AdminManageResult.InvalidEmail -> errorMsg = invalidEmailErr
                            AdminManageResult.CannotTransferToSelf -> errorMsg = transferSelfErr
                            is AdminManageResult.Error -> errorMsg = result.message
                            else -> Unit
                        }
                    }
                },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.testTag("confirm_transfer_admin_button")
            ) {
                Text(stringResource(R.string.action_transfer_admin))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun ChangeAdminCodeDialog(
    onDismiss: () -> Unit,
    onUpdate: (currentCode: String, newCode: String, onResult: (AdminCodeUpdateResult) -> Unit) -> Unit
) {
    var currentCode by remember { mutableStateOf("") }
    var newCode by remember { mutableStateOf("") }
    var confirmCode by remember { mutableStateOf("") }
    var showCurrent by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val tooShortErr = stringResource(R.string.error_admin_code_too_short)
    val mismatchErr = stringResource(R.string.error_passcode_mismatch)
    val wrongCurrentErr = stringResource(R.string.error_admin_code_incorrect)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Key, contentDescription = null) },
        title = { Text(stringResource(R.string.dialog_change_admin_code_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = currentCode,
                    onValueChange = {
                        currentCode = it
                        errorMsg = null
                    },
                    label = { Text(stringResource(R.string.label_current_admin_code)) },
                    leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showCurrent = !showCurrent }) {
                            Icon(
                                imageVector = if (showCurrent) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(R.string.cd_toggle_passcode_visibility)
                            )
                        }
                    },
                    visualTransformation = if (showCurrent) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("current_admin_code_input")
                )
                OutlinedTextField(
                    value = newCode,
                    onValueChange = {
                        newCode = it
                        errorMsg = null
                    },
                    label = { Text(stringResource(R.string.label_new_admin_code)) },
                    leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showNew = !showNew }) {
                            Icon(
                                imageVector = if (showNew) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(R.string.cd_toggle_passcode_visibility)
                            )
                        }
                    },
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_admin_code_input")
                )
                OutlinedTextField(
                    value = confirmCode,
                    onValueChange = {
                        confirmCode = it
                        errorMsg = null
                    },
                    label = { Text(stringResource(R.string.label_confirm_admin_code)) },
                    leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_new_admin_code_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving && currentCode.isNotBlank() && newCode.isNotBlank(),
                onClick = {
                    val trimmedNew = newCode.trim()
                    if (trimmedNew.length < AdminRepository.MIN_ADMIN_CODE_LENGTH) {
                        errorMsg = tooShortErr
                        return@TextButton
                    }
                    if (trimmedNew != confirmCode.trim()) {
                        errorMsg = mismatchErr
                        return@TextButton
                    }
                    isSaving = true
                    onUpdate(currentCode.trim(), trimmedNew) { result ->
                        isSaving = false
                        when (result) {
                            AdminCodeUpdateResult.Success -> onDismiss()
                            AdminCodeUpdateResult.InvalidNewCode -> errorMsg = tooShortErr
                            AdminCodeUpdateResult.IncorrectCurrentCode -> errorMsg = wrongCurrentErr
                            is AdminCodeUpdateResult.Error -> errorMsg = result.message
                        }
                    }
                },
                modifier = Modifier.testTag("confirm_change_admin_code_button")
            ) {
                Text(stringResource(R.string.action_update_fleet))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

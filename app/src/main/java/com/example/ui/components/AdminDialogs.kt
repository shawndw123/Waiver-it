package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AdminRepository
import com.example.data.FleetEntity
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AdminBootstrapScreen(
    userEmail: String,
    onSetupSubmit: (accessCode: String, onResult: (Result<Unit>) -> Unit) -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var accessCode by remember { mutableStateOf("") }
    var confirmCode by remember { mutableStateOf("") }
    var showCode by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var codeError by remember { mutableStateOf<Int?>(null) }
    var confirmError by remember { mutableStateOf<Int?>(null) }
    var serverError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val isDark = isSystemInDarkTheme()
    val headerTop = if (isDark) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.primary
    val headerBottom = if (isDark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
    val headerContent = if (isDark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(Brush.verticalGradient(listOf(headerTop, headerBottom)))
                }
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.bootstrap_admin_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = headerContent,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.bootstrap_admin_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = headerContent.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.bootstrap_initial_admin_account),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = userEmail,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            OutlinedTextField(
                value = accessCode,
                onValueChange = {
                    accessCode = it
                    codeError = null
                    serverError = null
                },
                label = { Text(stringResource(R.string.label_admin_access_code)) },
                placeholder = { Text(stringResource(R.string.placeholder_admin_access_code)) },
                leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showCode = !showCode }) {
                        Icon(
                            imageVector = if (showCode) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = stringResource(R.string.cd_toggle_passcode_visibility)
                        )
                    }
                },
                visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
                isError = codeError != null,
                supportingText = {
                    Text(stringResource(codeError ?: R.string.helper_admin_access_code))
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bootstrap_admin_code_input")
            )

            OutlinedTextField(
                value = confirmCode,
                onValueChange = {
                    confirmCode = it
                    confirmError = null
                    serverError = null
                },
                label = { Text(stringResource(R.string.label_confirm_admin_code)) },
                placeholder = { Text(stringResource(R.string.placeholder_confirm_admin_code)) },
                leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showConfirm = !showConfirm }) {
                        Icon(
                            imageVector = if (showConfirm) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = stringResource(R.string.cd_toggle_passcode_visibility)
                        )
                    }
                },
                visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                isError = confirmError != null,
                supportingText = confirmError?.let { errRes -> { Text(stringResource(errRes)) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bootstrap_admin_code_confirm_input")
            )

            serverError?.let { err ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                enabled = !isSaving,
                onClick = {
                    val trimmed = accessCode.trim()
                    val trimmedConfirm = confirmCode.trim()
                    var valid = true
                    if (trimmed.length < AdminRepository.MIN_ADMIN_CODE_LENGTH) {
                        codeError = R.string.error_admin_code_too_short
                        valid = false
                    }
                    if (trimmed != trimmedConfirm) {
                        confirmError = R.string.error_passcode_mismatch
                        valid = false
                    }
                    if (!valid) return@Button

                    isSaving = true
                    serverError = null
                    onSetupSubmit(trimmed) { result ->
                        isSaving = false
                        if (result.isFailure) {
                            serverError = result.exceptionOrNull()?.localizedMessage
                                ?: "Unable to complete admin setup. Please try again."
                        } else {
                            accessCode = ""
                            confirmCode = ""
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("complete_admin_bootstrap_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(stringResource(R.string.action_initialize_admin))
            }

            OutlinedButton(
                enabled = !isSaving,
                onClick = onSignOutClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("bootstrap_switch_account_button")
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

@Composable
fun AdminUnlockDialog(
    onDismiss: () -> Unit,
    onUnlockAttempt: (code: String, onResult: (Boolean, String?) -> Unit) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var showCode by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }

    val invalidCodeFallback = stringResource(R.string.error_admin_code_incorrect)

    val submit = {
        val candidate = code.trim()
        if (candidate.isNotEmpty() && !isVerifying) {
            isVerifying = true
            errorMessage = null
            onUnlockAttempt(candidate) { success, err ->
                isVerifying = false
                if (success) {
                    code = ""
                    onDismiss()
                } else {
                    errorMessage = err ?: invalidCodeFallback
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            code = ""
            onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Outlined.AdminPanelSettings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(stringResource(R.string.dialog_unlock_admin_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.dialog_unlock_admin_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.label_admin_access_code)) },
                    leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showCode = !showCode }) {
                            Icon(
                                imageVector = if (showCode) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(R.string.cd_toggle_passcode_visibility)
                            )
                        }
                    },
                    visualTransformation = if (showCode) VisualTransformation.None else PasswordVisualTransformation(),
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_admin_code_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = code.isNotBlank() && !isVerifying,
                onClick = submit,
                modifier = Modifier.testTag("confirm_unlock_admin_button")
            ) {
                Text(stringResource(R.string.action_unlock_admin))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    code = ""
                    onDismiss()
                },
                modifier = Modifier.testTag("cancel_unlock_admin_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun AdminLockedGateCard(
    title: String,
    body: String,
    onUnlockClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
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
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(60.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onUnlockClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("gate_unlock_admin_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_enter_admin_code))
                }
            }
        }
    }
}

@Composable
fun AccountMenuDialog(
    userEmail: String,
    username: String,
    displayName: String,
    isAdmin: Boolean,
    isAdminUnlocked: Boolean,
    isAnyFleetAdmin: Boolean = false,
    onDismiss: () -> Unit,
    onUpdateUsername: (username: String, onResult: (Result<String>) -> Unit) -> Unit,
    onUnlockAdminClick: () -> Unit,
    onLockAdminClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    var showEditUsernameDialog by remember { mutableStateOf(false) }

    if (showEditUsernameDialog) {
        EditUsernameDialog(
            currentUsername = username,
            onDismiss = { showEditUsernameDialog = false },
            onSaveUsername = onUpdateUsername
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.AccountCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = username.ifBlank { displayName.ifBlank { stringResource(R.string.account_dialog_title) } },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (username.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Badge,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${stringResource(R.string.label_account_username)}: $username",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Text(
                            text = userEmail,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                isAdmin && isAdminUnlocked -> MaterialTheme.colorScheme.tertiaryContainer
                                isAdmin -> MaterialTheme.colorScheme.secondaryContainer
                                isAnyFleetAdmin -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.primaryContainer
                            }
                        ) {
                            Text(
                                text = stringResource(
                                    when {
                                        isAdmin && isAdminUnlocked -> R.string.role_badge_admin_unlocked
                                        isAdmin -> R.string.role_badge_admin_locked
                                        isAnyFleetAdmin -> R.string.role_badge_fleet_admin
                                        else -> R.string.role_badge_fleet_member
                                    }
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isAdmin && isAdminUnlocked -> MaterialTheme.colorScheme.onTertiaryContainer
                                    isAdmin -> MaterialTheme.colorScheme.onSecondaryContainer
                                    isAnyFleetAdmin -> MaterialTheme.colorScheme.onSecondaryContainer
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showEditUsernameDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("account_edit_username_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_edit_username))
                }

                if (isAdmin) {
                    if (isAdminUnlocked) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onLockAdminClick()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("account_lock_admin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_lock_admin_mode))
                        }
                    } else {
                        Button(
                            onClick = {
                                onDismiss()
                                onUnlockAdminClick()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("account_unlock_admin_button")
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSignOutClick()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("account_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_sign_out))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FleetMembersSheet(
    fleet: FleetEntity,
    isEnterpriseAdmin: Boolean,
    onDismiss: () -> Unit,
    onSaveMembers: (
        fleet: FleetEntity,
        assignedEmails: List<String>,
        fleetAdminEmails: List<String>?,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val emails = remember(fleet.id, fleet.assignedEmails, fleet.fleetAdminEmails) {
        mutableStateListOf<String>().apply {
            addAll((fleet.assignedEmails + fleet.fleetAdminEmails).distinct())
        }
    }
    val fleetAdmins = remember(fleet.id, fleet.fleetAdminEmails) {
        mutableStateListOf<String>().apply { addAll(fleet.fleetAdminEmails) }
    }
    var emailInput by remember { mutableStateOf("") }
    var addAsFleetAdmin by remember { mutableStateOf(false) }
    var inputError by remember { mutableStateOf<Int?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val tryAddEmail = {
        val normalized = AdminRepository.normalizeEmail(emailInput)
        when {
            !AdminRepository.isValidEmail(normalized) -> {
                inputError = R.string.error_invalid_google_email
            }
            normalized in emails -> {
                if (isEnterpriseAdmin && addAsFleetAdmin && normalized !in fleetAdmins) {
                    fleetAdmins.add(normalized)
                    emailInput = ""
                    inputError = null
                } else {
                    inputError = R.string.error_email_already_assigned
                }
            }
            emails.size >= 100 -> {
                inputError = R.string.error_max_assigned_users
            }
            else -> {
                emails.add(normalized)
                if (isEnterpriseAdmin && addAsFleetAdmin && normalized !in fleetAdmins) {
                    fleetAdmins.add(normalized)
                }
                emailInput = ""
                inputError = null
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.sheet_fleet_members_title, fleet.name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(
                        if (isEnterpriseAdmin) R.string.sheet_fleet_members_admin_subtitle
                        else R.string.sheet_fleet_members_fleet_admin_subtitle
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.helper_membership_limits),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = emailInput,
                    onValueChange = {
                        emailInput = it
                        inputError = null
                    },
                    label = { Text(stringResource(R.string.label_google_account_email)) },
                    placeholder = { Text(stringResource(R.string.placeholder_google_email)) },
                    leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                    isError = inputError != null,
                    supportingText = inputError?.let { errRes -> { Text(stringResource(errRes)) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { tryAddEmail() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("fleet_member_email_input")
                )

                Surface(
                    onClick = tryAddEmail,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(56.dp)
                        .testTag("add_fleet_member_email_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.action_add_google_account)
                        )
                    }
                }
            }

            if (isEnterpriseAdmin) {
                FilterChip(
                    selected = addAsFleetAdmin,
                    onClick = { addAsFleetAdmin = !addAsFleetAdmin },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.action_add_as_fleet_admin)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_add_as_fleet_admin_chip")
                )
            }

            if (!isEnterpriseAdmin && fleetAdmins.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.note_fleet_admins_managed_by_enterprise),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        fleetAdmins.forEach { adminEmail ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = adminEmail,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (emails.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.empty_fleet_members_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (isEnterpriseAdmin) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    emails.forEach { assignedEmail ->
                        val isTargetFleetAdmin = assignedEmail in fleetAdmins
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isTargetFleetAdmin) {
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("assigned_member_row_$assignedEmail")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = assignedEmail,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    FilterChip(
                                        selected = isTargetFleetAdmin,
                                        onClick = {
                                            if (isTargetFleetAdmin) {
                                                fleetAdmins.remove(assignedEmail)
                                            } else {
                                                fleetAdmins.add(assignedEmail)
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Shield,
                                                contentDescription = stringResource(
                                                    R.string.cd_toggle_fleet_admin,
                                                    assignedEmail
                                                ),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(
                                                    if (isTargetFleetAdmin) R.string.action_remove_fleet_admin
                                                    else R.string.action_make_fleet_admin
                                                ),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("toggle_fleet_admin_$assignedEmail")
                                    )
                                    IconButton(
                                        onClick = {
                                            emails.remove(assignedEmail)
                                            fleetAdmins.remove(assignedEmail)
                                        },
                                        modifier = Modifier.testTag("remove_member_button_$assignedEmail")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(
                                                R.string.cd_remove_assigned_user,
                                                assignedEmail
                                            ),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Fleet Admin view: can add/remove regular members, while Fleet Admins stay protected
                val regularMembers = emails.filter { it !in fleetAdmins }
                if (regularMembers.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        regularMembers.forEach { assignedEmail ->
                            InputChip(
                                selected = true,
                                onClick = { emails.remove(assignedEmail) },
                                label = { Text(assignedEmail) },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(
                                            R.string.cd_remove_assigned_user,
                                            assignedEmail
                                        ),
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("assigned_member_chip_$assignedEmail")
                            )
                        }
                    }
                }
            }

            saveError?.let { err ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fleet_members_save_error")
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        if (emailInput.isNotBlank()) {
                            val normalized = AdminRepository.normalizeEmail(emailInput)
                            if (!AdminRepository.isValidEmail(normalized)) {
                                inputError = R.string.error_invalid_google_email
                                return@Button
                            }
                            if (normalized !in emails && emails.size < 100) {
                                emails.add(normalized)
                            }
                            if (isEnterpriseAdmin && addAsFleetAdmin && normalized !in fleetAdmins) {
                                fleetAdmins.add(normalized)
                            }
                            emailInput = ""
                        }
                        isSaving = true
                        saveError = null
                        onSaveMembers(
                            fleet,
                            emails.toList(),
                            if (isEnterpriseAdmin) fleetAdmins.toList() else null
                        ) { result ->
                            isSaving = false
                            if (result.isSuccess) {
                                onDismiss()
                            } else {
                                saveError = result.exceptionOrNull()?.localizedMessage
                                    ?: "Failed to update fleet access"
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("save_fleet_members_button")
                ) {
                    Text(stringResource(R.string.action_save_assignments))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

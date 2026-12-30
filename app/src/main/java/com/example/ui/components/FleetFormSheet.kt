package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AdminRepository
import com.example.data.FleetEntity
import com.example.data.FleetRepository
import com.example.data.FleetSaveResult

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FleetFormSheet(
    editingFleet: FleetEntity?,
    editingFleetVehicleCount: Int = 0,
    isAdminUnlocked: Boolean = false,
    onDismiss: () -> Unit,
    onCreateFleet: (
        name: String,
        passcode: String,
        assignedEmails: List<String>,
        fleetAdminEmails: List<String>,
        onResult: (FleetSaveResult) -> Unit
    ) -> Unit,
    onUpdateFleet: (
        existingFleet: FleetEntity,
        newName: String,
        currentPasscode: String?,
        newPasscode: String?,
        newAssignedEmails: List<String>?,
        newFleetAdminEmails: List<String>?,
        onResult: (FleetSaveResult) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteFleet: (FleetEntity) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = editingFleet != null
    val hasExistingPasscode = editingFleet?.hasPasscode == true

    var fleetName by remember(editingFleet) {
        mutableStateOf(editingFleet?.name.orEmpty())
    }
    var currentPasscode by remember(editingFleet) { mutableStateOf("") }
    var passcode by remember(editingFleet) { mutableStateOf("") }
    var confirmPasscode by remember(editingFleet) { mutableStateOf("") }

    val assignedEmails = remember(editingFleet) {
        mutableStateListOf<String>().apply {
            addAll(
                (editingFleet?.assignedEmails.orEmpty() + editingFleet?.fleetAdminEmails.orEmpty())
                    .distinct()
            )
        }
    }
    val fleetAdminEmails = remember(editingFleet) {
        mutableStateListOf<String>().apply {
            addAll(editingFleet?.fleetAdminEmails.orEmpty())
        }
    }
    var memberEmailInput by remember(editingFleet) { mutableStateOf("") }
    var addAsFleetAdmin by remember(editingFleet) { mutableStateOf(false) }
    var memberEmailError by remember { mutableStateOf<Int?>(null) }

    var showCurrentPasscode by remember { mutableStateOf(false) }
    var showPasscode by remember { mutableStateOf(false) }
    var showConfirmPasscode by remember { mutableStateOf(false) }

    var nameError by remember { mutableStateOf<Int?>(null) }
    var currentPasscodeError by remember { mutableStateOf<Int?>(null) }
    var passcodeError by remember { mutableStateOf<Int?>(null) }
    var confirmError by remember { mutableStateOf<Int?>(null) }
    var generalError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val tryAddMemberEmail = {
        val normalized = AdminRepository.normalizeEmail(memberEmailInput)
        when {
            !AdminRepository.isValidEmail(normalized) -> {
                memberEmailError = R.string.error_invalid_google_email
            }
            normalized in assignedEmails -> {
                if (addAsFleetAdmin && normalized !in fleetAdminEmails) {
                    fleetAdminEmails.add(normalized)
                    memberEmailInput = ""
                    memberEmailError = null
                } else {
                    memberEmailError = R.string.error_email_already_assigned
                }
            }
            assignedEmails.size >= 100 -> {
                memberEmailError = R.string.error_max_assigned_users
            }
            else -> {
                assignedEmails.add(normalized)
                if (addAsFleetAdmin && normalized !in fleetAdminEmails) {
                    fleetAdminEmails.add(normalized)
                }
                memberEmailInput = ""
                memberEmailError = null
            }
        }
    }

    val clearAndDismiss = {
        currentPasscode = ""
        passcode = ""
        confirmPasscode = ""
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = clearAndDismiss,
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
            Text(
                text = stringResource(
                    if (isEditing) R.string.sheet_edit_fleet_title
                    else R.string.sheet_create_fleet_title
                ),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = fleetName,
                onValueChange = {
                    fleetName = it
                    nameError = null
                    generalError = null
                },
                label = { Text(stringResource(R.string.label_fleet_name)) },
                placeholder = { Text(stringResource(R.string.placeholder_fleet_name)) },
                leadingIcon = {
                    Icon(Icons.Outlined.Groups, contentDescription = null)
                },
                isError = nameError != null,
                supportingText = nameError?.let { errRes ->
                    { Text(stringResource(errRes)) }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_fleet_name")
            )

            if (isEditing && hasExistingPasscode) {
                OutlinedTextField(
                    value = currentPasscode,
                    onValueChange = {
                        currentPasscode = it
                        currentPasscodeError = null
                        generalError = null
                    },
                    label = { Text(stringResource(R.string.label_current_passcode)) },
                    placeholder = { Text(stringResource(R.string.placeholder_current_passcode)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Lock, contentDescription = null)
                    },
                    trailingIcon = {
                        IconButton(onClick = { showCurrentPasscode = !showCurrentPasscode }) {
                            Icon(
                                imageVector = if (showCurrentPasscode) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = stringResource(R.string.cd_toggle_passcode_visibility)
                            )
                        }
                    },
                    visualTransformation = if (showCurrentPasscode) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    isError = currentPasscodeError != null,
                    supportingText = currentPasscodeError?.let { errRes ->
                        { Text(stringResource(errRes)) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_current_passcode")
                )
            }

            OutlinedTextField(
                value = passcode,
                onValueChange = {
                    passcode = it
                    passcodeError = null
                    generalError = null
                },
                label = {
                    Text(
                        stringResource(
                            if (isEditing && hasExistingPasscode) {
                                R.string.label_new_passcode_optional
                            } else {
                                R.string.label_fleet_passcode
                            }
                        )
                    )
                },
                placeholder = {
                    Text(
                        stringResource(
                            if (isEditing && hasExistingPasscode) {
                                R.string.placeholder_new_passcode_optional
                            } else {
                                R.string.placeholder_fleet_passcode
                            }
                        )
                    )
                },
                leadingIcon = {
                    Icon(Icons.Outlined.Lock, contentDescription = null)
                },
                trailingIcon = {
                    IconButton(onClick = { showPasscode = !showPasscode }) {
                        Icon(
                            imageVector = if (showPasscode) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Outlined.Visibility
                            },
                            contentDescription = stringResource(R.string.cd_toggle_passcode_visibility)
                        )
                    }
                },
                visualTransformation = if (showPasscode) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                isError = passcodeError != null,
                supportingText = {
                    Text(
                        text = stringResource(passcodeError ?: R.string.helper_fleet_passcode)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_fleet_passcode")
            )

            if (!isEditing || !hasExistingPasscode || passcode.isNotEmpty()) {
                OutlinedTextField(
                    value = confirmPasscode,
                    onValueChange = {
                        confirmPasscode = it
                        confirmError = null
                        generalError = null
                    },
                    label = { Text(stringResource(R.string.label_confirm_passcode)) },
                    placeholder = { Text(stringResource(R.string.placeholder_confirm_passcode)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Lock, contentDescription = null)
                    },
                    trailingIcon = {
                        IconButton(onClick = { showConfirmPasscode = !showConfirmPasscode }) {
                            Icon(
                                imageVector = if (showConfirmPasscode) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = stringResource(R.string.cd_toggle_passcode_visibility)
                            )
                        }
                    },
                    visualTransformation = if (showConfirmPasscode) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    isError = confirmError != null,
                    supportingText = confirmError?.let { errRes ->
                        { Text(stringResource(errRes)) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (isAdminUnlocked) ImeAction.Next else ImeAction.Done
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_confirm_fleet_passcode")
                )
            }

            if (isAdminUnlocked) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.section_assigned_google_accounts),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.helper_assigned_google_accounts),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                            value = memberEmailInput,
                            onValueChange = {
                                memberEmailInput = it
                                memberEmailError = null
                            },
                            label = { Text(stringResource(R.string.label_google_account_email)) },
                            placeholder = { Text(stringResource(R.string.placeholder_google_email)) },
                            leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                            isError = memberEmailError != null,
                            supportingText = memberEmailError?.let { errRes ->
                                { Text(stringResource(errRes)) }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { tryAddMemberEmail() }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fleet_form_member_email_input")
                        )

                        Surface(
                            onClick = tryAddMemberEmail,
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .size(56.dp)
                                .testTag("fleet_form_add_member_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.action_add_google_account)
                                )
                            }
                        }
                    }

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
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )

                    if (assignedEmails.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            assignedEmails.forEach { email ->
                                val isFleetAdmin = email in fleetAdminEmails
                                InputChip(
                                    selected = true,
                                    onClick = {
                                        assignedEmails.remove(email)
                                        fleetAdminEmails.remove(email)
                                    },
                                    leadingIcon = if (isFleetAdmin) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Shield,
                                                contentDescription = stringResource(R.string.badge_fleet_admin),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    label = { Text(email) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cd_remove_assigned_user, email),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }
                    }
                }
            }

            generalError?.let { err ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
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

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = clearAndDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("cancel_fleet_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }

                Button(
                    enabled = !isSaving,
                    onClick = {
                        val trimmedName = fleetName.trim()
                        val trimmedPass = passcode.trim()
                        val trimmedConfirm = confirmPasscode.trim()
                        val trimmedCurrent = currentPasscode.trim()

                        var valid = true
                        if (trimmedName.isEmpty()) {
                            nameError = R.string.error_fleet_name_required
                            valid = false
                        }

                        val changingPasscode = !isEditing || trimmedPass.isNotEmpty() || !hasExistingPasscode
                        if (changingPasscode) {
                            if (trimmedPass.length < FleetRepository.MIN_PASSCODE_LENGTH) {
                                passcodeError = R.string.error_passcode_too_short
                                valid = false
                            }
                            if (trimmedPass != trimmedConfirm) {
                                confirmError = R.string.error_passcode_mismatch
                                valid = false
                            }
                            if (isEditing && hasExistingPasscode && trimmedCurrent.isEmpty()) {
                                currentPasscodeError = R.string.error_current_passcode_required
                                valid = false
                            }
                        }

                        if (isAdminUnlocked && memberEmailInput.isNotBlank()) {
                            val normalized = AdminRepository.normalizeEmail(memberEmailInput)
                            if (!AdminRepository.isValidEmail(normalized)) {
                                memberEmailError = R.string.error_invalid_google_email
                                valid = false
                            } else {
                                if (normalized !in assignedEmails && assignedEmails.size < 100) {
                                    assignedEmails.add(normalized)
                                }
                                if (addAsFleetAdmin && normalized !in fleetAdminEmails) {
                                    fleetAdminEmails.add(normalized)
                                }
                                memberEmailInput = ""
                            }
                        }

                        if (!valid) return@Button

                        isSaving = true
                        generalError = null
                        val handleResult: (FleetSaveResult) -> Unit = { result ->
                            isSaving = false
                            when (result) {
                                is FleetSaveResult.Success -> clearAndDismiss()
                                FleetSaveResult.DuplicateName -> {
                                    nameError = R.string.error_fleet_name_duplicate
                                }
                                FleetSaveResult.InvalidPasscode -> {
                                    passcodeError = R.string.error_passcode_too_short
                                }
                                FleetSaveResult.IncorrectCurrentPasscode -> {
                                    currentPasscodeError = R.string.error_current_passcode_incorrect
                                }
                                is FleetSaveResult.Error -> {
                                    generalError = result.message
                                }
                            }
                        }

                        if (editingFleet == null) {
                            onCreateFleet(
                                trimmedName,
                                trimmedPass,
                                assignedEmails.toList(),
                                fleetAdminEmails.toList(),
                                handleResult
                            )
                        } else {
                            onUpdateFleet(
                                editingFleet,
                                trimmedName,
                                trimmedCurrent.takeIf { it.isNotEmpty() },
                                trimmedPass.takeIf { it.isNotEmpty() },
                                if (isAdminUnlocked) assignedEmails.toList() else null,
                                if (isAdminUnlocked) fleetAdminEmails.toList() else null,
                                handleResult
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("save_fleet_button")
                ) {
                    Text(
                        stringResource(
                            if (isEditing) R.string.action_update_fleet
                            else R.string.action_save_fleet
                        )
                    )
                }
            }

            if (editingFleet != null && isAdminUnlocked) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_fleet_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_delete_fleet))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDeleteConfirm && editingFleet != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.dialog_delete_fleet_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.dialog_delete_fleet_body,
                        editingFleet.name,
                        editingFleetVehicleCount
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        clearAndDismiss()
                        onDeleteFleet(editingFleet)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("confirm_delete_fleet_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

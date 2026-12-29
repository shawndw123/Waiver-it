package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FleetEntity

@Composable
fun FleetPasscodeDialog(
    fleet: FleetEntity,
    isForVehicleEdit: Boolean = false,
    onDismiss: () -> Unit,
    onVerifyAttempt: (passcode: String, onResult: (Boolean) -> Unit) -> Unit
) {
    var passcode by remember(fleet.id, isForVehicleEdit) { mutableStateOf("") }
    var showPasscode by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }

    val submit = {
        val candidate = passcode.trim()
        if (candidate.isNotEmpty() && !isVerifying) {
            isVerifying = true
            hasError = false
            onVerifyAttempt(candidate) { success ->
                isVerifying = false
                if (success) {
                    passcode = ""
                    onDismiss()
                } else {
                    hasError = true
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            passcode = ""
            onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isForVehicleEdit) {
                    stringResource(R.string.dialog_edit_vehicle_passcode_title, fleet.name)
                } else {
                    stringResource(R.string.dialog_access_fleet_title, fleet.name)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isForVehicleEdit) {
                        stringResource(R.string.dialog_edit_vehicle_passcode_body, fleet.name)
                    } else {
                        stringResource(R.string.dialog_access_fleet_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = passcode,
                    onValueChange = {
                        passcode = it
                        hasError = false
                    },
                    label = { Text(stringResource(R.string.label_enter_passcode)) },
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
                    isError = hasError,
                    supportingText = if (hasError) {
                        { Text(stringResource(R.string.error_passcode_incorrect)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fleet_access_passcode_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = passcode.isNotBlank() && !isVerifying,
                onClick = submit,
                modifier = Modifier.testTag("confirm_fleet_access_button")
            ) {
                Text(
                    stringResource(
                        if (isForVehicleEdit) R.string.action_verify_passcode
                        else R.string.action_access_fleet
                    )
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    passcode = ""
                    onDismiss()
                },
                modifier = Modifier.testTag("cancel_fleet_access_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

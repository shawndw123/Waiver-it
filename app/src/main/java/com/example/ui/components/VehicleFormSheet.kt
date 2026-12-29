package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Factory
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.VehicleEntity
import com.example.data.VehicleSaveResult
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleFormSheet(
    editingVehicle: VehicleEntity?,
    initialQrCode: String? = null,
    scannedQrCode: String? = null,
    onConsumeScannedQr: () -> Unit = {},
    onScanQrClick: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (
        registrationNumber: String,
        serialNumber: String,
        make: String,
        model: String,
        year: Int,
        qrCode: String,
        onResult: (VehicleSaveResult) -> Unit
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var registration by remember(editingVehicle) {
        mutableStateOf(editingVehicle?.registrationNumber.orEmpty())
    }
    var serialNumber by remember(editingVehicle) {
        mutableStateOf(editingVehicle?.serialNumber.orEmpty())
    }
    var make by remember(editingVehicle) {
        mutableStateOf(editingVehicle?.make.orEmpty())
    }
    var model by remember(editingVehicle) {
        mutableStateOf(editingVehicle?.model.orEmpty())
    }
    var yearText by remember(editingVehicle) {
        mutableStateOf(editingVehicle?.yearInt?.toString().orEmpty())
    }
    var qrCode by remember(editingVehicle, initialQrCode) {
        mutableStateOf(editingVehicle?.qrCode ?: initialQrCode.orEmpty())
    }

    var regError by remember { mutableStateOf<Int?>(null) }
    var serialError by remember { mutableStateOf<Int?>(null) }
    var makeError by remember { mutableStateOf<Int?>(null) }
    var modelError by remember { mutableStateOf<Int?>(null) }
    var yearError by remember { mutableStateOf<Int?>(null) }
    var qrError by remember { mutableStateOf<Int?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(scannedQrCode) {
        if (!scannedQrCode.isNullOrBlank()) {
            qrCode = scannedQrCode.trim()
            qrError = null
            onConsumeScannedQr()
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
            Text(
                text = stringResource(
                    if (editingVehicle == null) R.string.sheet_add_vehicle_title
                    else R.string.sheet_edit_vehicle_title
                ),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = registration,
                onValueChange = { input ->
                    registration = input.uppercase()
                    regError = null
                },
                label = { Text(stringResource(R.string.label_registration_number)) },
                placeholder = { Text(stringResource(R.string.placeholder_registration)) },
                leadingIcon = {
                    Icon(Icons.Outlined.ConfirmationNumber, contentDescription = null)
                },
                isError = regError != null,
                supportingText = regError?.let { errRes ->
                    { Text(stringResource(errRes)) }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_registration_number")
            )

            OutlinedTextField(
                value = serialNumber,
                onValueChange = { input ->
                    serialNumber = input.uppercase()
                    serialError = null
                },
                label = { Text(stringResource(R.string.label_serial_number)) },
                placeholder = { Text(stringResource(R.string.placeholder_serial)) },
                leadingIcon = {
                    Icon(Icons.Outlined.Badge, contentDescription = null)
                },
                isError = serialError != null,
                supportingText = serialError?.let { errRes ->
                    { Text(stringResource(errRes)) }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_serial_number")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = make,
                    onValueChange = {
                        make = it
                        makeError = null
                    },
                    label = { Text(stringResource(R.string.label_make)) },
                    placeholder = { Text(stringResource(R.string.placeholder_make)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Factory, contentDescription = null)
                    },
                    isError = makeError != null,
                    supportingText = makeError?.let { errRes ->
                        { Text(stringResource(errRes)) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_make")
                )

                OutlinedTextField(
                    value = yearText,
                    onValueChange = { input ->
                        if (input.length <= 4 && input.all { it.isDigit() }) {
                            yearText = input
                            yearError = null
                        }
                    },
                    label = { Text(stringResource(R.string.label_year)) },
                    placeholder = { Text(stringResource(R.string.placeholder_year)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                    },
                    isError = yearError != null,
                    supportingText = yearError?.let { errRes ->
                        { Text(stringResource(errRes)) }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("input_year")
                )
            }

            OutlinedTextField(
                value = model,
                onValueChange = {
                    model = it
                    modelError = null
                },
                label = { Text(stringResource(R.string.label_model)) },
                placeholder = { Text(stringResource(R.string.placeholder_model)) },
                leadingIcon = {
                    Icon(Icons.Outlined.DirectionsCar, contentDescription = null)
                },
                isError = modelError != null,
                supportingText = modelError?.let { errRes ->
                    { Text(stringResource(errRes)) }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_model")
            )

            OutlinedTextField(
                value = qrCode,
                onValueChange = {
                    qrCode = it
                    qrError = null
                },
                label = { Text(stringResource(R.string.label_qr_code)) },
                placeholder = { Text(stringResource(R.string.placeholder_qr_code)) },
                leadingIcon = {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null)
                },
                trailingIcon = {
                    IconButton(
                        onClick = onScanQrClick,
                        modifier = Modifier.testTag("scan_assign_qr_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = stringResource(R.string.cd_scan_qr_assign),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                isError = qrError != null,
                supportingText = {
                    Text(
                        text = stringResource(qrError ?: R.string.helper_qr_code)
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_qr_code")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("cancel_vehicle_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }

                Button(
                    enabled = !isSaving,
                    onClick = {
                        val trimmedReg = registration.trim()
                        val trimmedSerial = serialNumber.trim()
                        val trimmedMake = make.trim()
                        val trimmedModel = model.trim()
                        val parsedYear = yearText.trim().toIntOrNull()

                        var valid = true
                        if (trimmedReg.isEmpty()) {
                            regError = R.string.error_registration_required
                            valid = false
                        }
                        if (trimmedSerial.isEmpty()) {
                            serialError = R.string.error_serial_required
                            valid = false
                        }
                        if (trimmedMake.isEmpty()) {
                            makeError = R.string.error_make_required
                            valid = false
                        }
                        if (trimmedModel.isEmpty()) {
                            modelError = R.string.error_model_required
                            valid = false
                        }
                        if (parsedYear == null || parsedYear !in 1900..2035) {
                            yearError = R.string.error_year_invalid
                            valid = false
                        }

                        if (valid && parsedYear != null) {
                            isSaving = true
                            onSave(
                                trimmedReg,
                                trimmedSerial,
                                trimmedMake,
                                trimmedModel,
                                parsedYear,
                                qrCode.trim()
                            ) { result ->
                                isSaving = false
                                when (result) {
                                    is VehicleSaveResult.Success -> onDismiss()
                                    VehicleSaveResult.DuplicateRegistration -> {
                                        regError = R.string.error_registration_duplicate
                                    }
                                    VehicleSaveResult.DuplicateQrCode -> {
                                        qrError = R.string.error_qr_duplicate
                                    }
                                    VehicleSaveResult.FleetLocked,
                                    is VehicleSaveResult.Error -> onDismiss()
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("save_vehicle_button")
                ) {
                    Text(
                        stringResource(
                            if (editingVehicle == null) R.string.action_save_vehicle
                            else R.string.action_update_vehicle
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

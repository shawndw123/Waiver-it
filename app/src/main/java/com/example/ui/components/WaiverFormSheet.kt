package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.WaiverCategory
import com.example.data.WaiverItemEntity

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WaiverFormSheet(
    editingWaiver: WaiverItemEntity?,
    onDismiss: () -> Unit,
    onSave: (
        category: WaiverCategory,
        areaLocation: String,
        description: String,
        safetyVerified: Boolean,
        onComplete: () -> Unit
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedCategory by remember(editingWaiver) {
        mutableStateOf(
            editingWaiver?.let { WaiverCategory.fromKey(it.category) }
                ?: WaiverCategory.MINOR_DENT
        )
    }
    var areaLocation by remember(editingWaiver) {
        mutableStateOf(editingWaiver?.areaLocation.orEmpty())
    }
    var description by remember(editingWaiver) {
        mutableStateOf(editingWaiver?.description.orEmpty())
    }
    var safetyVerified by remember(editingWaiver) {
        mutableStateOf(editingWaiver?.safetyVerified ?: true)
    }

    var areaError by remember { mutableStateOf<Int?>(null) }
    var descriptionError by remember { mutableStateOf<Int?>(null) }
    var safetyError by remember { mutableStateOf<Int?>(null) }
    var isSaving by remember { mutableStateOf(false) }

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
                    text = stringResource(
                        if (editingWaiver == null) R.string.sheet_add_waiver_title
                        else R.string.sheet_edit_waiver_title
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.section_waiver_items_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.label_waiver_category),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    WaiverCategory.entries.forEach { category ->
                        val selected = selectedCategory == category
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = category },
                            label = { Text(stringResource(category.labelRes())) },
                            leadingIcon = {
                                Icon(
                                    imageVector = category.icon(),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("waiver_cat_${category.storageKey.lowercase()}")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = areaLocation,
                onValueChange = {
                    areaLocation = it
                    areaError = null
                },
                label = { Text(stringResource(R.string.label_waiver_area)) },
                placeholder = { Text(stringResource(R.string.placeholder_waiver_area)) },
                leadingIcon = {
                    Icon(Icons.Outlined.PinDrop, contentDescription = null)
                },
                isError = areaError != null,
                supportingText = areaError?.let { errRes ->
                    { Text(stringResource(errRes)) }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_waiver_area")
            )

            OutlinedTextField(
                value = description,
                onValueChange = {
                    description = it
                    descriptionError = null
                },
                label = { Text(stringResource(R.string.label_waiver_description)) },
                placeholder = { Text(stringResource(R.string.placeholder_waiver_description)) },
                leadingIcon = {
                    Icon(Icons.Outlined.Description, contentDescription = null)
                },
                isError = descriptionError != null,
                supportingText = descriptionError?.let { errRes ->
                    { Text(stringResource(errRes)) }
                },
                minLines = 3,
                maxLines = 5,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_waiver_description")
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (safetyError != null) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (safetyError != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable(role = Role.Checkbox) {
                                safetyVerified = !safetyVerified
                                safetyError = null
                            }
                            .padding(end = 8.dp)
                            .testTag("checkbox_safety_verified"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = safetyVerified,
                            onCheckedChange = {
                                safetyVerified = it
                                safetyError = null
                            }
                        )
                        Text(
                            text = stringResource(R.string.checkbox_safety_verified),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    safetyError?.let { errRes ->
                        Text(
                            text = stringResource(errRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 12.dp, bottom = 6.dp, end = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("cancel_waiver_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }

                Button(
                    enabled = !isSaving,
                    onClick = {
                        val trimmedArea = areaLocation.trim()
                        val trimmedDesc = description.trim()
                        var valid = true
                        if (trimmedArea.isEmpty()) {
                            areaError = R.string.error_waiver_area_required
                            valid = false
                        }
                        if (trimmedDesc.isEmpty()) {
                            descriptionError = R.string.error_waiver_description_required
                            valid = false
                        }
                        if (!safetyVerified) {
                            safetyError = R.string.error_safety_must_be_confirmed
                            valid = false
                        }
                        if (valid) {
                            isSaving = true
                            onSave(
                                selectedCategory,
                                trimmedArea,
                                trimmedDesc,
                                safetyVerified
                            ) {
                                isSaving = false
                                onDismiss()
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("save_waiver_button")
                ) {
                    Text(
                        stringResource(
                            if (editingWaiver == null) R.string.action_save_waiver
                            else R.string.action_update_waiver
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.data.BloodComponent
import com.example.data.BloodType
import com.example.data.NewRequestDraft
import com.example.data.UrgencyLevel
import com.example.ui.components.BloodTypePickerGrid

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateRequestSheet(
    defaultCity: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (NewRequestDraft) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var bloodType by remember { mutableStateOf(BloodType.O_NEG) }
    var component by remember { mutableStateOf(BloodComponent.WHOLE_BLOOD) }
    var urgency by remember { mutableStateOf(UrgencyLevel.URGENT) }
    var caseLabel by remember { mutableStateOf("") }
    var hospital by remember { mutableStateOf("") }
    var city by remember { mutableStateOf(defaultCity) }
    var instructions by remember { mutableStateOf("") }
    var unitsNeeded by remember { mutableIntStateOf(2) }
    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "Broadcast Blood Request",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Compatible donors see this instantly in the live feed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(18.dp))
            Text("Blood type needed", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            BloodTypePickerGrid(selected = bloodType, onSelect = { bloodType = it })

            Spacer(modifier = Modifier.height(16.dp))
            Text("Urgency", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UrgencyLevel.entries.forEach { level ->
                    FilterChip(
                        selected = urgency == level,
                        onClick = { urgency = level },
                        label = { Text(level.label) },
                        modifier = Modifier.testTag("urgency_${level.wire}"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Component", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BloodComponent.entries.forEach { item ->
                    FilterChip(
                        selected = component == item,
                        onClick = { component = item },
                        label = { Text(item.label) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Units needed", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (unitsNeeded > 1) unitsNeeded-- },
                            enabled = unitsNeeded > 1,
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease units")
                        }
                        Text(
                            text = unitsNeeded.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp),
                        )
                        IconButton(
                            onClick = { if (unitsNeeded < 10) unitsNeeded++ },
                            enabled = unitsNeeded < 10,
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase units")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = caseLabel,
                onValueChange = {
                    if (it.length <= 60) caseLabel = it
                    errorText = null
                },
                label = { Text("Case label (no full patient name)") },
                placeholder = { Text("e.g., Trauma Surgery Unit · Ward 4B") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("request_case_input"),
                shape = RoundedCornerShape(14.dp),
            )

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = hospital,
                onValueChange = {
                    if (it.length <= 80) hospital = it
                    errorText = null
                },
                label = { Text("Hospital or blood bank") },
                placeholder = { Text("e.g., St. Jude General Hospital") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("request_hospital_input"),
                shape = RoundedCornerShape(14.dp),
            )

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = city,
                onValueChange = {
                    if (it.length <= 60) city = it
                    errorText = null
                },
                label = { Text("City or district") },
                placeholder = { Text("e.g., Austin") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("request_city_input"),
                shape = RoundedCornerShape(14.dp),
            )

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = instructions,
                onValueChange = {
                    if (it.length <= 240) instructions = it
                },
                label = { Text("Arrival desk or notes (optional)") },
                placeholder = { Text("e.g., Check in at East Wing Blood Bank desk") },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            if (errorText != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = errorText ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = {
                    val cleanCase = caseLabel.trim()
                    val cleanHospital = hospital.trim()
                    val cleanCity = city.trim()
                    when {
                        cleanCase.length < 3 ->
                            errorText = "Please enter a case label (at least 3 characters)."
                        cleanHospital.length < 3 ->
                            errorText = "Please enter the hospital or blood bank name."
                        cleanCity.length < 2 ->
                            errorText = "Please enter the city or district."
                        else -> onSubmit(
                            NewRequestDraft(
                                caseLabel = cleanCase,
                                bloodType = bloodType,
                                component = component,
                                urgency = urgency,
                                hospital = cleanHospital,
                                city = cleanCity,
                                instructions = instructions.trim(),
                                unitsNeeded = unitsNeeded,
                            )
                        )
                    }
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_request_button"),
                shape = RoundedCornerShape(16.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        text = "Post Live Request",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        }
    }
}

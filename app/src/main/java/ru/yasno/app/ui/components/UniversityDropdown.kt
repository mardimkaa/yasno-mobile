package ru.yasno.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.yasno.app.domain.university.University
import ru.yasno.app.ui.theme.YasnoRadius

/**
 * Reusable dropdown for picking a [University] from the catalog.
 * Used in event creation form and in the event registration application dialog
 * so that ВУЗ is always selected from a controlled list rather than typed freely.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversityDropdown(
    universities: List<University>,
    selectedUniversityId: String,
    onUniversitySelected: (University) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "ВУЗ",
    isLoading: Boolean = false,
    errorText: String? = null,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = universities.firstOrNull { it.id == selectedUniversityId }
    val displayValue =
        when {
            selected != null -> selected.shortName
            isLoading -> "Загрузка..."
            else -> ""
        }

    Column(modifier = modifier.padding(vertical = 6.dp)) {
        ExposedDropdownMenuBox(
            expanded = expanded && enabled,
            onExpandedChange = { if (enabled) expanded = !expanded },
        ) {
            OutlinedTextField(
                value = displayValue,
                onValueChange = {},
                modifier =
                    Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                readOnly = true,
                enabled = enabled,
                label = { Text(label) },
                trailingIcon = {
                    if (isLoading) {
                        Row {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                    } else {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    }
                },
                isError = errorText != null,
                shape = RoundedCornerShape(YasnoRadius.radius12),
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                        disabledBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                        errorBorderColor = MaterialTheme.colorScheme.error,
                    ),
            )
            if (universities.isNotEmpty()) {
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    universities.forEach { university ->
                        val secondary =
                            if (university.city.isNotBlank()) {
                                "${university.shortName} · ${university.city}"
                            } else {
                                university.shortName
                            }
                        DropdownMenuItem(
                            text = { Text(secondary) },
                            onClick = {
                                onUniversitySelected(university)
                                expanded = false
                            },
                        )
                    }
                }
            }
        }
        if (errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}

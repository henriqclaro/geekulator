package com.geekulator.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.geekulator.app.R
import com.geekulator.app.domain.model.ThemeAppearanceMode
import com.geekulator.app.domain.model.ThemePaletteMode
import com.geekulator.app.domain.model.UserThemePreferences
import com.geekulator.app.ui.theme.PillShape
import com.geekulator.app.ui.theme.SheetModalShape

private const val EQUALS_JOINER = " = "

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    themePreferences: UserThemePreferences,
    onSelectPaletteMode: (ThemePaletteMode) -> Unit,
    onSelectAppearanceMode: (ThemeAppearanceMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val titleText = stringResource(R.string.settings_title)
    val paletteHeading = stringResource(R.string.settings_palette_heading)
    val dynamicText = stringResource(R.string.settings_palette_dynamic)
    val classicBlueText = stringResource(R.string.settings_palette_classic_blue)
    val themeHeading = stringResource(R.string.settings_theme_heading)
    val systemText = stringResource(R.string.settings_theme_system)
    val lightText = stringResource(R.string.settings_theme_light)
    val darkText = stringResource(R.string.settings_theme_dark)
    val closeText = stringResource(R.string.action_close)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetModalShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextButton(onClick = onDismiss) {
                    Text(text = closeText)
                }
            }

            Text(
                text = paletteHeading,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = themePreferences.paletteMode == ThemePaletteMode.DYNAMIC,
                    onClick = { onSelectPaletteMode(ThemePaletteMode.DYNAMIC) },
                    label = { Text(text = dynamicText) },
                    shape = PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
                FilterChip(
                    selected = themePreferences.paletteMode == ThemePaletteMode.CLASSIC_BLUE,
                    onClick = { onSelectPaletteMode(ThemePaletteMode.CLASSIC_BLUE) },
                    label = { Text(text = classicBlueText) },
                    shape = PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = themeHeading,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = themePreferences.appearanceMode == ThemeAppearanceMode.SYSTEM,
                    onClick = { onSelectAppearanceMode(ThemeAppearanceMode.SYSTEM) },
                    label = { Text(text = systemText) },
                    shape = PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
                FilterChip(
                    selected = themePreferences.appearanceMode == ThemeAppearanceMode.LIGHT,
                    onClick = { onSelectAppearanceMode(ThemeAppearanceMode.LIGHT) },
                    label = { Text(text = lightText) },
                    shape = PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
                FilterChip(
                    selected = themePreferences.appearanceMode == ThemeAppearanceMode.DARK,
                    onClick = { onSelectAppearanceMode(ThemeAppearanceMode.DARK) },
                    label = { Text(text = darkText) },
                    shape = PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryBottomSheet(
    historyEntries: List<Pair<String, String>>,
    onSelectEntry: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val titleText = stringResource(R.string.history_sheet_title)
    val emptyText = stringResource(R.string.history_empty)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetModalShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (historyEntries.isEmpty()) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                historyEntries.forEach { (expr, result) ->
                    val entryText = expr + EQUALS_JOINER + result
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectEntry(expr)
                                onDismiss()
                            },
                    ) {
                        Text(
                            text = entryText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedVariablesBottomSheet(
    onInsertVariable: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val titleText = stringResource(R.string.variables_sheet_title)
    val hintText = stringResource(R.string.variables_empty)
    val quickVars = listOf("x", "y", "t", "θ", "ans")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetModalShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = hintText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quickVars.forEach { varName ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            onInsertVariable(varName)
                            onDismiss()
                        },
                        label = { Text(text = varName) },
                        shape = PillShape,
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

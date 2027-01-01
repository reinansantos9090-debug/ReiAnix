package com.reianix.reianix_local.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.reianix.reianix_local.R
import com.reianix.reianix_local.data.settings.ReiAnixPalette
import com.reianix.reianix_local.data.settings.ReiAnixSettingsContract
import com.reianix.reianix_local.ui.theme.reiAnixDarkPaletteScheme
import com.reianix.reianix_local.ui.theme.swatch

private val ReiAnixPalette.label: Int
    get() = when (this) {
        ReiAnixPalette.DEFAULT -> R.string.theme_palette_default_blue
        ReiAnixPalette.WHITE -> R.string.choice_white
        ReiAnixPalette.CRIMSON -> R.string.theme_palette_crimson
        ReiAnixPalette.OCEAN -> R.string.theme_palette_ocean
        ReiAnixPalette.VIOLET -> R.string.theme_palette_violet
        ReiAnixPalette.EMERALD -> R.string.theme_palette_emerald
        ReiAnixPalette.AMBER -> R.string.theme_palette_amber
        ReiAnixPalette.ROSE -> R.string.theme_palette_rose
        ReiAnixPalette.DANDELION_YELLOW -> R.string.theme_palette_dandelion_yellow
        ReiAnixPalette.DARK_GREEN -> R.string.theme_palette_dark_green
        ReiAnixPalette.MAROON -> R.string.theme_palette_maroon
        ReiAnixPalette.NAVY_BLUE -> R.string.theme_palette_navy_blue
        ReiAnixPalette.GREY -> R.string.theme_palette_grey
        ReiAnixPalette.BROWN -> R.string.theme_palette_brown
        ReiAnixPalette.PERIWINKLE -> R.string.theme_palette_periwinkle
        ReiAnixPalette.TURQUOISE -> R.string.theme_palette_turquoise
        ReiAnixPalette.APPLE_GREEN -> R.string.theme_palette_apple_green
        ReiAnixPalette.LAVENDER -> R.string.theme_palette_lavender
    }

@Composable
internal fun ReiAnixPaletteRow(selected: ReiAnixPalette, onConfirm: (ReiAnixPalette) -> Unit) {
    var draftKey by rememberSaveable { mutableStateOf<String?>(null) }
    val title = stringResource(R.string.pref_accent_color)

    ReiAnixSettingsRow(
        icon = settingsIcon(ReiAnixSettingsContract.APPEARANCE_PALETTE_KEY),
        title = title,
        description = stringResource(selected.label),
        onClick = { draftKey = selected.key },
    )

    val draft = draftKey?.let { ReiAnixPalette.fromKey(it) } ?: return
    val dialogAccent = MaterialTheme.colorScheme.primary
    val buttonColors = ButtonDefaults.textButtonColors(contentColor = dialogAccent)
    AlertDialog(
        onDismissRequest = { draftKey = null },
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        title = { Text(title) },
        text = {
            Column(
                Modifier.heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
            ) {
                ReiAnixPalette.entries.forEach { palette ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(
                                selected = palette == draft,
                                role = Role.RadioButton,
                                onClick = { draftKey = palette.key },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = palette == draft,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = dialogAccent,
                                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                        Box(
                            Modifier.padding(start = 12.dp).size(14.dp)
                                .background(palette.swatch, CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                        Text(stringResource(palette.label), Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { draftKey = null }, colors = buttonColors) {
                Text(stringResource(R.string.locale_cancel))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    draftKey = null
                    if (draft != selected) onConfirm(draft)
                },
                colors = buttonColors,
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
    )
}

package com.constancia.app.ui.settings

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.constancia.app.R
import com.constancia.app.core.color.ColorMath
import com.constancia.app.domain.model.ColorZone
import com.constancia.app.domain.model.ThemeColors
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.stats.WidgetPose
import com.constancia.app.ui.components.ColorDot
import com.constancia.app.ui.components.ColorPickerDialog
import com.constancia.app.ui.theme.LocalProgressColor
import com.constancia.app.widget.StreakWidget
import com.constancia.app.widget.WidgetRenderer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PersonalizationScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val prefsState by viewModel.preferences.collectAsStateWithLifecycle()
    val prefs = prefsState
    var editingZone by rememberSaveable { mutableStateOf<ColorZone?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.personalization_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        if (prefs == null) return@Scaffold
        val colors = prefs.editableColors
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Preview(widgetColor = StreakWidget.widgetBaseColor(LocalContext.current, prefs))

            Heading(stringResource(R.string.personalization_presets))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemePreset.selectable.forEach { preset ->
                    PresetCard(
                        preset = preset,
                        colors = preset.colors ?: materialYouColors(),
                        selected = prefs.themePreset == preset,
                        enabled = preset != ThemePreset.MATERIAL_YOU || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        onClick = { viewModel.setThemePreset(preset) },
                    )
                }
                if (prefs.themePreset == ThemePreset.CUSTOM || prefs.customColors != ThemePreset.DEFAULT.colors) {
                    PresetCard(
                        preset = ThemePreset.CUSTOM,
                        colors = prefs.customColors,
                        selected = prefs.themePreset == ThemePreset.CUSTOM,
                        enabled = true,
                        onClick = { viewModel.setThemePreset(ThemePreset.CUSTOM) },
                    )
                }
            }

            Heading(stringResource(R.string.personalization_zones))
            Text(
                stringResource(R.string.personalization_zones_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                ColorZone.entries.forEach { zone ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { ColorDot(colors[zone], size = 36) },
                        headlineContent = { Text(zoneName(zone)) },
                        supportingContent = { Text(zoneDescription(zone)) },
                        trailingContent = {
                            Text(ColorMath.toHex(colors[zone]), style = MaterialTheme.typography.labelMedium)
                        },
                        modifier = Modifier.clickable(role = Role.Button) { editingZone = zone },
                    )
                }
            }

            OutlinedButton(onClick = viewModel::resetTheme, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Restore, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.personalization_reset))
            }
        }

        editingZone?.let { zone ->
            ColorPickerDialog(
                title = zoneName(zone),
                initial = colors[zone],
                onDismiss = { editingZone = null },
                onConfirm = { argb ->
                    viewModel.setZoneColor(zone, argb)
                    editingZone = null
                },
            )
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}

/** Vista previa en directo: la app ya se está pintando con el tema elegido. */
@Composable
private fun Preview(widgetColor: Int) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.personalization_preview), style = MaterialTheme.typography.labelLarge)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(12.dp),
            ) {
                Text(
                    stringResource(R.string.personalization_preview_habit),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
            Text(stringResource(R.string.personalization_preview_progress), style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(
                progress = { 0.75f },
                color = LocalProgressColor.current,
                strokeCap = StrokeCap.Round,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {}) { Text(stringResource(R.string.action_save)) }
                Spacer(Modifier.weight(1f))
                WidgetPose.entries.forEach { pose -> WidgetThumbnail(widgetColor, pose) }
            }
        }
    }
}

@Composable
private fun WidgetThumbnail(color: Int, pose: WidgetPose) {
    val px = with(LocalDensity.current) { 56.dp.roundToPx() }
    val image = remember(color, pose, px) {
        WidgetRenderer.render(px, px, pose, if (pose == WidgetPose.WAVING) 0 else 24, color).asImageBitmap()
    }
    Image(bitmap = image, contentDescription = null, modifier = Modifier.size(56.dp))
}

@Composable
private fun PresetCard(
    preset: ThemePreset,
    colors: ThemeColors,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .width(104.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(Color(colors.background))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(colors.primary, colors.cards, colors.progress, colors.widget).forEach { ColorDot(it, size = 16) }
        }
        Text(
            presetName(preset),
            style = MaterialTheme.typography.labelLarge,
            color = Color(ColorMath.onColor(colors.background)),
        )
        if (!enabled) {
            Text(
                stringResource(R.string.material_you_unavailable),
                style = MaterialTheme.typography.labelSmall,
                color = Color(ColorMath.onColor(colors.background)),
            )
        }
    }
}

/** Colores aproximados de Material You para pintar su tarjeta. */
@Composable
private fun materialYouColors(): ThemeColors {
    val context = LocalContext.current
    return remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val s = dynamicLightColorScheme(context)
            ThemeColors(
                s.primary.toArgb(), s.background.toArgb(), s.surfaceContainerLow.toArgb(),
                s.tertiary.toArgb(), s.primary.toArgb(),
            )
        } else {
            ThemePreset.DEFAULT.colors!!
        }
    }
}

@Composable
private fun presetName(preset: ThemePreset): String = stringResource(
    when (preset) {
        ThemePreset.CONSTANCIA -> R.string.preset_constancia
        ThemePreset.MARMOL -> R.string.preset_marmol
        ThemePreset.OCASO -> R.string.preset_ocaso
        ThemePreset.EGEO -> R.string.preset_egeo
        ThemePreset.INFRAMUNDO -> R.string.preset_inframundo
        ThemePreset.MATERIAL_YOU -> R.string.preset_material_you
        ThemePreset.CUSTOM -> R.string.preset_custom
    },
)

@Composable
private fun zoneName(zone: ColorZone): String = stringResource(
    when (zone) {
        ColorZone.PRIMARY -> R.string.zone_primary
        ColorZone.BACKGROUND -> R.string.zone_background
        ColorZone.CARDS -> R.string.zone_cards
        ColorZone.PROGRESS -> R.string.zone_progress
        ColorZone.WIDGET -> R.string.zone_widget
    },
)

@Composable
private fun zoneDescription(zone: ColorZone): String = stringResource(
    when (zone) {
        ColorZone.PRIMARY -> R.string.zone_primary_desc
        ColorZone.BACKGROUND -> R.string.zone_background_desc
        ColorZone.CARDS -> R.string.zone_cards_desc
        ColorZone.PROGRESS -> R.string.zone_progress_desc
        ColorZone.WIDGET -> R.string.zone_widget_desc
    },
)

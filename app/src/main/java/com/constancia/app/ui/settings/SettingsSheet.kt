package com.constancia.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.constancia.app.R
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.ui.components.formatMedium
import com.constancia.app.ui.lock.AppLock

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    onDismiss: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenPersonalization: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val current = prefs ?: return

    val context = LocalContext.current
    val lockAvailable = remember { AppLock.isAvailable(context) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = current.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                    ) {
                        Text(
                            stringResource(
                                when (mode) {
                                    ThemeMode.SYSTEM -> R.string.theme_system
                                    ThemeMode.LIGHT -> R.string.theme_light
                                    ThemeMode.DARK -> R.string.theme_dark
                                },
                            ),
                        )
                    }
                }
            }
            val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
            ListItem(
                colors = itemColors,
                leadingContent = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.settings_personalization)) },
                supportingContent = { Text(stringResource(R.string.settings_personalization_desc)) },
                modifier = Modifier.clickable(onClick = onOpenPersonalization),
            )
            ListItem(
                colors = itemColors,
                headlineContent = { Text(stringResource(R.string.settings_auto_reschedule)) },
                supportingContent = { Text(stringResource(R.string.settings_auto_reschedule_desc)) },
                trailingContent = {
                    Switch(checked = current.autoRescheduleByDefault, onCheckedChange = viewModel::setAutoReschedule)
                },
            )
            ListItem(
                colors = itemColors,
                headlineContent = { Text(stringResource(R.string.settings_weekly_summary)) },
                supportingContent = { Text(stringResource(R.string.settings_weekly_summary_desc)) },
                trailingContent = {
                    Switch(checked = current.weeklySummary, onCheckedChange = viewModel::setWeeklySummary)
                },
            )
            ListItem(
                colors = itemColors,
                headlineContent = { Text(stringResource(R.string.settings_lock)) },
                supportingContent = {
                    Text(stringResource(if (lockAvailable) R.string.settings_lock_desc else R.string.settings_lock_unavailable))
                },
                trailingContent = {
                    Switch(
                        checked = current.appLock && lockAvailable,
                        onCheckedChange = viewModel::setAppLock,
                        enabled = lockAvailable,
                    )
                },
            )
            ListItem(
                colors = itemColors,
                leadingContent = { Icon(Icons.Outlined.Backup, contentDescription = null) },
                headlineContent = { Text(stringResource(R.string.settings_backup)) },
                supportingContent = {
                    Text(
                        current.lastBackupOn?.let { stringResource(R.string.backup_last, it.formatMedium()) }
                            ?: stringResource(R.string.backup_never),
                    )
                },
                modifier = Modifier.clickable(onClick = onOpenBackup),
            )
        }
    }
}

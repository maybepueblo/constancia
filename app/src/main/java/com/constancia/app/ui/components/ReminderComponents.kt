package com.constancia.app.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.constancia.app.R
import com.constancia.app.notification.AlarmReminderScheduler
import com.constancia.app.notification.ReminderNotifier
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

fun LocalTime.formatShort(): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).format(this)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerModal(
    initial: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reminder_time_title)) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(LocalTime.of(state.hour, state.minute))
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Estado de los permisos necesarios para los recordatorios; se refresca al volver a la app. */
class ReminderPermissionState(
    val notificationsAllowed: Boolean,
    val exactAlarmsAllowed: Boolean,
    val requestNotifications: () -> Unit,
    val openExactAlarmSettings: () -> Unit,
)

@Composable
fun rememberReminderPermissionState(): ReminderPermissionState {
    val context = LocalContext.current
    var notifications by remember { mutableStateOf(ReminderNotifier.canPostNotifications(context)) }
    var exact by remember { mutableStateOf(AlarmReminderScheduler.canScheduleExactAlarms(context)) }

    LifecycleResumeEffect(Unit) {
        notifications = ReminderNotifier.canPostNotifications(context)
        exact = AlarmReminderScheduler.canScheduleExactAlarms(context)
        onPauseOrDispose { }
    }

    var deniedOnce by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifications = granted && ReminderNotifier.canPostNotifications(context)
        if (!granted) deniedOnce = true
    }

    return ReminderPermissionState(
        notificationsAllowed = notifications,
        exactAlarmsAllowed = exact,
        requestNotifications = {
            // Tras una denegación el sistema puede no volver a mostrar el diálogo: se abren los ajustes.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !deniedOnce) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openNotificationSettings(context)
            }
        },
        openExactAlarmSettings = { openExactAlarmSettings(context) },
    )
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

/** Avisos contextuales (solo si hay recordatorios configurados y falta algún permiso). */
@Composable
fun ReminderPermissionBanner(state: ReminderPermissionState, modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        if (!state.notificationsAllowed) {
            PermissionCard(
                icon = { Icon(Icons.Outlined.NotificationsOff, contentDescription = null) },
                title = stringResource(R.string.perm_notifications_title),
                body = stringResource(R.string.perm_notifications_body),
                action = stringResource(R.string.perm_notifications_action),
                onAction = state.requestNotifications,
            )
        } else if (!state.exactAlarmsAllowed) {
            PermissionCard(
                icon = { Icon(Icons.Outlined.AlarmOff, contentDescription = null) },
                title = stringResource(R.string.perm_exact_title),
                body = stringResource(R.string.perm_exact_body),
                action = stringResource(R.string.perm_exact_action),
                onAction = state.openExactAlarmSettings,
            )
        }
    }
}

@Composable
private fun PermissionCard(
    icon: @Composable () -> Unit,
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            icon()
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onAction, modifier = Modifier.padding(top = 4.dp)) { Text(action) }
        }
    }
}

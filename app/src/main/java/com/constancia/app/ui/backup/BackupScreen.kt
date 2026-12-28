package com.constancia.app.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.constancia.app.R
import com.constancia.app.domain.repository.BackupSummary
import com.constancia.app.ui.components.formatMedium
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    viewModel: BackupViewModel = hiltViewModel(),
) {
    val files = viewModel.files
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lastBackupOn by viewModel.lastBackupOn.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = context.resources
    val snackbar = remember { SnackbarHostState() }

    // Un lanzador por tipo: el contrato se fija al crearlo.
    val saveBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> viewModel.onSaveLocationChosen(uri) }
    val saveZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> viewModel.onSaveLocationChosen(uri) }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.onImportFileChosen(uri)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is BackupEvent.PickSaveLocation ->
                    if (event.mime == "application/zip") saveZipLauncher.launch(event.name) else saveBackupLauncher.launch(event.name)
                is BackupEvent.ShareToDrive -> files.shareToDrive(context, event.file)
                is BackupEvent.ShareByEmail -> files.shareByEmail(context, event.file, files.emailSubject())
                BackupEvent.Saved -> snackbar.showSnackbar(resources.getString(R.string.backup_saved))
                is BackupEvent.Imported -> snackbar.showSnackbar(
                    resources.getString(R.string.backup_imported, event.summary.habits, event.summary.logs),
                )
                BackupEvent.InvalidFile -> snackbar.showSnackbar(resources.getString(R.string.backup_invalid))
                BackupEvent.NewerVersion -> snackbar.showSnackbar(resources.getString(R.string.backup_newer))
                BackupEvent.Error -> snackbar.showSnackbar(resources.getString(R.string.backup_error))
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            if (state.working) LinearProgressIndicator(Modifier.fillMaxWidth())

            Section(
                title = stringResource(R.string.backup_export_title),
                body = stringResource(R.string.backup_export_body),
            ) {
                Text(
                    lastBackupOn?.let { stringResource(R.string.backup_last, it.formatMedium()) }
                        ?: stringResource(R.string.backup_never),
                    style = MaterialTheme.typography.labelLarge,
                )
                DestinationButtons(enabled = !state.working, onDestination = viewModel::requestBackupExport)
            }

            Section(
                title = stringResource(R.string.backup_import_title),
                body = stringResource(R.string.backup_import_body),
            ) {
                FilledTonalButton(
                    onClick = { openLauncher.launch(arrayOf("*/*")) },
                    enabled = !state.working,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.backup_import_action))
                }
            }

            Section(
                title = stringResource(R.string.backup_csv_title),
                body = stringResource(R.string.backup_csv_body),
            ) {
                DestinationButtons(enabled = !state.working, onDestination = viewModel::exportCsvTo)
            }

            Text(
                stringResource(R.string.backup_manual_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    when (val dialog = state.dialog) {
        is BackupDialog.ExportPassword -> ExportPasswordDialog(
            onDismiss = viewModel::dismissDialog,
            onConfirm = { password -> viewModel.exportBackupTo(dialog.destination, password) },
        )
        is BackupDialog.ImportPassword -> ImportPasswordDialog(
            wrongPassword = dialog.wrongPassword,
            onDismiss = viewModel::dismissDialog,
            onConfirm = viewModel::onImportPassword,
        )
        is BackupDialog.ConfirmReplace -> ConfirmReplaceDialog(
            incoming = dialog.incoming,
            current = dialog.current,
            onDismiss = viewModel::dismissDialog,
            onConfirm = viewModel::confirmReplace,
        )
        null -> Unit
    }
}

@Composable
private fun Section(title: String, body: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun DestinationButtons(enabled: Boolean, onDestination: (ExportDestination) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DestinationButton(Icons.Outlined.CloudUpload, R.string.backup_to_drive, enabled) { onDestination(ExportDestination.DRIVE) }
        DestinationButton(Icons.Outlined.Email, R.string.backup_to_email, enabled) { onDestination(ExportDestination.EMAIL) }
        DestinationButton(Icons.Outlined.FileDownload, R.string.backup_to_device, enabled) { onDestination(ExportDestination.DEVICE) }
    }
}

@Composable
private fun DestinationButton(icon: ImageVector, label: Int, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(label), modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ExportPasswordDialog(onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    var password by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf("") }
    val mismatch = password.isNotEmpty() && repeat.isNotEmpty() && password != repeat
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_password_body), style = MaterialTheme.typography.bodyMedium)
                PasswordField(password, { password = it }, stringResource(R.string.backup_password_label))
                if (password.isNotEmpty()) {
                    PasswordField(repeat, { repeat = it }, stringResource(R.string.backup_password_repeat), isError = mismatch)
                    if (mismatch) {
                        Text(
                            stringResource(R.string.backup_password_mismatch),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password.ifEmpty { null }) },
                enabled = password.isEmpty() || password == repeat,
            ) {
                Text(
                    stringResource(
                        if (password.isEmpty()) R.string.backup_export_without_password else R.string.backup_export_with_password,
                    ),
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun ImportPasswordDialog(wrongPassword: Boolean, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var password by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_encrypted_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_encrypted_body))
                PasswordField(password, { password = it }, stringResource(R.string.backup_password_label), isError = wrongPassword)
                if (wrongPassword) {
                    Text(
                        stringResource(R.string.backup_wrong_password),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password) }, enabled = password.isNotEmpty()) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun ConfirmReplaceDialog(
    incoming: BackupSummary,
    current: BackupSummary,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val exportedOn = incoming.exportedAt?.let {
        runCatching {
            java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                .format(Instant.parse(it).atZone(ZoneId.systemDefault()))
        }.getOrNull()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.backup_replace_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_replace_body))
                Text(
                    stringResource(R.string.backup_replace_current, current.habits, current.logs, current.tasks),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.backup_replace_incoming, incoming.habits, incoming.logs, incoming.tasks),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (exportedOn != null) {
                    Text(
                        stringResource(R.string.backup_replace_date, exportedOn),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    stringResource(R.string.backup_replace_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.backup_replace_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, isError: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

package com.constancia.app.ui.backup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.repository.BackupInspection
import com.constancia.app.domain.repository.BackupSummary
import com.constancia.app.domain.repository.ImportResult
import com.constancia.app.domain.usecase.backup.ExportBackupUseCase
import com.constancia.app.domain.usecase.backup.ExportCsvUseCase
import com.constancia.app.domain.usecase.backup.GetCurrentDataSummaryUseCase
import com.constancia.app.domain.usecase.backup.ImportBackupUseCase
import com.constancia.app.domain.usecase.backup.InspectBackupUseCase
import com.constancia.app.domain.usecase.settings.ObservePreferencesUseCase
import com.constancia.app.domain.usecase.settings.UpdatePreferencesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

enum class ExportKind { BACKUP, CSV }

/** Diálogos y pasos del flujo; solo uno activo a la vez. */
sealed interface BackupDialog {
    /** Pedir contraseña opcional antes de exportar una copia. */
    data class ExportPassword(val destination: ExportDestination) : BackupDialog

    /** La copia elegida está cifrada: pedir contraseña. */
    data class ImportPassword(val wrongPassword: Boolean = false) : BackupDialog

    /** Aviso obligatorio: se reemplazarán todos los datos actuales. */
    data class ConfirmReplace(val incoming: BackupSummary, val current: BackupSummary) : BackupDialog
}

sealed interface BackupEvent {
    /** La pantalla lanza el selector de ubicación (SAF) con este nombre. */
    data class PickSaveLocation(val name: String, val mime: String) : BackupEvent
    data class ShareToDrive(val file: ExportedFile) : BackupEvent
    data class ShareByEmail(val file: ExportedFile) : BackupEvent
    data object Saved : BackupEvent
    data class Imported(val summary: BackupSummary) : BackupEvent
    data object InvalidFile : BackupEvent
    data object NewerVersion : BackupEvent
    data object Error : BackupEvent
}

data class BackupUiState(
    val working: Boolean = false,
    val dialog: BackupDialog? = null,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val time: TimeProvider,
    val files: BackupFiles,
    private val exportBackup: ExportBackupUseCase,
    private val exportCsv: ExportCsvUseCase,
    private val inspectBackup: InspectBackupUseCase,
    private val importBackup: ImportBackupUseCase,
    private val currentSummary: GetCurrentDataSummaryUseCase,
    private val updatePreferences: UpdatePreferencesUseCase,
    observePreferences: ObservePreferencesUseCase,
) : ViewModel() {

    val lastBackupOn: StateFlow<LocalDate?> = observePreferences()
        .map { it.lastBackupOn }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    private val _events = Channel<BackupEvent>(Channel.BUFFERED)
    val events: Flow<BackupEvent> = _events.receiveAsFlow()

    /** Bytes pendientes de guardar con SAF (el usuario está eligiendo ubicación). */
    private var pendingSave: ByteArray? = null
    private var pendingSaveIsBackup = false
    private var pendingImport: ByteArray? = null
    private var pendingImportPassword: String? = null

    private fun stamp() = time.today().format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun dismissDialog() {
        _state.update { it.copy(dialog = null) }
        pendingImport = null
        pendingImportPassword = null
    }

    // ------------------------------------------------------------- Exportar

    fun requestBackupExport(destination: ExportDestination) {
        _state.update { it.copy(dialog = BackupDialog.ExportPassword(destination)) }
    }

    fun exportBackupTo(destination: ExportDestination, password: String?) {
        _state.update { it.copy(dialog = null) }
        val encrypted = !password.isNullOrEmpty()
        val name = "constancia-copia-${stamp()}.constancia"
        val mime = if (encrypted) "application/octet-stream" else "application/json"
        perform { deliver(destination, name, mime, isBackup = true) { exportBackup(password) } }
    }

    fun exportCsvTo(destination: ExportDestination) {
        perform { deliver(destination, "constancia-datos-${stamp()}.zip", "application/zip", isBackup = false) { exportCsv() } }
    }

    private suspend fun deliver(
        destination: ExportDestination,
        name: String,
        mime: String,
        isBackup: Boolean,
        produce: suspend () -> ByteArray,
    ) {
        val bytes = produce()
        when (destination) {
            ExportDestination.DEVICE -> {
                pendingSave = bytes
                pendingSaveIsBackup = isBackup
                _events.send(BackupEvent.PickSaveLocation(name, mime))
            }
            ExportDestination.DRIVE -> _events.send(BackupEvent.ShareToDrive(files.prepare(name, mime, bytes)))
            ExportDestination.EMAIL -> _events.send(BackupEvent.ShareByEmail(files.prepare(name, mime, bytes)))
        }
        // Al compartir no hay forma de saber si se completó: se da por hecha al abrir Drive o el correo.
        if (isBackup && destination != ExportDestination.DEVICE) updatePreferences.lastBackupOn(time.today())
    }

    fun onSaveLocationChosen(uri: Uri?) {
        val bytes = pendingSave
        pendingSave = null
        if (uri == null) return
        perform {
            // Android puede cerrar la app mientras se elige la carpeta: avisar, no dejar un archivo vacío
            // haciéndose pasar por una copia.
            checkNotNull(bytes) { "Exportación perdida" }
            files.writeTo(uri, bytes)
            if (pendingSaveIsBackup) updatePreferences.lastBackupOn(time.today())
            _events.send(BackupEvent.Saved)
        }
    }

    // ------------------------------------------------------------- Importar

    fun onImportFileChosen(uri: Uri?) {
        if (uri == null) return
        perform {
            val bytes = files.read(uri)
            pendingImport = bytes
            inspect(bytes, password = null)
        }
    }

    fun onImportPassword(password: String) {
        val bytes = pendingImport ?: return
        perform { inspect(bytes, password) }
    }

    private suspend fun inspect(bytes: ByteArray, password: String?) {
        when (val result = inspectBackup(bytes, password)) {
            BackupInspection.NeedsPassword -> _state.update {
                it.copy(dialog = BackupDialog.ImportPassword(wrongPassword = password != null))
            }
            is BackupInspection.Valid -> {
                pendingImportPassword = password
                _state.update {
                    it.copy(dialog = BackupDialog.ConfirmReplace(result.summary, currentSummary()))
                }
            }
            BackupInspection.Invalid -> {
                dismissDialog()
                _events.send(BackupEvent.InvalidFile)
            }
            BackupInspection.NewerVersion -> {
                dismissDialog()
                _events.send(BackupEvent.NewerVersion)
            }
        }
    }

    fun confirmReplace() {
        val bytes = pendingImport ?: return
        val password = pendingImportPassword
        dismissDialog()
        perform {
            when (val result = importBackup(bytes, password)) {
                is ImportResult.Success -> _events.send(BackupEvent.Imported(result.summary))
                ImportResult.WrongPassword -> {
                    pendingImport = bytes
                    _state.update { it.copy(dialog = BackupDialog.ImportPassword(true)) }
                }
                ImportResult.InvalidFile -> _events.send(BackupEvent.InvalidFile)
                ImportResult.NewerVersion -> _events.send(BackupEvent.NewerVersion)
            }
        }
    }

    private fun perform(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(working = true) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _events.send(BackupEvent.Error)
            } finally {
                _state.update { it.copy(working = false) }
            }
        }
    }
}

package com.constancia.app.domain.usecase.backup

import com.constancia.app.domain.repository.BackupInspection
import com.constancia.app.domain.repository.BackupRepository
import com.constancia.app.domain.repository.BackupSummary
import com.constancia.app.domain.repository.ImportResult
import com.constancia.app.domain.repository.ReminderScheduler
import javax.inject.Inject

class ExportBackupUseCase @Inject constructor(private val repo: BackupRepository) {
    suspend operator fun invoke(password: String?): ByteArray = repo.exportBackup(password?.takeIf { it.isNotEmpty() })
}

class ExportCsvUseCase @Inject constructor(private val repo: BackupRepository) {
    suspend operator fun invoke(): ByteArray = repo.exportCsvZip()
}

class InspectBackupUseCase @Inject constructor(private val repo: BackupRepository) {
    suspend operator fun invoke(bytes: ByteArray, password: String? = null): BackupInspection =
        repo.inspect(bytes, password)
}

class GetCurrentDataSummaryUseCase @Inject constructor(private val repo: BackupRepository) {
    suspend operator fun invoke(): BackupSummary = repo.currentSummary()
}

/** Importa (reemplazando todo) y reprograma las alarmas de los recordatorios restaurados. */
class ImportBackupUseCase @Inject constructor(
    private val repo: BackupRepository,
    private val scheduler: ReminderScheduler,
) {
    suspend operator fun invoke(bytes: ByteArray, password: String?): ImportResult {
        val result = repo.importBackup(bytes, password?.takeIf { it.isNotEmpty() })
        if (result is ImportResult.Success) scheduler.rescheduleAll()
        return result
    }
}

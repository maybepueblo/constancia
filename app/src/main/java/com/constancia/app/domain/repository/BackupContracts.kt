package com.constancia.app.domain.repository

/** Resumen del contenido de una copia (o de los datos actuales), para avisar antes de reemplazar. */
data class BackupSummary(
    val habits: Int,
    val logs: Int,
    val tasks: Int,
    /** Fecha de exportación ISO-8601, si se conoce. */
    val exportedAt: String?,
)

sealed interface BackupInspection {
    data object NeedsPassword : BackupInspection
    data class Valid(val summary: BackupSummary) : BackupInspection
    data object Invalid : BackupInspection
    data object NewerVersion : BackupInspection
}

sealed interface ImportResult {
    data class Success(val summary: BackupSummary) : ImportResult
    data object WrongPassword : ImportResult
    data object InvalidFile : ImportResult
    data object NewerVersion : ImportResult
}

interface BackupRepository {
    /** Copia completa (JSON). Con contraseña: cifrada con AES-256-GCM. */
    suspend fun exportBackup(password: String?): ByteArray

    suspend fun inspect(bytes: ByteArray, password: String?): BackupInspection

    /** Reemplaza TODOS los datos actuales por los de la copia, en una única transacción. */
    suspend fun importBackup(bytes: ByteArray, password: String?): ImportResult

    suspend fun currentSummary(): BackupSummary

    /** ZIP con todos los datos y estadísticas en varios CSV (separador ';', UTF-8 con BOM para Excel). */
    suspend fun exportCsvZip(): ByteArray
}

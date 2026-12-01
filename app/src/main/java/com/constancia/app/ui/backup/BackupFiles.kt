package com.constancia.app.ui.backup

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.constancia.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Destinos de exportación pedidos: Drive, correo o el propio dispositivo. */
enum class ExportDestination { DRIVE, EMAIL, DEVICE }

/** Archivo listo para entregar: en caché (compartible) y con nombre/MIME. */
data class ExportedFile(val name: String, val mime: String, val uri: Uri, val bytes: ByteArray)

/**
 * E/S de archivos para copias: caché compartible con FileProvider, escritura en una ubicación
 * elegida por el usuario (Storage Access Framework) y lectura del archivo a importar.
 */
@Singleton
class BackupFiles @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val exportDir: File get() = File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun prepare(name: String, mime: String, bytes: ByteArray): ExportedFile = withContext(Dispatchers.IO) {
        exportDir.listFiles()?.forEach { it.delete() } // no acumular copias antiguas en caché
        val file = File(exportDir, name).apply { writeBytes(bytes) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        ExportedFile(name, mime, uri, bytes)
    }

    suspend fun writeTo(target: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(target, "wt")?.use { it.write(bytes) }
            ?: error("No se pudo abrir el destino")
    }

    suspend fun read(source: Uri): ByteArray = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(source)?.use { it.readBytes() } ?: error("No se pudo leer el archivo")
    }

    /** Abre Google Drive (o el selector de apps si no está instalado) con el archivo adjunto. */
    fun shareToDrive(activityContext: Context, file: ExportedFile) {
        val intent = baseSend(file).setPackage(DRIVE_PACKAGE)
        try {
            activityContext.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            activityContext.startActivity(Intent.createChooser(baseSend(file), file.name))
        }
    }

    /** Abre una app de correo con el archivo adjunto (solo apps de email gracias al selector mailto:). */
    fun shareByEmail(activityContext: Context, file: ExportedFile, subject: String) {
        val intent = baseSend(file)
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .apply { selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")) }
        try {
            activityContext.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            activityContext.startActivity(
                Intent.createChooser(baseSend(file).putExtra(Intent.EXTRA_SUBJECT, subject), file.name),
            )
        }
    }

    private fun baseSend(file: ExportedFile): Intent = Intent(Intent.ACTION_SEND)
        .setType(file.mime)
        .putExtra(Intent.EXTRA_STREAM, file.uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = ClipData.newRawUri(file.name, file.uri) }

    fun emailSubject(): String = context.getString(R.string.backup_email_subject)

    private companion object {
        const val DRIVE_PACKAGE = "com.google.android.apps.docs"
    }
}

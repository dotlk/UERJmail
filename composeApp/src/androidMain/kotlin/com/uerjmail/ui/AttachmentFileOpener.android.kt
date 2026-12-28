
package com.uerjmail.ui

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.domain.model.EmailPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
actual fun rememberAttachmentOpener(): AttachmentOpener {
    val context = LocalContext.current

    return remember(context) {
        { attachment, mailService, localSourceUri ->
            val localUri = localSourceUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
            val localOpenResult = if (
                localUri != null && runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(localUri)?.use { true } == true
                    }
                }.getOrDefault(false)
            ) {
                launchAttachmentViewer(context, localUri, attachment)
            } else {
                null
            }

            if (localOpenResult?.isSuccess == true) {
                localOpenResult
            } else {
            val downloadResult = mailService.downloadAttachment(attachment)

            downloadResult.fold(
                onSuccess = { bytes ->
                    try {
                        val filename = sanitizeFilename(
                            attachment.filename ?: "anexo"
                        )

                        val mimeType = resolveMimeType(
                            attachment.contentType,
                            filename
                        )

                        val uri = saveAttachment(
                            context = context,
                            filename = filename,
                            mimeType = mimeType,
                            bytes = bytes
                        )

                        val openIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }

                        try {
                            context.startActivity(
                                Intent.createChooser(
                                    openIntent,
                                    "Abrir anexo"
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )

                            Result.success(Unit)
                        } catch (exception: ActivityNotFoundException) {
                            Result.failure(
                                Exception(
                                    "Arquivo salvo, mas não há aplicativo compatível para abri-lo."
                                )
                            )
                        }
                    } catch (exception: Exception) {
                        Result.failure(
                            exception.message?.let(::Exception)
                                ?: Exception("Não foi possível salvar o anexo.")
                        )
                    }
                },
                onFailure = { exception ->
                    Result.failure(exception)
                }
            )
            }
        }
    }
}

private fun launchAttachmentViewer(
    context: Context,
    uri: Uri,
    attachment: EmailPart
): Result<Unit> {
    val filename = sanitizeFilename(attachment.filename ?: "anexo")
    val mimeType = resolveMimeType(attachment.contentType, filename)
    val openIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    return try {
        context.startActivity(
            Intent.createChooser(openIntent, "Abrir anexo")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        Result.success(Unit)
    } catch (exception: ActivityNotFoundException) {
        Result.failure(Exception("NÃ£o hÃ¡ aplicativo compatÃ­vel para abrir este anexo."))
    } catch (exception: Exception) {
        Result.failure(exception.message?.let(::Exception) ?: Exception("NÃ£o foi possÃ­vel abrir o anexo."))
    }
}

private suspend fun saveAttachment(
    context: Context,
    filename: String,
    mimeType: String,
    bytes: ByteArray
): Uri {
    return withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToDownloads(
                context,
                filename,
                mimeType,
                bytes
            )
        } else {
            saveToAppDownloads(
                context,
                filename,
                mimeType,
                bytes
            )
        }
    }
}

private fun saveToDownloads(
    context: Context,
    filename: String,
    mimeType: String,
    bytes: ByteArray
): Uri {
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        put(
            MediaStore.MediaColumns.RELATIVE_PATH,
            Environment.DIRECTORY_DOWNLOADS
        )
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }

    val resolver = context.contentResolver

    val uri = resolver.insert(
        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
        values
    ) ?: throw Exception("Não foi possível criar o arquivo em Downloads.")

    try {
        resolver.openOutputStream(uri)?.use { output ->
            output.write(bytes)
        } ?: throw Exception("Não foi possível gravar o arquivo.")

        val completedValues = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }

        resolver.update(uri, completedValues, null, null)

        return uri
    } catch (exception: Exception) {
        resolver.delete(uri, null, null)
        throw exception
    }
}

private fun saveToAppDownloads(
    context: Context,
    filename: String,
    mimeType: String,
    bytes: ByteArray
): Uri {
    val directory = context.getExternalFilesDir(
        Environment.DIRECTORY_DOWNLOADS
    ) ?: throw Exception("Diretório de downloads indisponível.")

    if (!directory.exists()) {
        directory.mkdirs()
    }

    val file = File(directory, filename)
    file.writeBytes(bytes)

    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
}

private fun resolveMimeType(
    contentType: String?,
    filename: String
): String {
    val declaredType = contentType
        ?.substringBefore(";")
        ?.trim()
        ?.takeIf {
            it.contains("/") && it != "application/octet-stream"
        }

    if (declaredType != null) return declaredType

    val extension = filename
        .substringAfterLast('.', "")
        .lowercase()

    return MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(extension)
        ?: "application/octet-stream"
}

private fun sanitizeFilename(filename: String): String {
    return filename
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .trim()
        .ifBlank { "anexo" }
}

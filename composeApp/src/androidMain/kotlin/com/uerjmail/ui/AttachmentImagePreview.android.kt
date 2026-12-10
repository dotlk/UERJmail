
package com.uerjmail.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.domain.model.EmailPart

@Composable
actual fun AttachmentImagePreview(
    attachment: EmailPart,
    mailService: SOGoMailService,
    modifier: Modifier
) {
    var imageBytes by remember(attachment.downloadUrl) {
        mutableStateOf<ByteArray?>(null)
    }

    var isLoading by remember(attachment.downloadUrl) {
        mutableStateOf(true)
    }

    var error by remember(attachment.downloadUrl) {
        mutableStateOf<String?>(null)
    }

    LaunchedEffect(attachment.downloadUrl) {
        isLoading = true
        error = null
        imageBytes = null

        val declaredSize = attachment.size?.toLongOrNull()

        if (declaredSize != null && declaredSize > MAX_PREVIEW_SIZE_BYTES) {
            error = "Imagem muito grande."
        } else {
            val result = mailService.downloadAttachment(attachment)

            result.onSuccess { imageBytes = it }
            result.onFailure {
                error = it.message ?: "Prévia indisponível."
            }
        }

        isLoading = false
    }

    val bitmap = remember(imageBytes) {
        imageBytes?.let {
            BitmapFactory.decodeByteArray(it, 0, it.size)
        }
    }

    Box(
        modifier = modifier.size(88.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoading -> CircularProgressIndicator()

            bitmap != null -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = attachment.filename,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            else -> Text(
                text = error ?: "Prévia indisponível",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

private const val MAX_PREVIEW_SIZE_BYTES = 5L * 1024L * 1024L

package com.uerjmail.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.domain.model.EmailPart

@Composable
expect fun AttachmentImagePreview(
    attachment: EmailPart,
    mailService: SOGoMailService,
    modifier: Modifier = Modifier
)
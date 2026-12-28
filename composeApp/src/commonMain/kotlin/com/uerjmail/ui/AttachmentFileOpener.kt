
package com.uerjmail.ui

import androidx.compose.runtime.Composable
import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.domain.model.EmailPart

typealias AttachmentOpener = suspend (
    EmailPart,
    SOGoMailService,
    String?
) -> Result<Unit>

@Composable
expect fun rememberAttachmentOpener(): AttachmentOpener

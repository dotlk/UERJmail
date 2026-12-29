package com.uerjmail.data.remote

import kotlinx.serialization.Serializable

data class SOGoComposeDraft(
    val email: String,
    val id: String,
    val path: String,
    val from: String,
    val to: List<String>,
    val cc: List<String>,
    val bcc: List<String>,
    val subject: String,
    val text: String,
    val isHtml: Boolean,
    val attachments: List<SOGoDraftAttachment> = emptyList()
)

data class SOGoDraftAttachment(
    val filename: String,
    val mimeType: String,
    val sizeBytes: Long,
    val downloadUrl: String? = null
)

data class SOGoOutgoingMessage(
    val from: String,
    val to: List<String>,
    val cc: List<String> = emptyList(),
    val bcc: List<String> = emptyList(),
    val subject: String = "",
    val text: String = "",
    val isHtml: Boolean = false
)

@Serializable
internal data class ComposeMessageRequest(
    val from: String,
    val to: List<String>,
    val cc: List<String>,
    val bcc: List<String>,
    val subject: String,
    val text: String,
    val isHTML: Boolean
)

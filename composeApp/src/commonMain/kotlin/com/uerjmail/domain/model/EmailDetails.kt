
package com.uerjmail.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class EmailDetails(
    val from: List<EmailAddress> = emptyList(),
    val to: List<EmailAddress> = emptyList(),
    val replyTo: List<EmailAddress> = emptyList(),
    val subject: String = "",
    val date: String = "",
    val isRead: Boolean = false,
    val isDraft: Boolean = false,
    val shouldAskReceipt: Boolean = false,
    val messageUrl: String? = null,
    val parts: EmailPart? = null
)

@Serializable
data class EmailPart(
    val contentType: String? = null,
    val type: String? = null,
    val content: String? = null,
    val filename: String? = null,
    val size: String? = null,
    val extension: String? = null,
    val downloadUrl: String? = null,
    val viewUrl: String? = null,
    val preferredPart: String? = null,
    val children: List<EmailPart> = emptyList()
) {
    fun findAttachments(): List<EmailPart> {
        val fileNameOnly = filename
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            .orEmpty()

        val isSyntheticBodyPart =
            fileNameOnly.startsWith("untitled", ignoreCase = true) &&
                contentType?.startsWith("text/", ignoreCase = true) == true

        val currentIsAttachment =
            !isSyntheticBodyPart &&
                fileNameOnly.isNotBlank() &&
                !downloadUrl.isNullOrBlank()

        return buildList {
            if (currentIsAttachment) {
                add(this@EmailPart)
            }

            children.forEach { child ->
                addAll(child.findAttachments())
            }
        }
    }
}

package com.uerjmail.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class EmailMessage(
    val uid: Long,
    val recipients: List<EmailAddress>,
    val hasAttachment: Boolean,
    val isFlagged: Boolean,
    val subject: String,
    val senders: List<EmailAddress>,
    val isRead: Boolean,
    val priority: EmailPriority?,
    val relativeDate: String,
    val size: String,
    val flags: List<String>,
    val isAnswered: Boolean,
    val isForwarded: Boolean,
    val receivedAt: String? = null
)

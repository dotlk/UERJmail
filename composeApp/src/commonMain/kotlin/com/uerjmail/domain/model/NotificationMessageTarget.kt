package com.uerjmail.domain.model

data class NotificationMessageTarget(
    val accountEmail: String,
    val uid: Long,
    val subject: String,
    val senderName: String,
    val senderEmail: String
)

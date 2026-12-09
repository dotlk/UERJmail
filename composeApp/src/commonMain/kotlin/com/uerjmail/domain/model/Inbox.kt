package com.uerjmail.domain.model

data class Inbox(
    val maxQuota: Long,
    val usedSpace: Long,
    val messages: List<EmailMessage>,
    val threaded: Boolean,
    val syncToken: String,
    val unseenCount: Int,
    val uids: List<Long>
)
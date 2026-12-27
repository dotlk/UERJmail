package com.uerjmail.domain.model

data class FavoriteMessage(
    val message: EmailMessage,
    val sourceFolder: MailFolder
)

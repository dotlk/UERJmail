package com.uerjmail.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class EmailAddress(
    val name: String? = null,
    val email: String
)

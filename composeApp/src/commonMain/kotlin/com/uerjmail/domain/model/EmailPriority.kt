package com.uerjmail.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class EmailPriority(
    val name: String,
    val level: Int
)

package com.uerjmail.data.remote.model

import kotlinx.serialization.Serializable

@Serializable
data class SOGoLoginResponse(
    val cn: String? = null,
    val expire: Int? = null,
    val grace: Int? = null
)

package com.uerjmail.data.remote

internal expect fun Throwable.isConnectionFailure(): Boolean

internal fun Throwable.mailLoadMessage(fallback: String): String =
    if (isConnectionFailure()) "Sem conexão. Verifique sua internet e tente novamente."
    else message ?: fallback

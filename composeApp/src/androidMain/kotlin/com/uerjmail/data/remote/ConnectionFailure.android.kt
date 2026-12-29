package com.uerjmail.data.remote

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException

internal actual fun Throwable.isConnectionFailure(): Boolean =
    generateSequence(this) { it.cause }.any {
        it is UnknownHostException || it is ConnectException || it is NoRouteToHostException
    }

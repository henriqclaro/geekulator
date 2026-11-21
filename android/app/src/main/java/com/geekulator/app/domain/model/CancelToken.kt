package com.geekulator.app.domain.model

interface CancelToken {
    fun cancel()

    fun isCancelled(): Boolean
}

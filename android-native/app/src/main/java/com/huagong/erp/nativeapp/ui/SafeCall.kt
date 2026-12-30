package com.huagong.erp.nativeapp.ui

import kotlinx.coroutines.CancellationException

/** runCatching that never swallows coroutine CancellationException on page navigation. */
suspend inline fun <T> runCatchingUi(crossinline block: suspend () -> T): Result<T> {
    return try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
}

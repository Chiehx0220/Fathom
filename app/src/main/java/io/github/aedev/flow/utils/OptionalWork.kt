package io.github.aedev.flow.utils

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** Dispensable work: null on [timeoutMs] or failure, logged as [what]; cancellation propagates. */
internal suspend fun <T> optional(
    what: String,
    timeoutMs: Long = Long.MAX_VALUE,
    block: suspend () -> T,
): T? =
    try {
        withTimeoutOrNull(timeoutMs) { block() }
    } catch (e: TimeoutCancellationException) {
        // Inner timeout; enclosing one: cancellation.
        currentCoroutineContext().ensureActive()
        logFailure(what, e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logFailure(what, e)
    }

private fun logFailure(
    what: String,
    cause: Exception,
): Nothing? {
    Log.w("OptionalWork", "$what failed: ${cause.message}")
    return null
}

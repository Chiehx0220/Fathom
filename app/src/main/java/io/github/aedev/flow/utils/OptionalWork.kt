package io.github.aedev.flow.utils

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** Work its caller can do without: null after [timeoutMs] or on failure, logged as [what]; cancellation propagates. */
internal suspend fun <T> optional(
    what: String,
    timeoutMs: Long = Long.MAX_VALUE,
    block: suspend () -> T,
): T? =
    try {
        withTimeoutOrNull(timeoutMs) { block() }
    } catch (e: TimeoutCancellationException) {
        // Timeout inside [block], unless an enclosing one.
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

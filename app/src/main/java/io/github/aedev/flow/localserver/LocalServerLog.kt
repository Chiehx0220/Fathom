package io.github.aedev.flow.localserver

import kotlinx.coroutines.CancellationException

internal fun serverLog(message: String) {
    android.util.Log.d("LocalServer", message)
}

/** Inline, suspending inside suspend callers; failure log "[what] failed" and [fallback]; cancellation propagates. */
internal inline fun <T> loggedOrElse(
    what: String,
    fallback: (Exception) -> T,
    block: () -> T,
): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        serverLog("$what failed: ${e.message}")
        fallback(e)
    }

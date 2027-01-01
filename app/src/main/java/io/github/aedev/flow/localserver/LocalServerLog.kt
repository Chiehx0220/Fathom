package io.github.aedev.flow.localserver

import io.github.aedev.flow.content.Page
import kotlinx.coroutines.CancellationException

internal fun serverLog(message: String) {
    android.util.Log.d("LocalServer", message)
}

/** First-page failure: throw; continuation failure: [end]. */
internal inline fun <T> pageOrEnd(
    what: String,
    nextPage: Page?,
    end: (Page) -> T,
    block: () -> T,
): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        serverLog("$what failed: ${e.message}")
        end(nextPage ?: throw IllegalStateException("$what unavailable", e))
    }

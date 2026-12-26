package io.github.aedev.flow.localserver.http

import java.net.InetSocketAddress
import java.net.ServerSocket

/** Sequential port attempts from [FIRST_PORT]. */
internal const val PORT_SPAN = 10

internal const val FIRST_PORT = 8080

/** [startOnFreePort] result: port and server. */
internal data class Bound<T>(
    val port: Int,
    val value: T,
)

/** Pre-start probe: Ktor binds on worker thread (bind failure uncatchable). */
internal fun canBind(port: Int): Boolean =
    runCatching {
        ServerSocket().use {
            it.reuseAddress = true
            it.bind(InetSocketAddress(port))
        }
    }.isSuccess

/** First port accepted by [free] and [start]; null if none. */
internal fun <T> startOnFreePort(
    first: Int = FIRST_PORT,
    span: Int = PORT_SPAN,
    free: (Int) -> Boolean = ::canBind,
    start: (Int) -> T,
): Bound<T>? {
    for (port in first until first + span) {
        if (!free(port)) continue
        val value = runCatching { start(port) }.getOrNull() ?: continue
        return Bound(port, value)
    }
    return null
}

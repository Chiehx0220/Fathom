package io.github.aedev.flow.localserver.http

import io.github.aedev.flow.localserver.Pairing
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.HistoryDbHelper
import io.github.aedev.flow.localserver.source.ContentSource
import java.net.InetAddress

// Per-request dependencies for handler extensions.
internal class RequestContext(
    internal val peer: InetAddress,
    internal val dbHelper: HistoryDbHelper,
    internal val pairing: Pairing,
    internal val source: ContentSource,
    internal val requestPath: String,
    internal val headers: Map<String, String>,
) {
    internal val remoteAddress: String? get() = peer.hostAddress
    internal val remoteIsLoopback: Boolean get() = peer.isLoopbackAddress

    internal fun getServiceId(params: Query): Int =
        params["serviceId"]?.trim()?.toIntOrNull()?.takeIf(LocalServerMedia::isSupportedService) ?: LocalServerMedia.SERVICE_YOUTUBE
}

package io.github.aedev.flow.localserver.http

import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.localserver.Pairing
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.PhoneData
import io.github.aedev.flow.localserver.source.ContentSource
import java.net.InetAddress

// Per-request dependencies for handler extensions.
internal class RequestContext(
    internal val peer: InetAddress,
    internal val phone: PhoneData,
    internal val pairing: Pairing,
    internal val source: ContentSource,
    internal val requestPath: String,
    internal val headers: Map<String, String>,
) {
    internal val remoteAddress: String? get() = peer.hostAddress
    internal val remoteIsLoopback: Boolean get() = peer.isLoopbackAddress

    internal fun getServiceId(params: Query): Int =
        params["serviceId"]?.trim()?.toIntOrNull()?.takeIf(LocalServerMedia::isSupportedService) ?: ServiceIds.YOUTUBE

    /** Home source of `serviceId`; [MIX_SOURCE_ID]: both. */
    internal fun homeSource(params: Query): HomeContentSourceFilter =
        if (params.int("serviceId") == MIX_SOURCE_ID) {
            HomeContentSourceFilter.MIX
        } else {
            HomeContentSourceFilter.entries.first { it.serviceId == getServiceId(params) }
        }
}

/** `serviceId` of the mixed home (store.js `MIX`). */
private const val MIX_SOURCE_ID = -1

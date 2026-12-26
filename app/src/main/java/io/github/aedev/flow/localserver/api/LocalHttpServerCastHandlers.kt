package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.source.streamInfo
import io.github.aedev.flow.player.dlna.DlnaCastManager
import io.github.aedev.flow.player.dlna.DlnaDevice

private const val CAST_START_TIMEOUT_MS = 15_000L
private const val CAST_POLL_MS = 250L
private const val SEEK_SETTLE_MS = 1_500L
private const val MIN_SEEK_SECONDS = 5L

/** [DlnaDevice.usn]: cast target id. */
internal fun castState(
    devices: List<DlnaDevice>,
    discovering: Boolean,
    casting: DlnaDevice?,
) = CastState(discovering, casting?.usn.orJsonNull(), devices.map { CastDeviceDto(it.friendlyName, it.usn) })

/** `scan=1`: idle discovery start; reported running before coroutine start. */
internal fun RequestContext.handleCastDevices(params: Query): CastState {
    val scan = params.flag("scan")
    if (scan && !DlnaCastManager.isDiscovering.value) DlnaCastManager.startDiscovery(phone.appContext)
    val discovering = scan || DlnaCastManager.isDiscovering.value
    return castState(DlnaCastManager.devices.value, discovering, DlnaCastManager.currentDevice.value)
}

internal suspend fun RequestContext.handleCastStart(params: Query): Status {
    val url = params["id"].orEmpty().trim()
    val device = DlnaCastManager.devices.value.firstOrNull { it.usn == params["usn"] }
    if (device == null || url.isEmpty()) fail(404, Status("no_device"))
    val info = source.streamInfo(getServiceId(params), url)
    DlnaCastManager.castStreamInfo(
        device = device,
        title = params["title"].orEmpty().ifEmpty { info.name },
        currentPlayerUrl = null,
        videoOnlyStreams = info.videoOnlyStreams.orEmpty(),
        audioStreams = info.audioStreams.orEmpty(),
        muxedStreams = info.videoStreams.orEmpty(),
        durationSeconds = info.duration,
    )
    if (!awaitCasting(device)) fail(502, Status("failed"))
    val position = params.double("t")?.toLong() ?: 0L
    if (position >= MIN_SEEK_SECONDS) {
        Thread.sleep(SEEK_SETTLE_MS)
        DlnaCastManager.seekTo(device, position)
    }
    return SUCCESS
}

internal fun RequestContext.handleCastStop(): Status {
    DlnaCastManager.disconnect()
    return SUCCESS
}

private fun awaitCasting(device: DlnaDevice): Boolean {
    var waited = 0L
    while (waited < CAST_START_TIMEOUT_MS) {
        if (DlnaCastManager.currentDevice.value?.usn == device.usn) return true
        Thread.sleep(CAST_POLL_MS)
        waited += CAST_POLL_MS
    }
    return false
}

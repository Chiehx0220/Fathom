package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.localserver.media.LocalServerMedia

/** Page playback moment; [LEFT]: page teardown. */
internal enum class WatchEvent { START, PROGRESS, END, LEFT }

/**
 * One page progress report, passed whole to relay and grading.
 *
 * [serviceId] null: history only. [viewerChose]: false when autoplayed.
 */
internal data class WatchReport(
    val videoUrl: String,
    val positionMs: Long,
    val durationMs: Long,
    val view: String = "",
    val event: WatchEvent = WatchEvent.PROGRESS,
    val serviceId: Int? = null,
    val viewerChose: Boolean = true,
) {
    val videoId: String get() = LocalServerMedia.getVideoId(videoUrl)
    val closing: Boolean get() = event == WatchEvent.END || event == WatchEvent.LEFT
}

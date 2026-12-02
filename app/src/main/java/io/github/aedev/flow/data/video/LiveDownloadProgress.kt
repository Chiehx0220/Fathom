package io.github.aedev.flow.data.video

import io.github.aedev.flow.data.local.entity.DownloadItemStatus
import java.util.concurrent.ConcurrentHashMap

/** Latest tick per video (Room: pause/finish only); cleared on terminal state. */
internal class LiveDownloadProgress {
    private val byVideo = ConcurrentHashMap<String, DownloadProgressUpdate>()

    fun record(update: DownloadProgressUpdate) {
        when (update.status) {
            DownloadItemStatus.COMPLETED, DownloadItemStatus.FAILED, DownloadItemStatus.CANCELLED -> byVideo.remove(update.videoId)
            else -> byVideo[update.videoId] = update
        }
    }

    operator fun get(videoId: String): DownloadProgressUpdate? = byVideo[videoId]
}

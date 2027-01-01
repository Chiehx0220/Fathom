package io.github.aedev.flow.data.video

import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.player.stream.StreamProcessor
import io.github.aedev.flow.player.stream.captions
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** [VideoDownloadOptionsLoader] Bilibili branch: native-playback formats. */
@Singleton
class BilibiliDownloadOptions
    @Inject
    constructor(
        private val api: BilibiliApi,
    ) {
        /** Bilibili id shape (video or live room). */
        fun owns(videoId: String): Boolean = BilibiliRef.isVideoId(videoId)

        /** Null: live room, lookup failure or no video track. */
        suspend fun load(video: Video): VideoDownloadOptions? {
            if (BilibiliRef.Live.ofId(video.id) != null) return null
            val ref = BilibiliRef.Video.parse(video.id)
            val playback =
                withTimeoutOrNull(LOOKUP_TIMEOUT_MS) { runCatching { api.playback(ref.bvid, ref.part) }.getOrNull() } ?: return null
            val (videoFormats, audioFormats) = playback.toDownloadFormats()
            if (videoFormats.isEmpty()) return null
            return VideoDownloadOptions(
                video = video.filledFrom(playback),
                videoFormats = videoFormats,
                audioFormats = audioFormats,
                streamSizes = emptyMap(),
                subtitles = StreamProcessor.toSubtitleOptions(playback.captions()),
            )
        }

        private companion object {
            const val LOOKUP_TIMEOUT_MS = 8_000L
        }
    }

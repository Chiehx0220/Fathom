package io.github.aedev.flow.localserver.source

import android.content.Context
import io.github.aedev.flow.content.DateWrapper
import io.github.aedev.flow.content.Description
import io.github.aedev.flow.content.Frameset
import io.github.aedev.flow.content.Image
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.content.StreamSegment
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.innertube.models.response.PlayerResponse
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.phone.thumbnailUrl
import io.github.aedev.flow.player.stream.CaptionFormat
import io.github.aedev.flow.player.stream.CaptionTrackResolver
import io.github.aedev.flow.player.stream.InnerTubeStreamBridge
import io.github.aedev.flow.player.stream.InnerTubeVideoStreamExtractor
import io.github.aedev.flow.player.stream.ResolvedCaption
import io.github.aedev.flow.player.stream.StoryboardSpec
import io.github.aedev.flow.player.stream.StreamProcessor
import io.github.aedev.flow.player.stream.model.StreamType
import io.github.aedev.flow.player.subtitle.AudioCaptions
import io.github.aedev.flow.utils.optional
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import java.time.Instant

/** YouTube [StreamInfo]: repository details, PoToken-attested InnerTube streams/captions/storyboard; related by caller. */
internal object LocalServerYouTubeInfo {
    suspend fun streamInfo(
        context: Context,
        videoId: String,
    ): StreamInfo =
        coroutineScope {
            require(videoId.isNotBlank()) { "Not a YouTube video" }
            val repo = localServerEntryPoint(context).youTubeRepository()
            val details = async { repo.getVideo(videoId) }
            // One watch response: description, chapters.
            val description = async { optional("Description of $videoId") { repo.getVideoDescription(videoId) }?.description?.text }
            val chapters = async { optional("Chapters of $videoId") { repo.videoChapters(videoId) }.orEmpty() }
            val info = infoOf(context, videoId, LocalServerYouTubeStreams.extractionFor(videoId), details.await())
            description.await()?.takeIf { it.isNotBlank() }?.let { info.description = Description(it, Description.PLAIN_TEXT) }
            info.streamSegments =
                chapters.await().map { chapter ->
                    StreamSegment(chapter.title, chapter.startTimeSeconds).also { it.previewUrl = chapter.thumbnailUrl }
                }
            info
        }

    private suspend fun infoOf(
        context: Context,
        videoId: String,
        extraction: InnerTubeVideoStreamExtractor.VideoExtractionResult?,
        video: Video?,
    ): StreamInfo {
        val player = extraction?.playerResponse
        if (video == null && player == null) throw IllegalStateException("YouTube video $videoId unavailable")

        val details = player?.videoDetails
        val url = "https://www.youtube.com/watch?v=$videoId"
        val live = extraction?.isLive == true || video?.isLive == true
        val info =
            StreamInfo(
                ServiceIds.YOUTUBE,
                url,
                url,
                if (live) StreamType.LIVE_STREAM else StreamType.VIDEO_STREAM,
                videoId,
                video?.title ?: details?.title.orEmpty(),
            )
        video?.let { applyVideo(info, it) }
        info.duration = details?.lengthSeconds?.toLongOrNull() ?: video?.duration?.toLong() ?: -1L
        if (extraction != null) {
            info.videoOnlyStreams = InnerTubeStreamBridge.convertVideoFormats(extraction.videoFormats)
            info.audioStreams = InnerTubeStreamBridge.convertAudioFormats(extraction.audioFormats)
            info.hlsUrl = extraction.liveHlsUrl.orEmpty()
            info.dashMpdUrl = extraction.liveDashUrl.orEmpty()
        }
        player?.let {
            info.subtitles = captionsOf(context, it)
            info.previewFrames = framesOf(it, info.duration)
        }
        return info
    }

    private fun applyVideo(
        info: StreamInfo,
        video: Video,
    ) {
        info.thumbnails = listOf(Image(video.thumbnailUrl))
        info.description = Description(video.description, Description.PLAIN_TEXT)
        info.viewCount = video.viewCount
        info.likeCount = video.likeCount
        info.uploaderName = video.channelName
        info.uploaderUrl = channelUrlOf(video.channelId)
        info.uploaderAvatars =
            (video.channelThumbnailUrls.ifEmpty { listOf(video.channelThumbnailUrl) }).filter { it.isNotBlank() }.map { Image(it) }
        info.isUploaderVerified = video.isVerifiedChannel
        info.textualUploadDate = video.uploadDate.takeIf { it.isNotBlank() }
        if (video.timestampIsExact) info.uploadDate = DateWrapper(Instant.ofEpochMilli(video.timestamp))
        info.category = video.category.orEmpty()
        info.tags = video.tags
        info.isShortFormContent = video.isShort
    }

    private fun channelUrlOf(channelId: String): String =
        when {
            channelId.isBlank() -> ""
            channelId.startsWith("@") -> "https://www.youtube.com/$channelId"
            else -> "https://www.youtube.com/channel/$channelId"
        }

    /** Native tracklist as WebVTT, default audio track's captions, phone-language translation. */
    private suspend fun captionsOf(
        context: Context,
        player: PlayerResponse,
    ): List<ResolvedCaption> {
        val translateTo = localServerEntryPoint(context).playerPreferences().preferredSubtitleLanguage.first()
        val captions = CaptionTrackResolver.resolve(player, CaptionFormat.VTT, translateTo)
        return AudioCaptions.visible(StreamProcessor.processCaptions(captions), audioTrackId = null)
    }

    private fun framesOf(
        player: PlayerResponse,
        durationSeconds: Long,
    ): List<Frameset> =
        StoryboardSpec
            .parse(player.storyboards?.playerStoryboardSpecRenderer?.spec, durationSeconds * 1000L)
            .mapNotNull { level ->
                val perSheet = level.columns * level.rows
                val sheets = (level.frameCount + perSheet - 1) / perSheet
                val urls = (0 until sheets).mapNotNull { level.tileAt(it.toLong() * perSheet * level.intervalMs)?.sheetUrl }
                if (urls.size != sheets) return@mapNotNull null
                Frameset(
                    urls,
                    level.thumbnailWidth,
                    level.thumbnailHeight,
                    level.frameCount,
                    level.intervalMs.toInt(),
                    level.columns,
                    level.rows,
                )
            }
}

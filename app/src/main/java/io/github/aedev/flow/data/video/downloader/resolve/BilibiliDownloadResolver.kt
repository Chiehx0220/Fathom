package io.github.aedev.flow.data.video.downloader.resolve

import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.video.downloader.request.DownloadRequest
import io.github.aedev.flow.data.video.toDownloadFormats
import io.github.aedev.flow.innertube.models.ResponseContext
import io.github.aedev.flow.innertube.models.YouTubeClient
import io.github.aedev.flow.innertube.models.response.PlayerResponse
import io.github.aedev.flow.innertube.models.response.PlayerResponse.StreamingData.Format
import io.github.aedev.flow.player.stream.InnerTubeVideoStreamExtractor
import io.github.aedev.flow.player.stream.captions
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/** Bilibili download resolution; [DownloadStreamResolver] asks first, InnerTube fallback on `null`. */
@Singleton
class BilibiliDownloadResolver
    @Inject
    constructor(
        private val api: BilibiliApi,
    ) {
        internal suspend fun resolve(
            request: DownloadRequest,
            avoidItags: Set<Int>,
            defaults: suspend () -> DownloadStreamResolver.SelectionDefaults,
        ): ResolveOutcome? {
            if (BilibiliRef.Live.ofId(request.videoId) != null) return ResolveOutcome.Unavailable
            if (!BilibiliRef.isVideoId(request.videoId)) return null
            val ref = BilibiliRef.Video.parse(request.videoId)
            val playback =
                try {
                    api.playback(ref.bvid, ref.part)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    return ResolveOutcome.Unavailable
                }
            val (video, audio) = playback.toDownloadFormats()
            val outcome = DownloadStreamResolver.select(request, extractionOf(video, audio), avoidItags, defaults())
            if (outcome !is ResolveOutcome.Resolved || request.wantsAudioOnly) return outcome
            return ResolveOutcome.Resolved(outcome.streams.copy(captions = playback.captions()))
        }

        /** Direct formats only; blank InnerTube envelope (duration: format field). */
        private fun extractionOf(
            video: List<Format>,
            audio: List<Format>,
        ) = InnerTubeVideoStreamExtractor.VideoExtractionResult(
            videoFormats = video,
            audioFormats = audio,
            playerResponse =
                PlayerResponse(
                    responseContext = ResponseContext(visitorData = null, serviceTrackingParams = null),
                    playabilityStatus = PlayerResponse.PlayabilityStatus(status = "OK", reason = null),
                    playerConfig = null,
                    streamingData = null,
                    videoDetails = null,
                    playbackTracking = null,
                ),
            usedClient = YouTubeClient.WEB,
            sabrInfo = null,
        )
    }

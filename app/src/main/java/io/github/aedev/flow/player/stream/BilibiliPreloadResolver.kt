package io.github.aedev.flow.player.stream

import android.content.Context
import android.util.Log
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.isBilibili
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.player.stream.model.StreamType
import io.github.aedev.flow.utils.NetworkState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Gapless preload resolution, YouTube-parity data. */
internal object BilibiliPreloadResolver {
    private const val TAG = "BilibiliPreload"
    private const val RESOLVE_TIMEOUT_MS = 25_000L

    /** Null: non-Bilibili, live room or unresolved. */
    suspend fun resolveOrNull(
        video: Video,
        context: Context,
    ): ResolvedStreamData? {
        if (!video.isBilibili || BilibiliRef.Live.ofId(video.id) != null) return null
        return try {
            resolve(video, context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve ${video.id}: ${e.message}")
            null
        }
    }

    private suspend fun resolve(
        video: Video,
        context: Context,
    ): ResolvedStreamData? {
        val prefs = PlayerPreferences(context)
        val isWifi = NetworkState.isOnWifi(context)
        val preferences =
            StreamPreferences(
                quality = if (isWifi) prefs.defaultQualityWifi.first() else prefs.defaultQualityCellular.first(),
                audioLanguage = prefs.preferredAudioLanguage.first(),
                codecKey = prefs.videoCodecPriority.first(),
                subtitleLanguage = CaptionTrackResolver.NO_PREFERRED_LANGUAGE,
            )
        val request =
            PlaybackResolutionRequest(
                videoId = video.id,
                isWifi = isWifi,
                escalateToSabr = false,
                resumePositionOverrideMs = null,
                allowShorts = false,
            )
        // Player-screen resolution path (preload parity).
        val step =
            withTimeoutOrNull(RESOLVE_TIMEOUT_MS) { BilibiliPlaybackSource(bilibiliApi(context)).resolve(request, preferences) }
                ?: return null
        val streams = step.buildStreams()

        return ResolvedStreamData(
            enrichedVideo = BilibiliVideoMapper.videoFromInfo(video.id, step.playback.info, fallback = video),
            videoStream = streams.selectedVideo,
            audioStream = streams.selectedAudio,
            videoStreams = streams.videoStreams,
            audioStreams = streams.audioStreams,
            subtitles = step.playback.captions(),
            durationSeconds =
                step.playback.info.durationSec
                    .toLong(),
            dashManifestUrl = null,
            streamType = StreamType.VIDEO_STREAM,
            preferredCodec = preferences.codecKey,
            itVideoFormats = emptyList(),
            itAudioFormats = emptyList(),
            bilibiliInfo = step.playback.info,
        )
    }
}

/** Non-YouTube preload entry; null when unresolved. */
internal suspend fun nonYouTubePreload(
    video: Video,
    context: Context,
): ResolvedStreamData? = BilibiliPreloadResolver.resolveOrNull(video, context)

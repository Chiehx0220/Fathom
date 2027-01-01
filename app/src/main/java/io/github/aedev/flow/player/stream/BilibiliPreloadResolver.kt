package io.github.aedev.flow.player.stream

import android.content.Context
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.isBilibili
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.player.stream.model.StreamType
import io.github.aedev.flow.utils.NetworkState
import io.github.aedev.flow.utils.optional
import kotlinx.coroutines.flow.first

/** Gapless preload resolution, YouTube-parity data. */
internal object BilibiliPreloadResolver {
    private const val RESOLVE_TIMEOUT_MS = 25_000L

    /** Null: non-Bilibili, live room or unresolved. */
    suspend fun resolveOrNull(
        video: Video,
        context: Context,
    ): ResolvedStreamData? {
        if (!video.isBilibili || BilibiliRef.Live.ofId(video.id) != null) return null
        return optional("Preload of ${video.id}", RESOLVE_TIMEOUT_MS) { resolve(video, context) }
    }

    private suspend fun resolve(
        video: Video,
        context: Context,
    ): ResolvedStreamData {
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
        val step = BilibiliPlaybackSource(bilibiliApi(context)).resolve(request, preferences)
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

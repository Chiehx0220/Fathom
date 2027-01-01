package io.github.aedev.flow.player.stream

import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.bilibili.BilibiliContentNotAvailableException
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.utils.optional
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** [PlaybackLoadResolver] Bilibili branch: VOD or live [ResolvedPlayback] step. */
internal class BilibiliPlaybackSource(
    private val api: BilibiliApi,
) {
    /** Room or video by id. */
    suspend fun resolveAny(
        request: PlaybackResolutionRequest,
        preferences: StreamPreferences,
    ): ResolvedPlayback = if (BilibiliRef.Live.ofId(request.videoId) != null) resolveLive(request) else resolve(request, preferences)

    suspend fun resolve(
        request: PlaybackResolutionRequest,
        preferences: StreamPreferences,
    ): VodFromBilibili =
        coroutineScope {
            val ref = BilibiliRef.Video.parse(request.videoId)
            val related = async { optional("Related videos of ${ref.bvid}", RELATED_TIMEOUT_MS) { relatedVideos(ref.bvid) }.orEmpty() }
            val playback = api.playback(ref.bvid, ref.part)
            VodFromBilibili(
                playback = playback,
                relatedVideos = related.await(),
                preferences = preferences,
                resumePositionOverrideMs = request.resumePositionOverrideMs,
            )
        }

    /** Live room: stream only. */
    suspend fun resolveLive(request: PlaybackResolutionRequest): LiveFromBilibili {
        val roomId = BilibiliRef.Live.ofId(request.videoId)?.roomId ?: throw BilibiliContentNotAvailableException("Not a live room id")
        return LiveFromBilibili(api.livePlayback(roomId))
    }

    /** Related lane as screen [Video]s (self excluded, deduplicated). */
    private suspend fun relatedVideos(bvid: String): List<Video> =
        api
            .related(bvid)
            .filter { it.bvid != bvid }
            .map { BilibiliVideoMapper.videoFromRelated(it) }
            .distinctBy { it.id }

    private companion object {
        const val RELATED_TIMEOUT_MS = 6_000L
    }
}

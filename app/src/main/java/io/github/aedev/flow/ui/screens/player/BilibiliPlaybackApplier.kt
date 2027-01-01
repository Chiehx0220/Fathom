package io.github.aedev.flow.ui.screens.player

import android.content.Context
import android.util.Log
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.bilibili.BilibiliVideoInfo
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.innertube.models.response.VideoChapter
import io.github.aedev.flow.player.EnhancedPlayerManager
import io.github.aedev.flow.player.GlobalPlayerState
import io.github.aedev.flow.player.error.VideoErrorMapper
import io.github.aedev.flow.player.stream.BilibiliStep
import io.github.aedev.flow.player.stream.LiveFromBilibili
import io.github.aedev.flow.player.stream.VodFromBilibili
import io.github.aedev.flow.player.stream.toStoryboard
import io.github.aedev.flow.ui.screens.player.state.*
import io.github.aedev.flow.ui.screens.player.state.VideoPlayerUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** [PlaybackSessionApplier] Bilibili steps (merge isolation). */
internal class BilibiliPlaybackApplier(
    private val context: Context,
    private val uiState: MutableStateFlow<VideoPlayerUiState>,
    private val isLoadCurrent: (Long) -> Boolean,
    private val playbackPreparer: PlaybackPreparer,
    private val streamPreparer: PlaybackStreamPreparer,
    private val secondaryMetadata: PlayerSecondaryMetadataLoader,
    private val resumeFrom: suspend (videoId: String) -> Long,
    private val playerManager: EnhancedPlayerManager,
    private val scope: CoroutineScope,
    private val networkDispatcher: CoroutineDispatcher,
    private val recordWatchClick: (Video) -> Unit,
    private val liveChat: LiveChatController,
) {
    suspend fun apply(
        step: BilibiliStep,
        load: LoadContext,
    ) {
        try {
            when (step) {
                is VodFromBilibili -> prepareVodStreamFromBilibili(load, step)
                is LiveFromBilibili -> prepareLiveStreamFromBilibili(load, step)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Bilibili playback failed for ${load.videoId}", e)
            val videoError = VideoErrorMapper.from(context, e, load.videoId)
            val related = (step as? VodFromBilibili)?.relatedVideos.orEmpty()
            if (isLoadCurrent(load.token)) {
                uiState.update { it.applyVodFailure(related, videoError) }
            }
        }
    }

    private suspend fun prepareLiveStreamFromBilibili(
        load: LoadContext,
        step: LiveFromBilibili,
    ) = withContext(Dispatchers.Main) {
        if (!isLoadCurrent(load.token)) return@withContext

        val videoId = load.videoId
        val streams = streamPreparer.assembleLive(videoId, uiState.value.cachedVideo, step)
        val identity = streams.identity
        GlobalPlayerState.setCurrentVideo(identity.enrichedVideo)
        if (load.viewerChose) recordWatchClick(identity.enrichedVideo)
        playbackPreparer.beginSession(videoId, identity.title, identity.channel, identity.thumbnail)

        uiState.update { it.applyLiveStreams(emptyList(), streams.hlsUrl).copy(cachedVideo = identity.enrichedVideo) }

        val liveStarted =
            playbackPreparer.prepareLiveStreams(
                videoId = videoId,
                hlsUrl = streams.hlsUrl,
                dashManifestUrl = null,
                subtitles = emptyList(),
                isCurrent = { isLoadCurrent(load.token) },
                progressiveStream = streams.progressiveStream,
            )
        if (!liveStarted) return@withContext

        secondaryMetadata.loadChannelMetadata(
            videoId = videoId,
            embeddedAvatarUrls = identity.embeddedAvatarUrls,
            loadToken = load.token,
        )
        val roomId = step.playback.room.roomId
        playerManager.danmaku.startLive(roomId)
        liveChat.start(BilibiliRef.Live(roomId).id)
    }

    /** [prepareVodStreamFromInnerTube] counterpart; no watch-response metadata (heatmap, category). */
    private suspend fun prepareVodStreamFromBilibili(
        load: LoadContext,
        step: VodFromBilibili,
    ) = withContext(Dispatchers.Main) {
        if (!isLoadCurrent(load.token)) return@withContext

        val videoId = load.videoId
        val playback = step.playback
        val streams = streamPreparer.assembleVod(videoId, uiState.value.cachedVideo, step)
        val identity = streams.identity

        GlobalPlayerState.setCurrentVideo(identity.enrichedVideo)
        if (load.viewerChose) recordWatchClick(identity.enrichedVideo)
        playbackPreparer.beginSession(videoId, identity.title, identity.channel, identity.thumbnail)
        val autoplay = playbackPreparer.applyAutoplayCandidates(videoId = videoId, videos = step.relatedVideos)

        val savedPositionMs =
            step.resumePositionOverrideMs
                ?.takeIf { it > 0L }
                ?: resumeFrom(videoId)

        Log.w(
            TAG,
            "VOD playing $videoId via native Bilibili client (video=${streams.videoStreams.size}, audio=${streams.audioStreams.size})",
        )

        uiState.update {
            it.applyVodStreams(
                cachedVideo = identity.enrichedVideo,
                isArchivedLivestream = false,
                relatedVideos = step.relatedVideos,
                videoStream = streams.videoStream,
                audioStream = streams.audioStream,
                availableQualities = streams.availableQualities,
                savedPositionMs = savedPositionMs,
                isAdaptiveMode = streams.isAdaptiveMode,
                autoplayEnabled = autoplay,
                innerTubeVideoFormats = emptyList(),
                innerTubeAudioFormats = emptyList(),
                streamSizes = streams.streamSizes,
                storyboard = emptyList(),
            )
        }

        loadChapters(load, playback.info)
        loadStoryboard(load, playback.info)
        secondaryMetadata.loadRelatedVideos(videoId, step.relatedVideos, load.token)
        secondaryMetadata.loadChannelMetadata(
            videoId = videoId,
            embeddedAvatarUrls = identity.embeddedAvatarUrls,
            loadToken = load.token,
        )

        playbackPreparer.prepareBilibiliVodStreams(
            videoId = videoId,
            streams = streams,
            step = step,
            savedPositionMs = savedPositionMs,
            speedContext = uiState.value.speedContextFor(videoId = videoId, channelId = identity.channelId),
            isCurrent = { isLoadCurrent(load.token) },
        )

        playerManager.danmaku.load(bilibiliApi(context), playback.info)
    }

    private fun loadChapters(
        load: LoadContext,
        info: BilibiliVideoInfo,
    ) = loadExtra(load, "chapters", { bilibiliApi(context).chapters(info) }) { state, chapters ->
        state.applyChapters(chapters.map { VideoChapter(it.title, it.startSeconds, it.imageUrl) })
    }

    private fun loadStoryboard(
        load: LoadContext,
        info: BilibiliVideoInfo,
    ) = loadExtra(load, "storyboard", { bilibiliApi(context).videoshot(info).toStoryboard() }) { state, storyboard ->
        state.copy(storyboard = storyboard)
    }

    /** Off playback path: first frame unblocked. */
    private fun <T> loadExtra(
        load: LoadContext,
        what: String,
        read: suspend () -> List<T>,
        apply: (VideoPlayerUiState, List<T>) -> VideoPlayerUiState,
    ) {
        scope.launch(networkDispatcher) {
            val items =
                try {
                    withTimeoutOrNull(8_000L) { read() }.orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Bilibili $what failed for ${load.videoId}: ${e.message}")
                    emptyList()
                }
            Log.w(TAG, "Bilibili $what for ${load.videoId}: ${items.size}")
            if (items.isEmpty() || !isLoadCurrent(load.token)) return@launch
            uiState.update { apply(it, items) }
        }
    }

    private companion object {
        const val TAG = "BilibiliPlaybackApplier"
    }
}

package io.github.aedev.flow.localserver.phone

import android.content.Context
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.model.ShortVideo
import io.github.aedev.flow.data.shorts.queue.ShortsQueueSource
import io.github.aedev.flow.localserver.api.ErrorBody
import io.github.aedev.flow.localserver.api.VideoDetail
import io.github.aedev.flow.localserver.api.fail
import io.github.aedev.flow.localserver.api.toDetail
import io.github.aedev.flow.localserver.http.BadRequestException
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.source.ensureFlowNeuroInitialized
import io.github.aedev.flow.localserver.source.streamInfo
import io.github.aedev.flow.localserver.source.streams
import io.github.aedev.flow.localserver.source.toFlowVideo
import io.github.aedev.flow.localserver.source.youTubeRepository
import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.localserver.web.WebFormat
import io.github.aedev.flow.ui.components.shorts.SHORTS_PLAYBACK_AUTO_INTERVAL
import io.github.aedev.flow.ui.components.shorts.SHORTS_PLAYBACK_AUTO_NEXT
import io.github.aedev.flow.ui.screens.shorts.ShortsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap

// Shorts bridge: headless [ShortsViewModel] queue, signals, actions; browser playback.

private const val LOAD_TIMEOUT_MS = 45_000L
private const val MORE_TIMEOUT_MS = 15_000L
private const val PUBLISH_TIMEOUT_MS = 3_000L

/** Timed-mode bounds (phone pager). */
private val INTERVAL_SECONDS = 5..20

private object LocalServerShorts {
    private val mutex = Mutex()
    private var app: Context? = null
    private val host =
        HeadlessViewModel(ShortsViewModel::class.java) {
            val context = checkNotNull(app)
            val graph = localServerEntryPoint(context)
            ShortsViewModel(
                context = context,
                repository = graph.youTubeRepository(),
                feed = graph.shortsRepository(),
                streams = graph.shortsStreams(),
                metadata = graph.shortsMetadata(),
                engagement = graph.videoEngagement(),
                playlistRepository = graph.playlistRepository(),
                watchHistory = graph.shortsWatchHistory(),
                queueFactory = graph.shortsQueueFactory(),
                playerPreferences = graph.playerPreferences(),
                videoStats = graph.videoStats(),
                feedback = graph.videoFeedback(),
            )
        }

    val viewModel: ShortsViewModel? get() = host.current

    /** Played-stream metadata: fallback for undescribed queue reels. */
    val played = ConcurrentHashMap<String, ShortVideo>()

    fun release() {
        host.release()
        played.clear()
    }

    /** [more]: one further page; [refresh]: new feed. */
    suspend fun queue(
        context: Context,
        more: Boolean,
        refresh: Boolean,
    ): List<ShortVideo> =
        mutex.withLock {
            if (refresh) release()
            app = context
            val shorts = host.get()
            shorts.load(ShortsQueueSource.Feed)
            withTimeoutOrNull(LOAD_TIMEOUT_MS) { shorts.uiState.first { !it.isLoading } }
            // Loading flag clears before the queue publishes.
            withTimeoutOrNull(PUBLISH_TIMEOUT_MS) { shorts.uiState.first { it.shorts.isNotEmpty() || it.error != null } }
            if (more) {
                val size = shorts.uiState.value.shorts.size
                shorts.updateCurrentIndex((size - 1).coerceAtLeast(0))
                shorts.loadMoreShorts()
                withTimeoutOrNull(MORE_TIMEOUT_MS) { shorts.uiState.first { it.shorts.size > size } }
            }
            shorts.uiState.value.shorts
        }

    fun reel(id: String): ShortVideo? {
        val queued =
            viewModel
                ?.uiState
                ?.value
                ?.shorts
                ?.firstOrNull { it.id == id }
        val known = played[id] ?: return queued
        return queued?.copy(
            title = queued.title.ifBlank { known.title },
            channelName = queued.channelName.ifBlank { known.channelName },
            channelId = queued.channelId.ifBlank { known.channelId },
            channelThumbnailUrl = queued.channelThumbnailUrl.ifBlank { known.channelThumbnailUrl },
            durationMs = queued.durationMs.takeIf { it > 0 } ?: known.durationMs,
        ) ?: known
    }
}

internal fun releaseLocalServerShorts() = LocalServerShorts.release()

@Serializable
internal class ReelDto(
    val id: String,
    val url: String,
    val thumbnailUrl: String,
    val title: String,
    val channelName: String,
)

/** [enabled]: phone tab switch; [autoNext], [intervalSeconds] (0: off): phone playback mode; [playbackSpeed]: phone Shorts rate. */
@Serializable
internal class ReelsDto(
    val enabled: Boolean,
    val autoNext: Boolean,
    val intervalSeconds: Int,
    val playbackSpeed: Float,
    val items: List<ReelDto>,
)

@Serializable
internal class ReelState(
    val liked: Boolean,
    val saved: Boolean,
    val subscribed: Boolean,
)

internal fun RequestContext.handleApiShorts(params: Query): ReelsDto {
    val context = dbHelper.appContext
    val preferences = localServerEntryPoint(context).playerPreferences()
    return runBlocking {
        if (!preferences.effectiveShortsNavigationEnabled.first()) return@runBlocking ReelsDto(false, false, 0, 1f, emptyList())
        dbHelper.ensureFlowNeuroInitialized()
        val mode = preferences.shortsPlaybackMode.first()
        val interval =
            if (mode == SHORTS_PLAYBACK_AUTO_INTERVAL) preferences.shortsAutoScrollSeconds.first().coerceIn(INTERVAL_SECONDS) else 0
        val items = LocalServerShorts.queue(context, params.flag("more"), params.flag("refresh"))
        ReelsDto(
            enabled = true,
            autoNext = mode == SHORTS_PLAYBACK_AUTO_NEXT || mode == SHORTS_PLAYBACK_AUTO_INTERVAL,
            intervalSeconds = interval,
            playbackSpeed = preferences.shortsPlaybackSpeed.first(),
            items =
                items.map {
                    ReelDto(
                        id = it.id,
                        url = videoIdToUrl(it.id),
                        thumbnailUrl = WebFormat.getThumbnailUrl(it.thumbnailUrl),
                        title = it.title,
                        channelName = it.channelName,
                    )
                },
        )
    }
}

/** Playback plan; no history or click on open (phone parity). */
internal fun RequestContext.handleApiShortsPlay(params: Query): VideoDetail {
    val id = params.required("id")
    val info = source.streamInfo(ServiceIds.YOUTUBE, videoIdToUrl(id))
    val detail = info.toDetail(ServiceIds.YOUTUBE, emptyList())
    LocalServerShorts.played[id] =
        info.toFlowVideo().let {
            ShortVideo(
                id = id,
                thumbnailUrl = it.thumbnailUrl,
                title = it.title,
                channelName = it.channelName,
                channelId = it.channelId,
                channelThumbnailUrl = it.channelThumbnailUrl,
                durationMs = it.duration * 1000L,
            )
        }
    LocalServerShorts.viewModel?.loadShortDetails(id)
    return detail
}

/** Pager events → ViewModel methods. */
internal fun RequestContext.handleApiShortsEvent(params: Query): ReelState {
    val id = params.required("id")
    val event = params.required("event")
    val shorts = LocalServerShorts.viewModel ?: fail(409, ErrorBody(error = "Shorts not loaded"))
    val reel = LocalServerShorts.reel(id) ?: fail(404, ErrorBody(error = "Unknown reel"))
    val position = params.long("position") ?: 0L
    val duration = params.long("duration") ?: 0L
    val graph = localServerEntryPoint(dbHelper.appContext)
    return runBlocking {
        var saved = graph.playlistRepository().isInSavedShorts(id)
        when (event) {
            "shown" -> {
                shorts.onReelShown(id)
            }

            "dwell" -> {
                shorts.onReelDwelled(reel)
            }

            "progress" -> {
                shorts.recordShortProgress(reel, position, duration)
            }

            "watched" -> {
                shorts.recordShortWatched(reel, position, duration)
            }

            "abandoned" -> {
                shorts.recordShortAbandoned(reel, position, duration)
            }

            "like" -> {
                shorts.toggleLike(reel)
            }

            "save" -> {
                shorts.toggleSaveShort(reel).also { saved = !saved }
            }

            "subscribe" -> {
                shorts.toggleSubscription(reel.channelId, reel.channelName, reel.channelThumbnailUrl)
            }

            "not_interested" -> {
                shorts.notInterested(reel)
            }

            "block" -> {
                shorts.blockChannel(reel)
            }

            "undo" -> {
                shorts.snackbarMessage.value
                    ?.undo
                    ?.invoke()
            }

            "state" -> {
                Unit
            }

            else -> {
                throw BadRequestException("Unknown event")
            }
        }
        ReelState(
            liked = graph.videoEngagement().likeState(id).first() == "LIKED",
            saved = saved,
            subscribed = reel.channelId.isNotBlank() && graph.subscriptionRepository().isSubscribed(reel.channelId).first(),
        )
    }
}

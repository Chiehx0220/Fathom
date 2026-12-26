package io.github.aedev.flow.localserver.http

import android.content.Context
import io.github.aedev.flow.data.local.likedVideosDataStore
import io.github.aedev.flow.localserver.control.REMOTE_PATH
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.phone.HistoryDbHelper
import io.github.aedev.flow.localserver.phone.continueFrames
import io.github.aedev.flow.localserver.phone.continueWatching
import io.github.aedev.flow.localserver.phone.playlistRepository
import io.github.aedev.flow.localserver.phone.settingsChangeFlows
import io.github.aedev.flow.localserver.phone.subscriptionRepository
import io.github.aedev.flow.localserver.phone.subscriptions
import io.github.aedev.flow.localserver.phone.viewHistory
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

internal const val EVENTS_PATH = "/events"

/** WebSocket paths; same-origin only. */
internal val SOCKET_PATHS = setOf(REMOTE_PATH, EVENTS_PATH)

/** Frame: topic[ JSON payload]. */
internal const val TOPIC_SETTINGS = "settings"
internal const val TOPIC_SUBSCRIPTIONS = "subscriptions"
internal const val TOPIC_LIKES = "likes"
internal const val TOPIC_WATCH_LATER = "later"
internal const val TOPIC_INBOX = "inbox"
internal const val TOPIC_PROFILES = "profiles"
internal const val TOPIC_HISTORY = "history"

/** Continue shelf membership or order. */
internal const val TOPIC_CONTINUE = "continue"

/** A newer recommendation feed is held, or the first one arrived. */
internal const val TOPIC_RECS = "recs"

/** Single card percent; payload `{url, progress}`. */
internal const val TOPIC_PROGRESS = "progress"

/** [TOPIC_HISTORY] window: newest ids. */
private const val HISTORY_WINDOW = 20

private const val SETTLE_MS = 150L

/** Per-source topics; initial value skipped, debounced. */
@OptIn(FlowPreview::class)
internal fun changeTopics(
    sources: List<Pair<String, Flow<Any?>>>,
    settleMs: Long = SETTLE_MS,
): Flow<String> =
    sources
        .map { (topic, values) ->
            values
                .distinctUntilChanged()
                .drop(1)
                .debounce(settleMs)
                .map { topic }
        }.merge()

/** Page-visible settings; any section's flow change publishes. */
private fun settingsValues(context: Context): Flow<List<Any?>> = combine(settingsChangeFlows(context)) { it.toList() }

internal fun appChangeTopics(dbHelper: HistoryDbHelper): Flow<String> {
    val context = dbHelper.appContext
    val inbox = localServerEntryPoint(context)
    val profiles = localServerEntryPoint(context)
    val topics =
        changeTopics(
            listOf(
                TOPIC_SETTINGS to settingsValues(context),
                TOPIC_SUBSCRIPTIONS to localServerEntryPoint(context).subscriptionRepository().getAllSubscriptions(),
                TOPIC_LIKES to context.likedVideosDataStore.data.map { it.asMap() },
                TOPIC_WATCH_LATER to dbHelper.playlistRepository().getWatchLaterIdsFlow(),
                TOPIC_INBOX to inbox.notificationRepository().allNotifications,
                TOPIC_PROFILES to profiles.profileRepository().state,
                TOPIC_HISTORY to dbHelper.viewHistory().getRecentLibraryHistory(HISTORY_WINDOW).map { rows -> rows.map { it.videoId } },
            ),
        )
    return merge(topics, continueFrames(dbHelper.continueWatching(), SETTLE_MS), RecsEvents.frames)
}

/** Topic stream for connection lifetime. */
internal suspend fun serveEvents(
    session: DefaultWebSocketSession,
    topics: Flow<String>,
) = coroutineScope {
    val sender = launch { topics.collect { session.outgoing.send(Frame.Text(it)) } }
    try {
        session.incoming.consumeEach { }
    } finally {
        sender.cancel()
    }
}

/** Recommendation feed events from the home hosts. */
internal object RecsEvents {
    private val shared = MutableSharedFlow<String>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    val frames: Flow<String> = shared

    fun publish() {
        shared.tryEmit(TOPIC_RECS)
    }
}

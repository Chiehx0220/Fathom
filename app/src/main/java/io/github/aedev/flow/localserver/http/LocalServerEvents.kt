package io.github.aedev.flow.localserver.http

import android.content.Context
import io.github.aedev.flow.data.local.likedVideosDataStore
import io.github.aedev.flow.localserver.api.PageSession
import io.github.aedev.flow.localserver.control.REMOTE_PATH
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.phone.PhoneData
import io.github.aedev.flow.localserver.phone.PushEvents
import io.github.aedev.flow.localserver.phone.TOPIC_HISTORY
import io.github.aedev.flow.localserver.phone.TOPIC_INBOX
import io.github.aedev.flow.localserver.phone.TOPIC_LIKES
import io.github.aedev.flow.localserver.phone.TOPIC_PROFILES
import io.github.aedev.flow.localserver.phone.TOPIC_SETTINGS
import io.github.aedev.flow.localserver.phone.TOPIC_SUBSCRIPTIONS
import io.github.aedev.flow.localserver.phone.TOPIC_WATCH_LATER
import io.github.aedev.flow.localserver.phone.continueFrames
import io.github.aedev.flow.localserver.phone.settingsChangeFlows
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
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

internal fun appChangeTopics(phone: PhoneData): Flow<String> {
    val context = phone.appContext
    val inbox = localServerEntryPoint(context)
    val profiles = localServerEntryPoint(context)
    val topics =
        changeTopics(
            listOf(
                TOPIC_SETTINGS to settingsValues(context),
                TOPIC_SUBSCRIPTIONS to localServerEntryPoint(context).subscriptionRepository().getAllSubscriptions(),
                TOPIC_LIKES to context.likedVideosDataStore.data.map { it.asMap() },
                TOPIC_WATCH_LATER to phone.library.playlistRepository().getWatchLaterIdsFlow(),
                TOPIC_INBOX to inbox.notificationRepository().allNotifications,
                TOPIC_PROFILES to profiles.profileRepository().state,
                TOPIC_HISTORY to
                    phone.history.viewHistory().getRecentLibraryHistory(HISTORY_WINDOW).map { rows ->
                        rows.map { it.videoId }
                    },
            ),
        )
    return merge(topics, continueFrames(phone.watching.continueWatching(), SETTLE_MS), PushEvents.frames)
}

/** Topic stream out, page state in, for the connection lifetime. */
internal suspend fun serveEvents(
    session: DefaultWebSocketSession,
    topics: Flow<String>,
    page: PageSession = PageSession(),
) = coroutineScope {
    val sender = launch { topics.collect { session.outgoing.send(Frame.Text(it)) } }
    try {
        session.incoming.consumeEach { frame ->
            if (frame is Frame.Text) page.receive(frame.readText())?.let { session.outgoing.send(Frame.Text(it)) }
        }
    } finally {
        sender.cancel()
        page.close()
    }
}

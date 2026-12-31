package io.github.aedev.flow.localserver.phone

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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

/** The phone took over a video; payload `{url}`. */
internal const val TOPIC_TAKEN = "taken"

/** Playback stopped, position settled; payload `{url, view}`: paused copies move along. */
internal const val TOPIC_MOVED = "moved"

/** The page's remote pairing ended; payload `{}`. */
internal const val TOPIC_RELEASED = "released"

/** Frames raised by code, not by a data flow. */
internal object PushEvents {
    private val shared = MutableSharedFlow<String>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    val frames: Flow<String> = shared

    fun recs() {
        shared.tryEmit(TOPIC_RECS)
    }

    /** The phone started playing [url]: pages on it pause. */
    fun taken(url: String) = emit(TOPIC_TAKEN, "url" to url)

    /** [view] stopped on [url]. */
    fun moved(
        url: String,
        view: String,
    ) = emit(TOPIC_MOVED, "url" to url, "view" to view)

    private fun emit(
        topic: String,
        vararg fields: Pair<String, String>,
    ) {
        shared.tryEmit("$topic ${JsonObject(fields.associate { (name, value) -> name to JsonPrimitive(value) })}")
    }
}

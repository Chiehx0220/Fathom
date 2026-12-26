package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.phone.PageStage
import io.github.aedev.flow.localserver.phone.TOPIC_RELEASED
import io.github.aedev.flow.localserver.phone.pageStage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val STATE_FRAME = "state "

/**
 * One connection's reports, `state {view,url,paused,t,d,…}` (seconds): the relay stage always, the
 * phone's remote screen when paired (`release_code`).
 */
internal class PageSession(
    private val stage: PageStage = pageStage,
) {
    private val views = HashSet<String>()

    /** Returns the frame to answer with, if any. */
    fun receive(text: String): String? {
        val state = parse(text) ?: return null
        val view = state["view"]?.takeIf { it.isNotEmpty() }
        val url = state["url"]?.takeIf { it.isNotEmpty() }
        if (view != null && url != null) {
            views.add(view)
            stage.update(view, url, state["paused"] == "0", state.millis("t"), state.millis("d"))
        }
        val released = state["release_code"] != null && !applyRemoteState(state)
        return "$TOPIC_RELEASED {}".takeIf { released }
    }

    fun close() = stage.leave(views)

    private fun parse(text: String): Query? {
        if (!text.startsWith(STATE_FRAME)) return null
        val body = runCatching { Json.parseToJsonElement(text.removePrefix(STATE_FRAME)).jsonObject }.getOrNull() ?: return null
        return Query(body.mapValues { (_, value) -> (value as? JsonPrimitive)?.content.orEmpty() })
    }

    private fun Query.millis(name: String) = double(name)?.takeIf { it.isFinite() }?.let { (it * 1000).toLong() } ?: 0L
}

package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.phone.TOPIC_RELEASED
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val STATE_FRAME = "state "

/** Paired page's `state {release_code,…}` frame → remote screen; reply frame, if any: pairing over. */
internal fun receivePageState(text: String): String? {
    if (!text.startsWith(STATE_FRAME)) return null
    val body = runCatching { Json.parseToJsonElement(text.removePrefix(STATE_FRAME)).jsonObject }.getOrNull() ?: return null
    val state = Query(body.mapValues { (_, value) -> (value as? JsonPrimitive)?.content.orEmpty() })
    return "$TOPIC_RELEASED {}".takeUnless { applyRemoteState(state) }
}

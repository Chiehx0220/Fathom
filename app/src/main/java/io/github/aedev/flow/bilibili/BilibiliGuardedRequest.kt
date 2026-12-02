package io.github.aedev.flow.bilibili

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Guarded GET, 2 attempts; HTML or -352 (risk control): fresh device and cookies. Body read on any status (block = 412).
 *
 * @param referer claimed origin page.
 * @param okCodes non-blocking answer codes (0, "comments closed").
 */
internal suspend fun BilibiliSession.guardedGet(
    json: Json,
    referer: String,
    okCodes: Set<Int> = setOf(0),
    url: suspend () -> String,
): String {
    var last = ""
    repeat(2) {
        last = getLenient(url(), headers(referer))
        if (!last.trimStart().startsWith("{")) {
            reset()
            return@repeat
        }
        val code = runCatching { json.decodeFromString<CodeOnly>(last).code }.getOrDefault(-1)
        if (code in okCodes) return last
        if (code == -352) reset()
    }
    throw BilibiliContentNotAvailableException("Bilibili blocked the request: ${last.take(120)}")
}

/** Single GET decoded as [T]; no risk-control retry. */
internal suspend inline fun <reified T> BilibiliSession.getJson(
    json: Json,
    url: String,
    headers: Map<String, String>,
): T = json.decodeFromString<T>(get(url, headers))

/** Unreadable body: content unavailable. */
internal inline fun <reified T> Json.decodeBilibili(
    body: String,
    what: String = "response",
): T =
    try {
        decodeFromString<T>(body)
    } catch (e: SerializationException) {
        throw BilibiliContentNotAvailableException("Unreadable Bilibili $what: ${e.message}")
    }

@Serializable
internal data class CodeOnly(
    val code: Int = 0,
    val message: String = "",
)

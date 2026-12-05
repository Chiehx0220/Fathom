package io.github.aedev.flow.bilibili

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** API answer codes of a risk control refusal. */
internal val RISK_CONTROL_CODES = setOf(-352, -412)

/**
 * Guarded GET, 2 attempts; HTML or [RISK_CONTROL_CODES]: fresh device and cookies. Body read on any status (block = 412).
 *
 * @param referer claimed origin page.
 * @param okCodes non-blocking answer codes (0, "comments closed").
 * @throws BilibiliBlockedException last answer: risk control.
 */
internal suspend fun BilibiliSession.guardedGet(
    json: Json,
    referer: String,
    okCodes: Set<Int> = setOf(0),
    url: suspend () -> String,
): String {
    var last = ""
    var blocked = false
    repeat(2) {
        last = getLenient(url(), headers(referer))
        val code = if (last.trimStart().startsWith("{")) json.answerCode(last) else null
        if (code != null && code in okCodes) return last
        blocked = code == null || code in RISK_CONTROL_CODES
        if (blocked) reset()
    }
    if (blocked) throw blockedRequest(last)
    throw BilibiliContentNotAvailableException("Bilibili refused the request: ${last.excerpt()}")
}

/** Single GET decoded as [T]; no risk-control retry. */
internal suspend inline fun <reified T> BilibiliSession.getJson(
    json: Json,
    url: String,
    headers: Map<String, String>,
): T {
    val body = get(url, headers)
    if (json.answerCode(body) in RISK_CONTROL_CODES) throw blockedRequest(body)
    return json.decodeFromString<T>(body)
}

/** Risk control refusal of a request answered with [body]. */
internal fun blockedRequest(body: String) = BilibiliBlockedException("Bilibili blocked the request: ${body.excerpt()}")

private fun String.excerpt() = take(120)

/** `code` of an API answer; -1: unreadable. */
internal fun Json.answerCode(body: String): Int = runCatching { decodeFromString<CodeOnly>(body).code }.getOrDefault(-1)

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

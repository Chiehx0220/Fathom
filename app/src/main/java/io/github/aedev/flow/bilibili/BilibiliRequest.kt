package io.github.aedev.flow.bilibili

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/** API answer codes of a risk control refusal. */
internal val RISK_CONTROL_CODES = setOf(-352, -412)

internal const val RISK_CONTROL_STATUS = 412

/** Two attempts; refusal: identity renewed in between, once per identity ([BilibiliSession.renewIdentity]). */
internal suspend fun <T> BilibiliSession.guarded(attempt: suspend () -> T): T {
    val used = identity
    return try {
        attempt()
    } catch (e: BilibiliBlockedException) {
        renewIdentity(used)
        attempt()
    }
}

/**
 * JSON GET, [guarded].
 *
 * @param referer claimed origin page.
 * @param account account cookie replacing the visitor cookies.
 * @param url built per attempt: signature and device belong to the current identity.
 * @param read answer to result; [BilibiliBlockedException] inside counts as a refusal.
 */
internal suspend fun <T> BilibiliSession.ask(
    json: Json,
    referer: String,
    account: String? = null,
    url: suspend () -> String,
    read: (body: String) -> T,
): T =
    guarded {
        val headers = headers(referer)
        if (account != null) headers["Cookie"] = account
        val answer = getAnyStatus(url(), headers)
        // Refusal page: HTML in place of JSON.
        val isJson = answer.body.trimStart().startsWith("{")
        when {
            answer.status == RISK_CONTROL_STATUS -> throw blockedRequest(answer.body)
            isJson && json.answerCode(answer.body) in RISK_CONTROL_CODES -> throw blockedRequest(answer.body)
            answer.status !in 200..299 -> throw BilibiliHttpException(answer.status, referer)
            !isJson -> throw blockedRequest(answer.body)
        }
        read(answer.body)
    }

/** [ask] decoded as [T]; error codes left to the caller. */
internal suspend inline fun <reified T> BilibiliSession.getJson(
    json: Json,
    referer: String,
    account: String? = null,
    crossinline refused: (T) -> Boolean = { false },
    noinline url: suspend () -> String,
): T =
    ask(json, referer, account, url) { body ->
        json.decodeBilibili<T>(body).also { if (refused(it)) throw blockedRequest(body) }
    }

/** [ask] decoded as [T]; a code outside [okCodes]: content unavailable. */
internal suspend inline fun <reified T> BilibiliSession.getOk(
    json: Json,
    referer: String,
    okCodes: Set<Int> = setOf(0),
    noinline url: suspend () -> String,
): T =
    ask(json, referer, url = url) { body ->
        if (json.answerCode(body) !in okCodes) throw refusedRequest(body)
        json.decodeBilibili<T>(body)
    }

/** Risk control refusal of a request answered with [body]. */
internal fun blockedRequest(body: String) = BilibiliBlockedException("Bilibili blocked the request: ${body.excerpt()}")

internal fun refusedRequest(body: String) = BilibiliContentNotAvailableException("Bilibili refused the request: ${body.excerpt()}")

private fun String.excerpt() = take(120)

/** `code` of an API answer; -1: unreadable. */
internal fun Json.answerCode(body: String): Int = runCatching { decodeFromString<CodeOnly>(body).code }.getOrDefault(-1)

internal inline fun <reified T> Json.decodeBilibili(body: String): T = decodeBilibili(serializer<T>(), body)

/** [withoutEmptyObjects] applied; unreadable body: content unavailable. */
internal fun <T> Json.decodeBilibili(
    shape: KSerializer<T>,
    body: String,
): T =
    try {
        decodeFromJsonElement(shape, parseToJsonElement(body).withoutEmptyObjects(shape.descriptor))
    } catch (e: SerializationException) {
        throw BilibiliContentNotAvailableException("Unreadable Bilibili response: ${e.message}")
    }

@Serializable
internal data class CodeOnly(
    val code: Int = 0,
    val message: String = "",
)

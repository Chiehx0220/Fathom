package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.content.Page
import io.github.aedev.flow.localserver.media.TtlCache
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Base64

private const val MAX_TOKEN_CHARS = 65_536

// Inline token bound (8 KiB request line); longer cursors held server-side under a digest.
private const val MAX_INLINE_CHARS = 4_096
private const val HELD = "~"
private const val HELD_CURSORS = 128
private const val HELD_TTL_MS = 6 * 60 * 60 * 1000L

@Serializable
private class PageFields(
    val url: String? = null,
    val id: String? = null,
    val ids: List<String>? = null,
    val cookies: Map<String, String>? = null,
    val body: String? = null,
)

/** Page cursor: base64url JSON of [Page], or held-cursor key; invalid or expired: null. */
internal object PageToken {
    private val json = Json { explicitNulls = false }
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()
    private val held = TtlCache<Page>(HELD_CURSORS)

    fun encode(page: Page?): String? =
        page?.let {
            val fields = PageFields(it.url, it.id, it.ids, it.cookies, it.body?.let(encoder::encodeToString))
            val token = encoder.encodeToString(json.encodeToString(fields).toByteArray())
            if (token.length <= MAX_INLINE_CHARS) token else hold(token, it)
        }

    fun decode(token: String?): Page? {
        if (token.isNullOrEmpty() || token.length > MAX_TOKEN_CHARS) return null
        if (token.startsWith(HELD)) return held.get(token)
        return runCatching {
            val fields = json.decodeFromString<PageFields>(String(decoder.decode(token)))
            Page(fields.url, fields.id, fields.ids, fields.cookies, fields.body?.let(decoder::decode))
        }.getOrNull()
    }

    private fun hold(
        token: String,
        page: Page,
    ): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
        return (HELD + encoder.encodeToString(digest)).also { held.put(it, page, HELD_TTL_MS) }
    }
}

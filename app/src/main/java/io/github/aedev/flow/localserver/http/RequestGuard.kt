package io.github.aedev.flow.localserver.http

import io.github.aedev.flow.content.Page
import io.github.aedev.flow.localserver.api.PageToken
import java.util.Locale

// Header checks: cross-site writes, DNS rebinding, foreign WebSocket origin; spoofable headers backed by [Pairing].

/** Missing parameter: 400. */
internal class BadRequestException(
    message: String,
) : IllegalArgumentException(message)

/** Non-200 JSON response exception. */
internal class ApiFailure(
    val code: Int,
    val body: String,
) : RuntimeException(body)

/** Query string: last value wins; unparsable number: absent. */
internal class Query(
    private val values: Map<String, String>,
) {
    operator fun get(name: String): String? = values[name]

    /** Required non-empty [name], else 400. */
    fun required(name: String): String = values[name]?.takeIf { it.isNotEmpty() } ?: throw BadRequestException("Missing '$name' parameter")

    fun page(name: String): Page? = PageToken.decode(values[name])

    fun int(name: String): Int? = values[name]?.toIntOrNull()

    fun long(name: String): Long? = values[name]?.toLongOrNull()

    fun double(name: String): Double? = values[name]?.toDoubleOrNull()

    fun float(name: String): Float? = values[name]?.toFloatOrNull()

    /** `name=1`. */
    fun flag(name: String): Boolean = values[name] == "1"

    /** `name=true` boolean; absent: null. */
    fun bool(name: String): Boolean? = values[name]?.let { it == "true" }
}

private fun pathsWith(access: Access): Set<String> = LOCAL_ROUTES.filter { it.access == access }.mapTo(HashSet()) { it.path }

/** State-changing and file routes: own page only. */
internal val OWN_PAGE_PATHS: Set<String> = pathsWith(Access.OWN_PAGE)

/** Cross-device read-only media routes. */
internal val CROSS_ORIGIN_PATHS: Set<String> = pathsWith(Access.CROSS_ORIGIN)

private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")
private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".home.arpa", ".internal")

/** [hostHeader]: device address or local name (DNS rebinding refusal); absent: program. */
internal fun isLocalHostHeader(hostHeader: String?): Boolean {
    val value = hostHeader?.trim().orEmpty()
    if (value.isEmpty()) return hostHeader == null
    val host =
        if (value.startsWith("[")) {
            return value.contains("]")
        } else {
            value.substringBefore(':').lowercase(Locale.US)
        }
    return host == "localhost" ||
        IPV4.matches(host) ||
        !host.contains('.') ||
        LOCAL_SUFFIXES.any { host.endsWith(it) }
}

/** Same-origin: `Sec-Fetch-Site`, else `Origin` (`none`: typed address); no headers: program. */
internal fun isSameOriginRequest(headers: Map<String, String>): Boolean {
    val site = headers["sec-fetch-site"]
    if (site != null) return site == "same-origin" || site == "none"
    val origin = headers["origin"] ?: return true
    val host = headers["host"] ?: return false
    return origin.removePrefix("http://") == host && origin.startsWith("http://")
}

/** Refusal reason for [path]; null: allowed. */
internal fun refusalFor(
    method: String,
    path: String,
    headers: Map<String, String>,
): String? =
    when {
        !isLocalHostHeader(headers["host"]) -> "Forbidden: this address is not recognised"

        method.equals(
            "OPTIONS",
            ignoreCase = true,
        ) && path !in CROSS_ORIGIN_PATHS -> "Forbidden: cross-origin requests are not accepted here"

        path in OWN_PAGE_PATHS && !isSameOriginRequest(headers) -> "Forbidden: this request did not come from the server's own page"

        else -> null
    }

private fun hostOf(authority: String): String =
    (if (authority.startsWith("[")) authority.substringBefore(']') + "]" else authority.substringBefore(':')).lowercase(Locale.US)

/** Own-origin WebSocket; no `Origin`: program. */
internal fun isAllowedWebSocketOrigin(
    origin: String?,
    hostHeader: String?,
): Boolean {
    if (origin == null) return true
    if (hostHeader == null || !isLocalHostHeader(hostHeader) || !origin.startsWith("http://")) return false
    return hostOf(origin.removePrefix("http://")) == hostOf(hostHeader)
}

/** Reason phrase of [code]. */
internal fun statusText(code: Int): String =
    when (code) {
        200 -> "OK"
        204 -> "No Content"
        206 -> "Partial Content"
        302 -> "Found"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        416 -> "Range Not Satisfiable"
        502 -> "Bad Gateway"
        else -> "Internal Server Error"
    }

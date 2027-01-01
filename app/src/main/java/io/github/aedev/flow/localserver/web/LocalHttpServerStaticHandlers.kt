package io.github.aedev.flow.localserver.web

import io.github.aedev.flow.localserver.http.Reply
import io.github.aedev.flow.localserver.http.RequestContext
import java.io.FileNotFoundException

// App shell, CSS, JS, fonts; third-party files in assets/web/vendor.

private val VENDOR_PATH = Regex("""/vendor/[A-Za-z0-9._-]+(/[A-Za-z0-9._-]+)*""")
private const val IMMUTABLE = "public, max-age=31536000, immutable"

/** Hourly revalidation; stale copy while the phone is away. */
private const val ARTWORK_CACHE = "public, max-age=3600, stale-while-revalidate=31536000"
private val FONT_PATH = Regex("""/fonts/[A-Za-z0-9._-]+\.woff2""")

/** /vendor/ asset path; null on traversal or invalid file name. */
internal fun vendorAssetPath(path: String): String? {
    if (!VENDOR_PATH.matches(path) || path.split('/').any { it == ".." || it == "." }) return null
    return "web" + path
}

internal fun vendorContentType(path: String): String? =
    when (path.substringAfterLast('.', "").lowercase()) {
        "js", "mjs" -> "text/javascript; charset=UTF-8"
        "css" -> "text/css; charset=UTF-8"
        "json" -> "application/json; charset=UTF-8"
        "txt", "md" -> "text/plain; charset=UTF-8"
        else -> null
    }

/** State illustrations (`assets/web/app/img`), one route each. */
internal val ARTWORK_PATHS =
    listOf("shipwreck", "lighthouse", "empty-search", "empty-harbor", "empty-boat", "empty-calm").map { "/$it.svg" }

private suspend fun Reply.notFound() = send(404, "Page Not Found", "text/plain; charset=UTF-8")

private fun RequestContext.assetBytes(asset: String): ByteArray? =
    try {
        phone.appContext.assets
            .open(asset)
            .use { it.readBytes() }
    } catch (e: FileNotFoundException) {
        null
    }

/** Vendor text file: hashed chunk names, versioned entries; immutable cache. */
internal suspend fun RequestContext.handleVendorAsset(
    reply: Reply,
    path: String,
) {
    val asset = vendorAssetPath(path)
    val type = vendorContentType(path)
    val bytes = if (asset != null && type != null) assetBytes(asset) else null
    if (bytes == null || type == null) {
        reply.notFound()
        return
    }
    reply.send(200, bytes.toString(Charsets.UTF_8), type, IMMUTABLE)
}

/** State illustration (self-animating SVG); [path]: file under `app/img`. */
internal suspend fun RequestContext.handleArtwork(
    reply: Reply,
    path: String,
) {
    val bytes = assetBytes("web/app/img$path") ?: return reply.notFound()
    reply.send(200, bytes.toString(Charsets.UTF_8), "image/svg+xml; charset=UTF-8", ARTWORK_CACHE)
}

/** /fonts/ asset path; plain `.woff2` names only. */
internal fun fontAssetPath(path: String): String? = if (FONT_PATH.matches(path) && !path.contains("..")) "web/app$path" else null

/** Content-hashed font: immutable cache across app updates. */
internal suspend fun RequestContext.handleAppFont(
    reply: Reply,
    path: String,
) {
    val bytes = fontAssetPath(path)?.let { assetBytes(it) }
    if (bytes == null) {
        reply.notFound()
        return
    }
    reply.sendBytes(200, bytes, "font/woff2", mapOf("Cache-Control" to IMMUTABLE))
}

// SPA shell, CSS, ES modules: ?v= cache busting ([WebAssets.appVersion]), immutable max-age.
internal suspend fun RequestContext.handleAppShell(reply: Reply) {
    reply.send(200, WebShell.appPage(phone.settings.offeredServices()), "text/html; charset=UTF-8")
}

internal suspend fun RequestContext.handleAppCss(reply: Reply) {
    reply.send(200, WebAssets.appCss, "text/css; charset=UTF-8", IMMUTABLE)
}

private val MODULE_NAME = Regex("""/js/([A-Za-z0-9._-]+\.js)""")

/** ES module [path] (`/js/<name>.js`); imports carry the same `?v=`. */
internal suspend fun RequestContext.handleAppModule(
    reply: Reply,
    path: String,
) {
    val source = MODULE_NAME.matchEntire(path)?.let { WebAssets.module(it.groupValues[1]) }
    if (source == null) {
        reply.notFound()
        return
    }
    reply.send(200, source, "text/javascript; charset=UTF-8", IMMUTABLE)
}

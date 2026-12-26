package io.github.aedev.flow.bilibili

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Stream CDNs: hosts, required headers, mirror trust. */
object BilibiliCdn {
    private const val ORIGIN = "https://www.bilibili.com"

    private val CDN_HOSTS = listOf("akamaized.net", "bilivideo.com", "bilivideo.cn", "mountaintoys.cn")

    /** 403 unless Referer is bilibili.com. */
    fun headers(): Map<String, String> = mapOf("Origin" to ORIGIN, "Referer" to "$ORIGIN/")

    /** CDN header injection; other hosts untouched. */
    fun addHeaders(
        url: String,
        builder: okhttp3.Request.Builder,
    ) {
        if (isCdnUrl(url)) headers().forEach { (name, value) -> builder.header(name, value) }
    }

    /** Listed domain or subdomain; look-alikes refused. */
    fun isCdnHost(host: String): Boolean = CDN_HOSTS.any { host.equals(it, ignoreCase = true) || host.endsWith(".$it", ignoreCase = true) }

    fun isCdnUrl(url: String): Boolean = url.toHttpUrlOrNull()?.host?.let(::isCdnHost) == true

    /** M-CDN (PCDN) nodes `*.mcdn.bilivideo.cn`, `*.edge.mountaintoys.cn`: no HEAD, 403 for non-browser clients, short-lived signatures. */
    fun isMcdnUrl(url: String): Boolean = "mcdn.bilivideo" in url || "mountaintoys" in url || "os=mcdn" in url

    /** [primary] + [backups] without M-CDN; [primary] if all M-CDN. */
    fun stableUrls(
        primary: String,
        backups: List<String>,
    ): List<String> = (listOf(primary) + backups).filter { it.isNotEmpty() && !isMcdnUrl(it) }.distinct().ifEmpty { listOf(primary) }
}

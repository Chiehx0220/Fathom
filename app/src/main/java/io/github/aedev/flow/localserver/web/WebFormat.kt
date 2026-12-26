package io.github.aedev.flow.localserver.web

import io.github.aedev.flow.content.Image
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.model.isBilibiliServiceId
import io.github.aedev.flow.localserver.media.coverRoute

// Page formatting, escaping, thumbnails.
object WebFormat {
    /** Service display name. */
    @JvmStatic
    fun getServiceName(serviceId: Int): String {
        if (serviceId.isBilibiliServiceId) return "Bilibili"
        return if (serviceId == ServiceIds.YOUTUBE) "YouTube" else "Fathom"
    }

    private fun isUsableImageUrl(url: String?): Boolean = !url.isNullOrBlank()

    private fun normalizeImageUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.startsWith("//")) "https:$trimmed" else coverRoute(trimmed)
    }

    /** Largest image URL; "": no image. */
    @JvmStatic
    fun getThumbnailUrl(thumbnails: List<Image>): String {
        if (thumbnails.isNotEmpty()) {
            for (i in thumbnails.indices.reversed()) {
                val img = thumbnails[i]
                if (isUsableImageUrl(img.url)) {
                    return normalizeImageUrl(img.url)
                }
            }
        }
        return ""
    }

    @JvmStatic
    fun hasThumbnail(thumbnails: List<Image>): Boolean = thumbnails.any { isUsableImageUrl(it.url) }

    // URL-string image shape (items); list shape: StreamInfo/ChannelExtractor.
    @JvmStatic
    fun getThumbnailUrl(url: String?): String = url?.takeIf(::isUsableImageUrl)?.let(::normalizeImageUrl).orEmpty()

    /** Single-URL presence check. */
    @JvmStatic
    fun hasThumbnail(url: String?): Boolean = isUsableImageUrl(url)

    @JvmStatic
    fun encodeUrl(url: String?): String =
        try {
            java.net.URLEncoder.encode(url, "UTF-8")
        } catch (e: Exception) {
            url ?: ""
        }

    /** JSON string literal; `<`, `>`, `&` escaped (safe inside <script>). */
    @JvmStatic
    fun jsonString(text: String?): String {
        val sb = StringBuilder("\"")
        for (c in text.orEmpty()) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c == '<' || c == '>' || c == '&' || c == ' ' || c == ' ' || c < ' ' -> sb.append("\\u%04x".format(c.code))
                else -> sb.append(c)
            }
        }
        return sb.append('"').toString()
    }
}

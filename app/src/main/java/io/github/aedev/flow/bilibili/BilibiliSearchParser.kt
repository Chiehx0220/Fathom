/*
 * Ported from PipePipeExtractor (GPL-3.0), commit aef9726d5b1172213066f60bc338eb4278651d61:
 * services/bilibili/extractors/BilibiliStreamInfoItemExtractor.java (search video rows) and
 * BilibiliSearchResultChannelInfoItemExtractor.java (search user rows).
 * Copyright the PipePipeExtractor / NewPipeExtractor contributors.
 */
package io.github.aedev.flow.bilibili

internal object BilibiliSearchParser {
    fun toItem(item: SearchResponse.Item): BilibiliSearchItem? =
        when (item.type) {
            "video" -> video(item)
            "bili_user" -> user(item)
            "live_room" -> live(item)
            else -> null
        }

    private fun video(item: SearchResponse.Item): BilibiliSearchItem.Video? {
        val bvid = BilibiliSigning.bvidOf(item.bvid, item.aid) ?: return null
        return BilibiliSearchItem.Video(
            bvid = bvid,
            title = cleanTitle(item.title),
            thumbnailUrl = absolute(item.pic),
            durationSec = parseDuration(item.duration),
            viewCount = item.play,
            uploader = BilibiliUploader(item.mid, item.author, absolute(item.upic)),
            uploadTimeSec = item.pubdate,
            category = item.typename,
            tags =
                item.tag
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() },
        )
    }

    private fun user(item: SearchResponse.Item): BilibiliSearchItem.User? {
        if (item.mid <= 0) return null
        return BilibiliSearchItem.User(
            mid = item.mid,
            name = item.uname,
            avatarUrl = absolute(item.upic),
            description = item.usign,
            followerCount = item.fans,
            videoCount = item.videos,
        )
    }

    private fun live(item: SearchResponse.Item): BilibiliSearchItem.Live? {
        if (item.roomid <= 0) return null
        return BilibiliSearchItem.Live(
            BilibiliLiveItem(
                roomId = item.roomid,
                title = cleanTitle(item.title),
                coverUrl = absolute(item.userCover),
                uploaderName = item.uname,
                uploaderAvatarUrl = absolute(item.uface),
                viewerCount = item.online,
            ),
        )
    }

    /** Image URLs: "//i0.hdslb.com/...". */
    private fun absolute(url: String): String = if (url.startsWith("//")) "https:$url" else url.toHttps()

    /** Keyword highlight tags and HTML escapes removed. */
    fun cleanTitle(raw: String): String = raw.replace("<em class=\"keyword\">", "").replace("</em>", "").unescapeHtml()

    /** "3:25" or "1:02:03" (seconds from right); unreadable → 0. */
    fun parseDuration(text: String): Int {
        if (text.isBlank()) return 0
        return text.split(':').fold(0) { acc, part -> acc * 60 + (part.trim().toIntOrNull() ?: return 0) }
    }
}

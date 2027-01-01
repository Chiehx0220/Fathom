package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliRef

/** Bilibili web links. */
internal object LocalServerBilibili {
    val serviceId: Int get() = BILIBILI_SERVICE_ID

    fun videoUrl(id: String): String = BilibiliRef.ofVideoId(id)?.url ?: "https://www.bilibili.com/video/$id"

    fun channelUrl(mid: String): String = "https://space.bilibili.com/$mid"

    /** "https://www.bilibili.com/video/BV1xx?p=2" -> "BV1xx?p=2". */
    fun videoIdOf(url: String): String = BilibiliRef.Video.ofUrl(url)?.id ?: url
}

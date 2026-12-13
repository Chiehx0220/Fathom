package io.github.aedev.flow.data.backup

import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliRef

/** Bilibili side of [NewPipeSubscriptionCodec] (PipePipe `service_id: 5`). */
internal object NewPipeBilibili {
    const val SERVICE_ID = BILIBILI_SERVICE_ID

    fun url(channelId: String): String = "https://space.bilibili.com/${channelId.trim()}"

    fun ref(url: String): NewPipeChannelRef? = BilibiliRef.midOfLink(url)?.let(NewPipeChannelRef::Bilibili)
}

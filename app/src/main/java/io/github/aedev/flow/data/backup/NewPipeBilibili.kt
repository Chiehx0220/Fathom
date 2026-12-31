package io.github.aedev.flow.data.backup

import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.local.ChannelSubscription

/** Bilibili side of [NewPipeSubscriptionCodec] (PipePipe `service_id: 5`). */
internal object NewPipeBilibili {
    const val SERVICE_ID = BILIBILI_SERVICE_ID

    /** Uploader page; null for other services. */
    fun url(subscription: ChannelSubscription): String? = BilibiliRef.Uploader.ofId(subscription.channelId.trim())?.url

    fun ref(url: String): NewPipeChannelRef? = BilibiliRef.midOfLink(url)?.let(NewPipeChannelRef::Bilibili)
}

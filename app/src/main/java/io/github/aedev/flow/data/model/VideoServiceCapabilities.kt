package io.github.aedev.flow.data.model

import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.bilibili.serviceIdOfVideo
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.player.stream.serviceSupportsBulletComments

/** Owning service by id shape (legacy rows: 0; Bilibili ids never YouTube); [Video.serviceId] fallback. */
val Video.resolvedServiceId: Int
    get() = serviceIdOfVideo(id, serviceId)

val Video.isYouTube: Boolean
    get() = resolvedServiceId.isYouTubeServiceId

/** [Video.isYouTube] for resolved serviceId. */
val Int.isYouTubeServiceId: Boolean
    get() = this == ServiceIds.YOUTUBE

/** [BILIBILI_SERVICE_ID] owner. */
val Int.isBilibiliServiceId: Boolean
    get() = this == BILIBILI_SERVICE_ID

/** Channel page URL of a non-YouTube channel id; null for others. */
fun serviceChannelUrl(channelId: String): String? =
    if (BilibiliRef.Uploader.ofId(channelId) != null) "https://space.bilibili.com/$channelId" else null

val Video.isBilibili: Boolean
    get() = resolvedServiceId.isBilibiliServiceId

/** Bulk-comment capability ([serviceSupportsBulletComments]). */
val Video.supportsBulletComments: Boolean
    get() = serviceSupportsBulletComments(resolvedServiceId)

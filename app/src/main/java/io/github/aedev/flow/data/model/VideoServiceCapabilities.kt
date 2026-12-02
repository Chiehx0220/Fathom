package io.github.aedev.flow.data.model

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

/** Bulk-comment capability ([serviceSupportsBulletComments]). */
val Video.supportsBulletComments: Boolean
    get() = serviceSupportsBulletComments(resolvedServiceId)

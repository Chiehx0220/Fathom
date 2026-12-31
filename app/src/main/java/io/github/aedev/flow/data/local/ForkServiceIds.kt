package io.github.aedev.flow.data.local

import io.github.aedev.flow.bilibili.serviceIdOfChannel
import io.github.aedev.flow.bilibili.serviceIdOfVideo

// Service id by id shape; stored rows carry none.

val VideoHistoryEntry.serviceId: Int get() = serviceIdOfVideo(videoId)

val LikedVideoInfo.serviceId: Int get() = serviceIdOfVideo(videoId)

val ChannelSubscription.serviceId: Int get() = serviceIdOfChannel(channelId)

/** Legacy fork like record: `...|isMusic|serviceId` suffix, dropped. */
internal fun List<String>.withoutServiceSuffix(minimumParts: Int): List<String> {
    val hasSuffix = size > minimumParts + 1 && last().toIntOrNull() != null && this[lastIndex - 1] in setOf("true", "false")
    return if (hasSuffix) dropLast(1) else this
}

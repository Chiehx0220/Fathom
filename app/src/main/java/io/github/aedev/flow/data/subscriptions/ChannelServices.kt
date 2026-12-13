package io.github.aedev.flow.data.subscriptions

import io.github.aedev.flow.data.innertube.ChannelLabel
import io.github.aedev.flow.data.local.ChannelSubscription
import io.github.aedev.flow.data.model.isYouTubeServiceId

/** Per-channel service routing; absent id = YouTube. [labelByChannel]: non-YouTube name + avatar. */
data class ChannelServices(
    val idByChannel: Map<String, Int> = emptyMap(),
    val labelByChannel: Map<String, ChannelLabel> = emptyMap(),
) {
    /** [all] (distinct) split into YouTube and other services. */
    fun partition(channelIds: List<String>): Partition {
        val all = channelIds.distinct()
        val other = all.filter { idByChannel[it]?.isYouTubeServiceId == false }
        return Partition(all, all - other.toSet(), other)
    }

    class Partition(
        val all: List<String>,
        val youTube: List<String>,
        val other: List<String>,
    )

    companion object {
        val NONE = ChannelServices()

        fun of(subscriptions: List<ChannelSubscription>) =
            ChannelServices(
                idByChannel = subscriptions.associate { it.channelId to it.serviceId },
                labelByChannel =
                    subscriptions
                        .filter { !it.serviceId.isYouTubeServiceId }
                        .associate { it.channelId to ChannelLabel(it.channelName, it.channelThumbnail) },
            )
    }
}

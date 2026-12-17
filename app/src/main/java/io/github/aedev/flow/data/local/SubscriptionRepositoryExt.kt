package io.github.aedev.flow.data.local

import kotlinx.coroutines.flow.first

/** Subscribe or refresh display info; subscribedAt, lastVideoId, notification state preserved. */
suspend fun SubscriptionRepository.subscribeOrUpdateInfo(
    channelId: String,
    channelName: String,
    channelThumbnail: String,
) {
    val existing = getSubscription(channelId).first()
    subscribe(
        existing?.copy(channelName = channelName, channelThumbnail = channelThumbnail)
            ?: ChannelSubscription(channelId, channelName, channelThumbnail),
    )
}

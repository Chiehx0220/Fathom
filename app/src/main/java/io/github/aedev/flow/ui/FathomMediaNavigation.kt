package io.github.aedev.flow.ui

import io.github.aedev.flow.ui.components.layout.navigation.MediaNavigator

/** [channelArg] channel, else active video's (stale or blank player id). */
internal fun MediaNavigator.openChannelOrActive(
    channelArg: String,
    activeChannelId: String?,
) = openChannel(channelArg.takeIf { it.isNotBlank() } ?: activeChannelId.orEmpty())

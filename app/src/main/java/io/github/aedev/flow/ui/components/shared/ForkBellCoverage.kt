package io.github.aedev.flow.ui.components.shared

import io.github.aedev.flow.bilibili.serviceIdOfChannel
import io.github.aedev.flow.data.model.isYouTubeServiceId

/** Shorts/live bell options: YouTube only (others: upload check). */
internal fun bellHasKinds(channelId: String): Boolean = serviceIdOfChannel(channelId).isYouTubeServiceId

package io.github.aedev.flow.ui.screens.home.chips

import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.isYouTube
import io.github.aedev.flow.utils.ThumbnailUrlResolver

/** High-quality YouTube cover; other services unchanged. */
internal fun Video.withHighQualityThumbnail(): Video =
    if (isYouTube) copy(thumbnailUrl = ThumbnailUrlResolver.buildHighQualityYoutubeThumbnail(id)) else this

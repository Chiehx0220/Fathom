package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.player.stream.model.AudioStream
import io.github.aedev.flow.player.stream.model.VideoStream

internal class ListPage(
    val items: List<InfoItem>,
    val next: Page?,
) {
    companion object {
        val END = ListPage(emptyList(), null)
    }
}

/** Channel page info; nullable image urls. */
class ChannelHeader(
    val name: String,
    val url: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val subscriberCount: Long,
    val description: String,
)

internal class ChannelPage(
    val header: ChannelHeader,
    val items: List<InfoItem>,
    val next: Page?,
)

class PlaylistHeader(
    val name: String,
    val url: String,
    val uploaderName: String,
    val streamCount: Long,
)

internal class PlaylistPage(
    val header: PlaylistHeader,
    val items: List<InfoItem>,
    val next: Page?,
)

/** Stream lists for proxy and DASH manifest. */
internal interface StreamLists {
    val length: Long
    val videoStreams: List<VideoStream>
    val videoOnlyStreams: List<VideoStream>
    val audioStreams: List<AudioStream>
    val hlsUrl: String?
}

internal class InfoStreams(
    private val info: StreamInfo,
) : StreamLists {
    override val length: Long get() = info.duration
    override val videoStreams: List<VideoStream> get() = info.videoStreams.orEmpty()
    override val videoOnlyStreams: List<VideoStream> get() = info.videoOnlyStreams.orEmpty()
    override val audioStreams: List<AudioStream> get() = info.audioStreams.orEmpty()
    override val hlsUrl: String? get() = info.hlsUrl
}

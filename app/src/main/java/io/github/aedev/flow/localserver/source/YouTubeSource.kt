package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.BlockDto
import io.github.aedev.flow.localserver.phone.PhoneData
import io.github.aedev.flow.localserver.phone.blockDtoOf
import io.github.aedev.flow.localserver.phone.networkLabel
import io.github.aedev.flow.player.stream.InnerTubeVideoStreamExtractor
import io.github.aedev.flow.utils.youtubeVideoIdFromUrl
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** InnerTube YouTube. */
internal class YouTubeSource(
    private val phone: PhoneData,
) : ServiceSource {
    private val context = phone.appContext

    override suspend fun search(
        query: String,
        nextPage: Page?,
    ) = LocalServerYouTubeSearch.search(query, nextPage)

    override suspend fun channel(
        channelUrl: String,
        nextPage: Page?,
    ) = LocalServerYouTubeChannel.videos(channelUrl, nextPage)

    override suspend fun playlist(
        playlistUrl: String,
        nextPage: Page?,
    ) = LocalServerYouTubePlaylist.page(context, playlistUrl, nextPage)

    override suspend fun streamInfo(mediaUrl: String) = LocalServerYouTubeInfo.streamInfo(context, videoIdOf(mediaUrl))

    override suspend fun watchInfo(mediaUrl: String): StreamInfo =
        coroutineScope {
            val related = async { LocalServerYouTubeRelated.page(phone, videoIdOf(mediaUrl), null) }
            streamInfo(mediaUrl).also {
                it.relatedItems = related.await().items
                it.relatedNextPage = related.await().next
            }
        }

    override suspend fun related(
        videoUrl: String,
        nextPage: Page,
    ) = LocalServerYouTubeRelated.page(phone, videoIdOf(videoUrl), nextPage)

    override suspend fun streams(
        mediaUrl: String,
        fresh: Boolean,
    ): StreamLists {
        val videoId = videoIdOf(mediaUrl)
        if (fresh) LocalServerYouTubeStreams.invalidate(videoId)
        return YouTubeStreamLists(LocalServerYouTubeStreams.extractionFor(videoId))
    }

    override fun playbackBlock(
        mediaUrl: String,
        failure: Throwable?,
    ): BlockDto? {
        val videoId = videoIdOf(mediaUrl).takeIf(LocalServerYouTubeStreams::hasFailed) ?: return null
        return blockDtoOf(
            InnerTubeVideoStreamExtractor.blockOf(videoId),
            InnerTubeVideoStreamExtractor.refusalOf(videoId),
            InnerTubeVideoStreamExtractor.isGone(videoId),
        ) { networkLabel(context) }
    }

    override fun forgetFailedPlayback(mediaUrl: String) = LocalServerYouTubeStreams.forgetFailure(videoIdOf(mediaUrl))

    private fun videoIdOf(mediaUrl: String) = youtubeVideoIdFromUrl(mediaUrl) ?: LocalServerMedia.getVideoId(mediaUrl)
}

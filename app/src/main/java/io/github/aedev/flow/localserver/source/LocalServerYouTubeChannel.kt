package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.innertube.YouTube
import io.github.aedev.flow.innertube.pages.channel.ChannelTabContent
import io.github.aedev.flow.innertube.pages.channel.ChannelTabKind
import io.github.aedev.flow.innertube.pages.renderer.FeedItem
import io.github.aedev.flow.innertube.pages.renderer.FeedItemOwner
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.pageOrEnd
import io.github.aedev.flow.localserver.phone.currentFeedExclusions
import io.github.aedev.flow.localserver.phone.withoutMembersOnly
import io.github.aedev.flow.ui.youtubeChannelBrowseId
import io.github.aedev.flow.ui.youtubeChannelUrl

/** InnerTube Videos tab; continuation `yt:u:<token>`, owner in id/ids. */
internal object LocalServerYouTubeChannel {
    private const val MORE = "yt:u:"
    private const val MAX_THIN_READS = 4

    /** Read-on past pages emptied by filtering. */
    suspend fun videos(
        channelUrl: String,
        nextPage: Page?,
    ): ChannelPage =
        pageOrEnd("InnerTube channel", nextPage, { ChannelPage(header(ownerOf(it), channelUrl), emptyList(), null) }) {
            var page = load(channelUrl, nextPage)
            var reads = 1
            while (page.items.isEmpty() && page.next != null && reads++ < MAX_THIN_READS) page = load(channelUrl, page.next)
            page
        }

    private suspend fun load(
        channelUrl: String,
        nextPage: Page?,
    ): ChannelPage {
        if (nextPage != null) {
            val owner = ownerOf(nextPage)
            val content =
                YouTube
                    .channelTabContinuation(
                        nextPage.url.orEmpty().removePrefix(MORE),
                        owner,
                        ChannelTabKind.Videos,
                    ).getOrThrow()
            return ChannelPage(
                header(owner, channelUrl, subscribersOf(nextPage)),
                itemsOf(content, channelUrl),
                nextOf(content, owner, subscribersOf(nextPage)),
            )
        }

        val browseId =
            youtubeChannelBrowseId(channelUrl)
                ?: YouTube
                    .resolveChannelId(
                        requireNotNull(youtubeChannelUrl(channelUrl)) { "Not a YouTube channel: $channelUrl" },
                    ).getOrThrow()
        val landing = YouTube.channel(browseId).getOrThrow()
        val owner =
            FeedItemOwner(
                id = landing.header.id.ifBlank { browseId },
                name = landing.header.title,
                avatarUrl = landing.header.avatarUrl,
            )
        val header =
            ChannelHeader(
                name = landing.header.title,
                url = channelUrlOf(owner.id, channelUrl),
                avatarUrl = landing.header.avatarUrl.takeIf { it.isNotBlank() },
                bannerUrl = landing.header.bannerUrl?.takeIf { it.isNotBlank() },
                subscriberCount = landing.header.subscriberCount ?: -1,
                description = landing.header.description.orEmpty(),
            )
        val content =
            landing.initialTab?.takeIf { it.kind == ChannelTabKind.Videos }
                ?: landing.tabs.firstOrNull { it.kind == ChannelTabKind.Videos }?.let { tab ->
                    val params = tab.params ?: ChannelTabKind.Videos.defaultParams.orEmpty()
                    YouTube.channelTab(browseId, params, owner, ChannelTabKind.Videos).getOrThrow()
                }
                ?: return ChannelPage(header, emptyList(), null)

        return ChannelPage(header, itemsOf(content, channelUrl), nextOf(content, owner, header.subscriberCount))
    }

    private suspend fun itemsOf(
        content: ChannelTabContent,
        channelUrl: String,
    ): List<InfoItem> {
        val items =
            content.items
                .filterIsInstance<FeedItem.VideoItem>()
                .map { it.video }
                .withoutMembersOnly(currentFeedExclusions())
                .map { it.toStreamInfoItem(ServiceIds.YOUTUBE) as InfoItem }
        LocalServerMedia.backfillUploaderUrl(items, channelUrl)
        return items
    }

    private fun nextOf(
        content: ChannelTabContent,
        owner: FeedItemOwner,
        subscribers: Long,
    ): Page? =
        content.continuation?.let {
            Page(MORE + it, owner.id, listOf(owner.name, owner.avatarUrl, subscribers.toString()), null, null)
        }

    private fun subscribersOf(page: Page): Long = page.ids?.getOrNull(2)?.toLongOrNull() ?: -1

    private fun ownerOf(page: Page): FeedItemOwner =
        FeedItemOwner(
            id = page.id.orEmpty(),
            name = page.ids?.getOrNull(0).orEmpty(),
            avatarUrl = page.ids?.getOrNull(1).orEmpty(),
        )

    /** Headerless continuation: carried owner and count. */
    private fun header(
        owner: FeedItemOwner,
        channelUrl: String,
        subscribers: Long = -1,
    ) = ChannelHeader(
        name = owner.name,
        url = channelUrlOf(owner.id, channelUrl),
        avatarUrl = owner.avatarUrl.takeIf { it.isNotBlank() },
        bannerUrl = null,
        subscriberCount = subscribers,
        description = "",
    )

    private fun channelUrlOf(
        id: String,
        fallback: String,
    ) = if (id.startsWith("UC")) "https://www.youtube.com/channel/$id" else fallback
}

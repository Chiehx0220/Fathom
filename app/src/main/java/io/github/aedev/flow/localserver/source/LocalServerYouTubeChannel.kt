package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.innertube.YouTube
import io.github.aedev.flow.innertube.pages.channel.ChannelTabContent
import io.github.aedev.flow.innertube.pages.channel.ChannelTabKind
import io.github.aedev.flow.innertube.pages.renderer.FeedItem
import io.github.aedev.flow.innertube.pages.renderer.FeedItemOwner
import io.github.aedev.flow.localserver.loggedOrElse
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.currentFeedExclusions
import io.github.aedev.flow.localserver.phone.withoutMembersOnly
import io.github.aedev.flow.ui.youtubeChannelBrowseId
import io.github.aedev.flow.ui.youtubeChannelUrl

/** InnerTube Videos tab; continuation `yt:u:<token>` (owner in id/ids); unprefixed: extractor. */
internal object LocalServerYouTubeChannel {
    private const val MORE = "yt:u:"
    private const val YOUTUBE = 0
    private const val MAX_THIN_READS = 4

    /** Own continuation (not forwarded to extractor). */
    fun owns(page: Page?): Boolean = page?.url?.startsWith(MORE) == true

    /** Videos page; null: extractor fallback. */
    suspend fun videos(
        channelUrl: String,
        tab: String,
        sort: String?,
        nextPage: Page?,
    ): ChannelPage? {
        if (tab != "videos" || sort != null) return null
        if (nextPage != null && !owns(nextPage)) return null
        // Continuation failure: end; first-page failure: extractor.
        return loggedOrElse(
            "InnerTube channel",
            { nextPage?.takeIf { owns(it) }?.let { ChannelPage(header(ownerOf(it), channelUrl), emptyList(), null) } },
        ) { loadNonEmpty(channelUrl, nextPage) }
    }

    /** Read-on past pages emptied by filtering. */
    private suspend fun loadNonEmpty(
        channelUrl: String,
        nextPage: Page?,
    ): ChannelPage? {
        var page = load(channelUrl, nextPage)
        var reads = 1
        while (page != null && page.items.isEmpty() && page.next != null && reads < MAX_THIN_READS) {
            page = load(channelUrl, page.next) ?: return page
            reads++
        }
        return page
    }

    private suspend fun load(
        channelUrl: String,
        nextPage: Page?,
    ): ChannelPage? {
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
                ?: YouTube.resolveChannelId(youtubeChannelUrl(channelUrl) ?: return null).getOrThrow()
        val landing = YouTube.channel(browseId).getOrThrow()
        val owner =
            FeedItemOwner(
                id = landing.header.id.ifBlank { browseId },
                name = landing.header.title,
                avatarUrl = landing.header.avatarUrl,
            )
        val content =
            landing.initialTab?.takeIf { it.kind == ChannelTabKind.Videos }
                ?: landing.tabs.firstOrNull { it.kind == ChannelTabKind.Videos }?.let { tab ->
                    val params = tab.params ?: ChannelTabKind.Videos.defaultParams ?: return null
                    YouTube.channelTab(browseId, params, owner, ChannelTabKind.Videos).getOrThrow()
                }
                ?: return null

        val header =
            ChannelHeader(
                name = landing.header.title,
                url = channelUrlOf(owner.id, channelUrl),
                avatarUrl = landing.header.avatarUrl.takeIf { it.isNotBlank() },
                bannerUrl = landing.header.bannerUrl?.takeIf { it.isNotBlank() },
                subscriberCount = landing.header.subscriberCount ?: -1,
                description = landing.header.description.orEmpty(),
            )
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
                .map { it.toStreamInfoItem(YOUTUBE) as InfoItem }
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

package io.github.aedev.flow.localserver

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.data.recommendation.InteractionType
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// `/api/v1/...` handlers.

internal fun RequestContext.handleApiSearch(params: Query): SearchResult {
    val serviceId = getServiceId(params)
    val query = params.required("q")
    val nextPage = params.page("nextPage")
    if (nextPage == null) dbHelper.addSearchQuery(query)
    val page = source.search(serviceId, query, nextPage)
    return dbHelper.searchVisible(page.items).toSearchResult(page.next)
}

internal fun RequestContext.handleApiHome(params: Query): SearchResult {
    val serviceId = getServiceId(params)
    val nextPage = params.page("nextPage")
    val items: List<InfoItem>
    val next: Page?
    if (serviceId != LocalServerMedia.SERVICE_YOUTUBE) {
        val page = source.home(serviceId, nextPage)
        items = page.items
        next = page.next
    } else {
        // fetchTrendingItems(): unpaginated.
        items = source.trending(serviceId)
        next = null
    }
    return dbHelper.homeVisible(items).toSearchResult(next)
}

// Ranked home (YouTube: FlowNeuro); `more=1`: next discovery round; `hasMore` replaces nextPage.
internal fun RequestContext.handleApiRecommendations(params: Query): SearchResult {
    val serviceId = getServiceId(params)
    val nextPage = params.page("nextPage")
    val loadMore = params.flag("more")
    var items: List<InfoItem>
    var alreadyRanked = false
    var hasMore = false
    if (serviceId != LocalServerMedia.SERVICE_YOUTUBE) {
        // Unranked source: ranked below, nextPage for `more`.
        val page = source.home(serviceId, nextPage)
        items = page.items
        hasMore = page.next != null
    } else if (loadMore) {
        val (feedItems, more) = dbHelper.continueDiscoveryFeed(serviceId)
        items = feedItems
        alreadyRanked = true
        hasMore = more
    } else {
        // Trending, discovery, subscriptions, ranked; later rounds: continueDiscoveryFeed().
        val (feedItems, more) = dbHelper.buildAndRankHomeFeed(serviceId)
        items = feedItems
        alreadyRanked = true
        hasMore = more
    }
    val filtered = dbHelper.homeVisible(items)
    val ranked = if (alreadyRanked) filtered else dbHelper.rankWithFlowNeuro(filtered)
    return ranked.toSearchResult(null, hasMore)
}

internal fun RequestContext.handleApiChannel(params: Query): ChannelPageDto {
    val serviceId = getServiceId(params)
    val channelUrl = params.required("id")
    val tab = params["tab"] ?: "videos"
    // YoutubeChannelTabLinkHandlerFactory SORT_* literals; YouTube videos tab only.
    val sort = params["sort"]?.takeIf { it.isNotBlank() }
    val nextPage = params.page("nextPage")
    val channel = source.channel(serviceId, channelUrl, tab, sort, nextPage)
    val isSubscribed = dbHelper.isSubscribed(channel.header.url)
    val header = channel.header.toDto(isSubscribed, isSubscribed && dbHelper.isNotifying(channel.header.url))
    return ChannelPageDto(header, dbHelper.channelVisible(channel.items).toCards(), channel.next.token())
}

internal fun RequestContext.handleApiVideo(params: Query): VideoDetail {
    val serviceId = getServiceId(params)
    val videoUrl = params.required("id")
    if (params.bool("retry") == true) source.forgetFailedPlayback(serviceId, videoUrl)
    val info = source.watchInfoOrBlocked(serviceId, videoUrl)
    val thumbUrl =
        info.thumbnails
            .lastOrNull()
            ?.url
            .orEmpty()
    val uploaderAvatarUrl = info.uploaderAvatars.takeIf { it.isNotEmpty() }?.let { WebFormat.getThumbnailUrl(it) }
    dbHelper.saveToHistory(info.name, info.url, info.uploaderName, thumbUrl, serviceId, info.uploaderUrl, uploaderAvatarUrl)
    // FlowNeuro click, best-effort.
    dbHelper.reportFlowNeuroInteraction(info, InteractionType.CLICK)
    return info.toDetail(serviceId, dbHelper.suggestionVisible(info.relatedItems))
}

internal fun RequestContext.handleApiRelated(params: Query): RelatedDto {
    val serviceId = getServiceId(params)
    val videoUrl = params.required("id")
    val nextPage = params.page("nextPage") ?: throw BadRequestException("Missing or invalid 'nextPage' parameter")
    val page = source.related(serviceId, videoUrl, nextPage)
    return RelatedDto(dbHelper.suggestionVisible(page.items).toRelatedCards(), page.next.token())
}

internal fun RequestContext.handleApiComments(params: Query): CommentsDto {
    val serviceId = getServiceId(params)
    val videoUrl = params.required("id")
    val nextPage = params.page("nextPage")
    val page = source.comments(serviceId, videoUrl, nextPage)
    if (page.disabled) {
        return CommentsDto(emptyList(), JsonNull, commentsDisabled = true)
    }
    return CommentsDto(page.items.map { it.toDto() }, page.next.token()?.let(::JsonPrimitive), commentsDisabled = false)
}

internal fun RequestContext.handleApiWatchProgress(params: Query): Status {
    val videoUrl = params.required("id")
    val positionSeconds =
        params.int("positionSeconds") ?: throw BadRequestException("Missing or invalid 'positionSeconds' parameter")
    val durationSeconds = params.int("durationSeconds") ?: 0
    dbHelper.updateWatchPosition(videoUrl, positionSeconds * 1000L, durationSeconds * 1000L)

    // FlowNeuro WATCHED signal, best-effort; no serviceId → no-op.
    val serviceId = params.int("serviceId")
    if (serviceId != null) {
        try {
            val info = source.streamInfo(serviceId, videoUrl)
            dbHelper.reportFlowNeuroInteraction(info, InteractionType.WATCHED, watchedFraction(positionSeconds, durationSeconds))
        } catch (e: Exception) {
            serverLog("FlowNeuro watch-signal error: " + e.message)
        }
    }

    return Status("ok")
}

internal fun RequestContext.handleApiResume(params: Query) = ResumeDto(dbHelper.resumePosition(params.required("id")))

private fun watchedFraction(
    positionSeconds: Int,
    durationSeconds: Int,
) = if (durationSeconds > 0) (positionSeconds.toFloat() / durationSeconds).coerceIn(0f, 1f) else 0f

internal fun RequestContext.handleApiHistory() = Listing(dbHelper.historyCards())

internal fun RequestContext.handleApiContinue() = Listing(dbHelper.continueCards())

// Library: subscriptions, bookmarked playlists, watch later.
internal fun RequestContext.handleApiLibrary(): LibraryDto =
    LibraryDto(
        dbHelper.subscriptions().toCards(),
        dbHelper.bookmarkedPlaylists().toCards(),
        dbHelper.watchLaterItems().toCards(),
        dbHelper.userPlaylists().map { it.toCard() },
    )

// Subscription feed: newest uploads, one request per channel.
internal fun RequestContext.handleApiFeed(params: Query): SearchResult {
    val items = dbHelper.subscriptionVisible(subscriptionFeed(groupSubscriptions(params["group"])))
    return items.toSearchResult(null)
}

internal fun RequestContext.handleApiPlaylist(params: Query): PlaylistPageDto {
    val serviceId = getServiceId(params)
    val playlistUrl = params.required("id")
    val nextPage = params.page("nextPage")
    val playlist = source.playlist(serviceId, playlistUrl, nextPage)
    // -1: count absent.
    val header =
        PlaylistHeaderDto(
            playlist.header.url,
            playlist.header.name,
            playlist.header.uploaderName,
            playlist.header.streamCount.coerceAtLeast(-1),
            dbHelper.isPlaylistBookmarked(playlistUrl),
        )
    return PlaylistPageDto(header, playlist.items.toCards(), playlist.next.token())
}

// Watch-screen button state: subscribed/blocked, saved/liked/disliked.
internal fun RequestContext.handleApiState(params: Query): ButtonState {
    val videoUrl = params["id"].orEmpty()
    val channelUrl = params["channel"].orEmpty()
    val like = if (videoUrl.isEmpty()) null else dbHelper.likeState(videoUrl)
    return ButtonState(
        subscribed = channelUrl.isNotEmpty() && dbHelper.isSubscribed(channelUrl),
        notify = channelUrl.isNotEmpty() && dbHelper.isNotifying(channelUrl),
        blocked = channelUrl.isNotEmpty() && dbHelper.isChannelBlocked(channelUrl),
        watchLater = videoUrl.isNotEmpty() && dbHelper.isWatchLater(videoUrl),
        like = like.orJsonNull(),
    )
}

// SponsorBlock segments (s): skip button, seek-bar marks; YouTube only.
internal fun RequestContext.handleApiSponsor(params: Query): SponsorSegments {
    val serviceId = getServiceId(params)
    val videoUrl = params["id"].orEmpty()
    val segments = mutableListOf<SponsorSegment>()
    if (serviceId == LocalServerMedia.SERVICE_YOUTUBE && videoUrl.isNotEmpty()) {
        try {
            val actions = sponsorActions()
            for (segment in source.sponsorSegments(LocalServerMedia.getVideoId(videoUrl))) {
                val label =
                    when (segment.category) {
                        "sponsor" -> "sponsor"
                        "intro" -> "intro"
                        "outro" -> "outro"
                        "interaction" -> "reminder"
                        "selfpromo" -> "self-promotion"
                        "music_offtopic" -> "non-music part"
                        else -> null
                    } ?: continue
                val action = (actions[segment.category] ?: continue).webAction() ?: continue
                segments += SponsorSegment(segment.startMs / 1000.0, segment.endMs / 1000.0, segment.category, label, action)
            }
        } catch (e: Exception) {
            serverLog("SponsorBlock error: " + e.message)
        }
    }
    return SponsorSegments(segments)
}

// Shared phone settings; query params persisted first.
internal fun RequestContext.handleApiSettings(params: Query): JsonObject {
    PhoneToggle.entries.forEach { toggle -> params.bool(toggle.key)?.let { dbHelper.setToggle(toggle, it) } }
    PhoneChoice.entries.forEach { choice -> params[choice.key]?.let { dbHelper.setChoice(choice, it) } }
    params.bool("deepFlow")?.let(dbHelper::setDeepFlow)
    return dbHelper.settingsJson()
}

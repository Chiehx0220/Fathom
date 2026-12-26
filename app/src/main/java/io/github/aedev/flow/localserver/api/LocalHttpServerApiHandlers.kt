package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.data.recommendation.InteractionType
import io.github.aedev.flow.localserver.http.BadRequestException
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.HomePhase
import io.github.aedev.flow.localserver.phone.PhoneChoice
import io.github.aedev.flow.localserver.phone.PhoneHome
import io.github.aedev.flow.localserver.phone.PhoneToggle
import io.github.aedev.flow.localserver.phone.addSearchQuery
import io.github.aedev.flow.localserver.phone.applyPhoneHome
import io.github.aedev.flow.localserver.phone.applyWatchPreferences
import io.github.aedev.flow.localserver.phone.bookmarkedPlaylists
import io.github.aedev.flow.localserver.phone.channelVisible
import io.github.aedev.flow.localserver.phone.continueCards
import io.github.aedev.flow.localserver.phone.deepFlow
import io.github.aedev.flow.localserver.phone.historyCards
import io.github.aedev.flow.localserver.phone.homeVisible
import io.github.aedev.flow.localserver.phone.isChannelBlocked
import io.github.aedev.flow.localserver.phone.isNotifying
import io.github.aedev.flow.localserver.phone.isPlaylistBookmarked
import io.github.aedev.flow.localserver.phone.isSubscribed
import io.github.aedev.flow.localserver.phone.isWatchLater
import io.github.aedev.flow.localserver.phone.likeState
import io.github.aedev.flow.localserver.phone.phoneHome
import io.github.aedev.flow.localserver.phone.recordHomeImpressions
import io.github.aedev.flow.localserver.phone.recordSearch
import io.github.aedev.flow.localserver.phone.recordSponsorSkip
import io.github.aedev.flow.localserver.phone.reportFlowNeuroInteraction
import io.github.aedev.flow.localserver.phone.resumePosition
import io.github.aedev.flow.localserver.phone.saveToHistory
import io.github.aedev.flow.localserver.phone.searchVisible
import io.github.aedev.flow.localserver.phone.setChoice
import io.github.aedev.flow.localserver.phone.setDeepFlow
import io.github.aedev.flow.localserver.phone.setToggle
import io.github.aedev.flow.localserver.phone.settingsJson
import io.github.aedev.flow.localserver.phone.sponsorActions
import io.github.aedev.flow.localserver.phone.subscriptionFeed
import io.github.aedev.flow.localserver.phone.subscriptions
import io.github.aedev.flow.localserver.phone.suggestionVisible
import io.github.aedev.flow.localserver.phone.toCard
import io.github.aedev.flow.localserver.phone.trackWatch
import io.github.aedev.flow.localserver.phone.updateWatchPosition
import io.github.aedev.flow.localserver.phone.uploaderAvatarUrl
import io.github.aedev.flow.localserver.phone.userPlaylists
import io.github.aedev.flow.localserver.phone.watchInfoOrBlocked
import io.github.aedev.flow.localserver.phone.watchLaterItems
import io.github.aedev.flow.localserver.phone.watchSessions
import io.github.aedev.flow.localserver.phone.webAction
import io.github.aedev.flow.localserver.serverLog
import io.github.aedev.flow.localserver.source.related
import io.github.aedev.flow.localserver.web.WebFormat
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// `/api/v1/...` handlers.

internal fun RequestContext.handleApiSearch(params: Query): SearchResult {
    val serviceId = getServiceId(params)
    val query = params.required("q")
    val nextPage = params.page("nextPage")
    if (nextPage == null) {
        dbHelper.addSearchQuery(query)
        dbHelper.recordSearch(query)
    }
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

// Headless HomeViewModel feed; empty first page: source list.
internal fun RequestContext.handleApiRecommendations(params: Query): SearchResult {
    val serviceId = getServiceId(params)
    return servedRecommendations(serviceId, dbHelper.phoneHome(serviceId, params.flag("more")), params.flag("more"))
}

/** The viewer accepted the held feed. */
internal fun RequestContext.handleApiRecommendationsApply(params: Query): SearchResult {
    val serviceId = getServiceId(params)
    return servedRecommendations(serviceId, dbHelper.applyPhoneHome(serviceId), false)
}

private fun RequestContext.servedRecommendations(
    serviceId: Int,
    home: PhoneHome,
    loadMore: Boolean,
): SearchResult {
    if (home.phase == HomePhase.LOADING) return emptyList<InfoItem>().toSearchResult(null, false, kind = KIND_LOADING)
    val feed = dbHelper.homeVisible(home.items)
    if (feed.isNotEmpty() || loadMore) return feed.toSearchResult(null, feed.isNotEmpty(), rev = home.rev, pending = home.pending)
    // Engine settled empty: marked fallback list.
    val youtube = serviceId == LocalServerMedia.SERVICE_YOUTUBE
    val fallback = if (youtube) source.trending(serviceId) else source.home(serviceId, null).items
    return dbHelper.homeVisible(fallback).toSearchResult(null, false, kind = if (youtube) KIND_TRENDING else null)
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
    return info
        .toDetail(
            serviceId,
            dbHelper.suggestionVisible(info.relatedItems),
        ).also { dbHelper.applyWatchPreferences(it, info.category) }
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
    val videoId = LocalServerMedia.getVideoId(videoUrl)
    val event = params["event"]
    // "start": playback begins, session only.
    // No duration: live, recap only.
    if (event != "start" && durationSeconds > 0 && !watchSessions.isHeld(videoId)) {
        dbHelper.updateWatchPosition(videoUrl, positionSeconds * 1000L, durationSeconds * 1000L)
    }
    // No serviceId: history only.
    params.int("serviceId")?.let { serviceId ->
        trackWatch(serviceId, videoUrl, positionSeconds * 1000L, durationSeconds * 1000L)
        // `left`: page teardown.
        if (event == "end" || event == "left") watchSessions.end(videoId, interrupted = event == "left")
    }

    return Status("ok")
}

/** Viewport impressions; `ids` comma-separated. */
internal fun RequestContext.handleApiImpressions(params: Query): Status {
    val ids =
        params["ids"]
            .orEmpty()
            .split(',')
            .filter(String::isNotBlank)
            .take(MAX_IMPRESSION_IDS)
    dbHelper.recordHomeImpressions(params.int("serviceId") ?: 0, ids)
    return Status("ok")
}

private const val MAX_IMPRESSION_IDS = 60

internal fun RequestContext.handleApiResume(params: Query) = ResumeDto(dbHelper.resumePosition(params.required("id")))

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
internal fun RequestContext.handleApiFeed(params: Query): SearchResult = subscriptionFeed(params["group"]).toSearchResult(null)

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

internal fun RequestContext.handleApiSponsorSkipped(params: Query): Status {
    dbHelper.recordSponsorSkip(params.required("category"), (params.int("ms") ?: 0).coerceAtLeast(0).toLong())
    return SUCCESS
}

// Shared phone settings; query params persisted first.
internal fun RequestContext.handleApiSettings(params: Query): JsonObject {
    PhoneToggle.entries.forEach { toggle -> params.bool(toggle.key)?.let { dbHelper.setToggle(toggle, it) } }
    PhoneChoice.entries.forEach { choice -> params[choice.key]?.let { dbHelper.setChoice(choice, it) } }
    params.bool("deepFlow")?.let(dbHelper::setDeepFlow)
    return dbHelper.settingsJson()
}

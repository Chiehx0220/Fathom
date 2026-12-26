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
import io.github.aedev.flow.localserver.phone.phoneSide
import io.github.aedev.flow.localserver.phone.sponsorActions
import io.github.aedev.flow.localserver.phone.subscriptionFeed
import io.github.aedev.flow.localserver.phone.toCard
import io.github.aedev.flow.localserver.phone.trackWatch
import io.github.aedev.flow.localserver.phone.uploaderAvatarUrl
import io.github.aedev.flow.localserver.phone.watchInfoOrBlocked
import io.github.aedev.flow.localserver.phone.watchRelay
import io.github.aedev.flow.localserver.phone.watchSessions
import io.github.aedev.flow.localserver.phone.webAction
import io.github.aedev.flow.localserver.serverLog
import io.github.aedev.flow.localserver.source.related
import io.github.aedev.flow.localserver.web.WebFormat
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// `/api/v1/...` handlers.

internal suspend fun RequestContext.handleApiSearch(params: Query): SearchResult {
    val serviceId = getServiceId(params)
    val query = params.required("q")
    val nextPage = params.page("nextPage")
    if (nextPage == null) {
        phone.prefs.addSearchQuery(query)
        phone.activity.recordSearch(query)
    }
    val page = source.search(serviceId, query, nextPage)
    return phone.filters.searchVisible(page.items).toSearchResult(page.next)
}

internal suspend fun RequestContext.handleApiHome(params: Query): SearchResult {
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
    return phone.filters.homeVisible(items).toSearchResult(next)
}

// Headless HomeViewModel feed; empty first page: source list.
internal suspend fun RequestContext.handleApiRecommendations(params: Query): SearchResult {
    val serviceId = getServiceId(params)
    return servedRecommendations(serviceId, phone.home.phoneHome(serviceId, params.flag("more")), params.flag("more"))
}

/** The viewer accepted the held feed. */
internal suspend fun RequestContext.handleApiRecommendationsApply(params: Query): SearchResult {
    val serviceId = getServiceId(params)
    return servedRecommendations(serviceId, phone.home.applyPhoneHome(serviceId), false)
}

private suspend fun RequestContext.servedRecommendations(
    serviceId: Int,
    home: PhoneHome,
    loadMore: Boolean,
): SearchResult {
    if (home.phase == HomePhase.LOADING) return emptyList<InfoItem>().toSearchResult(null, false, kind = KIND_LOADING)
    val feed = phone.filters.homeVisible(home.items)
    if (feed.isNotEmpty() || loadMore) return feed.toSearchResult(null, feed.isNotEmpty(), rev = home.rev, pending = home.pending)
    // Engine settled empty: marked fallback list.
    val youtube = serviceId == LocalServerMedia.SERVICE_YOUTUBE
    val fallback = if (youtube) source.trending(serviceId) else source.home(serviceId, null).items
    return phone.filters.homeVisible(fallback).toSearchResult(null, false, kind = if (youtube) KIND_TRENDING else null)
}

internal suspend fun RequestContext.handleApiChannel(params: Query): ChannelPageDto {
    val serviceId = getServiceId(params)
    val channelUrl = params.required("id")
    val tab = params["tab"] ?: "videos"
    // YoutubeChannelTabLinkHandlerFactory SORT_* literals; YouTube videos tab only.
    val sort = params["sort"]?.takeIf { it.isNotBlank() }
    val nextPage = params.page("nextPage")
    val channel = source.channel(serviceId, channelUrl, tab, sort, nextPage)
    val isSubscribed = phone.subscriptions.isSubscribed(channel.header.url)
    val header = channel.header.toDto(isSubscribed, isSubscribed && phone.subscriptions.isNotifying(channel.header.url))
    return ChannelPageDto(header, phone.filters.channelVisible(channel.items).toCards(), channel.next.token())
}

internal suspend fun RequestContext.handleApiVideo(params: Query): VideoDetail {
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
    phone.history.saveToHistory(info.name, info.url, info.uploaderName, thumbUrl, serviceId, info.uploaderUrl, uploaderAvatarUrl)
    // FlowNeuro click, best-effort.
    phone.ranking.reportFlowNeuroInteraction(info, InteractionType.CLICK)
    return info
        .toDetail(
            serviceId,
            phone.filters.suggestionVisible(info.relatedItems),
        ).also { phone.playback.applyWatchPreferences(it, info.category) }
}

internal suspend fun RequestContext.handleApiRelated(params: Query): RelatedDto {
    val serviceId = getServiceId(params)
    val videoUrl = params.required("id")
    val nextPage = params.page("nextPage") ?: throw BadRequestException("Missing or invalid 'nextPage' parameter")
    val page = source.related(serviceId, videoUrl, nextPage)
    return RelatedDto(phone.filters.suggestionVisible(page.items).toRelatedCards(), page.next.token())
}

internal suspend fun RequestContext.handleApiComments(params: Query): CommentsDto {
    val serviceId = getServiceId(params)
    val videoUrl = params.required("id")
    val nextPage = params.page("nextPage")
    val page = source.comments(serviceId, videoUrl, nextPage)
    if (page.disabled) {
        return CommentsDto(emptyList(), JsonNull, commentsDisabled = true)
    }
    return CommentsDto(page.items.map { it.toDto() }, page.next.token()?.let(::JsonPrimitive), commentsDisabled = false)
}

internal suspend fun RequestContext.handleApiWatchProgress(params: Query): Status {
    val videoUrl = params.required("id")
    val positionSeconds =
        params.int("positionSeconds") ?: throw BadRequestException("Missing or invalid 'positionSeconds' parameter")
    val durationSeconds = params.int("durationSeconds") ?: 0
    val videoId = LocalServerMedia.getVideoId(videoUrl)
    val event = params["event"]
    // `left`: page teardown.
    val closing = event == "end" || event == "left"
    // "start": playback begins, session only.
    // No duration: live, recap only.
    val save = event != "start" && durationSeconds > 0 && !watchSessions.isHeld(videoId)
    val news =
        watchRelay.report(
            phone.history,
            params["view"].orEmpty(),
            videoUrl,
            positionSeconds * 1000L,
            durationSeconds * 1000L,
            closing,
            save,
        )
    // No serviceId: history only.
    params.int("serviceId")?.let { serviceId ->
        if (news) trackWatch(serviceId, videoUrl, positionSeconds * 1000L, durationSeconds * 1000L)
        if (closing) watchSessions.end(videoId, interrupted = event == "left")
    }

    return Status("ok")
}

/** Viewport impressions; `ids` comma-separated. */
internal suspend fun RequestContext.handleApiImpressions(params: Query): Status {
    val ids =
        params["ids"]
            .orEmpty()
            .split(',')
            .filter(String::isNotBlank)
            .take(MAX_IMPRESSION_IDS)
    phone.home.recordHomeImpressions(params.int("serviceId") ?: 0, ids)
    return Status("ok")
}

private const val MAX_IMPRESSION_IDS = 60

/** `view`, `since`: relay participant; `take`: it starts playing, the phone yields. */
internal suspend fun RequestContext.handleApiResume(params: Query): ResumeDto {
    val url = params.required("id")
    val view = params["view"].orEmpty()
    phoneSide.answerPage(url, take = params.flag("take"))
    val pickup = watchRelay.pickUp(phone.history, view, url, params["since"]?.toLongOrNull())
    return ResumeDto(pickup.positionMs, pickup.elsewhere, pickup.atMs.takeIf { view.isNotEmpty() })
}

internal suspend fun RequestContext.handleApiHistory() = Listing(phone.history.historyCards())

internal suspend fun RequestContext.handleApiContinue() = Listing(phone.watching.continueCards())

// Library: subscriptions, bookmarked playlists, watch later.
internal suspend fun RequestContext.handleApiLibrary(): LibraryDto =
    LibraryDto(
        phone.subscriptions.all().toCards(),
        phone.library.bookmarkedPlaylists().toCards(),
        phone.library.watchLaterItems().toCards(),
        phone.playlists.userPlaylists().map { it.toCard() },
    )

// Subscription feed: newest uploads, one request per channel.
internal suspend fun RequestContext.handleApiFeed(params: Query): SearchResult = subscriptionFeed(params["group"]).toSearchResult(null)

internal suspend fun RequestContext.handleApiPlaylist(params: Query): PlaylistPageDto {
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
            phone.library.isPlaylistBookmarked(playlistUrl),
        )
    return PlaylistPageDto(header, playlist.items.toCards(), playlist.next.token())
}

// Watch-screen button state: subscribed/blocked, saved/liked/disliked.
internal suspend fun RequestContext.handleApiState(params: Query): ButtonState {
    val videoUrl = params["id"].orEmpty()
    val channelUrl = params["channel"].orEmpty()
    val like = if (videoUrl.isEmpty()) null else phone.library.likeState(videoUrl)
    return ButtonState(
        subscribed = channelUrl.isNotEmpty() && phone.subscriptions.isSubscribed(channelUrl),
        notify = channelUrl.isNotEmpty() && phone.subscriptions.isNotifying(channelUrl),
        blocked = channelUrl.isNotEmpty() && phone.subscriptions.isChannelBlocked(channelUrl),
        watchLater = videoUrl.isNotEmpty() && phone.library.isWatchLater(videoUrl),
        like = like.orJsonNull(),
    )
}

// SponsorBlock segments (s): skip button, seek-bar marks; YouTube only.
internal suspend fun RequestContext.handleApiSponsor(params: Query): SponsorSegments {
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
    phone.activity.recordSponsorSkip(params.required("category"), (params.int("ms") ?: 0).coerceAtLeast(0).toLong())
    return SUCCESS
}

// Shared phone settings; query params persisted first.
internal suspend fun RequestContext.handleApiSettings(params: Query): JsonObject {
    PhoneToggle.entries.forEach { toggle -> params.bool(toggle.key)?.let { phone.settings.setToggle(toggle, it) } }
    PhoneChoice.entries.forEach { choice -> params[choice.key]?.let { phone.settings.setChoice(choice, it) } }
    params.bool("deepFlow")?.let { phone.prefs.setDeepFlow(it) }
    return phone.settings.settingsJson()
}

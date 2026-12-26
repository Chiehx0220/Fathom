package io.github.aedev.flow.localserver.http

import io.github.aedev.flow.localserver.api.ApiJson
import io.github.aedev.flow.localserver.api.ErrorBody
import io.github.aedev.flow.localserver.api.handleApiChannel
import io.github.aedev.flow.localserver.api.handleApiComments
import io.github.aedev.flow.localserver.api.handleApiContinue
import io.github.aedev.flow.localserver.api.handleApiDownload
import io.github.aedev.flow.localserver.api.handleApiFeed
import io.github.aedev.flow.localserver.api.handleApiHistory
import io.github.aedev.flow.localserver.api.handleApiHome
import io.github.aedev.flow.localserver.api.handleApiImpressions
import io.github.aedev.flow.localserver.api.handleApiLibrary
import io.github.aedev.flow.localserver.api.handleApiLiked
import io.github.aedev.flow.localserver.api.handleApiMyList
import io.github.aedev.flow.localserver.api.handleApiPlaylist
import io.github.aedev.flow.localserver.api.handleApiPlaylists
import io.github.aedev.flow.localserver.api.handleApiRecommendations
import io.github.aedev.flow.localserver.api.handleApiRecommendationsApply
import io.github.aedev.flow.localserver.api.handleApiRelated
import io.github.aedev.flow.localserver.api.handleApiResume
import io.github.aedev.flow.localserver.api.handleApiSearch
import io.github.aedev.flow.localserver.api.handleApiSettings
import io.github.aedev.flow.localserver.api.handleApiSponsor
import io.github.aedev.flow.localserver.api.handleApiSponsorSkipped
import io.github.aedev.flow.localserver.api.handleApiState
import io.github.aedev.flow.localserver.api.handleApiVideo
import io.github.aedev.flow.localserver.api.handleApiWatchProgress
import io.github.aedev.flow.localserver.api.handleBlockChannelAction
import io.github.aedev.flow.localserver.api.handleCastDevices
import io.github.aedev.flow.localserver.api.handleCastStart
import io.github.aedev.flow.localserver.api.handleCastStop
import io.github.aedev.flow.localserver.api.handleDanmaku
import io.github.aedev.flow.localserver.api.handleHandoff
import io.github.aedev.flow.localserver.api.handleHistoryAction
import io.github.aedev.flow.localserver.api.handlePlaylistAction
import io.github.aedev.flow.localserver.api.handlePlaylistBookmarkAction
import io.github.aedev.flow.localserver.api.handleRateVideoAction
import io.github.aedev.flow.localserver.api.handleReleaseLock
import io.github.aedev.flow.localserver.api.handleRemoteState
import io.github.aedev.flow.localserver.api.handleSearchHistory
import io.github.aedev.flow.localserver.api.handleSendLink
import io.github.aedev.flow.localserver.api.handleSubscribeAction
import io.github.aedev.flow.localserver.api.handleVideoFeedbackAction
import io.github.aedev.flow.localserver.api.handleWatchLaterAction
import io.github.aedev.flow.localserver.media.handleDownloadCover
import io.github.aedev.flow.localserver.media.handleHlsProxy
import io.github.aedev.flow.localserver.media.handleHlsVod
import io.github.aedev.flow.localserver.media.handleImageProxy
import io.github.aedev.flow.localserver.media.handleLiveChat
import io.github.aedev.flow.localserver.media.handleStreamProxy
import io.github.aedev.flow.localserver.media.handleSubtitlesProxy
import io.github.aedev.flow.localserver.media.handleThumbnailsProxy
import io.github.aedev.flow.localserver.phone.handleApiAiList
import io.github.aedev.flow.localserver.phone.handleApiBlocked
import io.github.aedev.flow.localserver.phone.handleApiDeArrow
import io.github.aedev.flow.localserver.phone.handleApiDislikes
import io.github.aedev.flow.localserver.phone.handleApiDownloads
import io.github.aedev.flow.localserver.phone.handleApiGroups
import io.github.aedev.flow.localserver.phone.handleApiNote
import io.github.aedev.flow.localserver.phone.handleApiNotes
import io.github.aedev.flow.localserver.phone.handleApiNotifications
import io.github.aedev.flow.localserver.phone.handleApiProfiles
import io.github.aedev.flow.localserver.phone.handleApiRecap
import io.github.aedev.flow.localserver.phone.handleApiSessionReset
import io.github.aedev.flow.localserver.phone.handleApiShorts
import io.github.aedev.flow.localserver.phone.handleApiShortsEvent
import io.github.aedev.flow.localserver.phone.handleApiShortsPlay
import io.github.aedev.flow.localserver.phone.handleDownloadFile
import io.github.aedev.flow.localserver.source.related
import io.github.aedev.flow.localserver.web.ARTWORK_PATHS
import io.github.aedev.flow.localserver.web.handleAppCss
import io.github.aedev.flow.localserver.web.handleAppFont
import io.github.aedev.flow.localserver.web.handleAppIcon
import io.github.aedev.flow.localserver.web.handleAppModule
import io.github.aedev.flow.localserver.web.handleAppShell
import io.github.aedev.flow.localserver.web.handleArtwork
import io.github.aedev.flow.localserver.web.handleVendorAsset
import kotlinx.serialization.encodeToString

/** Handler on [RequestContext] (headers: [RequestContext.headers]). */
internal typealias Handler = suspend RequestContext.(reply: Reply, params: Query) -> Unit

/** Routes: `api` JSON, `page` raw reply; state-changing routes [Access.OWN_PAGE]. */
internal val LOCAL_ROUTES: List<RouteSpec> =
    with(RouteTable()) {
        page("/") { reply, _ -> handleAppShell(reply) }
        page(PAIR_PATH, Access.OWN_PAGE) { reply, params -> handlePair(reply, params) }
        page("/hls", Access.CROSS_ORIGIN) { reply, params -> handleHlsProxy(reply, params) }
        page("/stream", Access.CROSS_ORIGIN) { reply, params -> handleStreamProxy(reply, params, headers) }
        page("/hlsvod", Access.CROSS_ORIGIN) { reply, params -> handleHlsVod(reply, params) }
        page("/downloadfile", Access.OWN_PAGE) { reply, params -> handleDownloadFile(reply, params, headers) }
        page("/download-cover", Access.OWN_PAGE) { reply, params -> handleDownloadCover(reply, params) }
        page("/subtitles", Access.CROSS_ORIGIN) { reply, params -> handleSubtitlesProxy(reply, params) }
        page("/thumbnails", Access.CROSS_ORIGIN) { reply, params -> handleThumbnailsProxy(reply, params) }
        page("/image-proxy", Access.CROSS_ORIGIN) { reply, params -> handleImageProxy(reply, params) }
        page("/app.css") { reply, _ -> handleAppCss(reply) }
        page("/js/{file...}") { reply, _ -> handleAppModule(reply, requestPath) }
        ARTWORK_PATHS.forEach { path -> page(path) { reply, _ -> handleArtwork(reply, path) } }
        page(ICON_PATH) { reply, _ -> handleAppIcon(reply) }

        api("/danmaku", Access.CROSS_ORIGIN) { handleDanmaku(it) }
        api("/live_chat", Access.CROSS_ORIGIN) { handleLiveChat(it) }
        api("/handoff", Access.OWN_PAGE) { handleHandoff(it) }
        api("/send-link", Access.OWN_PAGE) { handleSendLink(it, remoteAddress) }
        api("/play", Access.OWN_PAGE) { handleSendLink(it, remoteAddress) }
        api("/remote-state", Access.OWN_PAGE) { handleRemoteState(it) }
        api("/release-lock", Access.OWN_PAGE) { handleReleaseLock(it) }
        api("/history_action", Access.OWN_PAGE) { handleHistoryAction(it) }
        api("/search-history", Access.OWN_PAGE) { handleSearchHistory(it) }
        api("/subscribe", Access.OWN_PAGE) { handleSubscribeAction(it) }
        api("/block_channel", Access.OWN_PAGE) { handleBlockChannelAction(it) }
        api("/video_feedback", Access.OWN_PAGE) { handleVideoFeedbackAction(it) }
        api("/bookmark_playlist", Access.OWN_PAGE) { handlePlaylistBookmarkAction(it) }
        api("/watch_later_action", Access.OWN_PAGE) { handleWatchLaterAction(it) }
        api("/playlist_action", Access.OWN_PAGE) { handlePlaylistAction(it) }
        api("/rate_video", Access.OWN_PAGE) { handleRateVideoAction(it) }

        api("/api/v1/search") { handleApiSearch(it) }
        api("/api/v1/home") { handleApiHome(it) }
        api("/api/v1/channel") { handleApiChannel(it) }
        api("/api/v1/video") { handleApiVideo(it) }
        api("/api/v1/session/reset", Access.OWN_PAGE) { handleApiSessionReset() }
        api("/api/v1/related") { handleApiRelated(it) }
        api("/api/v1/comments") { handleApiComments(it) }
        api("/api/v1/watch_progress", Access.OWN_PAGE) { handleApiWatchProgress(it) }
        api("/api/v1/download", Access.OWN_PAGE) { handleApiDownload(it) }
        api("/api/v1/recommendations") { handleApiRecommendations(it) }
        api("/api/v1/recommendations/apply", Access.OWN_PAGE) { handleApiRecommendationsApply(it) }
        api("/api/v1/impressions", Access.OWN_PAGE) { handleApiImpressions(it) }
        api("/api/v1/cast/devices") { handleCastDevices(it) }
        api("/api/v1/cast/start", Access.OWN_PAGE) { handleCastStart(it) }
        api("/api/v1/cast/stop", Access.OWN_PAGE) { handleCastStop() }
        api("/api/v1/history") { handleApiHistory() }
        api("/api/v1/resume") { handleApiResume(it) }
        api("/api/v1/continue") { handleApiContinue() }
        api("/api/v1/library") { handleApiLibrary() }
        api("/api/v1/downloads") { handleApiDownloads() }
        api("/api/v1/feed") { handleApiFeed(it) }
        api("/api/v1/notifications", Access.OWN_PAGE) { handleApiNotifications(it) }
        api("/api/v1/groups") { handleApiGroups() }
        api("/api/v1/playlist") { handleApiPlaylist(it) }
        api("/api/v1/playlists") { handleApiPlaylists(it) }
        api("/api/v1/liked") { handleApiLiked() }
        api("/api/v1/mylist") { handleApiMyList(it) }
        api("/api/v1/state") { handleApiState(it) }
        api("/api/v1/notes", Access.OWN_PAGE) { handleApiNotes(it) }
        api("/api/v1/note", Access.OWN_PAGE) { handleApiNote(it) }
        api("/api/v1/recap", Access.OWN_PAGE) { handleApiRecap(it) }
        api("/api/v1/shorts", Access.OWN_PAGE) { handleApiShorts(it) }
        api("/api/v1/shorts/play") { handleApiShortsPlay(it) }
        api("/api/v1/shorts/event", Access.OWN_PAGE) { handleApiShortsEvent(it) }
        api("/api/v1/sponsor") { handleApiSponsor(it) }
        api("/api/v1/sponsor/skipped", Access.OWN_PAGE) { handleApiSponsorSkipped(it) }
        api("/api/v1/settings", Access.OWN_PAGE) { handleApiSettings(it) }
        api("/api/v1/profiles", Access.OWN_PAGE) { handleApiProfiles(it) }
        api("/api/v1/blocked") { handleApiBlocked() }
        api("/api/v1/dearrow", Access.OWN_PAGE) { handleApiDeArrow(it) }
        api("/api/v1/dislikes", Access.OWN_PAGE) { handleApiDislikes(it) }
        api("/api/v1/ailist", Access.OWN_PAGE) { handleApiAiList(it) }

        page("/vendor/{file...}") { reply, _ -> handleVendorAsset(reply, requestPath) }
        page("/fonts/{file...}") { reply, _ -> handleAppFont(reply, requestPath) }
        page("/{path...}") { reply, _ -> reply.send(404, "Page Not Found", "text/plain; charset=UTF-8") }
        specs
    }

/** Failure body + content type: JSON on JSON routes, else text; 500 message hidden. */
internal fun failureBody(
    json: Boolean,
    code: Int,
    message: String?,
): Pair<String, String> =
    when {
        json -> ApiJson.encodeToString(ErrorBody(error = message ?: "Unknown error")) to "application/json"
        code == 400 -> "Bad Request: $message" to "text/plain; charset=UTF-8"
        else -> "Internal Server Error" to "text/plain; charset=UTF-8"
    }

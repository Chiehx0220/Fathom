package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.localserver.control.Handoff
import io.github.aedev.flow.localserver.control.RemoteChoice
import io.github.aedev.flow.localserver.control.RemoteNext
import io.github.aedev.flow.localserver.control.RemoteSession
import io.github.aedev.flow.localserver.control.RemoteState
import io.github.aedev.flow.localserver.control.parseQualities
import io.github.aedev.flow.localserver.http.BadRequestException
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.ClientVideoMeta
import io.github.aedev.flow.localserver.phone.buildFlowVideoFromParams
import io.github.aedev.flow.localserver.phone.watchRelay
import io.github.aedev.flow.localserver.phone.watchSessions
import io.github.aedev.flow.localserver.serverLog
import io.github.aedev.flow.localserver.source.toFlowVideo
import io.github.aedev.flow.utils.YouTubeLink
import io.github.aedev.flow.utils.parseYouTubeLink
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import io.github.aedev.flow.data.model.Video as FlowVideo

private const val PLAYLIST_MAX_PAGES = 60

// Toggle actions; remote control (send-link, release-lock, page state).

private fun unknownAction(): Nothing = throw BadRequestException("Unknown action")

internal suspend fun RequestContext.handleSubscribeAction(params: Query): Status {
    val channelUrl = params.required("id")
    when (params["action"]) {
        "subscribe" -> phone.subscriptions.addSubscription(channelUrl, params["name"], params["avatar"])
        "unsubscribe" -> phone.subscriptions.removeSubscription(channelUrl)
        "notify_on" -> phone.subscriptions.setNotifying(channelUrl, true)
        "notify_off" -> phone.subscriptions.setNotifying(channelUrl, false)
        else -> unknownAction()
    }
    return SUCCESS
}

internal suspend fun RequestContext.handleBlockChannelAction(params: Query): Status {
    val channelUrl = params.required("id")
    when (params["action"]) {
        "block" -> phone.feedback.blockChannel(channelUrl, params["name"].orEmpty())
        "unblock" -> phone.feedback.unblockChannel(channelUrl)
        else -> unknownAction()
    }
    return SUCCESS
}

/** Video-menu feedback with client-supplied card metadata. */
internal suspend fun RequestContext.handleVideoFeedbackAction(params: Query): Status {
    val url = params.required("url")
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) throw BadRequestException("Not a video")
    val meta = ClientVideoMeta.of(params)
    val video = buildFlowVideoFromParams(videoId, meta, params.int("duration") ?: 0)
    when (params["action"]) {
        "not_interested" -> {
            phone.feedback.markNotInterested(video)
        }

        "watched" -> {
            watchSessions.hold(videoId)
            phone.feedback.markWatched(video)
        }

        "unwatched" -> {
            watchSessions.release(videoId)
            phone.feedback.markUnwatched(video)
        }

        else -> {
            unknownAction()
        }
    }
    return SUCCESS
}

internal suspend fun RequestContext.handlePlaylistBookmarkAction(params: Query): Status {
    val playlistUrl = params.required("id")
    when (params["action"]) {
        "bookmark" -> phone.library.bookmarkPlaylist(playlistUrl, params["name"], wholePlaylist(getServiceId(params), playlistUrl))
        "unbookmark" -> phone.library.unbookmarkPlaylist(playlistUrl)
        else -> unknownAction()
    }
    return SUCCESS
}

/** Whole playlist (app saves videos too); later-page failure: partial kept. */
private suspend fun RequestContext.wholePlaylist(
    serviceId: Int,
    playlistUrl: String,
): List<FlowVideo> {
    val service = source.of(serviceId)
    var page = service.playlist(playlistUrl, null)
    val items = page.items.toMutableList()
    val seen = HashSet<String>()
    var pages = 1
    while (pages < PLAYLIST_MAX_PAGES) {
        val next = page.next ?: break
        if (!seen.add(next.url.orEmpty() + next.id.orEmpty())) break
        page =
            try {
                service.playlist(playlistUrl, next)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                serverLog("Playlist page failed: " + e.message)
                break
            }
        items += page.items
        pages++
    }
    return items.filterIsInstance<StreamInfoItem>().map { it.toFlowVideo() }
}

internal suspend fun RequestContext.handleHistoryAction(params: Query): Status {
    when (params["action"]) {
        "remove" -> phone.history.removeFromHistory(params.required("url"))
        "clear" -> phone.history.clearHistory()
        else -> unknownAction()
    }
    return SUCCESS
}

internal suspend fun RequestContext.handleWatchLaterAction(params: Query): Status {
    val url = params.required("url")
    when (params["action"]) {
        "add" -> {
            val meta = ClientVideoMeta.of(params)
            phone.library.addWatchLater(url, meta, params.int("duration") ?: 0)
        }

        "remove" -> {
            phone.library.removeWatchLater(url)
        }

        else -> {
            unknownAction()
        }
    }
    return SUCCESS
}

internal suspend fun RequestContext.handleRateVideoAction(params: Query): Status {
    val url = params.required("url")
    val meta = ClientVideoMeta.of(params)
    when (params["action"]) {
        "like" -> phone.library.likeVideo(url, meta, getServiceId(params), params.int("duration") ?: 0)
        "dislike" -> phone.library.dislikeVideo(url, meta, params.int("duration") ?: 0)
        "remove" -> phone.library.removeLikeState(url)
        else -> unknownAction()
    }
    return SUCCESS
}

internal fun RequestContext.handleSendLink(
    params: Query,
    clientIp: String?,
): Status {
    val videoUrl = params.required("id")
    val clientReleaseCode = params["release_code"]
    val takeover = params.flag("takeover")
    val videoTitle = params["title"].takeUnless { it.isNullOrEmpty() } ?: "Video"

    return synchronized(RemoteSession) {
        var hasLock = false
        var currentLockCode = RemoteSession.getActiveLockCode()

        if (currentLockCode == null) {
            val newLockCode = UUID.randomUUID().toString()
            RemoteSession.tryLock(newLockCode, clientIp ?: "", videoTitle)
            currentLockCode = newLockCode
            hasLock = true
        } else if (currentLockCode == clientReleaseCode) {
            RemoteSession.tryLock(currentLockCode, clientIp ?: "", videoTitle)
            hasLock = true
        } else if (takeover) {
            val newLockCode = UUID.randomUUID().toString()
            RemoteSession.takeOver(newLockCode, clientIp ?: "", videoTitle)
            currentLockCode = newLockCode
            hasLock = true
            serverLog("Remote taken over by client IP $clientIp")
        }

        if (hasLock) {
            // __connect_only__: pairing without play_video (non-video page).
            if ("__connect_only__" != videoUrl) {
                serverLog("Casting link: $videoUrl from client IP $clientIp")
                RemoteSession.broadcast("play_video:$videoUrl")
            } else {
                serverLog("Remote connected (pairing only) from client IP $clientIp")
            }
            Status("success", releaseCode = currentLockCode)
        } else {
            val title = RemoteSession.getActiveVideoTitle()
            val busyMsg =
                "Server is currently controlled by device at IP ${RemoteSession.getActiveClientIp()}" +
                    (title?.let { " playing: $it" } ?: "")
            Status("busy", message = busyMsg)
        }
    }
}

internal fun RequestContext.handleReleaseLock(params: Query): Status {
    val clientReleaseCode = params.required("release_code")
    return synchronized(RemoteSession) {
        if (RemoteSession.getActiveLockCode() == clientReleaseCode) {
            RemoteSession.releaseLock()
            serverLog("Lock released by client.")
            SUCCESS
        } else {
            Status("error", message = "Invalid or expired lock code")
        }
    }
}

// Chapter titles: JSON array (free text, no safe delimiter).
private fun parseChapterTitles(raw: String?): List<String> {
    if (raw.isNullOrEmpty()) return emptyList()
    return try {
        Json.parseToJsonElement(raw).jsonArray.map { (it as? JsonPrimitive)?.content.orEmpty() }
    } catch (e: Exception) {
        emptyList()
    }
}

/** Page-reported picture: HTTPS only. */
private fun pictureUrl(raw: String?): String? = raw?.takeIf { it.startsWith("https://") }

/** A paired page's report (phone remote progress and mode); false: pairing gone. */
internal fun applyRemoteState(params: Query): Boolean {
    val code = RemoteSession.getActiveLockCode()
    if (code == null || code != params["release_code"]) return false
    RemoteSession.markSeen()
    val watching = params.flag("watching")
    val previous = RemoteSession.remoteState.value
    RemoteSession.updateRemoteState(
        RemoteState(
            watching = watching,
            minimized = params.flag("mini"),
            title = params["title"]?.takeIf { it.isNotEmpty() },
            thumbnail = pictureUrl(params["thumb"]),
            next = params["next"]?.takeIf { it.isNotEmpty() }?.let { RemoteNext(it, pictureUrl(params["nextthumb"])) },
            positionSec = params.double("t")?.takeIf { it.isFinite() } ?: 0.0,
            durationSec = params.double("d")?.takeIf { it.isFinite() } ?: 0.0,
            paused = params["paused"] != "0",
            volume = params.float("vol")?.coerceIn(0f, 1f) ?: 1f,
            muted = params.flag("muted"),
            fullscreen = params.flag("fs"),
            chapters = parseChapterTitles(params["chapters"]),
            chapterIndex = params.int("chapi") ?: -1,
            skipLabel = params["skip"]?.takeIf { it.isNotEmpty() },
            services =
                params["svcs"].orEmpty().split(',').mapNotNull { entry ->
                    val colon = entry.indexOf(':')
                    if (colon <= 0) null else entry.substring(0, colon).toIntOrNull()?.let { it to entry.substring(colon + 1) }
                },
            activeService = params.int("svc"),
            qualities = parseQualities(params["qualities"]),
            quality = params["quality"]?.takeIf { it.isNotEmpty() },
            chosenQuality = RemoteSession.choiceHold.chosenQuality(params["qchosen"], previous.chosenQuality),
            rate = RemoteSession.choiceHold.rate(params["rate"], previous.rate),
            danmaku = RemoteSession.choiceHold.switch(RemoteChoice.DANMAKU, params["danmaku"], previous.danmaku),
            captions = RemoteSession.choiceHold.switch(RemoteChoice.CAPTIONS, params["captions"], previous.captions),
            rating = RemoteSession.choiceHold.rating(params["like"], previous.rating),
        ),
    )
    return true
}

private const val HANDOFF_TITLE_MAX = 200

/** `/handoff`: position save, [Handoff] emission; message: delivery outcome. */
internal suspend fun RequestContext.handleHandoff(params: Query): Status {
    val url = params["id"].orEmpty().trim()
    val link = parseYouTubeLink(url)
    val playable = link is YouTubeLink.Video || link is YouTubeLink.Short || BilibiliRef.isBilibiliUrl(url)
    if (!playable) throw BadRequestException("Unsupported link")
    val position = params.double("t")?.takeIf { it.isFinite() && it >= 0 }
    val duration = params.double("d")?.takeIf { it.isFinite() && it > 0 }
    // No duration (live): no position either.
    val positionMs = position?.takeIf { duration != null }?.let { (it * 1000).toLong() }
    if (positionMs != null && duration != null) {
        watchRelay.push(phone.history, params["view"].orEmpty(), url, positionMs, (duration * 1000).toLong())
    }
    val outcome = RemoteSession.handoffOutcome?.invoke() ?: "unreachable"
    RemoteSession.handOff(Handoff(url, params["title"].orEmpty().take(HANDOFF_TITLE_MAX), LocalServerMedia.getVideoId(url), positionMs))
    return Status("success", message = outcome)
}

internal suspend fun RequestContext.handleSearchHistory(params: Query): JsonElement {
    val deleteQuery = params["delete"]
    if (!deleteQuery.isNullOrEmpty()) {
        phone.prefs.deleteSearchQuery(deleteQuery)
        return ApiJson.encodeToJsonElement(SUCCESS)
    }
    return ApiJson.encodeToJsonElement(phone.prefs.searchHistory())
}

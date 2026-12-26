package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.localserver.control.Handoff
import io.github.aedev.flow.localserver.control.RemoteSession
import io.github.aedev.flow.localserver.control.RemoteState
import io.github.aedev.flow.localserver.control.parseQualities
import io.github.aedev.flow.localserver.http.BadRequestException
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.phone.ClientVideoMeta
import io.github.aedev.flow.localserver.phone.addSubscription
import io.github.aedev.flow.localserver.phone.addWatchLater
import io.github.aedev.flow.localserver.phone.blockChannel
import io.github.aedev.flow.localserver.phone.bookmarkPlaylist
import io.github.aedev.flow.localserver.phone.buildFlowVideoFromParams
import io.github.aedev.flow.localserver.phone.clearHistory
import io.github.aedev.flow.localserver.phone.deleteSearchQuery
import io.github.aedev.flow.localserver.phone.dislikeVideo
import io.github.aedev.flow.localserver.phone.likeVideo
import io.github.aedev.flow.localserver.phone.markNotInterested
import io.github.aedev.flow.localserver.phone.markUnwatched
import io.github.aedev.flow.localserver.phone.markWatched
import io.github.aedev.flow.localserver.phone.removeFromHistory
import io.github.aedev.flow.localserver.phone.removeLikeState
import io.github.aedev.flow.localserver.phone.removeSubscription
import io.github.aedev.flow.localserver.phone.removeWatchLater
import io.github.aedev.flow.localserver.phone.searchHistory
import io.github.aedev.flow.localserver.phone.setNotifying
import io.github.aedev.flow.localserver.phone.unblockChannel
import io.github.aedev.flow.localserver.phone.unbookmarkPlaylist
import io.github.aedev.flow.localserver.phone.updateWatchPosition
import io.github.aedev.flow.localserver.phone.watchSessions
import io.github.aedev.flow.localserver.serverLog
import io.github.aedev.flow.utils.YouTubeLink
import io.github.aedev.flow.utils.parseYouTubeLink
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import java.util.UUID

// Toggle actions (subscribe, block, bookmark, history, watch later, rate, feedback), remote control (send-link, release-lock, remote-state).

private fun unknownAction(): Nothing = throw BadRequestException("Unknown action")

internal fun RequestContext.handleSubscribeAction(params: Query): Status {
    val channelUrl = params.required("id")
    when (params["action"]) {
        "subscribe" -> dbHelper.addSubscription(channelUrl, params["name"], params["avatar"])
        "unsubscribe" -> dbHelper.removeSubscription(channelUrl)
        "notify_on" -> dbHelper.setNotifying(channelUrl, true)
        "notify_off" -> dbHelper.setNotifying(channelUrl, false)
        else -> unknownAction()
    }
    return SUCCESS
}

internal fun RequestContext.handleBlockChannelAction(params: Query): Status {
    val channelUrl = params.required("id")
    when (params["action"]) {
        "block" -> dbHelper.blockChannel(channelUrl, params["name"].orEmpty())
        "unblock" -> dbHelper.unblockChannel(channelUrl)
        else -> unknownAction()
    }
    return SUCCESS
}

/** Video-menu feedback with client-supplied card metadata. */
internal fun RequestContext.handleVideoFeedbackAction(params: Query): Status {
    val url = params.required("url")
    val videoId = LocalServerMedia.getVideoId(url)
    if (videoId.isEmpty()) throw BadRequestException("Not a video")
    val meta = ClientVideoMeta.of(params)
    val video = buildFlowVideoFromParams(videoId, meta, params.int("duration") ?: 0)
    when (params["action"]) {
        "not_interested" -> {
            dbHelper.markNotInterested(video)
        }

        "watched" -> {
            watchSessions.hold(videoId)
            dbHelper.markWatched(video)
        }

        "unwatched" -> {
            watchSessions.release(videoId)
            dbHelper.markUnwatched(video)
        }

        else -> {
            unknownAction()
        }
    }
    return SUCCESS
}

internal fun RequestContext.handlePlaylistBookmarkAction(params: Query): Status {
    val playlistUrl = params.required("id")
    when (params["action"]) {
        "bookmark" -> dbHelper.bookmarkPlaylist(playlistUrl, params["name"], null)
        "unbookmark" -> dbHelper.unbookmarkPlaylist(playlistUrl)
        else -> unknownAction()
    }
    return SUCCESS
}

internal fun RequestContext.handleHistoryAction(params: Query): Status {
    when (params["action"]) {
        "remove" -> dbHelper.removeFromHistory(params.required("url"))
        "clear" -> dbHelper.clearHistory()
        else -> unknownAction()
    }
    return SUCCESS
}

internal fun RequestContext.handleWatchLaterAction(params: Query): Status {
    val url = params.required("url")
    when (params["action"]) {
        "add" -> {
            val meta = ClientVideoMeta.of(params)
            dbHelper.addWatchLater(url, meta, params.int("duration") ?: 0)
        }

        "remove" -> {
            dbHelper.removeWatchLater(url)
        }

        else -> {
            unknownAction()
        }
    }
    return SUCCESS
}

internal fun RequestContext.handleRateVideoAction(params: Query): Status {
    val url = params.required("url")
    val meta = ClientVideoMeta.of(params)
    when (params["action"]) {
        "like" -> dbHelper.likeVideo(url, meta, getServiceId(params), params.int("duration") ?: 0)
        "dislike" -> dbHelper.dislikeVideo(url, meta, params.int("duration") ?: 0)
        "remove" -> dbHelper.removeLikeState(url)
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

// ~1/s playback report: phone remote progress and mode.
internal fun RequestContext.handleRemoteState(params: Query): Status {
    val code = RemoteSession.getActiveLockCode()
    if (code == null || code != params["release_code"]) {
        return Status("error")
    }
    RemoteSession.markSeen()
    val watching = params.flag("watching")
    val previous = RemoteSession.remoteState.value
    RemoteSession.updateRemoteState(
        RemoteState(
            watching = watching,
            minimized = params.flag("mini"),
            title = params["title"]?.takeIf { it.isNotEmpty() },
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
            danmaku = RemoteSession.choiceHold.danmaku(params["danmaku"], previous.danmaku),
            rating = RemoteSession.choiceHold.rating(params["like"], previous.rating),
        ),
    )
    return SUCCESS
}

private const val HANDOFF_TITLE_MAX = 200

/** `/handoff`: position save, [Handoff] emission; message: delivery outcome. */
internal fun RequestContext.handleHandoff(params: Query): Status {
    val url = params["id"].orEmpty().trim()
    val link = parseYouTubeLink(url)
    val playable = link is YouTubeLink.Video || link is YouTubeLink.Short || BilibiliRef.isBilibiliUrl(url)
    if (!playable) throw BadRequestException("Unsupported link")
    val position = params.double("t")?.takeIf { it.isFinite() && it >= 0 }
    val duration = params.double("d")?.takeIf { it.isFinite() && it > 0 }
    val positionMs = position?.let { (it * 1000).toLong() }
    if (positionMs != null && duration != null) dbHelper.updateWatchPosition(url, positionMs, (duration * 1000).toLong())
    val outcome = RemoteSession.handoffOutcome?.invoke() ?: "unreachable"
    RemoteSession.handOff(Handoff(url, params["title"].orEmpty().take(HANDOFF_TITLE_MAX), LocalServerMedia.getVideoId(url), positionMs))
    return Status("success", message = outcome)
}

internal fun RequestContext.handleSearchHistory(params: Query): JsonElement {
    val deleteQuery = params["delete"]
    if (!deleteQuery.isNullOrEmpty()) {
        dbHelper.deleteSearchQuery(deleteQuery)
        return ApiJson.encodeToJsonElement(SUCCESS)
    }
    return ApiJson.encodeToJsonElement(dbHelper.searchHistory())
}

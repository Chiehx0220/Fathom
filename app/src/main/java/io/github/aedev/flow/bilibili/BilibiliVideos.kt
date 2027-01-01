/*
 * Ported from PipePipeExtractor (GPL-3.0), commit aef9726d5b1172213066f60bc338eb4278651d61:
 * services/bilibili/extractors/BillibiliStreamExtractor.java (video, related videos) and
 * BilibiliSearchExtractor.java. Chapters use the web player's own info endpoint and are not in PipePipe.
 * Copyright the PipePipeExtractor / NewPipeExtractor contributors.
 */
package io.github.aedev.flow.bilibili

import android.util.Log
import io.github.aedev.flow.content.Frameset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json

/** Video endpoints: metadata, playback, chapters, danmaku, related, popular. */
internal class BilibiliVideos(
    private val session: BilibiliSession,
    private val loggedInCookie: () -> String?,
    private val json: Json,
) {
    /** 1-based part (`?p=`). */
    suspend fun videoInfo(
        bvid: String,
        page: Int = 1,
    ): BilibiliVideoInfo {
        // Visitor cookies: buvid3 required for overseas IPs (else 412). Account cookies excluded (PPE ce289b45).
        val response = session.getJson<ViewResponse>(json, videoUrl(bvid)) { "$VIEW_URL?bvid=$bvid" }
        val data = response.data
        if (response.code != 0 || data == null) {
            throw BilibiliContentNotAvailableException(response.message.ifBlank { "Could not get Bilibili video metadata" })
        }
        val part = data.pages.getOrNull(page - 1) ?: throw BilibiliContentNotAvailableException("Part $page does not exist")
        return BilibiliVideoInfo(
            bvid = bvid,
            aid = data.aid,
            cid = part.cid,
            title = data.title,
            description = data.desc,
            thumbnailUrl = data.pic.toHttps(),
            durationSec = part.duration,
            uploader = BilibiliUploader(data.owner.mid, data.owner.name, data.owner.face.toHttps()),
            viewCount = data.stat.view,
            likeCount = data.stat.like,
            uploadTimeSec = data.pubdate,
            pages = data.pages.map { BilibiliPage(it.cid, it.page, it.part, it.duration) },
            isPaid = data.rights.pay == 1,
            category = data.tname,
        )
    }

    /** Metadata + playable streams of one part. */
    suspend fun playback(
        bvid: String,
        page: Int = 1,
    ): BilibiliPlayback =
        coroutineScope {
            val info = videoInfo(bvid, page)
            val subtitles = async { subtitlesOrNone(info) }
            streams(info).copy(subtitles = subtitles.await())
        }

    private suspend fun streams(info: BilibiliVideoInfo): BilibiliPlayback {
        val bvid = info.bvid
        val account = loggedInCookie()
        // Risk control: code 0, captcha voucher, no stream.
        val response =
            session.getJson<PlayUrlResponse>(
                json,
                videoUrl(bvid),
                account,
                refused = { it.code == 0 && it.data?.hasStreams() != true && !it.data?.voucher.isNullOrEmpty() },
            ) { session.signedUrl(PLAYURL_URL, playUrlParams(info, asVisitor = account == null)) }
        if (response.code != 0) {
            val message = response.message
            if (message.contains("地区")) throw BilibiliGeoRestrictedException(message)
            throw BilibiliContentNotAvailableException(message.ifBlank { "Bilibili code ${response.code}" })
        }
        val dash = response.data?.dash
        if (dash == null || response.data?.hasStreams() != true) throw BilibiliPaidContentException("Paid content")

        // Audio order (PipePipe): FLAC, Dolby, regular.
        val audioItems = listOfNotNull(dash.flac?.audio) + dash.dolby?.audio.orEmpty() + dash.audio.orEmpty()
        val playback =
            BilibiliPlayback(
                info = info,
                videoFormats = dash.video.orEmpty().mapNotNull { it.toFormat() },
                audioFormats = audioItems.mapNotNull { it.toFormat() },
                requestHeaders = session.userAgentHeaders(videoUrl(bvid)),
            )
        if (info.isPaid && playback.videoFormats.isEmpty() && playback.audioFormats.isEmpty()) {
            throw BilibiliPaidContentException("Paid content")
        }
        return playback
    }

    /** Optional to playback: empty on failure or after [SUBTITLES_TIMEOUT_MS]. */
    private suspend fun subtitlesOrNone(info: BilibiliVideoInfo): List<BilibiliSubtitle> =
        try {
            withTimeoutOrNull(SUBTITLES_TIMEOUT_MS) { subtitles(info) }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("BilibiliVideos", "Subtitles of ${info.bvid} failed: ${e.message}")
            emptyList()
        }

    private suspend fun subtitles(info: BilibiliVideoInfo): List<BilibiliSubtitle> =
        session
            .getJson<DanmakuViewResponse>(json, videoUrl(info.bvid)) { "$DANMAKU_VIEW_URL?aid=${info.aid}&oid=${info.cid}&type=1" }
            .toSubtitles()

    /** Part chapter marks; empty if none. */
    suspend fun chapters(info: BilibiliVideoInfo): List<BilibiliChapter> {
        val response =
            session.getJson<PlayerV2Response>(json, videoUrl(info.bvid), loggedInCookie()) {
                session.signedUrl(PLAYER_V2_URL, linkedMapOf("aid" to info.aid.toString(), "cid" to info.cid.toString()))
            }
        return response.data
            ?.viewPoints
            .orEmpty()
            .filter { it.content.isNotBlank() }
            .map { BilibiliChapter(it.content, it.from.toInt(), it.imgUrl.takeIf { url -> url.isNotBlank() }) }
    }

    /** Part seek-bar previews; empty if absent. */
    suspend fun videoshot(info: BilibiliVideoInfo): List<Frameset> {
        val response =
            session.getJson<VideoshotResponse>(json, videoUrl(info.bvid)) {
                "$VIDEOSHOT_URL?bvid=${info.bvid}&cid=${info.cid}&index=1"
            }
        return response.toFramesets()
    }

    /** Danmaku of one part; live chat: [liveMessages]. */
    suspend fun danmaku(info: BilibiliVideoInfo): List<BilibiliDanmaku> {
        val raw = session.guarded { session.getBytes("$DANMAKU_URL${info.cid}", session.headers(videoUrl(info.bvid))) }
        return BilibiliDanmakuParser.parse(BilibiliDanmakuParser.decodeBody(raw))
    }

    /** Empty on error code. */
    suspend fun related(bvid: String): List<BilibiliRelated> {
        val response = session.getJson<RelatedResponse>(json, videoUrl(bvid)) { "$RELATED_URL$bvid" }
        if (response.code != 0) return emptyList()
        return response.data.orEmpty().mapNotNull { it.toRelated() }
    }

    /** Popular list, 1-based page, 20/page; empty on error code. */
    suspend fun popular(page: Int = 1): List<BilibiliRelated> {
        val response =
            session.getJson<PopularResponse>(json, "https://www.bilibili.com/v/popular/all") { "$POPULAR_URL?ps=20&pn=$page" }
        if (response.code != 0) return emptyList()
        return response.data
            ?.list
            .orEmpty()
            .mapNotNull { it.toRelated() }
    }

    private fun videoUrl(bvid: String) = BilibiliRef.Video(bvid).url

    private fun playUrlParams(
        info: BilibiliVideoInfo,
        asVisitor: Boolean,
    ): LinkedHashMap<String, String> {
        val params = LinkedHashMap<String, String>()
        params["avid"] = BilibiliSigning.bv2av(info.bvid).toString()
        params["bvid"] = info.bvid
        params["cid"] = info.cid.toString()
        params["qn"] = "120"
        params["fnver"] = "0"
        params["fnval"] = "4048"
        params["fourk"] = "1"
        // https://codeberg.org/NullPointerException/PipePipe/issues/42
        if (asVisitor) params["try_look"] = "1"
        params["web_location"] = "1315873"
        params.putAll(BilibiliSigning.dmImgParams())
        return params
    }

    private fun PlayUrlResponse.PlayUrlData.hasStreams() = !dash?.video.isNullOrEmpty() || !dash?.audio.isNullOrEmpty()

    private fun RelatedResponse.Item.toRelated(): BilibiliRelated? {
        val id = BilibiliSigning.bvidOf(bvid, aid) ?: return null
        return BilibiliRelated(
            bvid = id,
            title = title,
            thumbnailUrl = pic.toHttps(),
            durationSec = duration,
            viewCount = stat.view,
            uploader = BilibiliUploader(owner.mid, owner.name, owner.face.toHttps()),
            uploadTimeSec = pubdate,
            category = tname,
        )
    }

    private fun PlayUrlResponse.DashItem.toFormat(): BilibiliStreamFormat? {
        if (baseUrl.isEmpty()) return null
        val urls = BilibiliCdn.stableUrls(baseUrl, backupUrl.orEmpty())
        return BilibiliStreamFormat(
            id = id,
            url = urls.first(),
            backupUrls = urls.drop(1),
            codecs = codecs,
            bandwidth = bandwidth,
            width = width,
            height = height,
            frameRate = frameRate,
            initRange = segmentBase?.initialization?.toRange(),
            indexRange = segmentBase?.indexRange?.toRange(),
        )
    }

    private fun String.toRange(): LongRange? {
        val parts = split("-")
        if (parts.size != 2) return null
        val start = parts[0].toLongOrNull() ?: return null
        val end = parts[1].toLongOrNull() ?: return null
        return start..end
    }

    private companion object {
        const val VIEW_URL = "https://api.bilibili.com/x/web-interface/wbi/view"
        const val PLAYURL_URL = "https://api.bilibili.com/x/player/wbi/playurl"
        const val PLAYER_V2_URL = "https://api.bilibili.com/x/player/wbi/v2"
        const val SUBTITLES_TIMEOUT_MS = 3_000L
        const val DANMAKU_VIEW_URL = "https://api.bilibili.com/x/v2/dm/view"
        const val VIDEOSHOT_URL = "https://api.bilibili.com/x/player/videoshot"
        const val DANMAKU_URL = "https://api.bilibili.com/x/v1/dm/list.so?oid="
        const val RELATED_URL = "https://api.bilibili.com/x/web-interface/archive/related?bvid="
        const val POPULAR_URL = "https://api.bilibili.com/x/web-interface/popular"
    }
}

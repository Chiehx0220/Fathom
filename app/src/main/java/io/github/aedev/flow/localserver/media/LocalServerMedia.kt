package io.github.aedev.flow.localserver.media

import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.player.stream.model.AudioStream
import io.github.aedev.flow.player.stream.model.AudioTrackType
import java.util.Locale

/** Shared media id helpers. */
object LocalServerMedia {
    /** Id marker, id terminator. */
    private val VIDEO_ID_MARKS = listOf("v=" to '&', "/shorts/" to '?', "youtu.be/" to '?')

    fun getVideoId(url: String?): String {
        if (url == null) return ""
        VIDEO_ID_MARKS.firstOrNull { (mark, _) -> mark in url }?.let { (mark, end) ->
            return url.substringAfter(mark).substringBefore(end)
        }
        // History id form "BV1xx?p=1" / "live:123" (whole link duplicates rows).
        return BilibiliRef.Video
            .ofUrl(url)
            ?.id
            ?: BilibiliRef.Live
                .ofUrl(url)
                ?.id
            ?: url
    }

    /** Owning service of [url]; default YouTube. */
    internal fun serviceIdOfUrl(url: String): Int = if (BilibiliRef.isBilibiliUrl(url)) BILIBILI_SERVICE_ID else ServiceIds.YOUTUBE

    // Uploader link backfill from channelUrl (empty link: 404).
    internal fun backfillUploaderUrl(
        items: List<InfoItem>,
        channelUrl: String,
    ) {
        items.filterIsInstance<StreamInfoItem>().filter { it.uploaderUrl.isNullOrBlank() }.forEach { it.uploaderUrl = channelUrl }
    }

    val SUPPORTED_SERVICE_IDS = listOf(ServiceIds.YOUTUBE, BILIBILI_SERVICE_ID)

    fun isSupportedService(serviceId: Int): Boolean = serviceId in SUPPORTED_SERVICE_IDS

    /** DASH audio codec: bare `"mp4a"` (invalid RFC 6381) to `mp4a.40.2`. */
    fun normalizeAudioCodec(codec: String?): String = codec?.trim()?.takeUnless { it.isEmpty() || it == "mp4a" } ?: "mp4a.40.2"

    fun isOriginalAudioTrack(stream: AudioStream): Boolean = stream.audioTrackType == AudioTrackType.ORIGINAL

    // Default audio order: original, locale, English, bitrate (proxy, manifest, picker).
    fun audioTrackPriorityComparator(): Comparator<AudioStream> {
        val langCode = Locale.getDefault().language
        return Comparator { a, b ->
            val isOrigA = isOriginalAudioTrack(a)
            val isOrigB = isOriginalAudioTrack(b)
            if (isOrigA != isOrigB) {
                return@Comparator if (isOrigA) -1 else 1
            }
            val localeA = a.audioLocale?.language
            val localeB = b.audioLocale?.language
            val langMatchA = (localeA != null && localeA.equals(langCode, ignoreCase = true))
            val langMatchB = (localeB != null && localeB.equals(langCode, ignoreCase = true))
            if (langMatchA != langMatchB) {
                return@Comparator if (langMatchA) -1 else 1
            }
            val engMatchA = (localeA != null && localeA.equals("en", ignoreCase = true))
            val engMatchB = (localeB != null && localeB.equals("en", ignoreCase = true))
            if (engMatchA != engMatchB) {
                return@Comparator if (engMatchA) -1 else 1
            }
            val brA = if (a.averageBitrate > 0) a.averageBitrate else a.bitrate
            val brB = if (b.averageBitrate > 0) b.averageBitrate else b.bitrate
            brB.toLong().compareTo(brA.toLong())
        }
    }

    /** Height of "720p60" [resolution]; 0 if unparseable. */
    fun getResolutionHeight(resolution: String?): Int =
        resolution
            .orEmpty()
            .split(Regex("(?i)p"))
            .first()
            .filter { it in '0'..'9' }
            .toIntOrNull() ?: 0
}

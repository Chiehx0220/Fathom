/*
 * Stream construction after PipePipeExtractor (GPL-3.0), commit aef9726d5b1172213066f60bc338eb4278651d61: services/bilibili/extractors/BillibiliStreamExtractor.java (buildVideoOnlyStreamsArray, getAudioStreams).
 * Audio filtering after PipePipeClient ListHelper.filterUnsupportedFormats.
 */
package io.github.aedev.flow.player.stream

import android.util.Log
import io.github.aedev.flow.bilibili.BilibiliStreamFormat
import io.github.aedev.flow.player.datasource.BilibiliMirrors
import io.github.aedev.flow.player.stream.model.AudioStream
import io.github.aedev.flow.player.stream.model.ItagInfo
import io.github.aedev.flow.player.stream.model.MediaFormat
import io.github.aedev.flow.player.stream.model.VideoStream
import java.util.Locale

/** [InnerTubeStreamBridge] counterpart: native formats to player streams; init/index ranges kept for DASH. */
object BilibiliStreamBridge {
    private const val TAG = "BilibiliStreamBridge"

    fun convertVideoFormats(
        bvid: String,
        formats: List<BilibiliStreamFormat>,
    ): List<VideoStream> =
        formats.mapIndexedNotNull { index, format ->
            BilibiliMirrors.register(format.url, format.backupUrls)
            try {
                val label = resolutionLabel(format)
                val item = ItagInfo(itagOf(format), ItagInfo.ItagType.VIDEO_ONLY, MediaFormat.MPEG_4, label, parseFps(format.frameRate))
                item.codec = format.codecs
                item.bitrate = format.bandwidth
                item.width = format.width
                item.height = format.height
                item.applyRanges(format)
                VideoStream(
                    id = streamId(bvid, "video", format, index),
                    content = format.url,
                    format = MediaFormat.MPEG_4,
                    itagItem = item,
                    resolution = label,
                    isVideoOnly = true,
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to build VideoStream for qn=${format.id}: ${e.message}")
                null
            }
        }

    /** Excluded: FLAC (decode failure), Dolby ec-3 (no opt-in). API order; highest bitrate selected. */
    fun convertAudioFormats(
        bvid: String,
        formats: List<BilibiliStreamFormat>,
    ): List<AudioStream> =
        formats
            .filter { isSupportedAudio(it.codecs) }
            .mapIndexedNotNull { index, format ->
                BilibiliMirrors.register(format.url, format.backupUrls)
                try {
                    val item = ItagInfo(itagOf(format), ItagInfo.ItagType.AUDIO, MediaFormat.M4A, null, 0)
                    item.codec = format.codecs
                    item.bitrate = format.bandwidth
                    item.audioChannels = STEREO
                    item.applyRanges(format)
                    AudioStream(
                        id = streamId(bvid, "audio", format, index),
                        content = format.url,
                        format = MediaFormat.M4A,
                        itagItem = item,
                        averageBitrate = format.bandwidth,
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to build AudioStream for qn=${format.id}: ${e.message}")
                    null
                }
            }

    private const val STEREO = 2

    private const val NO_ITAG = -1

    /** Above YouTube's itags. */
    private const val ITAG_BASE = 1_000_000

    /** Stable per quality and codec; [NO_ITAG] without byte ranges: no DASH manifest. */
    private fun itagOf(format: BilibiliStreamFormat): Int {
        if (format.initRange == null || format.indexRange == null) return NO_ITAG
        val codec =
            when (format.codecs.substringBefore('.').lowercase(Locale.ROOT)) {
                "avc1" -> 1
                "hev1", "hvc1" -> 2
                "av01" -> 3
                else -> 0
            }
        return ITAG_BASE + format.id * 10 + codec
    }

    /** Live FLV as single muxed stream (no HLS). */
    fun liveFlvStream(url: String): VideoStream =
        VideoStream(
            id = "${ID_PREFIX}live-flv",
            content = url,
            format = null,
            itagItem = null,
            resolution = "",
            isVideoOnly = false,
        )

    private const val ID_PREFIX = "bilibili-"

    private fun streamId(
        bvid: String,
        kind: String,
        format: BilibiliStreamFormat,
        index: Int,
    ) = "$ID_PREFIX$bvid-$kind-${format.id}-$index"

    private fun ItagInfo.applyRanges(format: BilibiliStreamFormat) {
        format.initRange?.let {
            initStart = it.first.toInt()
            initEnd = it.last.toInt()
        }
        format.indexRange?.let {
            indexStart = it.first.toInt()
            indexEnd = it.last.toInt()
        }
    }

    private fun isSupportedAudio(codecs: String): Boolean {
        val codec = codecs.lowercase(Locale.ROOT)
        return !codec.startsWith("flac") && !codec.startsWith("ec-3")
    }

    /** "1080p"/"1080p60" label for [VideoCodecUtils.qualityHeightFromStream]; tier name, not pixel height (720x1280 = "720p"). */
    private fun resolutionLabel(format: BilibiliStreamFormat): String {
        val tier = tierHeight(format)
        val fps = parseFps(format.frameRate)
        return if (fps >= 50) "${tier}p$fps" else "${tier}p"
    }

    /** Quality id (qn) to tier height; unknown id: shorter side. */
    private val TIER_HEIGHT_BY_QN =
        mapOf(
            127 to 4320,
            126 to 2160,
            125 to 2160,
            120 to 2160,
            116 to 1080,
            112 to 1080,
            80 to 1080,
            74 to 720,
            64 to 720,
            32 to 480,
            16 to 360,
            6 to 240,
        )

    private fun tierHeight(format: BilibiliStreamFormat): Int =
        TIER_HEIGHT_BY_QN[format.id] ?: minOf(format.width, format.height).takeIf { it > 0 } ?: format.height

    /** "30.000" or "30000/1001"; 0 when absent, malformed or a zero denominator. */
    private fun parseFps(frameRate: String?): Int {
        val parts = frameRate?.split('/') ?: return 0
        if (parts.size > 2) return 0
        val numerator = parts[0].toDoubleOrNull() ?: return 0
        val denominator = if (parts.size == 2) parts[1].toDoubleOrNull() else 1.0
        return if (denominator == null || denominator == 0.0) 0 else (numerator / denominator).toInt()
    }
}

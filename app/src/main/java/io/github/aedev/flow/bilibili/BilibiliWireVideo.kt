package io.github.aedev.flow.bilibili

/*
 * Video endpoint JSON (view, playurl, player v2, related, popular), as PipePipeExtractor (GPL-3.0, commit aef9726d5b1172213066f60bc338eb4278651d61) reads it.
 * Used fields only.
 */

import io.github.aedev.flow.content.Frameset
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
internal data class ViewResponse(
    val code: Int = 0,
    val message: String = "",
    val data: ViewData? = null,
) {
    @Serializable
    data class ViewData(
        val bvid: String = "",
        val aid: Long = 0,
        val pic: String = "",
        val title: String = "",
        val desc: String = "",
        val pubdate: Long = 0,
        val duration: Int = 0,
        /** Uploader's partition: "游戏", "生活", ... */
        val tname: String = "",
        val owner: Owner = Owner(),
        val stat: Stat = Stat(),
        val pages: List<Page> = emptyList(),
        val rights: Rights = Rights(),
    )

    @Serializable
    data class Owner(
        val mid: Long = 0,
        val name: String = "",
        val face: String = "",
    )

    @Serializable
    data class Stat(
        val view: Long = 0,
        val like: Long = 0,
    )

    @Serializable
    data class Page(
        val cid: Long = 0,
        val page: Int = 1,
        val part: String = "",
        val duration: Int = 0,
    )

    @Serializable
    data class Rights(
        val pay: Int = 0,
    )
}

@Serializable
internal data class PlayUrlResponse(
    val code: Int = 0,
    val message: String = "",
    val data: PlayUrlData? = null,
) {
    @Serializable
    data class PlayUrlData(
        val dash: Dash? = null,
        @SerialName("v_voucher") val voucher: String = "",
    ) {
        val hasStreams get() = !dash?.video.isNullOrEmpty() || !dash?.audio.isNullOrEmpty()
    }

    @Serializable
    data class Dash(
        val video: List<DashItem>? = null,
        val audio: List<DashItem>? = null,
        val dolby: Dolby? = null,
        val flac: Flac? = null,
    )

    @Serializable
    data class Dolby(
        val audio: List<DashItem>? = null,
    )

    @Serializable
    data class Flac(
        val audio: DashItem? = null,
    )

    @Serializable
    data class DashItem(
        val id: Int = 0,
        @SerialName("baseUrl") val baseUrl: String = "",
        @SerialName("backupUrl") val backupUrl: List<String>? = null,
        val bandwidth: Int = 0,
        val codecs: String = "",
        val width: Int = 0,
        val height: Int = 0,
        @SerialName("frameRate") val frameRate: String? = null,
        @SerialName("SegmentBase") val segmentBase: SegmentBase? = null,
    ) {
        fun toFormat(): BilibiliStreamFormat? {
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
    }

    @Serializable
    data class SegmentBase(
        @SerialName("Initialization") val initialization: String? = null,
        @SerialName("indexRange") val indexRange: String? = null,
    )
}

@Serializable
internal data class PlayerV2Response(
    val code: Int = 0,
    val data: Data? = null,
) {
    @Serializable
    data class Data(
        @SerialName("view_points") val viewPoints: List<ViewPoint> = emptyList(),
    )

    @Serializable
    data class ViewPoint(
        val content: String = "",
        val from: Long = 0,
        val imgUrl: String = "",
    )

    fun toChapters(): List<BilibiliChapter> =
        data
            ?.viewPoints
            .orEmpty()
            .filter { it.content.isNotBlank() }
            .map { BilibiliChapter(it.content, it.from.toInt(), it.imgUrl.ifBlank { null }) }
}

@Serializable
internal data class VideoshotResponse(
    val code: Int = 0,
    val data: Data? = null,
) {
    @Serializable
    data class Data(
        val image: List<String> = emptyList(),
        /** Frame timestamps (seconds), leading placeholder. */
        val index: List<Int> = emptyList(),
        @SerialName("img_x_len") val columns: Int = 0,
        @SerialName("img_y_len") val rows: Int = 0,
        @SerialName("img_x_size") val frameWidth: Int = 0,
        @SerialName("img_y_size") val frameHeight: Int = 0,
    )

    /** One per width, small to large; empty on error code or frameless sheet grid. */
    fun toFramesets(): List<Frameset> {
        val shot = data?.takeIf { code == 0 } ?: return emptyList()
        val perSheet = shot.columns * shot.rows
        val times = shot.index.drop(1).take(shot.image.size * perSheet)
        if (shot.image.isEmpty() || perSheet <= 0 || shot.frameWidth <= 0 || shot.frameHeight <= 0 || times.size < 2) return emptyList()
        val intervalMs = ((times.last() - times.first()) * 1000.0 / (times.size - 1)).roundToInt()
        if (intervalMs <= 0) return emptyList()
        val sheets = shot.image.map { if (it.startsWith("//")) "https:$it" else it }
        val startsMs = times.map { it * 1000L }
        return previewSizes(shot.frameWidth, shot.frameHeight).map { (width, height) ->
            val urls = if (width == shot.frameWidth) sheets else sheets.map { resizedImage(it, width * shot.columns) }
            Frameset(urls, width, height, times.size, intervalMs, shot.columns, shot.rows, startsMs)
        }
    }

    /** Long side within [PREVIEW_SIZES]; 480 px grid: 50 MB+ decoded per sheet. */
    private fun previewSizes(
        width: Int,
        height: Int,
    ): List<Pair<Int, Int>> {
        val longSide = maxOf(width, height)
        return PREVIEW_SIZES
            .map { minOf(it, longSide) }
            .distinct()
            .map { (width * it / longSide).coerceAtLeast(1) to (height * it / longSide).coerceAtLeast(1) }
    }
}

@Serializable
internal data class RelatedResponse(
    val code: Int = 0,
    val data: List<Item>? = null,
) {
    @Serializable
    data class Item(
        val bvid: String = "",
        val aid: Long = 0,
        val title: String = "",
        val pic: String = "",
        val duration: Int = 0,
        val pubdate: Long = 0,
        val tname: String = "",
        val owner: ViewResponse.Owner = ViewResponse.Owner(),
        val stat: ViewResponse.Stat = ViewResponse.Stat(),
    ) {
        fun toRelated(): BilibiliRelated? {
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
    }
}

@Serializable
internal data class PopularResponse(
    val code: Int = 0,
    val data: Data? = null,
) {
    @Serializable
    data class Data(
        val list: List<RelatedResponse.Item>? = null,
    )
}

private val PREVIEW_SIZES = listOf(160, 320)

/** "0-993", inclusive. */
private fun String.toRange(): LongRange? {
    val parts = split("-")
    if (parts.size != 2) return null
    val start = parts[0].toLongOrNull() ?: return null
    val end = parts[1].toLongOrNull() ?: return null
    return start..end
}

package io.github.aedev.flow.localserver.phone

import android.net.Uri
import io.github.aedev.flow.bilibili.serviceIdOfVideo
import io.github.aedev.flow.data.local.entity.DownloadFileType
import io.github.aedev.flow.data.local.entity.DownloadItemEntity
import io.github.aedev.flow.data.local.entity.DownloadItemStatus
import io.github.aedev.flow.data.local.entity.DownloadWithItems
import io.github.aedev.flow.data.video.DownloadStreamPolicy
import io.github.aedev.flow.data.video.storage.DownloadFiles
import io.github.aedev.flow.localserver.api.Listing
import io.github.aedev.flow.localserver.api.VideoCard
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.localserver.http.BadRequestException
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.Reply
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.source.streams
import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.localserver.web.WebFormat
import io.github.aedev.flow.player.stream.VideoCodecUtils
import io.github.aedev.flow.player.stream.model.VideoStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream

// GET /api/v1/downloads: finished, newest first
// GET /downloadfile?serviceId&id: saved file, Range support, path from download row only

internal class DownloadQuality(
    val height: Int,
    val codecs: List<String>,
)

/** Downloadable heights, tallest first, each with codec keys in preference order. */
internal fun downloadQualities(streams: List<VideoStream>): List<DownloadQuality> {
    val byHeight = streams.filter { it.height > 0 }.groupBy { it.height }
    return byHeight.keys.sortedDescending().map { height ->
        val codecs =
            byHeight
                .getValue(height)
                .map { VideoCodecUtils.codecKeyFromMimeType("video/mp4; codecs=\"${it.codec.orEmpty()}\"") }
                .distinct()
                .sortedBy { DownloadStreamPolicy.DOWNLOAD_CODEC_PRIORITY[it] ?: Int.MAX_VALUE }
        DownloadQuality(height, codecs)
    }
}

/** Finished download item: video, else audio. */
private fun DownloadWithItems.playableItem(): DownloadItemEntity? =
    items.firstOrNull { it.fileType == DownloadFileType.VIDEO && it.status == DownloadItemStatus.COMPLETED }
        ?: items.firstOrNull { it.fileType == DownloadFileType.AUDIO && it.status == DownloadItemStatus.COMPLETED }

private fun HistoryDbHelper.finishedDownloads(): List<DownloadWithItems> {
    val all = runBlocking { localServerEntryPoint(appContext).videoDownloadManager().allDownloads.first() }
    return all
        .filter { it.overallStatus == DownloadItemStatus.COMPLETED }
        .filter { download -> download.playableItem()?.let { DownloadFiles.exists(appContext, it.filePath) } == true }
        .sortedByDescending { it.download.createdAt }
}

internal fun RequestContext.handleApiDownloads(): Listing {
    val videos =
        dbHelper.finishedDownloads().map { entry ->
            val download = entry.download
            val id = LocalServerMedia.getVideoId(download.videoId)
            val serviceId = serviceIdOfVideo(id)
            VideoCard(
                id = id,
                url = videoIdToUrl(download.videoId, serviceId),
                serviceId = serviceId,
                title = download.title,
                channelName = download.uploader,
                channelId = if (download.channelId.isNotEmpty()) channelIdToUrl(download.channelId, serviceId) else "",
                thumbnailUrl = WebFormat.getThumbnailUrl(download.thumbnailUrl),
                channelThumbnailUrl = "",
                duration = download.duration.toInt(),
                viewCount = -1,
                uploadDate = "",
                isLive = false,
                isShort = false,
                progress = 0,
                // Local file playback (watch?...&local=1).
                local = true,
                sizeBytes = entry.totalSize,
            )
        }
    return Listing(videos)
}

/** Length and offset stream (file or SAF). */
private class DownloadSource(
    val length: Long,
    private val open: (Long) -> InputStream,
) {
    fun streamFrom(start: Long): InputStream = open(start)
}

private fun HistoryDbHelper.sourceOf(path: String): DownloadSource? {
    if (!DownloadFiles.isDocument(path)) {
        val file = File(path)
        if (!file.isFile) return null
        return DownloadSource(file.length()) { start ->
            FileInputStream(file).also { it.channel.position(start) }
        }
    }
    val resolver = appContext.contentResolver
    val uri = Uri.parse(path)
    val length = runCatching { resolver.openFileDescriptor(uri, "r")?.use { it.statSize } }.getOrNull() ?: return null
    return DownloadSource(length) { start ->
        val descriptor = resolver.openFileDescriptor(uri, "r") ?: throw IOException("The document cannot be opened")
        object : FileInputStream(descriptor.fileDescriptor) {
            init {
                channel.position(start)
            }

            override fun close() {
                super.close()
                descriptor.close()
            }
        }
    }
}

private fun contentTypeOf(path: String): String =
    when (path.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v", "mov" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "m4a", "aac" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "ogg", "opus" -> "audio/ogg"
        else -> "application/octet-stream"
    }

/** Single range (`a-b`, `a-`, `-n`) to inclusive bounds; null if unsatisfiable. */
internal fun parseByteRange(
    header: String?,
    length: Long,
): LongRange? {
    if (header == null || !header.startsWith("bytes=") || length <= 0) return null
    val spec = header.removePrefix("bytes=").substringBefore(',').trim()
    val dash = spec.indexOf('-')
    if (dash < 0) return null
    val from = spec.substring(0, dash).toLongOrNull()
    val to = spec.substring(dash + 1).toLongOrNull()
    if (from == null) {
        // suffix range
        return if (to == null || to <= 0) null else maxOf(0, length - to) until length
    }
    if (from >= length) return null
    val last = minOf(to ?: (length - 1), length - 1)
    return if (last >= from) from..last else null
}

internal fun RequestContext.handleDownloadFile(
    reply: Reply,
    params: Query,
    requestHeaders: Map<String, String>,
) {
    val videoId = params["id"]?.let(LocalServerMedia::getVideoId).orEmpty()
    if (videoId.isEmpty()) throw BadRequestException("Missing 'id' parameter")
    val download = runBlocking { localServerEntryPoint(dbHelper.appContext).videoDownloadManager().getDownloadWithItems(videoId) }
    val item = download?.takeIf { it.overallStatus == DownloadItemStatus.COMPLETED }?.playableItem()
    val source = item?.let { dbHelper.sourceOf(it.filePath) }
    if (item == null || source == null) {
        reply.send(404, "This video is not downloaded.", "text/plain; charset=UTF-8")
        return
    }

    val rangeHeader = requestHeaders.entries.firstOrNull { it.key.equals("Range", ignoreCase = true) }?.value
    val range = parseByteRange(rangeHeader, source.length)
    if (rangeHeader != null && range == null && source.length > 0) {
        reply.sendBytes(416, ByteArray(0), "text/plain", mapOf("Content-Range" to "bytes */${source.length}"))
        return
    }
    val start = range?.first ?: 0L
    val end = range?.last ?: (source.length - 1)
    val count = if (source.length == 0L) 0L else end - start + 1

    val headers = mutableMapOf("Accept-Ranges" to "bytes")
    if (range != null) headers["Content-Range"] = "bytes $start-$end/${source.length}"
    reply.stream(if (range != null) 206 else 200, contentTypeOf(item.filePath), count, headers) { out ->
        if (count == 0L) return@stream
        try {
            source.streamFrom(start).use { input ->
                val buffer = ByteArray(64 * 1024)
                var left = count
                while (left > 0) {
                    val read = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    left -= read
                }
            }
        } catch (e: IOException) {
            // Client abort (seek).
        }
    }
}

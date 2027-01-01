package io.github.aedev.flow.localserver.source

import android.net.Uri
import android.util.Log
import androidx.media3.datasource.DataSpec
import io.github.aedev.flow.innertube.models.response.PlayerResponse
import io.github.aedev.flow.player.datasource.RefusedStreamSwapper
import io.github.aedev.flow.player.datasource.StreamSwapTable
import io.github.aedev.flow.player.error.StreamDenialClassifier
import io.github.aedev.flow.player.error.StreamDenialKind
import io.github.aedev.flow.player.stream.ClientGateTracker
import io.github.aedev.flow.player.stream.InnerTubeStreamBridge
import io.github.aedev.flow.player.stream.InnerTubeVideoStreamExtractor
import io.github.aedev.flow.player.stream.TizenStreamResolver
import io.github.aedev.flow.player.stream.model.AudioStream
import io.github.aedev.flow.player.stream.model.VideoStream
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/** PoToken-attested multi-client InnerTube streams (metadata: [LocalServerYouTubeInfo]). */
internal object LocalServerYouTubeStreams {
    private const val TAG = "LocalServerYouTube"
    private const val EXTRACTION_TTL_MS = 50 * 60 * 1000L
    private const val EXTRACTION_TIMEOUT_MS = 45_000L

    // Shared PoToken WebView: long wait means queued behind in-app mint.
    private const val SLOW_EXTRACTION_WARNING_MS = 4000L

    private class CachedExtraction(
        val result: InnerTubeVideoStreamExtractor.VideoExtractionResult?,
        val expiresAtMs: Long,
    )

    private val extractionCache = ConcurrentHashMap<String, CachedExtraction>()
    private val extractionLock = Mutex()

    /** Cached InnerTube extraction; null if all clients fail. */
    suspend fun extractionFor(videoId: String): InnerTubeVideoStreamExtractor.VideoExtractionResult? {
        cached(videoId)?.let { return it.result }
        // Serialized: parallel calls drop WebView/parser replies.
        return extractionLock.withLock { cached(videoId)?.result ?: extract(videoId) }
    }

    private fun cached(videoId: String): CachedExtraction? =
        extractionCache[videoId]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }

    private suspend fun extract(videoId: String): InnerTubeVideoStreamExtractor.VideoExtractionResult? {
        val startedMs = System.currentTimeMillis()
        var finished = false
        val result =
            withTimeoutOrNull(EXTRACTION_TIMEOUT_MS) {
                walledToTizen(directStreams(videoId), videoId).also { finished = true }
            }
        val elapsedMs = System.currentTimeMillis() - startedMs
        if (elapsedMs >= SLOW_EXTRACTION_WARNING_MS) {
            Log.w(TAG, "extract($videoId) took ${elapsedMs}ms - likely queued behind the shared PoToken WebView")
        }
        if (!finished) {
            Log.w(TAG, "extract($videoId) gave no answer in ${EXTRACTION_TIMEOUT_MS}ms")
            return null
        }
        result?.let { swapper.register(videoId, (it.videoFormats + it.audioFormats).map { format -> format.url }) }
        extractionCache[videoId] = CachedExtraction(result, System.currentTimeMillis() + EXTRACTION_TTL_MS)
        extractionCache.entries.removeIf { it.value.expiresAtMs < System.currentTimeMillis() }
        return result
    }

    /** Direct URLs only: browsers open no SABR session. */
    private suspend fun directStreams(videoId: String): InnerTubeVideoStreamExtractor.VideoExtractionResult? =
        InnerTubeVideoStreamExtractor.extract(videoId, sabrPlayable = false)

    // MWEB/WEB URLs wall at ~60 s (SABR unsupported); TV_TIZEN exempt.
    val WEB_CLIENTS = setOf("MWEB", "WEB")
    private val walled: MutableSet<String> = ConcurrentHashMap.newKeySet()

    // Swap: refused URL to byte-identical file from serving source.
    private val swapTable = StreamSwapTable()
    private val swapper = RefusedStreamSwapper(swapTable, reportDenied = ::reportDenied, resolve = ::replacementsFor)

    /** Refusal classification and client demotion (MWEB/WEB excluded). */
    private fun reportDenied(url: String?): StreamDenialKind =
        if (StreamDenialClassifier.clientOf(url)?.uppercase() in WEB_CLIENTS) {
            StreamDenialClassifier.classify(url)
        } else {
            ClientGateTracker.reportDenied(url)
        }

    private suspend fun replacementsFor(
        videoId: String,
        kind: StreamDenialKind,
    ): List<PlayerResponse.StreamingData.Format>? {
        val result =
            when (kind) {
                StreamDenialKind.URL_EXPIRED -> directStreams(videoId)
                else -> TizenStreamResolver.resolve(videoId)
            } ?: return null
        return result.videoFormats + result.audioFormats
    }

    /** [url] swap replacement, else [url]. */
    fun swapped(url: String): String = swapTable.rewrite(url) ?: url

    /** Records replacement for refused [url]. */
    fun swapRefused(url: String): Boolean {
        if (swapTable.videoFor(url) == null) {
            reportDenied(url)
            return false
        }
        return swapper.onRefused(DataSpec(Uri.parse(url)), url)
    }

    /** Web-client refusal: TV_TIZEN onward. */
    fun markWalled(videoId: String) {
        if (walled.add(videoId)) invalidate(videoId)
    }

    private suspend fun walledToTizen(
        result: InnerTubeVideoStreamExtractor.VideoExtractionResult?,
        videoId: String,
    ): InnerTubeVideoStreamExtractor.VideoExtractionResult? {
        if (result == null || videoId !in walled || result.usedClient.clientName.uppercase() !in WEB_CLIENTS) return result
        val tizen = TizenStreamResolver.resolve(videoId)
        Log.d(TAG, "walled web streams for $videoId: TV_TIZEN ${if (tizen != null) "answered" else "unavailable"}")
        return tizen ?: result
    }

    /** Negative cache hit. */
    fun hasFailed(videoId: String): Boolean = cached(videoId)?.let { it.result == null } == true

    /** Negative cache eviction; playable entries kept. */
    fun forgetFailure(videoId: String) {
        if (hasFailed(videoId)) invalidate(videoId)
    }

    /** Serialized session [reset]; full extraction cache flush. */
    suspend fun restartWith(reset: suspend () -> Unit) =
        extractionLock.withLock {
            reset()
            extractionCache.clear()
            walled.clear()
        }

    /** Stale extraction drop (re-mint after GVS denial). */
    fun invalidate(videoId: String) {
        extractionCache.remove(videoId)
    }
}

/** InnerTube video-only and audio streams (muxed empty). */
internal class YouTubeStreamLists(
    private val extraction: InnerTubeVideoStreamExtractor.VideoExtractionResult?,
) : StreamLists {
    override val length: Long
        get() =
            extraction
                ?.playerResponse
                ?.videoDetails
                ?.lengthSeconds
                ?.toLongOrNull() ?: 0L

    override val videoStreams: List<VideoStream> get() = emptyList()
    override val hlsUrl: String? get() = extraction?.liveHlsUrl

    override val videoOnlyStreams: List<VideoStream> by lazy {
        extraction?.let { InnerTubeStreamBridge.convertVideoFormats(it.videoFormats) }.orEmpty()
    }

    override val audioStreams: List<AudioStream> by lazy {
        extraction?.let { InnerTubeStreamBridge.convertAudioFormats(it.audioFormats) }.orEmpty()
    }
}

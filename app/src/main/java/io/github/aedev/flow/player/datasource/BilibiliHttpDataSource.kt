package io.github.aedev.flow.player.datasource

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import io.github.aedev.flow.player.error.PlayerDiagnostics
import io.github.aedev.flow.player.error.StreamDenialClassifier

/** Bilibili CDN transfer: hedged two-mirror open ([HedgedOpen]), throughput to [BilibiliMirrors]. */
@UnstableApi
internal class BilibiliHttpDataSource(
    private val defaultRequestProperties: Map<String, String>,
) : BaseDataSource(true),
    HttpDataSource {
    private var dataSource: DataSource? = null
    private var currentUri: Uri? = null

    private class OpenedSource(
        val source: DataSource,
        val length: Long,
    )

    private var transfer: BilibiliMirrors.Transfer? = null

    @UnstableApi
    override fun open(dataSpec: DataSpec): Long {
        currentUri = dataSpec.uri
        transfer = null

        val factory =
            OkHttpDataSource
                .Factory(YouTubeHttpDataSource.sharedClient())
                .setUserAgent(BilibiliHttpSupport.USER_AGENT)

        val requestHeaders = LinkedHashMap<String, String>()
        requestHeaders.putAll(defaultRequestProperties)
        requestHeaders.putAll(BilibiliHttpSupport.headers())
        factory.setDefaultRequestProperties(requestHeaders)

        val startedMs = SystemClock.elapsedRealtime()
        return try {
            val winner =
                BilibiliHttpSupport.openFastest(
                    url = dataSpec.uri.toString(),
                    open = { url ->
                        val source = factory.createDataSource()
                        try {
                            OpenedSource(source, source.open(dataSpec.withUri(Uri.parse(url))))
                        } catch (e: Throwable) {
                            runCatching { source.close() }
                            throw e
                        }
                    },
                    close = { runCatching { it.source.close() } },
                )
            dataSource = winner.value.source
            val openedUri = Uri.parse(winner.url)
            currentUri = openedUri
            transfer = BilibiliMirrors.Transfer(winner.url)
            // Log filter: hedged or slow opens.
            val answeredMs = SystemClock.elapsedRealtime() - startedMs
            if (winner.hedged || answeredMs >= BilibiliHttpSupport.SLOW_OPEN_LOG_MS) {
                Log.w(
                    "BiliCdn",
                    "open host=${openedUri.host} pos=${dataSpec.position} reqLen=${dataSpec.length} " +
                        "answeredInMs=$answeredMs hedged=${winner.hedged}",
                )
            }
            winner.value.length
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode == 403) logForbidden(dataSpec)
            throw e
        } catch (e: java.io.IOException) {
            // Seek cancellation excluded.
            if (e !is java.io.InterruptedIOException && e.cause !is java.io.InterruptedIOException) {
                Log.w(
                    "BiliCdn",
                    "open FAILED host=${dataSpec.uri.host} pos=${dataSpec.position} " +
                        "afterMs=${SystemClock.elapsedRealtime() - startedMs} ${e::class.java.simpleName}: ${e.message}",
                )
            }
            throw e
        }
    }

    private fun logForbidden(dataSpec: DataSpec) {
        val url = dataSpec.uri.toString()
        val expiry = StreamDenialClassifier.describeExpiry(url)
        val kind = StreamDenialClassifier.classify(url)
        val client = StreamDenialClassifier.clientOf(url)
        val itag = StreamDenialClassifier.itagOf(url)
        val pot = StreamDenialClassifier.hasPoToken(url)
        Log.w(
            TAG,
            "HTTP 403 isBili=true c=$client itag=$itag mime=${StreamDenialClassifier.queryParam(url, "mime")} " +
                "pot=$pot range=${dataSpec.position}+${dataSpec.length} $expiry denial=$kind",
        )
        PlayerDiagnostics.logWarning(
            TAG,
            "403 isBili=true c=$client itag=$itag pot=$pot range=${dataSpec.position}+${dataSpec.length} $expiry denial=$kind",
        )
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        val source = dataSource ?: return C.RESULT_END_OF_INPUT
        val measured = transfer ?: return source.read(buffer, offset, length)
        return measured.read { source.read(buffer, offset, length).toLong() }.toInt()
    }

    override fun close() {
        transfer?.finish()
        transfer = null
        dataSource?.close()
        dataSource = null
    }

    override fun getUri(): Uri? = currentUri

    override fun getResponseCode(): Int = (dataSource as? HttpDataSource)?.responseCode ?: -1

    override fun getResponseHeaders(): Map<String, List<String>> = (dataSource as? HttpDataSource)?.responseHeaders ?: emptyMap()

    override fun clearAllRequestProperties() {}

    override fun clearRequestProperty(name: String) {}

    override fun setRequestProperty(
        name: String,
        value: String,
    ) {}

    private companion object {
        const val TAG = "YouTubeHttpDataSource"
    }
}

package io.github.aedev.flow.player.datasource

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import io.github.aedev.flow.bilibili.BilibiliSubtitleText

/** Per-[open] routing: Bilibili CDN to [BilibiliHttpDataSource], its subtitles through [BilibiliSubtitleText], else [youTube]. */
@UnstableApi
internal class BilibiliRoutingDataSource(
    private val youTube: HttpDataSource,
    private val newBilibiliSource: () -> HttpDataSource,
    private val newSubtitleSource: () -> HttpDataSource,
) : BaseDataSource(true),
    HttpDataSource {
    private var active: HttpDataSource? = null

    @UnstableApi
    override fun open(dataSpec: DataSpec): Long {
        val source =
            when {
                BilibiliHttpSupport.isBilibiliCdnUri(dataSpec.uri) -> newBilibiliSource()
                BilibiliSubtitleText.handles(dataSpec.uri.toString()) -> newSubtitleSource()
                else -> youTube
            }
        active = source
        return source.open(dataSpec)
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int = active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun close() {
        active?.close()
        active = null
    }

    override fun getUri(): Uri? = active?.uri

    override fun getResponseCode(): Int = active?.responseCode ?: -1

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()

    override fun clearAllRequestProperties() {}

    override fun clearRequestProperty(name: String) {}

    override fun setRequestProperty(
        name: String,
        value: String,
    ) {}

    companion object {
        /** [youTube] except Bilibili CDN → [BilibiliHttpDataSource] with [requestProperties]. */
        fun around(
            youTube: HttpDataSource,
            requestProperties: Map<String, String>,
        ): HttpDataSource = BilibiliRoutingDataSource(youTube, { BilibiliHttpDataSource(requestProperties) }, ::subtitleSource)

        private fun subtitleSource(): HttpDataSource =
            OkHttpDataSource
                .Factory(
                    YouTubeHttpDataSource
                        .sharedClient()
                        .newBuilder()
                        .addInterceptor(BilibiliSubtitleText)
                        .build(),
                ).setUserAgent(BilibiliHttpSupport.USER_AGENT)
                .createDataSource()
    }
}

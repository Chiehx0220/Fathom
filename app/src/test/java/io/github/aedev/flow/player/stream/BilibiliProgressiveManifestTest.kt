package io.github.aedev.flow.player.stream

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.bilibili.BilibiliStreamFormat
import io.github.aedev.flow.player.resolver.ManifestGenerator
import io.github.aedev.flow.player.stream.model.Stream
import org.junit.Test

/** Bilibili streams through YouTube's manifest generator. */
class BilibiliProgressiveManifestTest {
    private fun format(
        id: Int = 32,
        codecs: String = "avc1.640033",
        initRange: LongRange? = 0L..999L,
        indexRange: LongRange? = 1000L..1999L,
    ) = BilibiliStreamFormat(
        id = id,
        url = "https://upos-sz-mirrorcosov.bilivideo.com/v/1.m4s?a=1&b=2",
        backupUrls = emptyList(),
        codecs = codecs,
        bandwidth = 286_940,
        width = 852,
        height = 480,
        frameRate = "30.000",
        initRange = initRange,
        indexRange = indexRange,
    )

    private fun manifest(stream: Stream) = ManifestGenerator.generateProgressiveManifest(stream, stream.itagItem!!, durationSeconds = 177)

    @Test
    fun `a video names its ranges, codec, length and escaped url`() {
        val manifest = manifest(BilibiliStreamBridge.convertVideoFormats("BV1", listOf(format())).single())!!

        assertThat(manifest).contains("indexRange=\"1000-1999\"")
        assertThat(manifest).contains("range=\"0-999\"")
        assertThat(manifest).contains("codecs=\"avc1.640033\"")
        assertThat(manifest).contains("PT177.000S")
        assertThat(manifest).contains("a=1&amp;b=2")
    }

    @Test
    fun `audio keeps its full codec string`() {
        val audio = BilibiliStreamBridge.convertAudioFormats("BV1", listOf(format(id = 30280, codecs = "mp4a.40.5"))).single()

        assertThat(manifest(audio)).contains("codecs=\"mp4a.40.5\"")
    }

    @Test
    fun `a stream without ranges gets no manifest and plays progressively`() {
        val stream = BilibiliStreamBridge.convertVideoFormats("BV1", listOf(format(initRange = null, indexRange = null))).single()

        assertThat(manifest(stream)).isNull()
    }

    @Test
    fun `every quality and codec has its own itag`() {
        val formats = listOf(32, 80).flatMap { id -> listOf("avc1.64", "hev1.1", "av01.0").map { format(id, it) } }
        val itags = BilibiliStreamBridge.convertVideoFormats("BV1", formats).map { it.itag }

        assertThat(itags.toSet()).hasSize(formats.size)
        assertThat(itags.all { it > 0 }).isTrue()
    }
}

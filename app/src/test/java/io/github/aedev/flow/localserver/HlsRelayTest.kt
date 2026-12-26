package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.media.hlsRelayPath
import io.github.aedev.flow.localserver.media.isLiveGateway
import io.github.aedev.flow.localserver.media.isYouTubeLiveHls
import io.github.aedev.flow.localserver.media.liveRelayHeaders
import io.github.aedev.flow.localserver.media.rewriteHlsPlaylist
import org.junit.Test

class HlsRelayTest {
    private val base = "https://d1--cn-gotcha208.bilivideo.com/live-bvc/123/index.m3u8?expires=9"

    @Test
    fun `every address of a playlist goes through the relay`() {
        val playlist =
            """
            #EXTM3U
            #EXT-X-MAP:URI="h123.m4s"
            #EXTINF:1.0,
            1.m4s?x=1
            """.trimIndent()

        val out = rewriteHlsPlaylist(playlist, base).lines()

        assertThat(out[1]).isEqualTo(
            "#EXT-X-MAP:URI=\"" + hlsRelayPath("https://d1--cn-gotcha208.bilivideo.com/live-bvc/123/h123.m4s") + "\"",
        )
        assertThat(out[3]).isEqualTo(hlsRelayPath("https://d1--cn-gotcha208.bilivideo.com/live-bvc/123/1.m4s?x=1"))
    }

    @Test
    fun `an absolute address is kept and the content steering tag is dropped`() {
        val playlist =
            """
            #EXTM3U
            #EXT-X-CONTENT-STEERING:SERVER-URI="https://steer.example/x",PATHWAY-ID="a"
            #EXT-X-STREAM-INF:BANDWIDTH=1000
            https://other.bilivideo.com/live/a.m3u8
            """.trimIndent()

        val out = rewriteHlsPlaylist(playlist, base)

        assertThat(out).doesNotContain("STEERING")
        assertThat(out).contains(hlsRelayPath("https://other.bilivideo.com/live/a.m3u8"))
    }

    @Test
    fun `the live gateway that hands out a room's master playlist is relayed, and nothing else on its host`() {
        val gateway = "https://api.live.bilibili.com/xlive/play-gateway/master/url?cid=545068&qn=250"

        assertThat(isLiveGateway(gateway)).isTrue()
        assertThat(isLiveGateway("https://api.live.bilibili.com/room/v1/Room/get_info?room_id=1")).isFalse()
        assertThat(isLiveGateway("http://api.live.bilibili.com/xlive/play-gateway/master/url")).isFalse()
        assertThat(isLiveGateway("https://evil.example/xlive/play-gateway/master/url")).isFalse()
        assertThat(isLiveGateway("https://api.live.bilibili.com.evil.example/xlive/play-gateway/master/url")).isFalse()
        assertThat(isLiveGateway("not a url")).isFalse()
    }

    @Test
    fun `YouTube live manifests and segments are relayed, and nothing else`() {
        assertThat(isYouTubeLiveHls("https://manifest.googlevideo.com/api/manifest/hls_variant/id/a/file/index.m3u8")).isTrue()
        assertThat(isYouTubeLiveHls("https://rr4---sn-abc.googlevideo.com/videoplayback/id/a/file/seg.ts")).isTrue()
        assertThat(isYouTubeLiveHls("http://manifest.googlevideo.com/api/manifest/hls_variant/id/a")).isFalse()
        assertThat(isYouTubeLiveHls("https://manifest.googlevideo.com/other")).isFalse()
        assertThat(isYouTubeLiveHls("https://googlevideo.com.evil.example/api/manifest/hls_variant")).isFalse()
        assertThat(isYouTubeLiveHls("https://evil.example/videoplayback")).isFalse()
    }

    @Test
    fun `relay headers are given only to live stream addresses`() {
        assertThat(liveRelayHeaders("https://manifest.googlevideo.com/api/manifest/hls_variant/id/a")).isEmpty()
        assertThat(liveRelayHeaders("https://evil.example/live.m3u8")).isNull()
        assertThat(liveRelayHeaders("")).isNull()
    }
}

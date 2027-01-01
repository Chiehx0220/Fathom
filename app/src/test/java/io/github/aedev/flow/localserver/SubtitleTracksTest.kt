package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.api.subtitleTracks
import io.github.aedev.flow.localserver.api.webKey
import io.github.aedev.flow.player.stream.CaptionFormat
import io.github.aedev.flow.player.stream.ResolvedCaption
import org.junit.Test

/** Web subtitle list: native labels, label suffixes, one address per track. */
class SubtitleTracksTest {
    private fun caption(
        tag: String,
        auto: Boolean = false,
        name: String? = null,
        id: String? = null,
        query: String = "",
    ) = ResolvedCaption(tag, auto, "https://captions.example/t?lang=$tag$query", CaptionFormat.VTT, name = name, trackId = id)

    private fun tracksOf(vararg captions: ResolvedCaption) =
        zooInfo().apply { subtitles = captions.toList() }.subtitleTracks(serviceId = 0, encodedUrl = "zoo")

    @Test
    fun `suffix tells generated and translated tracks apart`() {
        val kinds =
            tracksOf(
                caption("en", name = "English (creator)", id = ".en"),
                caption("en", auto = true, name = "English (auto-generated)", id = "a.en"),
                caption("fr", auto = true),
                caption("zh-TW", auto = true, query = "&tlang=zh-TW"),
            ).map { it.kind }

        assertThat(kinds).containsExactly(null, null, "auto", "translated").inOrder()
    }

    @Test
    fun `two tracks in one language keep their own name and address`() {
        val captions = arrayOf(caption("en", name = "English", id = ".en"), caption("en", name = "English - SDH", id = ".en.SDH"))
        val tracks = tracksOf(*captions)

        assertThat(tracks.map { it.displayName }).containsExactly("English", "English - SDH").inOrder()
        assertThat(tracks.map { it.url }).containsNoDuplicates()
        assertThat(captions.map { it.webKey }).containsExactly(".en", ".en.SDH").inOrder()
    }
}

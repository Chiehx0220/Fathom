package io.github.aedev.flow.localserver

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Web watch page: phone captions, autoplay delay, comments and related switches. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = HiltTestApplication::class)
@HiltAndroidTest
class PlaybackPreferenceTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    @Test
    fun `preferred caption language is flagged only while auto captions are on`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val preferences = localServerEntryPoint(context).playerPreferences()
        val db = HistoryDbHelper(context)

        fun tracks() =
            listOf(SubtitleDto("en", "English", false, "/en"), SubtitleDto("zh-TW", "中文", false, "/zh"))
                .also(db::markAutoSubtitle)
                .map { it.autoShow == true }

        runBlocking {
            preferences.setPreferredSubtitleLanguage("zh")
            preferences.setAutoEnableSubtitles(true)
            assertThat(tracks()).containsExactly(false, true).inOrder()
            preferences.setAutoEnableSubtitles(false)
            assertThat(tracks()).containsExactly(false, false).inOrder()
        }
    }

    @Test
    fun `detail carries the phone switches`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val preferences = localServerEntryPoint(context).playerPreferences()
        val db = HistoryDbHelper(context)

        fun detail() = emptyDetail().also(db::applyWatchPreferences)

        runBlocking {
            preferences.setAutoplayCountdownSeconds(5)
            preferences.setCommentsEnabled(false)
            preferences.setShowRelatedVideos(false)
            detail().let {
                assertThat(it.autoplayDelaySeconds).isEqualTo(5)
                assertThat(it.hideComments).isTrue()
                assertThat(it.hideRelated).isTrue()
            }
            preferences.setCommentsEnabled(true)
            preferences.setShowRelatedVideos(true)
            preferences.setAutoplayCountdownSeconds(0)
            detail().let {
                assertThat(it.autoplayDelaySeconds).isEqualTo(0)
                assertThat(it.hideComments).isNull()
                assertThat(it.hideRelated).isNull()
            }
        }
    }

    private fun emptyDetail() =
        VideoDetail(
            id = "",
            url = "",
            serviceId = 0,
            title = "",
            channelName = "",
            channelId = "",
            thumbnailUrl = "",
            channelThumbnailUrl = "",
            duration = 0,
            viewCount = 0,
            likeCount = 0,
            uploadDate = "",
            description = "",
            descriptionType = "text",
            isLive = false,
            isShort = false,
            relatedVideos = emptyList(),
            relatedNextPage = null,
            playback = PlaybackDto(isAdaptive = false, qualities = emptyList(), playlistUrl = "", streamUrl = "", formats = emptyList()),
            subtitles = emptyList(),
            chapters = emptyList(),
            hasPreview = false,
        )
}

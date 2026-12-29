package io.github.aedev.flow.localserver

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.aedev.flow.localserver.phone.flushWatchSessions
import io.github.aedev.flow.localserver.source.streamInfo
import io.ktor.client.request.get
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

private const val VIDEO = "https://www.youtube.com/watch?v=jNQXAC9IVRw"
private const val CHANNEL = "https://www.youtube.com/channel/UC4QobU6STFB0P71PMvOGN5A"
private const val CHANNEL_ID = "UC4QobU6STFB0P71PMvOGN5A"

/** Web actions → native engagement writes. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = HiltTestApplication::class)
@HiltAndroidTest
class EngagementRouteTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    private val graph get() = localServerEntryPoint(ApplicationProvider.getApplicationContext())

    @Test
    fun `like keeps channel and duration`() {
        serverScenario {
            client.get("/rate_video?action=like&url=$VIDEO&title=Zoo&uploader=jawed&uploaderUrl=$CHANNEL&duration=19&serviceId=0")
            val like =
                graph
                    .likedVideosRepository()
                    .getAllLikedVideos()
                    .first()
                    .single()
            assertThat(like.channelId).isEqualTo(CHANNEL_ID)
            assertThat(like.durationSeconds).isEqualTo(19)
        }
    }

    @Test
    fun `repeated subscribe keeps the bell`() {
        serverScenario {
            client.get("/subscribe?action=subscribe&id=$CHANNEL&name=jawed")
            client.get("/subscribe?action=notify_on&id=$CHANNEL")
            client.get("/subscribe?action=subscribe&id=$CHANNEL&name=jawed")
            val saved = graph.subscriptionRepository().getSubscription(CHANNEL_ID).first()
            assertThat(saved?.isNotificationEnabled).isTrue()
            client.get("/subscribe?action=unsubscribe&id=$CHANNEL")
            assertThat(graph.subscriptionRepository().isSubscribed(CHANNEL_ID).first()).isFalse()
        }
    }

    @Test
    fun `progress reports grade a view once, when it ends`() {
        val source = FakeSource()
        serverScenario(source) {
            val progress = "/api/v1/watch_progress?id=$VIDEO&serviceId=0&durationSeconds=19&positionSeconds="
            // Autoplayed: no click lookup, only the grading one.
            client.get("${progress}0&event=start&auto=true")
            client.get("${progress}5")
            client.get("${progress}10")
            assertThat(source.calls).isEmpty()
            client.get("${progress}15&event=end")
            flushWatchSessions()
            source.awaitCalls(1)
            assertThat(source.calls.single()).startsWith("streamInfo")
            assertThat(client.get("/api/v1/sponsor/skipped?category=sponsor&ms=4000").status.value).isEqualTo(200)
        }
    }

    @Test
    fun `a click is recorded when a chosen video starts, not when its details are read`() {
        val source = FakeSource()
        serverScenario(source) {
            val progress = "/api/v1/watch_progress?id=$VIDEO&serviceId=0&durationSeconds=19&positionSeconds=0&event=start"
            client.get("$progress&view=auto&auto=true")
            Thread.sleep(200)
            assertThat(source.calls).isEmpty()
            client.get("$progress&view=chosen")
            source.awaitCalls(1)
            assertThat(source.calls.single()).startsWith("streamInfo")
        }
    }

    private fun FakeSource.awaitCalls(count: Int) {
        repeat(100) { if (calls.size < count) Thread.sleep(20) }
    }

    @Test
    fun `an idle view restating its position keeps newer progress from elsewhere`() {
        serverScenario {
            val history = graph.viewHistory()
            history.touchHistoryEntry(videoId = "jNQXAC9IVRw", title = "Zoo", duration = 19_000)
            val progress = "/api/v1/watch_progress?id=$VIDEO&durationSeconds=19&view=tab&positionSeconds="

            suspend fun stored() = history.getVideoHistory("jNQXAC9IVRw").first()?.position
            client.get("${progress}0&event=start")
            client.get("${progress}5")
            assertThat(stored()).isEqualTo(5_000)
            // Phone plays on.
            history.updatePlaybackProgress("jNQXAC9IVRw", 12_000, 19_000)
            client.get("${progress}5&event=left")
            assertThat(stored()).isEqualTo(12_000)
            client.get("/api/v1/watch_progress?id=$VIDEO&durationSeconds=19&view=unseen&positionSeconds=3&event=end")
            assertThat(stored()).isEqualTo(12_000)
            // Real movement in the same view wins again.
            client.get("${progress}7")
            assertThat(stored()).isEqualTo(7_000)
        }
    }

    @Test
    fun `deep flow and paused history are honoured`() {
        serverScenario {
            client.get("/api/v1/video?id=$VIDEO&serviceId=0")
            val history = graph.viewHistory()
            graph.playerPreferences().setDeepFlowActive(true)
            client.get("/api/v1/search?q=private&serviceId=0")
            assertThat(graph.searchHistoryRepository().getSearchHistoryFlow().first()).isEmpty()
            graph.playerPreferences().setDeepFlowActive(false)

            history.touchHistoryEntry(videoId = "jNQXAC9IVRw", title = "Zoo", duration = 19_000)
            graph.playerPreferences().setWatchHistoryPaused(true)
            client.get("/api/v1/watch_progress?id=$VIDEO&positionSeconds=9&durationSeconds=19")
            assertThat(history.getVideoHistory("jNQXAC9IVRw").first()?.position).isEqualTo(0)
            graph.playerPreferences().setWatchHistoryPaused(false)
        }
    }
}

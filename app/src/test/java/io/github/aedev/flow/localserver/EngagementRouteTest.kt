package io.github.aedev.flow.localserver

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.aedev.flow.data.local.entity.SubscriptionGroupEntity
import io.github.aedev.flow.data.recommendation.FlowNeuroEngine
import io.github.aedev.flow.data.recommendation.InteractionType
import io.github.aedev.flow.localserver.source.streamInfo
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.util.concurrent.CopyOnWriteArrayList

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
    fun `a chosen video clicks on start and is graded once, when it ends`() {
        val taught = CopyOnWriteArrayList<InteractionType>()
        mockkObject(FlowNeuroEngine.Companion)
        every { FlowNeuroEngine.onVideoInteractionAsync(any(), any(), any(), any(), any()) } answers {
            taught += thirdArg<InteractionType>()
        }
        val source = FakeSource()
        try {
            serverScenario(source) {
                graph.viewHistory().touchHistoryEntry(videoId = "jNQXAC9IVRw", title = "Zoo", duration = 19_000)
                val progress = "/api/v1/watch_progress?id=$VIDEO&serviceId=0&durationSeconds=19&positionSeconds="
                client.get("${progress}0&event=start&view=auto&auto=true")
                client.get("${progress}1&event=left&view=auto&auto=true")
                Thread.sleep(200)
                assertThat(taught).isEmpty()
                client.get("${progress}0&event=start&view=chosen")
                client.get("${progress}10&view=chosen")
                client.get("${progress}15&event=end&view=chosen")
                repeat(100) { if (taught.size < 2) Thread.sleep(20) }
                assertThat(taught).containsExactly(InteractionType.CLICK, InteractionType.WATCHED)
                assertThat(source.calls.single()).startsWith("streamInfo")
                assertThat(client.get("/api/v1/sponsor/skipped?category=sponsor&ms=4000").status.value).isEqualTo(200)
            }
        } finally {
            unmockkObject(FlowNeuroEngine.Companion)
        }
    }

    @Test
    fun `group chips follow the phone's hidden and Ungrouped settings`() {
        serverScenario {
            client.get("/subscribe?action=subscribe&id=$CHANNEL&name=jawed")
            val groups = graph.subscriptionGroupDao()
            groups.insertGroup(SubscriptionGroupEntity("Shown", ""))
            groups.insertGroup(SubscriptionGroupEntity("Hidden", ""))
            graph.playerPreferences().setSubscriptionGroupHidden("Hidden", hidden = true)
            graph.playerPreferences().setSubscriptionUngroupedEnabled(true)
            val chips = client.get("/api/v1/groups").bodyAsText()
            assertThat(chips).contains("\"label\":\"Shown\"")
            assertThat(chips).contains("\"label\":\"Ungrouped\"")
            assertThat(chips).doesNotContain("Hidden")
        }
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
            history.savePlaybackPosition("jNQXAC9IVRw", 12_000, 19_000, title = "Zoo")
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

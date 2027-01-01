package io.github.aedev.flow.ui.screens.subscriptions

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.model.Channel
import io.github.aedev.flow.data.model.Video
import io.mockk.every
import io.mockk.mockk
import org.junit.Test

class SubscriptionSourceTest {
    private fun video(videoId: String) = mockk<Video> { every { id } returns videoId }

    private val youTube = video("aqz-KE-bpKQ")
    private val bilibili = video("BV1Yw22znEgh")
    private val state =
        SubscriptionsUiState(
            subscribedChannels = listOf(mockk<Channel>()),
            recentVideos = listOf(youTube, bilibili),
            shorts = listOf(youTube),
        )

    @Test
    fun `picked source filters videos and Shorts, never channels`() {
        val shown = state.ofSource(HomeContentSourceFilter.BILIBILI)

        assertThat(shown.recentVideos).containsExactly(bilibili)
        assertThat(shown.shorts).isEmpty()
        assertThat(shown.subscribedChannels).isSameInstanceAs(state.subscribedChannels)
        assertThat(state.ofSource(HomeContentSourceFilter.MIX)).isSameInstanceAs(state)
    }
}

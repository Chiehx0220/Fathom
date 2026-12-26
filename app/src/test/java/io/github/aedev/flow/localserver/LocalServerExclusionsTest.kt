package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.recommendation.FeedExclusions
import io.github.aedev.flow.localserver.phone.blockedChannelIds
import io.github.aedev.flow.localserver.phone.thumbnailUrl
import io.github.aedev.flow.localserver.phone.withoutExcluded
import org.junit.Test

class LocalServerExclusionsTest {
    private fun video(
        id: String,
        channelId: String = "c",
        membersOnlyText: String? = null,
    ) = Video(
        id = id,
        title = id,
        channelName = "n",
        channelId = channelId,
        thumbnailUrl = "",
        duration = 60,
        viewCount = 0,
        uploadDate = "",
        membersOnlyText = membersOnlyText,
    )

    private val videos = listOf(video("a"), video("b", membersOnlyText = "Members only"), video("c", channelId = "blocked"), video("d"))

    @Test
    fun `no exclusions keeps every video`() {
        assertThat(videos.withoutExcluded(FeedExclusions.NONE)).isEqualTo(videos)
    }

    @Test
    fun `members-only videos drop only when the setting is on`() {
        assertThat(videos.withoutExcluded(FeedExclusions(hideMembersOnly = true)).map { it.id }).containsExactly("a", "c", "d").inOrder()
        assertThat(videos.withoutExcluded(FeedExclusions(blockedChannelIds = setOf("x"))).map { it.id }).contains("b")
    }

    @Test
    fun `blocked channels and not-interested ids drop`() {
        val exclusions = FeedExclusions(suppressedVideoIds = setOf("d"), blockedChannelIds = setOf("blocked"))
        assertThat(videos.withoutExcluded(exclusions).map { it.id }).containsExactly("a", "b").inOrder()
    }
}

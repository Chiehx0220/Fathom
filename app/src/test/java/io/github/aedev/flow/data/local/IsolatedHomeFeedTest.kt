package io.github.aedev.flow.data.local

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.ui.screens.home.HomeFeedCache
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Test

class IsolatedHomeFeedTest {
    private val phoneFeed = listOf(mockk<Video>())
    private val webFeed = listOf(mockk<Video>())

    @After
    fun tearDown() = HomeFeedCache.clear()

    @Test
    fun `isolation follows child coroutines across dispatchers`() =
        runBlocking {
            HomeFeedCache.update(phoneFeed, emptyList())
            val web = CoroutineScope(Dispatchers.Default + IsolatedHomeFeed.context(HomeContentSourceFilter.BILIBILI))

            web
                .launch(Dispatchers.IO) {
                    async(Dispatchers.Default) { HomeFeedCache.update(webFeed, emptyList()) }.await()
                    withContext(Dispatchers.IO) { HomeFeedCache.update(webFeed, emptyList()) }
                }.join()

            assertThat(HomeFeedCache.videos).isSameInstanceAs(phoneFeed)
        }

    @Test
    fun `source pinned inside, untouched outside`() =
        runBlocking {
            val preferences = mockk<PlayerPreferences>()

            val inside =
                withContext(IsolatedHomeFeed.context(HomeContentSourceFilter.BILIBILI)) {
                    preferences.homeContentSourceFilter.first()
                }

            assertThat(inside).isEqualTo(HomeContentSourceFilter.BILIBILI)
            assertThat(IsolatedHomeFeed.active).isFalse()
        }

    @Test
    fun `phone-source build is headless but writes the shared caches`() =
        runBlocking {
            val (headless, active) = withContext(IsolatedHomeFeed.context(null)) { IsolatedHomeFeed.headless to IsolatedHomeFeed.active }

            assertThat(headless).isTrue()
            assertThat(active).isFalse()
            assertThat(IsolatedHomeFeed.headless).isFalse()
        }
}

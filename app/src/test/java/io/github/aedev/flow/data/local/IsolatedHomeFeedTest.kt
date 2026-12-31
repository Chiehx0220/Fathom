package io.github.aedev.flow.data.local

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.dao.HomeFeedCacheDao
import io.github.aedev.flow.data.local.entity.HomeFeedCacheEntity
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.ui.screens.home.HomeFeedCache
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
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
    fun `isolated build reads and writes no phone bucket, shares the others`() =
        runBlocking<Unit> {
            val stored = mockk<HomeFeedCacheDao>(relaxed = true)
            val phoneRow = mockk<HomeFeedCacheEntity> { every { bucket } returns "LAST_FEED" }
            val sharedRow = mockk<HomeFeedCacheEntity> { every { bucket } returns "RELATED" }
            coEvery { stored.getFreshBucket("LAST_FEED", any()) } returns listOf(phoneRow)
            val dao = stored.sparingPhoneFeed()

            withContext(IsolatedHomeFeed.context(HomeContentSourceFilter.BILIBILI)) {
                assertThat(dao.getFreshBucket("LAST_FEED", 0)).isEmpty()
                dao.clearBucket("LAST_FEED")
                dao.insertAll(listOf(phoneRow, sharedRow))
            }

            coVerify(exactly = 0) { stored.clearBucket(any()) }
            coVerify { stored.insertAll(listOf(sharedRow)) }
            assertThat(dao.getFreshBucket("LAST_FEED", 0)).containsExactly(phoneRow)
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

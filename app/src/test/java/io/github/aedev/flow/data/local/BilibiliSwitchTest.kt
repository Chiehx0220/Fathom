package io.github.aedev.flow.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.source.BilibiliUsage
import io.github.aedev.flow.ui.screens.search.SearchServiceState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class BilibiliSwitchTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = PlayerPreferences(context)
    private val usage = mockk<BilibiliUsage>()
    private val home = stringPreferencesKey("home_content_source_filter")

    @Before
    fun setUp() =
        runBlocking<Unit> {
            context.playerPreferencesDataStore.edit { it.clear() }
            mockkObject(BilibiliUsage.Companion)
            every { BilibiliUsage.of(any()) } returns usage
            coEvery { usage.any() } returns false
        }

    @After
    fun tearDown() = unmockkAll()

    private suspend fun finishSetup() = preferences.setOnboardingDone(true)

    @Test
    fun `off for a new install, without looking for traces`() =
        runBlocking {
            assertThat(preferences.bilibiliEnabled.first()).isFalse()
            coVerify(exactly = 0) { usage.any() }
        }

    @Test
    fun `older install keeps Bilibili when it left traces, asked once`() =
        runBlocking {
            finishSetup()
            coEvery { usage.any() } returns true

            assertThat(preferences.bilibiliEnabled.first()).isTrue()
            assertThat(preferences.bilibiliEnabled.first()).isTrue()

            coVerify(exactly = 1) { usage.any() }
            assertThat(preferences.homeContentSourceFilter.first()).isEqualTo(HomeContentSourceFilter.YOUTUBE)
        }

    @Test
    fun `older install keeps Bilibili when Home picked it`() =
        runBlocking {
            finishSetup()
            preferences.setHomeContentSourceFilter(HomeContentSourceFilter.BILIBILI)

            assertThat(preferences.bilibiliEnabled.first()).isTrue()
            assertThat(preferences.homeContentSourceFilter.first()).isEqualTo(HomeContentSourceFilter.BILIBILI)
        }

    @Test
    fun `failed look leaves the switch undecided`() =
        runBlocking {
            finishSetup()
            coEvery { usage.any() } throws IllegalStateException("closed")

            assertThat(preferences.bilibiliEnabled.first()).isFalse()
            val stored = context.playerPreferencesDataStore.data.first()
            assertThat(stored.contains(booleanPreferencesKey("bilibili_enabled"))).isFalse()
        }

    @Test
    fun `turning on mixes Home unless a source was picked`() =
        runBlocking {
            preferences.setBilibiliEnabled(true)
            assertThat(preferences.homeContentSourceFilter.first()).isEqualTo(HomeContentSourceFilter.MIX)

            preferences.setHomeContentSourceFilter(HomeContentSourceFilter.YOUTUBE)
            preferences.setBilibiliEnabled(true)
            assertThat(preferences.homeContentSourceFilter.first()).isEqualTo(HomeContentSourceFilter.YOUTUBE)
        }

    @Test
    fun `off hides the picks without forgetting them`() =
        runBlocking {
            preferences.setBilibiliEnabled(true)
            preferences.setExploreSource(HomeContentSourceFilter.BILIBILI)
            preferences.setBilibiliEnabled(false)

            assertThat(preferences.homeContentSourceFilter.first()).isEqualTo(HomeContentSourceFilter.YOUTUBE)
            assertThat(preferences.exploreSource.first()).isEqualTo(HomeContentSourceFilter.YOUTUBE)
            assertThat(context.playerPreferencesDataStore.data.first()[home]).isEqualTo("MIX")

            preferences.setBilibiliEnabled(true)
            assertThat(preferences.exploreSource.first()).isEqualTo(HomeContentSourceFilter.BILIBILI)
        }

    @Test
    fun `offered once, never while on`() =
        runBlocking {
            preferences.setBilibiliEnabled(true)
            assertThat(preferences.takeBilibiliOffer()).isFalse()

            preferences.setBilibiliEnabled(false)
            assertThat(preferences.takeBilibiliOffer()).isTrue()
            assertThat(preferences.takeBilibiliOffer()).isFalse()
        }

    @Test
    fun `search starts on Home's single service, then on the last one used`() =
        runBlocking {
            preferences.setBilibiliEnabled(true)
            assertThat(preferences.searchServiceId()).isEqualTo(0)

            preferences.setHomeContentSourceFilter(HomeContentSourceFilter.BILIBILI)
            assertThat(preferences.searchServiceId()).isEqualTo(5)

            preferences.setSearchService(0)
            assertThat(preferences.searchServiceId()).isEqualTo(0)
        }

    @Test
    fun `search page keeps its own pick, and YouTube while Bilibili is off`() =
        runBlocking<Unit> {
            preferences.setBilibiliEnabled(true)
            val first = SearchServiceState(preferences, this)
            val second = SearchServiceState(preferences, this)
            first.set(5)
            second.set(0)
            val served = { page: SearchServiceState -> page.keyed(flowOf(-1)) { _, id -> id } }

            assertThat(served(first).first()).isEqualTo(5)
            assertThat(served(second).first()).isEqualTo(0)
            preferences.setBilibiliEnabled(false)
            assertThat(served(first).first()).isEqualTo(0)
            coroutineContext.cancelChildren()
        }

    @Test
    fun `subscriptions start mixed and keep the pick`() =
        runBlocking {
            assertThat(preferences.subscriptionSource.first()).isEqualTo(HomeContentSourceFilter.MIX)
            preferences.setSubscriptionSource(HomeContentSourceFilter.BILIBILI)
            assertThat(preferences.subscriptionSource.first()).isEqualTo(HomeContentSourceFilter.BILIBILI)
        }
}

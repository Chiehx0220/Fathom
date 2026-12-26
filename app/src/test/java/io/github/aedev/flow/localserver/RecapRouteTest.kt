package io.github.aedev.flow.localserver

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.aedev.flow.localserver.phone.releaseLocalServerRecap
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Web recap → headless RecapViewModel, phone ledger. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = HiltTestApplication::class)
@HiltAndroidTest
@OptIn(ExperimentalCoroutinesApi::class)
class RecapRouteTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    private val graph get() = localServerEntryPoint(ApplicationProvider.getApplicationContext())

    // viewModelScope: no looper behind the blocked test thread.
    @Before
    fun main() = Dispatchers.setMain(Dispatchers.Unconfined)

    @After
    fun release() {
        releaseLocalServerRecap()
        Dispatchers.resetMain()
    }

    @Test
    fun `a recorded search shows in the recap`() {
        serverScenario {
            graph.videoStats().onSearch("quokka")
            var body = ""
            repeat(50) {
                releaseLocalServerRecap()
                body = client.get("/api/v1/recap").bodyAsText()
                if ("quokka" !in body) Thread.sleep(100)
            }
            assertThat(body).contains("\"search\":1")
        }
    }
}

package io.github.aedev.flow.localserver

import io.github.aedev.flow.localserver.phone.FeedProgress
import io.github.aedev.flow.localserver.phone.awaitQuiet
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocalServerHomeSettleTest {
    private fun states(vararg steps: Pair<Long, FeedProgress>) =
        flow {
            for ((wait, state) in steps) {
                delay(wait)
                emit(state)
            }
            delay(60_000)
        }

    @Test
    fun `cached list, reload and late merge settle one second after the last change`() =
        runTest {
            val result =
                states(
                    10L to FeedProgress(8, false),
                    5L to FeedProgress(8, true),
                    1_500L to FeedProgress(5, false),
                    600L to FeedProgress(7, false),
                ).awaitQuiet()

            assertEquals(FeedProgress(7, false), result)
            assertEquals(3_115L, currentTime)
        }

    @Test
    fun `empty list waits the longer window`() =
        runTest {
            val result = states(0L to FeedProgress(0, false)).awaitQuiet()

            assertEquals(FeedProgress(0, false), result)
            assertEquals(2_500L, currentTime)
        }
}

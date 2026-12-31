package io.github.aedev.flow.data.local

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Test

class PerHomeBuildTest {
    private var depth: Int by PerHomeBuild(0)

    @Test
    fun `the web build's depth leaves the phone's alone`() =
        runBlocking<Unit> {
            depth++
            withContext(IsolatedHomeFeed.context(null)) {
                assertThat(depth).isEqualTo(0)
                depth += 5
            }
            assertThat(depth).isEqualTo(1)
        }
}

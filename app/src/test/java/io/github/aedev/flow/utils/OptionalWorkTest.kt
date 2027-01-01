package io.github.aedev.flow.utils

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertThrows
import org.junit.Test

class OptionalWorkTest {
    @Test
    fun `a result is passed on`() =
        runTest {
            assertThat(optional("work") { "done" }).isEqualTo("done")
        }

    @Test
    fun `failure and running out of time are null`() =
        runTest {
            assertThat(optional<String>("work") { error("boom") }).isNull()
            assertThat(optional("work", timeoutMs = 10) { delay(1_000) }).isNull()
        }

    @Test
    fun `a timeout inside the work is a failure of the work`() =
        runTest {
            assertThat(optional("work") { withTimeout(10) { delay(1_000) } }).isNull()
        }

    @Test
    fun `cancellation and an enclosing timeout end the caller too`() {
        assertThrows(CancellationException::class.java) {
            runBlocking { optional("work") { throw CancellationException("stop") } }
        }
        runTest {
            var wentOn = false
            withTimeoutOrNull(10) {
                optional("work") { delay(1_000) }
                wentOn = true
            }
            assertThat(wentOn).isFalse()
        }
    }
}

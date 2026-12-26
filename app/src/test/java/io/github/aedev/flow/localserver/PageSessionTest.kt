package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.api.PageSession
import io.github.aedev.flow.localserver.control.RemoteSession
import io.github.aedev.flow.localserver.phone.PageStage
import io.github.aedev.flow.localserver.phone.WatchRelay
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PageSessionTest {
    private val session = PageSession(PageStage(WatchRelay()))

    @After
    fun release() = RemoteSession.releaseLock()

    @Test
    fun `a paired report reaches the remote screen`() {
        RemoteSession.tryLock("code", "127.0.0.1", "Title")
        val reply = session.receive("""state {"release_code":"code","watching":"1","title":"Now","t":3.5,"d":19,"paused":"0"}""")
        assertThat(reply).isNull()
        assertThat(RemoteSession.remoteState.value.title).isEqualTo("Now")
        assertThat(RemoteSession.remoteState.value.positionSec).isEqualTo(3.5)
        assertThat(RemoteSession.remoteState.value.paused).isFalse()
    }

    @Test
    fun `a stale pairing is told it was released, an unpaired page is not`() {
        assertThat(session.receive("""state {"release_code":"old"}""")).isEqualTo("released {}")
        assertThat(session.receive("""state {"view":"a","url":"u","paused":"0"}""")).isNull()
        assertThat(session.receive("noise")).isNull()
    }
}

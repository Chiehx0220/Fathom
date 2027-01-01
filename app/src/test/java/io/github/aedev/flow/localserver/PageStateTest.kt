package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.api.receivePageState
import io.github.aedev.flow.localserver.control.RemoteNext
import io.github.aedev.flow.localserver.control.RemoteSession
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PageStateTest {
    @After
    fun release() = RemoteSession.releaseLock()

    @Test
    fun `a paired report reaches the remote screen`() {
        RemoteSession.tryLock("code", "127.0.0.1", "Title")
        val reply = receivePageState("""state {"release_code":"code","watching":"1","title":"Now","t":3.5,"d":19,"paused":"0"}""")
        assertThat(reply).isNull()
        assertThat(RemoteSession.remoteState.value.title).isEqualTo("Now")
        assertThat(RemoteSession.remoteState.value.positionSec).isEqualTo(3.5)
        assertThat(RemoteSession.remoteState.value.paused).isFalse()
    }

    @Test
    fun `a stale pairing is told it was released, noise is ignored`() {
        assertThat(receivePageState("""state {"release_code":"old"}""")).isEqualTo("released {}")
        assertThat(receivePageState("noise")).isNull()
    }

    @Test
    fun `the next video and captions are reported, pictures over https only`() {
        RemoteSession.tryLock("code", "127.0.0.1", "Title")
        receivePageState(
            """state {"release_code":"code","watching":"1","thumb":"http://10.0.0.1/x","next":"After","nextthumb":"https://i/x.jpg","captions":"1"}""",
        )
        val state = RemoteSession.remoteState.value
        assertThat(state.thumbnail).isNull()
        assertThat(state.next).isEqualTo(RemoteNext("After", "https://i/x.jpg"))
        assertThat(state.captions).isTrue()

        receivePageState("""state {"release_code":"code","watching":"1"}""")
        assertThat(RemoteSession.remoteState.value.next).isNull()
        assertThat(RemoteSession.remoteState.value.captions).isNull()
    }
}

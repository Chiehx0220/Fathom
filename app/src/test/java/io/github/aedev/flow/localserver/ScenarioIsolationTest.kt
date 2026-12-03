package io.github.aedev.flow.localserver

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.AppDatabase
import io.github.aedev.flow.data.local.entity.PlaylistEntity
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

private const val LEFTOVER = "Leftover playlist"

/** [serverScenario] isolation from rows of earlier tests. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ScenarioIsolationTest {
    @Test
    fun `a scenario starts without rows left by earlier tests`() {
        val database = AppDatabase.profile(ApplicationProvider.getApplicationContext())
        runBlocking {
            database.playlistDao().insertPlaylist(
                PlaylistEntity(id = "leftover", name = LEFTOVER, description = "", thumbnailUrl = "", isPrivate = false, createdAt = 1L),
            )
        }

        serverScenario {
            assertThat(client.get("/api/v1/library").bodyAsText()).doesNotContain(LEFTOVER)
        }
    }
}

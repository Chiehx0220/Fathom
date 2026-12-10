package io.github.aedev.flow.localserver

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.aedev.flow.data.notes.NoteKind
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.parameters
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

private const val VIDEO = "https://www.youtube.com/watch?v=notesTest01"

/** Web notes → note table. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = HiltTestApplication::class)
@HiltAndroidTest
class NotesRouteTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    private val graph get() = localServerEntryPoint(ApplicationProvider.getApplicationContext())

    @Test
    fun `posted note is stored, listed with its times, and blank deletes it`() {
        serverScenario {
            suspend fun post(text: String) =
                client.submitForm(
                    "/api/v1/note",
                    parameters {
                        append("kind", "video")
                        append("id", VIDEO)
                        append("text", text)
                        append("title", "Zoo")
                        append("duration", "19")
                    },
                )

            post("0:05 elephants\nlong trunks")
            val stored = graph.notesRepository().get(NoteKind.Video, "notesTest01")
            assertThat(stored?.subject?.title).isEqualTo("Zoo")
            val list = client.get("/api/v1/notes?filter=videos&query=trunks").bodyAsText()
            assertThat(list).contains("\"seconds\":5")
            assertThat(client.get("/api/v1/notes?filter=channels").bodyAsText()).contains("\"notes\":[]")

            post("")
            assertThat(graph.notesRepository().get(NoteKind.Video, "notesTest01")).isNull()
        }
    }
}

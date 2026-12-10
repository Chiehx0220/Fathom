package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertWithMessage
import io.github.aedev.flow.data.shorts.SHORT_COMPLETE_FRACTION
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** Drift guard: phone Shorts rules hand-copied by `shorts-signals.js` and `LocalServerShorts`. */
class ShortsMirrorTest {
    private val mirrored =
        mapOf(
            "ui/components/shorts/ShortsReelEffects.kt" to "15372d9f94ece043",
            "ui/screens/shorts/ShortsPagerEffects.kt" to "a3e8edb957da4c84",
        )

    @Test
    fun `phone reel rules unchanged since mirrored`() {
        val changed = mirrored.filter { (path, expected) -> fingerprint(path) != expected }.keys
        val actual = changed.joinToString { "$it = ${fingerprint(it)}" }
        assertWithMessage("Compare with web shorts-signals.js and LocalServerShorts, then record: $actual").that(changed).isEmpty()
        assertWithMessage("shorts-signals.js COMPLETE").that(SHORT_COMPLETE_FRACTION).isEqualTo(0.9f)
    }

    /** Code only: imports, comments, whitespace ignored. */
    private fun fingerprint(path: String): String {
        val code =
            File("src/main/java/io/github/aedev/flow/$path")
                .readText()
                .replace(Regex("""(?s)/\*.*?\*/"""), "")
                .replace(Regex("""(?m)//.*$|^(import|package) .*$"""), "")
                .replace(Regex("""\s+"""), "")
        return MessageDigest
            .getInstance("SHA-256")
            .digest(code.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(16)
    }
}

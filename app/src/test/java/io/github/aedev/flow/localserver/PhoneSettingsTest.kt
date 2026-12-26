package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.phone.PhoneChoice
import io.github.aedev.flow.localserver.phone.PhoneToggle
import io.github.aedev.flow.localserver.phone.WEB_CATEGORIES
import org.junit.Test

class PhoneSettingsTest {
    @Test
    fun `SponsorBlock fields cover the bridge categories, no more`() {
        val fields =
            PhoneChoice.entries
                .map { it.key }
                .filter { it.startsWith("sb_") }
                .map { it.removePrefix("sb_") }

        assertThat(fields).containsExactlyElementsIn(WEB_CATEGORIES)
    }

    @Test
    fun `settings keys are unique`() {
        val keys = PhoneToggle.entries.map { it.key } + PhoneChoice.entries.map { it.key }

        assertThat(keys).containsNoDuplicates()
    }
}

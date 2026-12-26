package io.github.aedev.flow.localserver

import io.github.aedev.flow.localserver.web.WebAssets
import org.junit.Assert.assertEquals
import org.junit.Test

class WebAssetsVersionTest {
    @Test
    fun siblingImportsGainTheVersion() {
        val source =
            """
            import { api } from './api.js';
            import './store.js';
            const lazy = () => import(vendor('x.js'));
            """.trimIndent()
        val expected =
            """
            import { api } from './api.js?v=ab12';
            import './store.js?v=ab12';
            const lazy = () => import(vendor('x.js'));
            """.trimIndent()
        assertEquals(expected, WebAssets.versioned(source, "ab12"))
    }

    @Test
    fun otherSpecifiersAreLeftAlone() {
        val source = "import x from '/vendor/a.js';\nimport y from \"https://example.com/b.js\";"
        assertEquals(source, WebAssets.versioned(source, "ab12"))
    }
}

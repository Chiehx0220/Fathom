package io.github.aedev.flow.ui.components.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import io.github.aedev.flow.data.local.ContentType

/** Result kinds of the searched service; default: all. */
internal val LocalServedContentTypes = compositionLocalOf<List<ContentType>> { ContentType.entries }

/** Filter bar and dialog [types] within [LocalServedContentTypes]. */
@Composable
internal fun rememberServedTypes(
    shortsEnabled: Boolean,
    types: () -> List<ContentType>,
): List<ContentType> {
    val served = LocalServedContentTypes.current
    return remember(shortsEnabled, served) { types().filter(served::contains) }
}

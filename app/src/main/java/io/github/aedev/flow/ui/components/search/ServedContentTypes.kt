package io.github.aedev.flow.ui.components.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import io.github.aedev.flow.data.local.ContentType

/** Result kinds the searched service has; default: all. */
internal val LocalServedContentTypes = compositionLocalOf<List<ContentType>> { ContentType.entries }

/** [types] of the filter bar and dialog, without the kinds the service lacks. */
@Composable
internal fun rememberServedTypes(
    shortsEnabled: Boolean,
    types: () -> List<ContentType>,
): List<ContentType> {
    val served = LocalServedContentTypes.current
    return remember(shortsEnabled, served) { types().filter(served::contains) }
}

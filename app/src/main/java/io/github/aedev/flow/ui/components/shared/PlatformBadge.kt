package io.github.aedev.flow.ui.components.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.serviceId
import io.github.aedev.flow.ui.theme.BilibiliPink
import io.github.aedev.flow.ui.theme.YouTubeRed

private val PlatformBadgeDotSize = 5.dp
private val PlatformBadgeFontSize = 9.sp

/** Card service badge toggle (off for single-service feeds). */
val LocalShowPlatformBadge = compositionLocalOf { true }

@Composable
fun ProvidePlatformBadge(
    show: Boolean,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalShowPlatformBadge provides show, content = content)

/** Mixed-service list check. */
fun List<Video>.mixesServices(): Boolean {
    val first = firstOrNull()?.serviceId ?: return false
    return any { it.serviceId != first }
}

/** [items] with the badge only when [show]. */
fun LazyListScope.itemsWithPlatformBadge(
    show: Boolean,
    count: Int,
    key: ((Int) -> Any)? = null,
    contentType: (Int) -> Any? = { null },
    itemContent: @Composable LazyItemScope.(Int) -> Unit,
) = items(count = count, key = key, contentType = contentType) { index ->
    ProvidePlatformBadge(show) { itemContent(index) }
}

/** [itemsIndexed] with the badge only when [show]. */
fun <T> LazyGridScope.itemsIndexedWithPlatformBadge(
    show: Boolean,
    items: List<T>,
    key: ((Int, T) -> Any)? = null,
    span: (LazyGridItemSpanScope.(Int, T) -> GridItemSpan)? = null,
    contentType: (Int, T) -> Any? = { _, _ -> null },
    itemContent: @Composable LazyGridItemScope.(Int, T) -> Unit,
) = itemsIndexed(items = items, key = key, span = span, contentType = contentType) { index, item ->
    ProvidePlatformBadge(show) { itemContent(index, item) }
}

/** Service brand color. */
fun serviceBrandColor(serviceId: Int): Color =
    when (serviceId) {
        BILIBILI_SERVICE_ID -> BilibiliPink
        else -> YouTubeRed
    }

internal fun serviceDisplayName(serviceId: Int): String =
    when (serviceId) {
        BILIBILI_SERVICE_ID -> "Bilibili"
        else -> "YouTube"
    }

/** Neutral pill with brand-color dot (theme-independent contrast). */
@Composable
fun PlatformBadge(
    serviceId: Int,
    modifier: Modifier = Modifier,
) {
    if (!LocalShowPlatformBadge.current) return
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        ) {
            Box(
                Modifier
                    .size(PlatformBadgeDotSize)
                    .background(serviceBrandColor(serviceId), CircleShape),
            )
            Text(
                text = serviceDisplayName(serviceId),
                style = MaterialTheme.typography.labelSmall,
                fontSize = PlatformBadgeFontSize,
                lineHeight = PlatformBadgeFontSize * 1.3f,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Avatar with service badge; [modifier] on avatar. */
@Composable
fun ChannelAvatarWithBadge(
    urls: List<String>,
    contentDescription: String?,
    avatarSize: Dp,
    serviceId: Int,
    modifier: Modifier = Modifier,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        ChannelAvatarStack(
            urls = urls,
            contentDescription = contentDescription,
            avatarSize = avatarSize,
            modifier = modifier,
        )
        // Avatar-width reporting: symmetric badge overhang.
        val columnWidth = maxOf(avatarSize, LocalMinimumInteractiveComponentSize.current)
        PlatformBadge(
            serviceId = serviceId,
            modifier =
                Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(Constraints(maxWidth = Constraints.Infinity))
                    val width = columnWidth.roundToPx()
                    layout(width, placeable.height) { placeable.place((width - placeable.width) / 2, 0) }
                },
        )
    }
}

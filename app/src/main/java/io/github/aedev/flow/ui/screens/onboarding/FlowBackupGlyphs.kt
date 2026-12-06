package io.github.aedev.flow.ui.screens.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R

private val GlyphGap = 6.dp

/** Flow backup tile: Flow and Fathom discs, both able to write the file. */
@Composable
internal fun FlowBackupGlyphs(
    discSize: Dp,
    iconSize: Dp,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(GlyphGap)) {
        listOf(R.drawable.ic_flow_upstream_logo, R.drawable.ic_fathom_logo).forEach { logo ->
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, modifier = Modifier.size(discSize)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(logo), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(iconSize))
                }
            }
        }
    }
}

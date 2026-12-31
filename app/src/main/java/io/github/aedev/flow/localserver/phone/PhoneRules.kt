package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SponsorBlockAction
import io.github.aedev.flow.ui.components.shared.card.DeArrowThumbnailMode
import io.github.aedev.flow.ui.components.shared.card.VideoCardPreferences
import io.github.aedev.flow.ui.components.shared.card.deArrowThumbnailMode
import io.github.aedev.flow.ui.screens.player.PlaybackPreparer
import io.github.aedev.flow.ui.screens.player.PlaybackSpeedContext
import io.github.aedev.flow.ui.screens.player.SpeedDecision
import kotlinx.coroutines.flow.first

// Phone-behavior adapters for the web page: single post-merge review point.
// Upstream policies reused; `@mirrors`: replicated screen-level flow.

/** DeArrow thumbnail mode, random-frame fallback. */
internal suspend fun phoneDeArrow(preferences: PlayerPreferences): Pair<DeArrowThumbnailMode, Boolean> {
    val mode =
        VideoCardPreferences(
            deArrowEnabled = true,
            deArrowTitlesOnly = preferences.deArrowTitlesOnly.first(),
            deArrowThumbnailsOnly = preferences.deArrowThumbnailsOnly.first(),
        ).deArrowThumbnailMode
    return mode to mode.useRandomFrame(preferences.deArrowRandomFrame.first())
}

/** @mirrors SponsorBlockHandler: start-off, segments display-only. */
internal suspend fun phoneSponsorAction(
    preferences: PlayerPreferences,
    category: String,
): SponsorBlockAction? =
    when {
        !preferences.sponsorBlockEnabled.first() -> SponsorBlockAction.SKIP_BUTTON
        preferences.sbStartOff.first() -> SponsorBlockAction.IGNORE
        else -> preferences.sbActionForCategory(category).first()
    }

/** Start speed; null: browser-remembered rate. */
internal suspend fun PlaybackPreparer.webStartSpeed(context: PlaybackSpeedContext): Float? =
    when (val decision = decideSpeed(context)) {
        is SpeedDecision.Override -> decision.speed
        is SpeedDecision.Remembered -> null
        SpeedDecision.Normal -> 1f
    }

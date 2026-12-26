package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SponsorBlockAction
import io.github.aedev.flow.data.local.dao.SubscriptionGroupDao
import io.github.aedev.flow.data.local.entity.SubscriptionGroupEntity
import io.github.aedev.flow.data.model.PlaylistInfo
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.playlist.sortedFor
import io.github.aedev.flow.ui.components.shared.card.DeArrowThumbnailMode
import io.github.aedev.flow.ui.components.shared.card.VideoCardPreferences
import io.github.aedev.flow.ui.components.shared.card.deArrowThumbnailMode
import io.github.aedev.flow.ui.screens.player.PlaybackSpeedPolicy
import io.github.aedev.flow.ui.screens.player.SpeedDecision
import io.github.aedev.flow.ui.screens.subscriptions.withStreamsFirst
import kotlinx.coroutines.flow.first

// Phone-behavior adapters for the web page: single post-merge review point.
// Upstream policies reused; `@mirrors`: replicated screen-level flow.

/** @mirrors SubscriptionsScreen: merged videos/Shorts list, live-first. */
internal fun inPhoneFeedOrder(
    videos: List<Video>,
    now: Long,
): List<Video> = videos.sortedByDescending { it.timestamp }.withStreamsFirst(now)

/** @mirrors SubscriptionFeedRepository: groups-disabled switch. */
internal suspend fun phoneChannelGroups(
    preferences: PlayerPreferences,
    dao: SubscriptionGroupDao,
): List<SubscriptionGroupEntity> = if (preferences.subscriptionGroupsEnabled.first()) dao.getAllGroupsOnce() else emptyList()

/** @mirrors VideoCardState: DeArrow thumbnail mode, random-frame fallback. */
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

/**
 * Start speed; null: browser-remembered rate.
 *
 * @mirrors PlaybackPreparer: speed-decision inputs.
 */
internal suspend fun phoneStartSpeed(
    preferences: PlayerPreferences,
    channelId: String?,
    category: String?,
): Float? {
    val channelSpeed =
        channelId
            ?.takeIf { it.isNotBlank() && preferences.speedPerChannel.first() }
            ?.let { preferences.channelPlaybackSpeed(it) }
    val musicAtNormalSpeed = preferences.musicAtNormalSpeed.first()
    val decision =
        PlaybackSpeedPolicy.decide(
            isMusic = musicAtNormalSpeed && PlaybackSpeedPolicy.isMusic(null, category, openedAsMusic = false),
            channelSpeed = channelSpeed,
            musicAtNormalSpeed = musicAtNormalSpeed,
            rememberSpeed = preferences.rememberPlaybackSpeed.first(),
            rememberedSpeed = preferences.playbackSpeed.first(),
        )
    return when (decision) {
        is SpeedDecision.Override -> decision.speed
        is SpeedDecision.Remembered -> null
        SpeedDecision.Normal -> 1f
    }
}

/** @mirrors LibraryViewModel: Library sort order. */
internal suspend fun inPhoneListOrder(
    preferences: PlayerPreferences,
    playlists: List<PlaylistInfo>,
): List<PlaylistInfo> = playlists.sortedFor(preferences.playlistListOrder.first())

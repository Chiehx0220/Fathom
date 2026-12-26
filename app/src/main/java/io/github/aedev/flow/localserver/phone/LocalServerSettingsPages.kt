package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.local.SponsorBlockAction
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.source.LocalServerBilibili
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable

// ---- Blocked channels ----

@Serializable
internal class BlockedChannelDto(
    val id: String,
    val name: String,
)

@Serializable
internal class BlockedDto(
    val channels: List<BlockedChannelDto>,
)

/** Blocked channels; `id`: channel URL. */
internal fun RequestContext.handleApiBlocked(): BlockedDto {
    val ids = dbHelper.blockedChannelIds()
    val entry = localServerEntryPoint(dbHelper.appContext)
    val names = runBlocking { entry.blockedChannelNames().known(ids) }
    return BlockedDto(
        ids
            .map { id -> BlockedChannelDto(blockedChannelUrl(id), names[id].orEmpty()) }
            .sortedBy { it.name.lowercase().ifEmpty { "￿" } },
    )
}

private fun blockedChannelUrl(id: String) = if (id.all(Char::isDigit)) LocalServerBilibili.channelUrl(id) else channelIdToUrl(id)

// ---- SponsorBlock ----

/** Segment web action; null: drop. */
internal fun SponsorBlockAction.webAction(): String? =
    when (this) {
        SponsorBlockAction.SKIP -> "skip"
        SponsorBlockAction.SKIP_ONCE -> "once"
        SponsorBlockAction.SKIP_BUTTON, SponsorBlockAction.SHOW_TOAST -> "button"
        SponsorBlockAction.MUTE, SponsorBlockAction.IGNORE -> "show"
        SponsorBlockAction.DISABLED -> null
    }

/** SponsorBlock bridge categories. */
internal val WEB_CATEGORIES = listOf("sponsor", "intro", "outro", "selfpromo", "interaction", "music_offtopic")

/** `/api/v1/sponsor` per-category action; `button` when off. */
internal fun RequestContext.sponsorActions(): Map<String, SponsorBlockAction?> {
    val preferences = dbHelper.playerPreferences()
    return runBlocking { WEB_CATEGORIES.associateWith { phoneSponsorAction(preferences, it) } }
}

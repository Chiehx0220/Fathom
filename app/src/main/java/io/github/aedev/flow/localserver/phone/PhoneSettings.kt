package io.github.aedev.flow.localserver.phone

import android.content.Context
import io.github.aedev.flow.data.contentfilter.aislist.AiListRepository
import io.github.aedev.flow.data.local.LocalDataManager
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SponsorBlockAction
import io.github.aedev.flow.data.local.WatchedThreshold
import io.github.aedev.flow.data.local.bilibiliEnabled
import io.github.aedev.flow.data.local.setBilibiliEnabled
import io.github.aedev.flow.data.model.isBilibiliServiceId
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.ui.screens.settings.playback.AutoplayCountdownOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Backing stores of mirrored settings. */
internal class PhoneStores(
    val player: PlayerPreferences,
    val data: LocalDataManager,
    val aiList: AiListRepository,
)

/** Mirrored phone settings. */
internal class PhoneSettings(
    private val phone: PhoneData,
) {
    fun phoneStores() = phoneStores(phone.appContext)

    suspend fun setChoice(
        choice: PhoneChoice,
        value: String,
    ) = choice.write(phoneStores(), value)

    suspend fun isOn(toggle: PhoneToggle): Boolean = toggle.read(phoneStores()).first()

    suspend fun setToggle(
        toggle: PhoneToggle,
        on: Boolean,
    ) = toggle.write(phoneStores(), on)

    /** Web-selectable service ids. */
    suspend fun offeredServices(): List<Int> {
        val bilibili = phoneStores().player.bilibiliEnabled.first()
        return LocalServerMedia.SUPPORTED_SERVICE_IDS.filter { bilibili || !it.isBilibiliServiceId }
    }

    /** `/api/v1/settings` body: toggles, choices; read-only: Deep Flow, offered services, launcher icon. */
    suspend fun settingsJson(): JsonObject {
        val deepFlow = phone.prefs.deepFlow()
        val stores = phoneStores()
        return JsonObject(
            PhoneToggle.entries.associate { it.key to JsonPrimitive(it.read(stores).first()) } +
                PhoneChoice.entries.associate { it.key to JsonPrimitive(it.read(stores).first()) } +
                mapOf(
                    "deepFlow" to JsonPrimitive(deepFlow.active),
                    "deepFlowEndsAt" to JsonPrimitive(deepFlow.endsAt),
                    "offered" to JsonArray(offeredServices().map(::JsonPrimitive)),
                    "appIcon" to
                        JsonPrimitive(
                            stores.player.selectedAppIcon
                                .first()
                                .orEmpty(),
                        ),
                ),
        )
    }
}

private fun phoneStores(context: Context): PhoneStores {
    val entry = localServerEntryPoint(context)
    return PhoneStores(entry.playerPreferences(), LocalDataManager(context), entry.aiList())
}

/** Web-mirrored phone switches: settings parameter/field, persisted write, change topic; enum order = JSON order. */
internal enum class PhoneToggle(
    val key: String,
    val read: PhoneStores.() -> Flow<Boolean>,
    val write: suspend PhoneStores.(Boolean) -> Unit,
) {
    HIDE_WATCHED("hideWatched", { player.hideWatchedVideosFromHome }, { on -> player.setHideWatchedVideosFromHome(on) }),
    HIDE_WATCHED_SUBSCRIPTIONS(
        "hideWatchedSubscriptions",
        { player.hideWatchedVideosFromSubscriptions },
        { on -> player.setHideWatchedVideosFromSubscriptions(on) },
    ),
    HIDE_WATCHED_SUGGESTIONS(
        "hideWatchedSuggestions",
        { player.hideWatchedSuggestions },
        { on -> player.setHideWatchedSuggestions(on) },
    ),
    HIDE_SHORTS("hideShorts", { player.shortsContentEnabled.map { !it } }, { on -> player.setShortsContentEnabled(!on) }),
    HIDE_MEMBERS_ONLY("hideMembersOnly", { player.hideMembersOnly }, { on -> player.setHideMembersOnly(on) }),
    NEW_VIDEOS_BUTTON("newVideosButton", { player.homeNewVideosButtonEnabled }, { on -> player.setHomeNewVideosButtonEnabled(on) }),
    DE_ARROW("deArrow", { player.deArrowEnabled }, { on -> player.setDeArrowEnabled(on) }),
    RETURN_YOUTUBE_DISLIKE("returnYouTubeDislike", { player.rytdEnabled }, { on -> player.setRytdEnabled(on) }),
    CONTINUE_WATCHING("continueWatching", { player.continueWatchingEnabled }, { on -> player.setContinueWatchingEnabled(on) }),
    PAUSE_HISTORY("pauseHistory", { player.watchHistoryPaused }, { on -> player.setWatchHistoryPaused(on) }),
    BILIBILI("bilibili", { player.bilibiliEnabled }, { on -> player.setBilibiliEnabled(on) }),
    AUTOPLAY("autoplay", { player.autoplayEnabled }, { on -> player.setAutoplayEnabled(on) }),
    QUEUE_AUTOPLAY("queueAutoplay", { player.queueAutoplayEnabled }, { on -> player.setQueueAutoplayEnabled(on) }),
    PROFILE_IN_TOP_BAR("profileInTopBar", { player.showProfileInTopBar }, { on -> player.setShowProfileInTopBar(on) }),
    SPONSOR_BLOCK("sponsorBlock", { player.sponsorBlockEnabled }, { on -> player.setSponsorBlockEnabled(on) }),
    BREAK_REMINDER("breakEnabled", { data.breakReminder }, { on -> data.setBreakReminder(on) }),
    AI_BLOCK("aiBlock", { aiList.blockEnabled }, { on -> aiList.setBlockEnabled(on) }),
    AI_WARN("aiWarn", { aiList.warnEnabled }, { on -> aiList.setWarnEnabled(on) }),
}

/** Enumerated phone setting by name; unknown value ignored. */
internal enum class PhoneChoice(
    val key: String,
    val read: PhoneStores.() -> Flow<String>,
    val write: suspend PhoneStores.(String) -> Unit,
) {
    WATCHED_THRESHOLD(
        "watchedThreshold",
        { player.watchedThreshold.map { it.name } },
        { name -> WatchedThreshold.entries.find { it.name == name }?.let { player.setWatchedThreshold(it) } },
    ),
    AUTOPLAY_DELAY(
        "autoplayDelay",
        { player.autoplayCountdownSeconds.map { it.toString() } },
        { value -> autoplayDelayOf(value)?.let { player.setAutoplayCountdownSeconds(it) } },
    ),
    BREAK_MINUTES(
        "breakMinutes",
        { data.breakFrequency.map { it.toString() } },
        { value -> value.toIntOrNull()?.takeIf { it in BREAK_OPTIONS }?.let { data.setBreakFrequency(it) } },
    ),
    SB_SPONSOR("sb_sponsor", sbRead("sponsor"), sbWrite("sponsor")),
    SB_INTRO("sb_intro", sbRead("intro"), sbWrite("intro")),
    SB_OUTRO("sb_outro", sbRead("outro"), sbWrite("outro")),
    SB_SELFPROMO("sb_selfpromo", sbRead("selfpromo"), sbWrite("selfpromo")),
    SB_INTERACTION("sb_interaction", sbRead("interaction"), sbWrite("interaction")),
    SB_MUSIC_OFFTOPIC("sb_music_offtopic", sbRead("music_offtopic"), sbWrite("music_offtopic")),
}

private fun autoplayDelayOf(value: String) = value.toIntOrNull()?.takeIf { it in AutoplayCountdownOptions }

private val BREAK_OPTIONS = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120)

/** Web action subset; phone-only mapped to nearest. */
private val WEB_ACTIONS =
    listOf(SponsorBlockAction.SKIP, SponsorBlockAction.SKIP_BUTTON, SponsorBlockAction.IGNORE, SponsorBlockAction.DISABLED)

private fun sbRead(category: String): PhoneStores.() -> Flow<String> = { player.sbActionForCategory(category).map { it.name } }

private fun sbWrite(category: String): suspend PhoneStores.(String) -> Unit =
    { name -> WEB_ACTIONS.firstOrNull { it.name == name }?.let { player.setSbActionForCategory(category, it) } }

/** Change flows: every mirrored setting, Deep Flow, AI list. */
internal fun settingsChangeFlows(context: Context): List<Flow<Any?>> {
    val stores = phoneStores(context)
    return PhoneToggle.entries.map { it.read(stores) } +
        PhoneChoice.entries.map { it.read(stores) } +
        deepFlowChangeFlows(stores.player) +
        listOf(stores.player.selectedAppIcon) +
        aiListChangeFlows(stores.player)
}

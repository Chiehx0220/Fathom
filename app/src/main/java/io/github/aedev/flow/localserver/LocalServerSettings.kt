package io.github.aedev.flow.localserver

import android.content.Context
import io.github.aedev.flow.data.local.LocalDataManager
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.WatchedThreshold
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Web-mirrored phone switches: settings parameter/field, persisted write, change topic; enum order = JSON order. */
internal enum class PhoneToggle(
    val key: String,
    val read: (PlayerPreferences) -> Flow<Boolean>,
    val write: suspend (PlayerPreferences, Boolean) -> Unit,
) {
    HIDE_WATCHED("hideWatched", { it.hideWatchedVideosFromHome }, { prefs, on -> prefs.setHideWatchedVideosFromHome(on) }),
    HIDE_WATCHED_SUBSCRIPTIONS(
        "hideWatchedSubscriptions",
        { it.hideWatchedVideosFromSubscriptions },
        { prefs, on -> prefs.setHideWatchedVideosFromSubscriptions(on) },
    ),
    HIDE_WATCHED_SUGGESTIONS(
        "hideWatchedSuggestions",
        { it.hideWatchedSuggestions },
        { prefs, on -> prefs.setHideWatchedSuggestions(on) },
    ),
    HIDE_SHORTS("hideShorts", { prefs -> prefs.shortsContentEnabled.map { !it } }, { prefs, on -> prefs.setShortsContentEnabled(!on) }),
    HIDE_MEMBERS_ONLY("hideMembersOnly", { it.hideMembersOnly }, { prefs, on -> prefs.setHideMembersOnly(on) }),
    DE_ARROW("deArrow", { it.deArrowEnabled }, { prefs, on -> prefs.setDeArrowEnabled(on) }),
    RETURN_YOUTUBE_DISLIKE("returnYouTubeDislike", { it.rytdEnabled }, { prefs, on -> prefs.setRytdEnabled(on) }),
    CONTINUE_WATCHING("continueWatching", { it.continueWatchingEnabled }, { prefs, on -> prefs.setContinueWatchingEnabled(on) }),
    PAUSE_HISTORY("pauseHistory", { it.watchHistoryPaused }, { prefs, on -> prefs.setWatchHistoryPaused(on) }),
    PROFILE_IN_TOP_BAR("profileInTopBar", { it.showProfileInTopBar }, { prefs, on -> prefs.setShowProfileInTopBar(on) }),
}

/** Enumerated phone setting by name; unknown value ignored. */
internal enum class PhoneChoice(
    val key: String,
    val read: (PlayerPreferences) -> Flow<String>,
    val write: suspend (PlayerPreferences, String) -> Unit,
) {
    WATCHED_THRESHOLD(
        "watchedThreshold",
        { prefs -> prefs.watchedThreshold.map { it.name } },
        { prefs, name -> WatchedThreshold.entries.find { it.name == name }?.let { prefs.setWatchedThreshold(it) } },
    ),
}

internal fun HistoryDbHelper.valueOf(choice: PhoneChoice): String = runBlocking { choice.read(playerPreferences()).first() }

internal fun HistoryDbHelper.setChoice(
    choice: PhoneChoice,
    value: String,
) = runBlocking { choice.write(playerPreferences(), value) }

internal fun HistoryDbHelper.isOn(toggle: PhoneToggle): Boolean = runBlocking { toggle.read(playerPreferences()).first() }

internal fun HistoryDbHelper.setToggle(
    toggle: PhoneToggle,
    on: Boolean,
) = runBlocking { toggle.write(playerPreferences(), on) }

/** `/api/v1/settings` body: [PhoneToggle] and [PhoneChoice] fields, Deep Flow state. */
internal fun HistoryDbHelper.settingsJson(): JsonObject {
    val deepFlow = deepFlow()
    return JsonObject(
        PhoneToggle.entries.associate { it.key to JsonPrimitive(isOn(it)) } +
            PhoneChoice.entries.associate { it.key to JsonPrimitive(valueOf(it)) } +
            mapOf("deepFlow" to JsonPrimitive(deepFlow.active), "deepFlowEndsAt" to JsonPrimitive(deepFlow.endsAt)),
    )
}

/** Change flows per settings section; section declares its own beside its handler. */
internal fun settingsChangeFlows(context: Context): List<Flow<Any?>> {
    val preferences = localServerEntryPoint(context).playerPreferences()
    return PhoneToggle.entries.map { it.read(preferences) } +
        PhoneChoice.entries.map { it.read(preferences) } +
        deepFlowChangeFlows(preferences) +
        sponsorBlockChangeFlows(preferences) +
        aiListChangeFlows(preferences) +
        wellbeingChangeFlows(LocalDataManager(context))
}

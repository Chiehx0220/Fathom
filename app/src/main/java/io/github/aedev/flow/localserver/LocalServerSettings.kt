package io.github.aedev.flow.localserver

import android.content.Context
import io.github.aedev.flow.data.local.LocalDataManager
import io.github.aedev.flow.data.local.PlayerPreferences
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
    HIDE_SHORTS("hideShorts", { prefs -> prefs.shortsContentEnabled.map { !it } }, { prefs, on -> prefs.setShortsContentEnabled(!on) }),
    HIDE_MEMBERS_ONLY("hideMembersOnly", { it.hideMembersOnly }, { prefs, on -> prefs.setHideMembersOnly(on) }),
    DE_ARROW("deArrow", { it.deArrowEnabled }, { prefs, on -> prefs.setDeArrowEnabled(on) }),
    RETURN_YOUTUBE_DISLIKE("returnYouTubeDislike", { it.rytdEnabled }, { prefs, on -> prefs.setRytdEnabled(on) }),
    PROFILE_IN_TOP_BAR("profileInTopBar", { it.showProfileInTopBar }, { prefs, on -> prefs.setShowProfileInTopBar(on) }),
}

internal fun HistoryDbHelper.isOn(toggle: PhoneToggle): Boolean = runBlocking { toggle.read(playerPreferences()).first() }

internal fun HistoryDbHelper.setToggle(
    toggle: PhoneToggle,
    on: Boolean,
) = runBlocking { toggle.write(playerPreferences(), on) }

/** `/api/v1/settings` body: [PhoneToggle] fields, Deep Flow state. */
internal fun HistoryDbHelper.settingsJson(): JsonObject {
    val deepFlow = deepFlow()
    return JsonObject(
        PhoneToggle.entries.associate { it.key to JsonPrimitive(isOn(it)) } +
            mapOf("deepFlow" to JsonPrimitive(deepFlow.active), "deepFlowEndsAt" to JsonPrimitive(deepFlow.endsAt)),
    )
}

/** Change flows per settings section; section declares its own beside its handler. */
internal fun settingsChangeFlows(context: Context): List<Flow<Any?>> {
    val preferences = PlayerPreferences(context)
    return PhoneToggle.entries.map { it.read(preferences) } +
        deepFlowChangeFlows(preferences) +
        sponsorBlockChangeFlows(preferences) +
        aiListChangeFlows(preferences) +
        wellbeingChangeFlows(LocalDataManager(context))
}

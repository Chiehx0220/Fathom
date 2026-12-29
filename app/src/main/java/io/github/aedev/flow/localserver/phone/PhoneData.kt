package io.github.aedev.flow.localserver.phone

import android.content.Context
import io.github.aedev.flow.data.recommendation.FlowNeuroEngine
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.serverLog
import kotlinx.coroutines.CancellationException

@Volatile
private var flowNeuroInitialized = false

/** Phone data for the web page: one object per domain over the app graph. */
internal class PhoneData(
    context: Context,
) {
    val appContext: Context = context.applicationContext
    val graph by lazy { localServerEntryPoint(appContext) }

    /** One per server: backfill tried once per note. */
    val noteBackfill by lazy { graph.noteBackfill() }

    val activity = PhoneActivity(this)
    val watching = PhoneContinueWatching(this)
    val feedback = PhoneFeedback(this)
    val filters = PhoneFilters(this)
    val history = PhoneHistory(this)
    val home = PhoneHomeBridge(this)
    val library = PhoneLibrary(this)
    val playback = PhonePlayback(this)
    val playlists = PhonePlaylists(this)
    val prefs = PhonePrefs(this)
    val ranking = PhoneRanking(this)
    val settings = PhoneSettings(this)
    val subscriptions = PhoneSubscriptions(this)
    val trending = PhoneTrending(this)

    fun playerPreferences() = graph.playerPreferences()

    fun youTubeRepository() = graph.youTubeRepository()

    /** API entry init; retried after failure. */
    suspend fun ensureFlowNeuroInitialized() {
        if (flowNeuroInitialized) return
        runCatching { FlowNeuroEngine.initialize(appContext) }
            .onSuccess { flowNeuroInitialized = true }
            .onFailure {
                if (it is CancellationException) throw it
                serverLog("FlowNeuro init failed: ${it.message}")
            }
    }
}

package io.github.aedev.flow.localserver

import android.content.Context

/** Server handler receiver: application context. */
class HistoryDbHelper(
    context: Context,
) {
    val appContext: Context = context.applicationContext

    /** One per server: backfill tried once per note. */
    internal val noteBackfill by lazy { localServerEntryPoint(appContext).noteBackfill() }
}

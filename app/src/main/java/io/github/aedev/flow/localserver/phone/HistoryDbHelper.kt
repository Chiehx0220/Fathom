package io.github.aedev.flow.localserver.phone

import android.content.Context
import io.github.aedev.flow.localserver.localServerEntryPoint

/** Server handler receiver: application context. */
class HistoryDbHelper(
    context: Context,
) {
    val appContext: Context = context.applicationContext

    /** One per server: backfill tried once per note. */
    internal val noteBackfill by lazy { localServerEntryPoint(appContext).noteBackfill() }
}

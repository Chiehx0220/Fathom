package io.github.aedev.flow.localserver

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Request-outliving background work. */
internal val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

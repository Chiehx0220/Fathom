package io.github.aedev.flow.data.local

import io.github.aedev.flow.platform.memory.MemoryGauges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** Web-client Home build: [headless] any, [source] set when isolated (pinned source, phone feed caches untouched). */
internal object IsolatedHomeFeed {
    private class Pin(
        val source: HomeContentSourceFilter?,
    )

    private val pinned = ThreadLocal<Pin?>()

    val headless: Boolean get() = pinned.get() != null

    val source: HomeContentSourceFilter? get() = pinned.get()?.source

    val active: Boolean get() = source != null

    /** [source] null: phone source, shared caches. */
    fun context(source: HomeContentSourceFilter?): CoroutineContext = pinned.asContextElement(Pin(source))

    /** Gauge registration, skipped when headless. */
    fun register(
        gauges: MemoryGauges,
        name: String,
        read: () -> Int,
    ) {
        if (!headless) gauges.register(name, read)
    }

    /** ViewModel scope carrying the pin. */
    fun viewModelScope(): CoroutineScope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Main.immediate + (pinned.get()?.let { pinned.asContextElement(it) } ?: EmptyCoroutineContext),
        )
}

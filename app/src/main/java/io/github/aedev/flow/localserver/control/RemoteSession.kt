package io.github.aedev.flow.localserver.control

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.LinkedBlockingQueue

/** Page-to-app handoff request. */
data class Handoff(
    val url: String,
    val title: String,
    val videoId: String,
    val positionMs: Long?,
)

/** Paired remote page. */
data class RemoteLock(
    val locked: Boolean,
    val clientIp: String?,
    val title: String?,
)

/** Quality option: player id, label. */
data class RemoteQuality(
    val id: String,
    val label: String,
)

/** Video picked after the current one. */
data class RemoteNext(
    val title: String,
    val thumbnail: String?,
)

/** Local like state (ranking only). */
enum class RemoteRating { NONE, LIKED, DISLIKED }

/** Last page report: open video, playback state. */
data class RemoteState(
    val watching: Boolean = false,
    /** Mini-player state. */
    val minimized: Boolean = false,
    val title: String? = null,
    val thumbnail: String? = null,
    /** Queue neighbour or first related; null: none. */
    val next: RemoteNext? = null,
    val positionSec: Double = 0.0,
    val durationSec: Double = 0.0,
    val paused: Boolean = true,
    val volume: Float = 1f,
    val muted: Boolean = false,
    val fullscreen: Boolean = false,
    /** Ordered chapter titles; chapterIndex: current, -1 none. */
    val chapters: List<String> = emptyList(),
    val chapterIndex: Int = -1,
    /** Active SponsorBlock category; null outside segments. */
    val skipLabel: String? = null,
    /** Sources (id to name) and current. */
    val services: List<Pair<Int, String>> = emptyList(),
    val activeService: Int? = null,
    /** Qualities, tallest first; empty: fixed. */
    val qualities: List<RemoteQuality> = emptyList(),
    /** Current quality label and chosen id ("auto": adaptive). */
    val quality: String? = null,
    val chosenQuality: String = "auto",
    val rate: Float = 1f,
    /** Danmaku toggle; null: unsupported. */
    val danmaku: Boolean? = null,
    /** Caption toggle; null: no caption tracks. */
    val captions: Boolean? = null,
    /** Null: unreported. */
    val rating: RemoteRating? = null,
) {
    /** Controllable video: watch page or mini player. */
    val hasVideo: Boolean get() = watching || minimized
}

/** Paired page, last report, command channel. */
object RemoteSession {
    const val HELD_TTL_MS = 300_000L

    /** Socketless page silence limit. */
    const val PAGE_ALIVE_MS = 10_000L

    private val remoteLockState = MutableStateFlow(RemoteLock(false, null, null))
    val remoteLock: StateFlow<RemoteLock> = remoteLockState.asStateFlow()

    internal val choiceHold = RemoteChoiceHold()

    private val handoffFlow = MutableSharedFlow<Handoff>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val handoffs: SharedFlow<Handoff> = handoffFlow.asSharedFlow()

    fun handOff(handoff: Handoff) = handoffFlow.tryEmit(handoff)

    /** Handoff delivery hook; server lifetime. */
    @Volatile var handoffOutcome: (() -> String)? = null

    private val remoteStateFlow = MutableStateFlow(RemoteState())
    val remoteState: StateFlow<RemoteState> = remoteStateFlow.asStateFlow()

    fun updateRemoteState(state: RemoteState) {
        remoteStateFlow.value = state
    }

    @Volatile
    private var activeLockCode: String? = null

    @Volatile
    private var activeClientIp: String? = null

    @Volatile
    private var lastSeenAt = 0L

    @Volatile
    private var activeVideoTitle: String? = null

    /** Command delivery to remote pages (server-provided). */
    @Volatile
    var commandBroadcaster: ((String) -> Unit)? = null

    /** Open socket count (server-provided). */
    @Volatile
    var listenerCount: () -> Int = { 0 }

    /** Open-socket close (server-provided). */
    @Volatile
    var listenerCloser: (() -> Unit)? = null

    private class ExpiringQueue(
        private val capacity: Int,
        private val ttlMs: Long,
    ) {
        private class Entry(
            val at: Long,
            val command: String,
        )

        private val entries = LinkedBlockingQueue<Entry>()

        fun add(
            command: String,
            now: Long,
        ) {
            if (entries.size > capacity) entries.poll() // Cap growth
            entries.offer(Entry(now, command))
        }

        fun drain(now: Long): List<String> {
            val taken = ArrayList<String>()
            while (true) {
                val entry = entries.poll() ?: break
                if (now - entry.at <= ttlMs) taken.add(entry.command)
            }
            return taken
        }
    }

    private val heldCommands = ExpiringQueue(capacity = 20, ttlMs = HELD_TTL_MS)

    fun broadcast(cmd: String) {
        commandBroadcaster?.invoke(cmd)
    }

    /** [cmd] broadcast or next-page hold; true: broadcast. */
    fun sendOrHold(
        cmd: String,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        if (listenerCount() > 0) {
            broadcast(cmd)
            return true
        }
        heldCommands.add(cmd, now)
        return false
    }

    fun takeHeldCommands(now: Long = System.currentTimeMillis()): List<String> = heldCommands.drain(now)

    fun getActiveClientIp(): String? = activeClientIp

    fun getActiveVideoTitle(): String? = activeVideoTitle

    fun getActiveLockCode(): String? = activeLockCode

    fun markSeen(now: Long = System.currentTimeMillis()) {
        lastSeenAt = now
    }

    /** False: unpaired; stale lock release. */
    fun isPageAlive(now: Long = System.currentTimeMillis()): Boolean =
        synchronized(this) {
            when {
                !remoteLockState.value.locked -> {
                    false
                }

                listenerCount() > 0 || now - lastSeenAt <= PAGE_ALIVE_MS -> {
                    true
                }

                else -> {
                    releaseLock()
                    false
                }
            }
        }

    /** Lock takeover: old sockets closed, state dropped, held commands kept. */
    fun takeOver(
        code: String,
        clientIp: String,
        title: String?,
    ) = synchronized(this) {
        releaseLock()
        listenerCloser?.invoke()
        tryLock(code, clientIp, title)
    }

    fun releaseLock() {
        activeLockCode = null
        activeClientIp = null
        activeVideoTitle = null
        remoteLockState.value = RemoteLock(false, null, null)
        remoteStateFlow.value = RemoteState()
    }

    fun tryLock(
        code: String,
        clientIp: String,
        title: String?,
    ): Boolean {
        val currentLockCode = activeLockCode
        if (currentLockCode == null) {
            activeLockCode = code
            activeClientIp = clientIp
            activeVideoTitle = title
            lastSeenAt = System.currentTimeMillis()
            remoteLockState.value = RemoteLock(true, clientIp, title)
            return true
        } else if (currentLockCode == code) {
            activeVideoTitle = title
            remoteLockState.value = RemoteLock(true, activeClientIp, title)
            return true
        }
        return false
    }
}

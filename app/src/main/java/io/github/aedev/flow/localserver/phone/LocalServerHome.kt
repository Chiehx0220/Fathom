package io.github.aedev.flow.localserver.phone

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.IsolatedHomeFeed
import io.github.aedev.flow.data.local.homeContentSourceFilter
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.localserver.LocalServerEntryPoint
import io.github.aedev.flow.localserver.http.RecsEvents
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.source.ensureFlowNeuroInitialized
import io.github.aedev.flow.localserver.source.toStreamInfoItem
import io.github.aedev.flow.localserver.source.youTubeRepository
import io.github.aedev.flow.ui.screens.home.HomeFeedCache
import io.github.aedev.flow.ui.screens.home.HomeViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val LOAD_TIMEOUT_MS = 45_000L
private const val MORE_START_MS = 2_000L
private const val MORE_TIMEOUT_MS = 15_000L
private const val SETTLE_QUIET_MS = 1_000L

/** Quiet window for a still-empty list. */
private const val SETTLE_EMPTY_QUIET_MS = 2_500L
private const val SETTLE_TIMEOUT_MS = 10_000L

/** First-request wait for a snapshot before answering loading. */
private const val FIRST_WAIT_MS = 8_000L
private const val FEED_TTL_MS = 30 * 60 * 1000L

/** Phone-side cache write newer than this host's last read: phone refresh. */
private const val PHONE_REFRESH_MARGIN_MS = 30_000L

/** Retry window after an unused candidate. */
private const val CANDIDATE_RETRY_MS = 5 * 60 * 1000L

internal enum class HomePhase { READY, LOADING, EMPTY }

/** Served home feed: phase, revision of the applied snapshot, whether a newer one is held. */
internal class HomeFeed(
    val phase: HomePhase,
    val items: List<Video> = emptyList(),
    val rev: Long = 0,
    val pending: Boolean = false,
)

/** Candidate due: snapshot expired or phone refreshed; none busy, none unused recently. */
internal fun shouldBuildCandidate(
    now: Long,
    snapshotAt: Long,
    lastUnusedAt: Long,
    cacheStamp: Long,
    seenStamp: Long,
    phoneSource: Boolean,
    busy: Boolean,
): Boolean {
    if (busy || now - lastUnusedAt < CANDIDATE_RETRY_MS) return false
    val expired = now - snapshotAt > FEED_TTL_MS
    val phoneRefreshed = phoneSource && cacheStamp - seenStamp > PHONE_REFRESH_MARGIN_MS
    return expired || phoneRefreshed
}

internal data class FeedProgress(
    val size: Int,
    val loading: Boolean,
)

/** First loaded state stable over quiet window. */
@OptIn(FlowPreview::class)
internal suspend fun Flow<FeedProgress>.awaitQuiet(): FeedProgress =
    distinctUntilChanged()
        .debounce { if (it.size == 0) SETTLE_EMPTY_QUIET_MS else SETTLE_QUIET_MS }
        .first { !it.loading }

/**
 * Per source: snapshot from the active headless [HomeViewModel] (load-more, impressions); a background candidate
 * replaces it on accept. [pinned] null: phone source, shared caches.
 */
private class LocalServerHome(
    context: Context,
    private val pinned: HomeContentSourceFilter?,
) {
    private class Candidate(
        val host: HeadlessViewModel<HomeViewModel>,
        var ready: Boolean = false,
    )

    private val app = context.applicationContext
    private val pin = IsolatedHomeFeed.context(pinned)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + pin)
    private val mutex = Mutex()
    private val book = HomeFeedBook<Video> { it.id }
    private var active: HeadlessViewModel<HomeViewModel>? = null
    private var candidate: Candidate? = null
    private var firstWatch: Job? = null
    private var firstSettled = false
    private var snapshotAt = 0L
    private var lastUnusedAt = 0L

    /** [HomeFeedCache] stamp at this host's last read. */
    private var seenStamp = 0L

    fun release() {
        scope.cancel()
        active?.release()
        candidate?.host?.release()
        active = null
        candidate = null
    }

    private fun newHost() = HeadlessViewModel(HomeViewModel::class.java) { homeViewModel(localServerEntryPoint(app)) }

    private fun homeViewModel(graph: LocalServerEntryPoint) =
        HomeViewModel(
            repository = graph.youTubeRepository(),
            subscriptionRepository = graph.subscriptionRepository(),
            subscriptionFeedRepository = graph.subscriptionFeedRepository(),
            shortsRepository = graph.shortsRepository(),
            playerPreferences = graph.playerPreferences(),
            shortsQueueHandoff = graph.shortsQueueHandoff(),
            feedSources = graph.homeFeedSources(),
            homeSubscriptionUploads = graph.homeSubscriptionUploads(),
            persistentHomeFeedCache = graph.homeFeedCache(),
            viewHistory = graph.viewHistory(),
            watchProgress = graph.watchProgressStore(),
            channelMemory = graph.channelMemory(),
            chipFeeds = graph.chipFeeds(),
            snapshotRecorder = graph.snapshotRecorder(),
            laneYield = graph.laneYield(),
            neighbourChannels = graph.neighbourChannels(),
            memoryGauges = graph.memoryGauges(),
            deviceTier = graph.deviceTier(),
            savedStateHandle = SavedStateHandle(),
            appContext = app,
        )

    private fun HeadlessViewModel<HomeViewModel>.started(): HomeViewModel = get().also { it.initialize(app) }

    private suspend fun settle(home: HomeViewModel) {
        awaitLoaded(home)
        awaitSettled(home)
    }

    /** Served feed from the snapshot; [more]: one load-more page first. */
    suspend fun feed(more: Boolean): HomeFeed =
        mutex.withLock {
            withContext(pin) {
                val home = (active ?: newHost().also { active = it }).started()
                if (book.snapshot == null) {
                    if (withTimeoutOrNull(FIRST_WAIT_MS) { settle(home) } != null) firstSettled = true
                    offerActive(home)
                    if (book.snapshot == null) watchFirst(home)
                } else {
                    offerActive(home)
                }
                if (more && book.snapshot != null) {
                    val before = home.uiState.value.videos.size
                    appendPage(home)
                    val videos = home.uiState.value.videos
                    book.extend(videos.drop(before))
                    seenStamp = HomeFeedCache.timestamp
                }
                startCandidateIfDue(home)
                served()
            }
        }

    /** Accept: the candidate behind the held feed becomes active. */
    suspend fun apply(): HomeFeed =
        mutex.withLock {
            withContext(pin) {
                val next = candidate?.takeIf { it.ready && book.pending != null }
                if (next != null) {
                    val home = next.host.started()
                    if (home.uiState.value.pendingFeed != null) home.showNewVideos()
                    val previous = active
                    active = next.host
                    candidate = null
                    previous?.release()
                } else if (book.pending != null) {
                    active?.current?.takeIf { it.uiState.value.pendingFeed != null }?.showNewVideos()
                }
                book.apply()
                snapshotAt = System.currentTimeMillis()
                seenStamp = HomeFeedCache.timestamp
                served()
            }
        }

    /** Active ViewModel: first snapshot, then its cold-start held feed. */
    private fun offerActive(home: HomeViewModel) {
        val state = home.uiState.value
        if (book.snapshot == null) {
            book.offer(state.videos.distinctBy { it.id })
            if (book.snapshot != null) {
                snapshotAt = System.currentTimeMillis()
                seenStamp = HomeFeedCache.timestamp
            }
        }
        if (candidate == null) state.pendingFeed?.let { book.offer(it.videos.distinctBy { video -> video.id }) }
    }

    private fun served(): HomeFeed {
        val snapshot = book.snapshot ?: return HomeFeed(if (firstSettled) HomePhase.EMPTY else HomePhase.LOADING)
        return HomeFeed(HomePhase.READY, snapshot.items, snapshot.rev, book.pending != null)
    }

    /** Slow first build: snapshot announced on arrival. */
    private fun watchFirst(home: HomeViewModel) {
        if (firstWatch?.isActive == true) return
        firstWatch =
            scope.launch {
                settle(home)
                mutex.withLock {
                    firstSettled = true
                    offerActive(home)
                    if (book.snapshot != null) RecsEvents.publish()
                }
            }
    }

    private fun startCandidateIfDue(home: HomeViewModel) {
        val now = System.currentTimeMillis()
        val busy = candidate != null || home.uiState.value.pendingFeed != null
        val due = shouldBuildCandidate(now, snapshotAt, lastUnusedAt, HomeFeedCache.timestamp, seenStamp, pinned == null, busy)
        if (book.snapshot == null || !due) return
        val next = Candidate(newHost())
        candidate = next
        scope.launch { build(next) }
    }

    /** Background candidate; kept only when its feed differs from the snapshot. */
    private suspend fun build(next: Candidate) {
        val kept =
            try {
                val home = next.host.started()
                settle(home)
                mutex.withLock {
                    val state = home.uiState.value
                    val fresh = (state.pendingFeed?.videos ?: state.videos).distinctBy { it.id }
                    seenStamp = HomeFeedCache.timestamp
                    (candidate === next && book.offer(fresh)).also { next.ready = it }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
        if (kept) {
            RecsEvents.publish()
            return
        }
        mutex.withLock {
            if (candidate === next) candidate = null
            lastUnusedAt = System.currentTimeMillis()
        }
        next.host.release()
    }

    private suspend fun awaitLoaded(home: HomeViewModel) {
        withTimeoutOrNull(LOAD_TIMEOUT_MS) { home.uiState.first { !it.isLoading && !it.isRefreshing } }
    }

    /** Quiescence wait (post-wave-1 merges). */
    private suspend fun awaitSettled(home: HomeViewModel) {
        withTimeoutOrNull(SETTLE_TIMEOUT_MS) {
            home.uiState.map { FeedProgress(it.videos.size, it.isLoading || it.isRefreshing) }.awaitQuiet()
        }
    }

    private suspend fun appendPage(home: HomeViewModel) {
        val size = home.uiState.value.videos.size
        if (size == 0) return
        home.onHomeVisible()
        home.onHomeViewportChanged(size - 1)
        // No load started (in flight, cooldown): the list as it is.
        val started =
            withTimeoutOrNull(MORE_START_MS) { home.uiState.first { it.isLoadingMore || it.videos.size > size || it.loadMoreFailed } }
        if (started != null) {
            withTimeoutOrNull(MORE_TIMEOUT_MS) {
                home.uiState.first { it.videos.size > size || !it.isLoadingMore || !it.hasMorePages || it.loadMoreFailed }
            }
        }
        home.onHomeHidden()
    }

    suspend fun recordImpressions(ids: List<String>) {
        withContext(pin) { active?.current?.recordImpressions(ids) }
    }
}

/** Key null: phone-source host. */
private val homes = HashMap<HomeContentSourceFilter?, LocalServerHome>()

/** Server stop: ViewModels cleared, scopes cancelled. */
internal fun releaseLocalServerHomes() =
    synchronized(homes) {
        homes.values.forEach(LocalServerHome::release)
        homes.clear()
    }

/** Host for [serviceId]: phone source when it covers the service, else isolated. */
private suspend fun HistoryDbHelper.homeFor(serviceId: Int): LocalServerHome {
    ensureFlowNeuroInitialized()
    val phone =
        localServerEntryPoint(appContext)
            .playerPreferences()
            .homeContentSourceFilter
            .first()
    val pinned = if (phone.allows(serviceId)) null else HomeContentSourceFilter.entries.first { it.serviceId == serviceId }
    return synchronized(homes) { homes.getOrPut(pinned) { LocalServerHome(appContext, pinned) } }
}

/** Served home of [serviceId]; [more]: next page. */
internal fun HistoryDbHelper.phoneHome(
    serviceId: Int,
    more: Boolean,
): PhoneHome = runBlocking { homeFor(serviceId).feed(more).toPhoneHome(serviceId) }

/** Accepts the held feed of [serviceId]. */
internal fun HistoryDbHelper.applyPhoneHome(serviceId: Int): PhoneHome = runBlocking { homeFor(serviceId).apply().toPhoneHome(serviceId) }

internal class PhoneHome(
    val phase: HomePhase,
    val items: List<InfoItem>,
    val rev: Long,
    val pending: Boolean,
)

private fun HomeFeed.toPhoneHome(serviceId: Int) =
    PhoneHome(
        phase = phase,
        items = items.filter { it.serviceId == serviceId }.map { it.toStreamInfoItem(serviceId) },
        rev = rev,
        pending = pending,
    )

/** Viewport impressions to the recommendation engine. */
internal fun HistoryDbHelper.recordHomeImpressions(
    serviceId: Int,
    ids: List<String>,
) = runBlocking { homeFor(serviceId).recordImpressions(ids) }

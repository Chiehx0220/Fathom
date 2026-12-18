package io.github.aedev.flow.localserver

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.IsolatedHomeFeed
import io.github.aedev.flow.data.local.homeContentSourceFilter
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.ui.screens.home.HomeFeedCache
import io.github.aedev.flow.ui.screens.home.HomeViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
private const val FEED_TTL_MS = 30 * 60 * 1000L

/** Phone-side cache write newer than this host's last read: phone refresh. */
private const val PHONE_REFRESH_MARGIN_MS = 30_000L

/** Served home feed: revision of the applied snapshot, whether a newer one is held. */
internal class HomeFeed(
    val items: List<Video>,
    val rev: Long,
    val pending: Boolean,
)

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

/** Headless [HomeViewModel] per source; [pinned] null: phone source on shared caches, else [IsolatedHomeFeed]. */
private class LocalServerHome(
    context: Context,
    private val pinned: HomeContentSourceFilter?,
) {
    private val app = context.applicationContext
    private val pin = IsolatedHomeFeed.context(pinned)
    private val mutex = Mutex()
    private val host = HeadlessViewModel(HomeViewModel::class.java) { homeViewModel(localServerEntryPoint(app)) }
    private val book = HomeFeedBook<Video> { it.id }
    private var builtAt = 0L

    /** [HomeFeedCache] stamp at this host's last read. */
    private var seenStamp = 0L

    fun release() = host.release()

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

    /** Rebuild on TTL or phone refresh; the new build adopts the shared cache. */
    private fun current(): HomeViewModel {
        val expired = System.currentTimeMillis() - builtAt > FEED_TTL_MS
        val phoneRefreshed = pinned == null && HomeFeedCache.timestamp - seenStamp > PHONE_REFRESH_MARGIN_MS
        if (expired || phoneRefreshed) host.release()
        return host.current ?: host.get().also {
            it.initialize(app)
            builtAt = System.currentTimeMillis()
            seenStamp = HomeFeedCache.timestamp
        }
    }

    /** Served feed; [more]: one load-more page first. Engine output is held until [apply]. */
    suspend fun feed(more: Boolean): HomeFeed? =
        mutex.withLock {
            withContext(pin) {
                val previous = host.current
                val home = current()
                awaitLoaded(home)
                // Rebuild (TTL, phone refresh) included: an unsettled build is empty.
                if (home !== previous) awaitSettled(home)
                offerEngine(home)
                if (more) {
                    val before = home.uiState.value.videos.size
                    appendPage(home)
                    val videos = home.uiState.value.videos
                    book.extend(videos.drop(before))
                }
                seenStamp = HomeFeedCache.timestamp
                served()
            }
        }

    /** The viewer accepted the held feed. */
    suspend fun apply(): HomeFeed? =
        mutex.withLock {
            withContext(pin) {
                host.current?.takeIf { it.uiState.value.pendingFeed != null }?.showNewVideos()
                book.apply()
                served()
            }
        }

    private fun offerEngine(home: HomeViewModel) {
        val state = home.uiState.value
        book.offer(state.videos.distinctBy { it.id })
        state.pendingFeed?.let { book.offer(it.videos.distinctBy { video -> video.id }) }
    }

    private fun served() = book.snapshot?.let { HomeFeed(it.items, it.rev, book.pending != null) }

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
        withContext(pin) { host.current?.recordImpressions(ids) }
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

/** Served home of [serviceId]; [more]: next page. Null until the engine has produced one. */
internal fun HistoryDbHelper.phoneHome(
    serviceId: Int,
    more: Boolean,
): PhoneHome? = runBlocking { homeFor(serviceId).feed(more)?.toPhoneHome(serviceId) }

/** Accepts the held feed of [serviceId]. */
internal fun HistoryDbHelper.applyPhoneHome(serviceId: Int): PhoneHome? = runBlocking { homeFor(serviceId).apply()?.toPhoneHome(serviceId) }

internal class PhoneHome(
    val items: List<InfoItem>,
    val rev: Long,
    val pending: Boolean,
)

private fun HomeFeed.toPhoneHome(serviceId: Int) =
    PhoneHome(
        items = items.filter { it.serviceId == serviceId }.map { it.toStreamInfoItem(serviceId) },
        rev = rev,
        pending = pending,
    )

/** Viewport impressions to the recommendation engine. */
internal fun HistoryDbHelper.recordHomeImpressions(
    serviceId: Int,
    ids: List<String>,
) = runBlocking { homeFor(serviceId).recordImpressions(ids) }

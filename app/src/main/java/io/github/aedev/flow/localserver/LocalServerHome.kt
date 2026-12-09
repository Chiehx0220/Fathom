package io.github.aedev.flow.localserver

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.HomeFeedCacheRepository
import io.github.aedev.flow.data.local.IsolatedHomeFeed
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SubscriptionRepository
import io.github.aedev.flow.data.local.ViewHistory
import io.github.aedev.flow.data.local.WatchProgressStore
import io.github.aedev.flow.data.local.homeContentSourceFilter
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.recommendation.ChannelMemoryRepository
import io.github.aedev.flow.data.recommendation.NeighbourChannelsRepository
import io.github.aedev.flow.data.repository.YouTubeRepository
import io.github.aedev.flow.data.shorts.ShortsFeedRepository
import io.github.aedev.flow.data.shorts.queue.ShortsQueueHandoff
import io.github.aedev.flow.data.subscriptions.HomeSubscriptionUploads
import io.github.aedev.flow.data.subscriptions.SubscriptionFeedRepository
import io.github.aedev.flow.platform.memory.DeviceTier
import io.github.aedev.flow.platform.memory.MemoryGauges
import io.github.aedev.flow.ui.screens.home.HomeFeedCache
import io.github.aedev.flow.ui.screens.home.HomeFeedSources
import io.github.aedev.flow.ui.screens.home.HomeSnapshotRecorder
import io.github.aedev.flow.ui.screens.home.HomeViewModel
import io.github.aedev.flow.ui.screens.home.chips.HomeChipFeeds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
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
private const val SETTLE_QUIET_MS = 2_500L
private const val SETTLE_TIMEOUT_MS = 10_000L
private const val FEED_TTL_MS = 30 * 60 * 1000L

/** Phone-side cache write newer than this host's last read: phone refresh. */
private const val PHONE_REFRESH_MARGIN_MS = 30_000L

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LocalServerHomeEntryPoint {
    fun youTubeRepository(): YouTubeRepository

    fun subscriptionRepository(): SubscriptionRepository

    fun subscriptionFeedRepository(): SubscriptionFeedRepository

    fun shortsRepository(): ShortsFeedRepository

    fun playerPreferences(): PlayerPreferences

    fun shortsQueueHandoff(): ShortsQueueHandoff

    fun homeFeedSources(): HomeFeedSources

    fun homeSubscriptionUploads(): HomeSubscriptionUploads

    fun homeFeedCache(): HomeFeedCacheRepository

    fun viewHistory(): ViewHistory

    fun watchProgressStore(): WatchProgressStore

    fun channelMemory(): ChannelMemoryRepository

    fun chipFeeds(): HomeChipFeeds

    fun snapshotRecorder(): HomeSnapshotRecorder

    fun neighbourChannels(): NeighbourChannelsRepository

    fun memoryGauges(): MemoryGauges

    fun deviceTier(): DeviceTier
}

internal fun Context.homeGraph() = EntryPointAccessors.fromApplication(this, LocalServerHomeEntryPoint::class.java)

/** Headless [HomeViewModel] per source; [pinned] null: phone source on shared caches, else [IsolatedHomeFeed]. */
private class LocalServerHome(
    context: Context,
    private val pinned: HomeContentSourceFilter?,
) {
    private val app = context.applicationContext
    private val pin = IsolatedHomeFeed.context(pinned)
    private val mutex = Mutex()
    private var store: ViewModelStore? = null

    @Volatile private var viewModel: HomeViewModel? = null
    private var builtAt = 0L

    /** [HomeFeedCache] stamp at this host's last read. */
    private var seenStamp = 0L

    fun release() {
        store?.clear()
        store = null
        viewModel = null
    }

    private fun build(): HomeViewModel {
        val graph = app.homeGraph()
        val factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = homeViewModel(graph) as T
            }
        store?.clear()
        val owner = ViewModelStore().also { store = it }
        return ViewModelProvider(owner, factory)[HomeViewModel::class.java].also {
            it.initialize(app)
            viewModel = it
            builtAt = System.currentTimeMillis()
            seenStamp = HomeFeedCache.timestamp
        }
    }

    private fun homeViewModel(graph: LocalServerHomeEntryPoint) =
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
            neighbourChannels = graph.neighbourChannels(),
            memoryGauges = graph.memoryGauges(),
            deviceTier = graph.deviceTier(),
            savedStateHandle = SavedStateHandle(),
            appContext = app,
        )

    /** Rebuild on TTL or phone refresh; the new build adopts the shared cache. */
    private fun current(): HomeViewModel {
        val existing = viewModel
        val expired = System.currentTimeMillis() - builtAt > FEED_TTL_MS
        val phoneRefreshed = pinned == null && HomeFeedCache.timestamp - seenStamp > PHONE_REFRESH_MARGIN_MS
        return if (existing == null || expired || phoneRefreshed) build() else existing
    }

    /** Current feed; [more]: one load-more page first. */
    suspend fun feed(more: Boolean): List<Video> =
        mutex.withLock {
            withContext(pin) {
                val firstBuild = viewModel == null
                val home = current()
                awaitLoaded(home)
                if (firstBuild) awaitSettled(home)
                // No screen to tap the New videos button.
                if (home.uiState.value.pendingFeed != null) home.showNewVideos()
                if (more) appendPage(home)
                seenStamp = HomeFeedCache.timestamp
                home.uiState.value.videos
                    .distinctBy { it.id }
            }
        }

    private suspend fun awaitLoaded(home: HomeViewModel) {
        withTimeoutOrNull(LOAD_TIMEOUT_MS) { home.uiState.first { !it.isLoading && !it.isRefreshing } }
    }

    /** Late merges land after wave 1: wait for the list size to go quiet. */
    @OptIn(FlowPreview::class)
    private suspend fun awaitSettled(home: HomeViewModel) {
        withTimeoutOrNull(SETTLE_TIMEOUT_MS) {
            home.uiState
                .map { it.videos.size }
                .debounce(SETTLE_QUIET_MS)
                .first()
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
        withContext(pin) { viewModel?.recordImpressions(ids) }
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
        appContext
            .homeGraph()
            .playerPreferences()
            .homeContentSourceFilter
            .first()
    val pinned = if (phone.allows(serviceId)) null else HomeContentSourceFilter.entries.first { it.serviceId == serviceId }
    return synchronized(homes) { homes.getOrPut(pinned) { LocalServerHome(appContext, pinned) } }
}

/** Home videos of [serviceId]; [more]: next page. */
internal fun HistoryDbHelper.phoneHomeItems(
    serviceId: Int,
    more: Boolean,
): List<InfoItem> =
    runBlocking {
        homeFor(serviceId)
            .feed(more)
            .filter { it.serviceId == serviceId }
            .map { it.toStreamInfoItem(serviceId) }
    }

/** Viewport impressions to the recommendation engine. */
internal fun HistoryDbHelper.recordHomeImpressions(
    serviceId: Int,
    ids: List<String>,
) = runBlocking { homeFor(serviceId).recordImpressions(ids) }

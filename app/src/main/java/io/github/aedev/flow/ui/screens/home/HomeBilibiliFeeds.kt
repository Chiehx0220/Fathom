package io.github.aedev.flow.ui.screens.home

import android.content.Context
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.serviceIdOfChannel
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SubscriptionRepository
import io.github.aedev.flow.data.local.homeContentSourceFilter
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.isBilibili
import io.github.aedev.flow.data.subscriptions.latestVideos
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.player.stream.BilibiliVideoMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull

// Home feed Bilibili lane (separate from HomeViewModel: merge isolation).

/** Guarded wave-1 fetch: disabled, timeout or failure yields empty. */
private suspend fun <T> fetchSafely(
    enabled: Boolean = true,
    timeoutMs: Long = 8_000L,
    fetch: suspend () -> List<T>,
): List<T> {
    if (!enabled) return emptyList()
    return withTimeoutOrNull(timeoutMs) {
        try {
            fetch()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }.orEmpty()
}

private const val BILIBILI_VIDEOS_PER_CHANNEL = 5
private const val BILIBILI_SUBS_TOTAL_LIMIT = 60
private const val BILIBILI_LIVES_LIMIT = 6

internal data class BilibiliWave1Feeds(
    val subs: List<Video>,
    /** Non-search trending + live videos. */
    val viral: List<Video>,
)

/** [pageOrigins] minus search label on trending/live cards. */
internal fun pageOriginsWithBilibili(
    videos: List<Video>,
    sourceOf: (String) -> FeedSource?,
    seedTitles: Map<String, String>,
    queries: Map<String, String>,
    followed: Set<String>,
    neighbourPointers: Map<String, String> = emptyMap(),
): Map<String, HomeCardOrigin> {
    val origins = pageOrigins(videos, sourceOf, seedTitles, queries, followed, neighbourPointers)
    val unsearched =
        videos
            .filter { it.isBilibili && it.id !in queries && origins[it.id]?.kind == HomeCardOrigin.Kind.SEARCH }
            .mapTo(HashSet()) { it.id }
    return origins - unsearched
}

/** Source filter for late-arriving cards. */
internal suspend fun List<Video>.allowedBy(preferences: PlayerPreferences): List<Video> {
    val filter = preferences.homeContentSourceFilter.first()
    return filter { filter.allows(it) }
}

/** Persisted [HomeContentSourceFilter]; default YouTube. */
internal fun PlayerPreferences.homeContentSourceFilterIn(
    scope: CoroutineScope,
    started: SharingStarted,
): StateFlow<HomeContentSourceFilter> = homeContentSourceFilter.stateIn(scope, started, HomeContentSourceFilter.YOUTUBE)

/** Home-only source filter, post-assembly (non-YouTube: fresh-subs lane); Subscriptions and Search unaffected. */
private fun List<Video>.shapedBy(filter: HomeContentSourceFilter): List<Video> =
    filter.serviceId?.let { id -> filter { it.serviceId == id } } ?: spreadByService()

/** Filter-only variant of [shapedBy] (backlog order preserved). */
private fun List<Video>.onlyFrom(filter: HomeContentSourceFilter): List<Video> =
    filter.serviceId?.let { id -> filter { it.serviceId == id } } ?: this

/** Page shaping: allowed services, evenly interleaved. */
internal fun List<Video>.forSourceFilter(filter: HomeContentSourceFilter): List<Video> = filter { filter.allows(it) }.spreadByService()

// Bilibili wave-1 fetch (subs, trending, live); separate from loadFlowFeed().
private fun CoroutineScope.launchBilibiliWave1Feeds(
    subscriptionRepository: SubscriptionRepository,
    context: Context,
    filter: HomeContentSourceFilter,
): Deferred<BilibiliWave1Feeds> =
    async {
        if (!filter.allows(BILIBILI_SERVICE_ID)) return@async BilibiliWave1Feeds(emptyList(), emptyList())
        val bilibili = bilibiliApi(context)
        // Channel-level service filter (ids lack service).
        val bilibiliSubs =
            runCatching {
                subscriptionRepository
                    .getAllSubscriptions()
                    .first()
                    .filter { serviceIdOfChannel(it.channelId, it.serviceId) == BILIBILI_SERVICE_ID }
            }.getOrElse { emptyList() }

        // Small uncursored fetch (subscription rotation cursor: YouTube-tuned).
        val deferredSubs =
            async {
                fetchSafely(enabled = bilibiliSubs.isNotEmpty()) {
                    bilibiliSubs
                        .mapNotNull { sub -> sub.channelId.toLongOrNull()?.let { mid -> sub to mid } }
                        .map { (sub, mid) ->
                            async {
                                runCatching {
                                    bilibili.latestVideos(mid, BILIBILI_VIDEOS_PER_CHANNEL, sub.channelName, sub.channelThumbnail)
                                }.getOrDefault(emptyList())
                            }
                        }.awaitAll()
                        .flatten()
                        .sortedByDescending { it.timestamp }
                        .take(BILIBILI_SUBS_TOTAL_LIMIT)
                }
            }

        // Popular videos + live rooms.
        val deferredViral =
            async {
                val popular = async { fetchSafely { bilibili.popular().map(BilibiliVideoMapper::videoFromRelated) } }
                val lives =
                    async {
                        fetchSafely {
                            bilibili.recommendedLives().take(BILIBILI_LIVES_LIMIT).map(BilibiliVideoMapper::videoFromLiveItem)
                        }
                    }
                popular.await() + lives.await()
            }

        BilibiliWave1Feeds(
            subs = deferredSubs.await(),
            viral = deferredViral.await(),
        )
    }

/** Even service interleave, intra-service order preserved. */
internal fun List<Video>.spreadByService(): List<Video> {
    val byService = groupBy { it.serviceId }
    if (byService.size < 2) return this
    return byService.values
        .flatMap { group -> group.mapIndexed { index, video -> video to (index + 0.5) / group.size } }
        .sortedBy { it.second }
        .map { it.first }
}

/** Non-YouTube home lane: wave-1 fetch, [filter] shaping. */
internal class HomeSourceLane(
    private val filter: HomeContentSourceFilter,
    private val feeds: Deferred<BilibiliWave1Feeds>,
) {
    suspend fun discovery(youTube: List<Video>): List<Video> = youTube + feeds.await().viral

    suspend fun subscriptions(youTube: List<Video>): List<Video> = youTube + feeds.await().subs

    fun mix(videos: List<Video>): List<Video> = videos.shapedBy(filter)

    fun backlog(videos: List<Video>): List<Video> = videos.onlyFrom(filter)
}

internal suspend fun CoroutineScope.launchHomeSourceLane(
    subscriptionRepository: SubscriptionRepository,
    context: Context,
    preferences: PlayerPreferences,
): HomeSourceLane {
    val filter = preferences.homeContentSourceFilter.first()
    return HomeSourceLane(filter, launchBilibiliWave1Feeds(subscriptionRepository, context, filter))
}

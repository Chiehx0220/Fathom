package io.github.aedev.flow.ui.screens.home

import android.content.Context
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SubscriptionRepository
import io.github.aedev.flow.data.local.homeContentSourceFilter
import io.github.aedev.flow.data.local.serviceId
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.isBilibili
import io.github.aedev.flow.data.model.serviceId
import io.github.aedev.flow.data.source.boundedOrEmpty
import io.github.aedev.flow.data.subscriptions.latestVideos
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.player.stream.BilibiliVideoMapper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first

// Home feed Bilibili lane.

private const val WAVE1_TIMEOUT_MS = 8_000L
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

private fun CoroutineScope.launchBilibiliWave1Feeds(
    subscriptionRepository: SubscriptionRepository,
    context: Context,
    filter: HomeContentSourceFilter,
): Deferred<BilibiliWave1Feeds> =
    async {
        if (!filter.allows(BILIBILI_SERVICE_ID)) return@async BilibiliWave1Feeds(emptyList(), emptyList())
        val bilibili = bilibiliApi(context)
        val bilibiliSubs =
            runCatching {
                subscriptionRepository
                    .getAllSubscriptions()
                    .first()
                    .filter { it.serviceId == BILIBILI_SERVICE_ID }
            }.getOrElse { emptyList() }

        // Uncursored: rotation cursor YouTube-tuned.
        val deferredSubs =
            async {
                boundedOrEmpty(WAVE1_TIMEOUT_MS) {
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

        val deferredViral =
            async {
                val popular = async { boundedOrEmpty(WAVE1_TIMEOUT_MS) { bilibili.popular().map(BilibiliVideoMapper::videoFromRelated) } }
                val lives =
                    async {
                        boundedOrEmpty(WAVE1_TIMEOUT_MS) {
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

/** Wave-1 lanes joined by the non-YouTube feeds; source filter in [HomeFeedSession.feedExclusions]. */
internal class HomeSourceLane(
    private val feeds: Deferred<BilibiliWave1Feeds>,
) {
    suspend fun discovery(youTube: List<Video>): List<Video> = youTube + feeds.await().viral

    suspend fun subscriptions(youTube: List<Video>): List<Video> = youTube + feeds.await().subs
}

internal suspend fun CoroutineScope.launchHomeSourceLane(
    subscriptionRepository: SubscriptionRepository,
    context: Context,
    preferences: PlayerPreferences,
): HomeSourceLane = HomeSourceLane(launchBilibiliWave1Feeds(subscriptionRepository, context, preferences.homeContentSourceFilter.first()))

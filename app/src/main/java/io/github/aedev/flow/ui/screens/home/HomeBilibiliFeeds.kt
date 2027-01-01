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
import io.github.aedev.flow.data.subscriptions.BilibiliSubscriptionFeed
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.player.stream.BilibiliVideoMapper
import io.github.aedev.flow.utils.optional
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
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
            optional("Bilibili subscriptions") {
                subscriptionRepository
                    .getAllSubscriptions()
                    .first()
                    .filter { it.serviceId == BILIBILI_SERVICE_ID }
            }.orEmpty()

        // Shuffled: no uploader is always the one the timeout cuts.
        val deferredSubs =
            async {
                BilibiliSubscriptionFeed(bilibili, subscriptionRepository)
                    .latestWithin(WAVE1_TIMEOUT_MS, bilibiliSubs.map { it.channelId }.shuffled(), BILIBILI_VIDEOS_PER_CHANNEL)
                    .take(BILIBILI_SUBS_TOTAL_LIMIT)
            }

        val deferredViral =
            async {
                val popular =
                    async {
                        optional("Popular videos", WAVE1_TIMEOUT_MS) {
                            bilibili.popular().map(BilibiliVideoMapper::videoFromRelated)
                        }.orEmpty()
                    }
                val lives =
                    async {
                        optional("Recommended lives", WAVE1_TIMEOUT_MS) {
                            bilibili.recommendedLives().take(BILIBILI_LIVES_LIMIT).map(BilibiliVideoMapper::videoFromLiveItem)
                        }.orEmpty()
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

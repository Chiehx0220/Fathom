package io.github.aedev.flow.data.subscriptions

import android.util.Log
import io.github.aedev.flow.data.local.dao.CacheDao
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.utils.PerformanceDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Feed cache seed from non-YouTube notification checks. */
@Singleton
class NonYouTubeFeedSeed
    @Inject
    constructor(
        private val cacheDao: CacheDao,
    ) {
        suspend fun seed(videos: List<Video>) {
            if (videos.isEmpty()) return
            val now = System.currentTimeMillis()
            val cutoff = now - SubscriptionFeedRepository.SUBSCRIPTION_CACHE_WINDOW_MS
            val rows = videos.filter { it.timestamp > cutoff }.map { it.toEntity(now) }
            if (rows.isEmpty()) return
            withContext(PerformanceDispatcher.diskIO) { cacheDao.insertSubscriptionFeedIfAbsent(rows) }
            Log.d(TAG, "Seeded ${rows.size} row(s)")
        }

        private companion object {
            const val TAG = "NonYouTubeFeedSeed"
        }
    }

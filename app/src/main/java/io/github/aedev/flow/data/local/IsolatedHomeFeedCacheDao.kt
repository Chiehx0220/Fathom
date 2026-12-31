package io.github.aedev.flow.data.local

import io.github.aedev.flow.data.local.dao.HomeFeedCacheDao
import io.github.aedev.flow.data.local.entity.HomeFeedCacheEntity

/** Phone Home buckets: empty and read-only within [IsolatedHomeFeed]; other buckets shared. */
internal fun HomeFeedCacheDao.sparingPhoneFeed(): HomeFeedCacheDao = IsolatedHomeFeedCacheDao(this)

private val PHONE_BUCKETS = setOf("LAST_FEED", "RESERVE", "SHORTS_RESERVE")

private class IsolatedHomeFeedCacheDao(
    private val dao: HomeFeedCacheDao,
) : HomeFeedCacheDao by dao {
    private fun hides(bucket: String): Boolean = IsolatedHomeFeed.active && bucket in PHONE_BUCKETS

    override suspend fun getFreshBucket(
        bucket: String,
        now: Long,
    ): List<HomeFeedCacheEntity> = if (hides(bucket)) emptyList() else dao.getFreshBucket(bucket, now)

    override suspend fun getFreshReserve(
        now: Long,
        limit: Int,
    ): List<HomeFeedCacheEntity> = if (IsolatedHomeFeed.active) emptyList() else dao.getFreshReserve(now, limit)

    override suspend fun insertAll(items: List<HomeFeedCacheEntity>) = dao.insertAll(items.filterNot { hides(it.bucket) })

    override suspend fun clearBucket(bucket: String) {
        if (!hides(bucket)) dao.clearBucket(bucket)
    }

    override suspend fun deleteReserveVideos(videoIds: List<String>) {
        if (!IsolatedHomeFeed.active) dao.deleteReserveVideos(videoIds)
    }
}

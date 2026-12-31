package io.github.aedev.flow.data.subscriptions

import android.util.Log
import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.bilibili.serviceIdOfChannel
import io.github.aedev.flow.data.local.SubscriptionRepository
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.isBilibiliServiceId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Uploads of several Bilibili uploaders + per-uploader failure reasons. */
internal data class BilibiliFeedChunk(
    val videos: List<Video>,
    val failureReasons: Map<String, String>,
)

/** Bilibili subscription refresh: native latest uploads (no RSS/channel tabs). */
@Singleton
class BilibiliSubscriptionFeed
    @Inject
    constructor(
        private val bilibiliApi: BilibiliApi,
        private val subscriptions: SubscriptionRepository,
    ) {
        /** By id shape. */
        fun owns(channelId: String): Boolean = serviceIdOfChannel(channelId).isBilibiliServiceId

        /** Latest uploads of one uploader; name and avatar from its subscription. */
        suspend fun latestVideos(
            channelId: String,
            limit: Int = 5,
        ): List<Video> {
            val mid = channelId.toLongOrNull() ?: return emptyList()
            val saved = subscriptions.getSubscription(channelId).first()
            return bilibiliApi.latestVideos(mid, limit, saved?.channelName.orEmpty(), saved?.channelThumbnail.orEmpty())
        }

        /** Chunked read of [channelIds], per-chunk [onChunk]; cutoff [minimumDateMillis]. */
        internal suspend fun readInChunks(
            channelIds: List<String>,
            minimumDateMillis: Long,
            onChunk: suspend (BilibiliFeedChunk) -> Unit,
        ) {
            for (chunk in channelIds.chunked(CHUNK_SIZE)) {
                val results =
                    coroutineScope {
                        chunk
                            .map { channelId -> async(Dispatchers.IO) { channelId to read(channelId, minimumDateMillis) } }
                            .awaitAll()
                    }
                val failures = HashMap<String, String>()
                val videos = ArrayList<Video>()
                for ((channelId, result) in results) {
                    result.onSuccess { videos += it }.onFailure { failures[channelId] = "${it::class.simpleName}: ${it.message}" }
                }
                onChunk(BilibiliFeedChunk(videos, failures))
            }
        }

        private suspend fun read(
            channelId: String,
            minimumDateMillis: Long,
        ): Result<List<Video>> =
            try {
                Result.success(latestVideos(channelId, MAX_VIDEOS_PER_CHANNEL).filter { it.timestamp > minimumDateMillis })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "[$channelId] Bilibili channel failed (${e::class.simpleName}): ${e.message}")
                Result.failure(e)
            }

        private companion object {
            const val TAG = "BilibiliSubscriptionFeed"

            /** Burst rate limit: chunked reads. */
            const val CHUNK_SIZE = 3
            const val MAX_VIDEOS_PER_CHANNEL = 60
        }
    }

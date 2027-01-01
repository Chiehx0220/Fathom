package io.github.aedev.flow.data.source

import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.local.AppDatabase
import io.github.aedev.flow.data.local.LikedVideosRepository
import io.github.aedev.flow.data.local.SubscriptionRepository
import io.github.aedev.flow.data.local.serviceId
import io.github.aedev.flow.data.model.isBilibiliServiceId
import io.github.aedev.flow.di.DeviceDb
import io.github.aedev.flow.di.ProfileDb
import io.github.aedev.flow.utils.PerformanceDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val STORED_VIDEO_IDS =
    "SELECT videoId FROM watch_history UNION SELECT videoId FROM playlist_video_cross_ref"

private const val DOWNLOADED_VIDEO_IDS = "SELECT videoId FROM downloads"

/** Stored Bilibili traces: subscriptions, likes, history, playlists, downloads. */
class BilibiliUsage
    @Inject
    constructor(
        @ProfileDb private val profile: AppDatabase,
        @DeviceDb private val device: AppDatabase,
        private val subscriptions: SubscriptionRepository,
        private val likes: LikedVideosRepository,
    ) {
        suspend fun any(): Boolean =
            subscriptions.getAllSubscriptions().first().any { it.serviceId.isBilibiliServiceId } ||
                likes.getAllLikedVideos().first().any { it.serviceId.isBilibiliServiceId } ||
                withContext(PerformanceDispatcher.diskIO) { profile.stores(STORED_VIDEO_IDS) || device.stores(DOWNLOADED_VIDEO_IDS) }

        private fun AppDatabase.stores(ids: String): Boolean =
            query(ids, null).use { rows ->
                generateSequence { if (rows.moveToNext()) rows.getString(0) else null }.any(BilibiliRef::isVideoId)
            }

        @EntryPoint
        @InstallIn(SingletonComponent::class)
        internal interface Access {
            fun bilibiliUsage(): BilibiliUsage
        }

        companion object {
            internal fun of(context: Context): BilibiliUsage =
                EntryPointAccessors.fromApplication(context.applicationContext, Access::class.java).bilibiliUsage()
        }
    }

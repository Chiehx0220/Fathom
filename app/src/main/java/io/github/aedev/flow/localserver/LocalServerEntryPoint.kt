package io.github.aedev.flow.localserver

import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.aedev.flow.data.contentfilter.aislist.AiListRepository
import io.github.aedev.flow.data.engagement.VideoEngagementUseCase
import io.github.aedev.flow.data.engagement.VideoFeedbackUseCase
import io.github.aedev.flow.data.local.HomeFeedCacheRepository
import io.github.aedev.flow.data.local.LikedVideosRepository
import io.github.aedev.flow.data.local.NotificationRepository
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.PlaylistRepository
import io.github.aedev.flow.data.local.PrivacyGate
import io.github.aedev.flow.data.local.SearchHistoryRepository
import io.github.aedev.flow.data.local.SubscriptionRepository
import io.github.aedev.flow.data.local.ViewHistory
import io.github.aedev.flow.data.local.WatchProgressStore
import io.github.aedev.flow.data.local.dao.SubscriptionGroupDao
import io.github.aedev.flow.data.profile.AppProfileSwitchSteps
import io.github.aedev.flow.data.profile.ProfileRepository
import io.github.aedev.flow.data.profile.ProfileSwitcher
import io.github.aedev.flow.data.recommendation.BlockedChannelNames
import io.github.aedev.flow.data.recommendation.ChannelMemoryRepository
import io.github.aedev.flow.data.recommendation.NeighbourChannelsRepository
import io.github.aedev.flow.data.repository.DeArrowRepository
import io.github.aedev.flow.data.repository.YouTubePlaylistRepository
import io.github.aedev.flow.data.repository.YouTubeRepository
import io.github.aedev.flow.data.shorts.ShortsFeedRepository
import io.github.aedev.flow.data.shorts.queue.ShortsQueueHandoff
import io.github.aedev.flow.data.stats.VideoStatsRecorder
import io.github.aedev.flow.data.subscriptions.HomeSubscriptionUploads
import io.github.aedev.flow.data.subscriptions.SubscriptionFeedRepository
import io.github.aedev.flow.data.subscriptions.SubscriptionWatchedVideos
import io.github.aedev.flow.data.video.VideoDownloadManager
import io.github.aedev.flow.data.video.downloader.work.DownloadController
import io.github.aedev.flow.platform.memory.DeviceTier
import io.github.aedev.flow.platform.memory.MemoryGauges
import io.github.aedev.flow.player.WatchedSuggestions
import io.github.aedev.flow.ui.screens.home.HomeFeedSources
import io.github.aedev.flow.ui.screens.home.HomeSnapshotRecorder
import io.github.aedev.flow.ui.screens.home.chips.HomeChipFeeds

/** App singletons for the local server (non-Hilt caller): sole graph access. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface LocalServerEntryPoint {
    fun watchProgressStore(): WatchProgressStore

    fun watchedSuggestions(): WatchedSuggestions

    fun subscriptionFeedRepository(): SubscriptionFeedRepository

    fun subscriptionWatchedVideos(): SubscriptionWatchedVideos

    fun videoDownloadManager(): VideoDownloadManager

    fun downloadController(): DownloadController

    fun youTubePlaylistRepository(): YouTubePlaylistRepository

    fun youTubeRepository(): YouTubeRepository

    fun videoFeedback(): VideoFeedbackUseCase

    fun videoEngagement(): VideoEngagementUseCase

    fun videoStats(): VideoStatsRecorder

    fun privacyGate(): PrivacyGate

    fun deArrow(): DeArrowRepository

    fun aiList(): AiListRepository

    fun subscriptionRepository(): SubscriptionRepository

    fun shortsRepository(): ShortsFeedRepository

    fun playerPreferences(): PlayerPreferences

    fun shortsQueueHandoff(): ShortsQueueHandoff

    fun homeFeedSources(): HomeFeedSources

    fun homeSubscriptionUploads(): HomeSubscriptionUploads

    fun homeFeedCache(): HomeFeedCacheRepository

    fun viewHistory(): ViewHistory

    fun channelMemory(): ChannelMemoryRepository

    fun chipFeeds(): HomeChipFeeds

    fun snapshotRecorder(): HomeSnapshotRecorder

    fun neighbourChannels(): NeighbourChannelsRepository

    fun memoryGauges(): MemoryGauges

    fun deviceTier(): DeviceTier

    fun notificationRepository(): NotificationRepository

    fun subscriptionGroupDao(): SubscriptionGroupDao

    fun profileRepository(): ProfileRepository

    fun profileSwitcher(): ProfileSwitcher

    fun profileSwitchSteps(): AppProfileSwitchSteps

    fun blockedChannelNames(): BlockedChannelNames

    fun likedVideosRepository(): LikedVideosRepository

    fun playlistRepository(): PlaylistRepository

    fun searchHistoryRepository(): SearchHistoryRepository
}

fun localServerEntryPoint(context: Context): LocalServerEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, LocalServerEntryPoint::class.java)

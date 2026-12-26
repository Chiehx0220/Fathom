package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.content.ChannelInfoItem
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.data.local.subscribeOrUpdateInfo
import io.github.aedev.flow.data.recommendation.FlowNeuroEngine
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.serverScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Subscriptions and blocks; bare-id models to URL-keyed [InfoItem]s. */
internal class PhoneSubscriptions(
    private val phone: PhoneData,
) {
    private fun subscriptionRepository() = phone.graph.subscriptionRepository()

    /** Subscriptions as [InfoItem]s. */
    suspend fun all(): List<InfoItem> =
        subscriptionRepository().getAllSubscriptions().first().map { sub ->
            val item = ChannelInfoItem(sub.serviceId, channelIdToUrl(sub.channelId, sub.serviceId), sub.channelName)
            if (sub.channelThumbnail.isNotEmpty()) {
                item.thumbnailUrl = sub.channelThumbnail
            }
            item
        }

    suspend fun isSubscribed(channelUrl: String?): Boolean {
        val channelId = channelUrlToId(channelUrl) ?: return false
        return subscriptionRepository().isSubscribed(channelId).first()
    }

    /** Native subscribe (engine signals); existing row: info refresh only. */
    suspend fun addSubscription(
        channelUrl: String,
        channelName: String?,
        channelAvatar: String?,
    ) {
        val channelId = channelUrlToId(channelUrl) ?: return
        val name = channelName.orEmpty()
        val avatar = channelAvatar.orEmpty()
        if (subscriptionRepository().isSubscribed(channelId).first()) {
            subscriptionRepository().subscribeOrUpdateInfo(channelId, name, avatar)
        } else {
            applySubscription(channelId, name, avatar, subscribed = true)
        }
    }

    suspend fun isNotifying(channelUrl: String?): Boolean {
        val channelId = channelUrlToId(channelUrl) ?: return false
        return channelId in subscriptionRepository().notifyingChannelIds().first()
    }

    suspend fun setNotifying(
        channelUrl: String,
        enabled: Boolean,
    ) {
        val channelId = channelUrlToId(channelUrl) ?: return
        engagement().setNotificationEnabled(channelId, enabled)
    }

    suspend fun removeSubscription(channelUrl: String) {
        val channelId = channelUrlToId(channelUrl) ?: return
        val saved = subscriptionRepository().getSubscription(channelId).first() ?: return
        applySubscription(channelId, saved.channelName, saved.channelThumbnail, subscribed = false)
    }

    private fun engagement() = phone.graph.videoEngagement()

    /** Returns once written (`onApplied`). */
    private suspend fun applySubscription(
        channelId: String,
        name: String,
        avatar: String,
        subscribed: Boolean,
    ) {
        val written = CompletableDeferred<Unit>()
        // Detached: tag learning (network) after the write.
        serverScope.launch {
            runCatching { engagement().applySubscription(channelId, name, avatar, subscribed) { written.complete(Unit) } }
                .onFailure { written.completeExceptionally(it) }
        }
        written.await()
    }

    /** FlowNeuroEngine block list (excluded from ranking). */
    suspend fun isChannelBlocked(channelUrl: String?): Boolean {
        val channelId = channelUrlToId(channelUrl) ?: return false
        phone.ensureFlowNeuroInitialized()
        return FlowNeuroEngine.getInstance(phone.appContext).getBlockedChannels().contains(channelId)
    }

    suspend fun blockedChannelIds(): Set<String> {
        phone.ensureFlowNeuroInitialized()
        return FlowNeuroEngine.getInstance(phone.appContext).getBlockedChannels()
    }
}

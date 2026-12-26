package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.content.ChannelInfoItem
import io.github.aedev.flow.content.InfoItem
import io.github.aedev.flow.data.local.subscribeOrUpdateInfo
import io.github.aedev.flow.data.recommendation.FlowNeuroEngine
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.serverScope
import io.github.aedev.flow.localserver.source.ensureFlowNeuroInitialized
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Native storage: bare-id models to URL-keyed [InfoItem]; blocking. */

internal fun HistoryDbHelper.subscriptionRepository() = localServerEntryPoint(appContext).subscriptionRepository()

/** Subscriptions as [InfoItem]s. */
fun HistoryDbHelper.subscriptions(): List<InfoItem> =
    runBlocking {
        subscriptionRepository().getAllSubscriptions().first().map { sub ->
            val item = ChannelInfoItem(sub.serviceId, channelIdToUrl(sub.channelId, sub.serviceId), sub.channelName)
            if (sub.channelThumbnail.isNotEmpty()) {
                item.thumbnailUrl = sub.channelThumbnail
            }
            item
        }
    }

fun HistoryDbHelper.isSubscribed(channelUrl: String?): Boolean {
    val channelId = channelUrlToId(channelUrl) ?: return false
    return runBlocking { subscriptionRepository().isSubscribed(channelId).first() }
}

/** Native subscribe (engine signals); existing row: info refresh only. */
fun HistoryDbHelper.addSubscription(
    channelUrl: String,
    channelName: String?,
    channelAvatar: String?,
) {
    val channelId = channelUrlToId(channelUrl) ?: return
    val name = channelName.orEmpty()
    val avatar = channelAvatar.orEmpty()
    if (runBlocking { subscriptionRepository().isSubscribed(channelId).first() }) {
        runBlocking { subscriptionRepository().subscribeOrUpdateInfo(channelId, name, avatar) }
    } else {
        applySubscription(channelId, name, avatar, subscribed = true)
    }
}

fun HistoryDbHelper.isNotifying(channelUrl: String?): Boolean {
    val channelId = channelUrlToId(channelUrl) ?: return false
    return channelId in runBlocking { subscriptionRepository().notifyingChannelIds().first() }
}

fun HistoryDbHelper.setNotifying(
    channelUrl: String,
    enabled: Boolean,
) {
    val channelId = channelUrlToId(channelUrl) ?: return
    runBlocking { engagement().setNotificationEnabled(channelId, enabled) }
}

fun HistoryDbHelper.removeSubscription(channelUrl: String) {
    val channelId = channelUrlToId(channelUrl) ?: return
    val saved = runBlocking { subscriptionRepository().getSubscription(channelId).first() } ?: return
    applySubscription(channelId, saved.channelName, saved.channelThumbnail, subscribed = false)
}

private fun HistoryDbHelper.engagement() = localServerEntryPoint(appContext).videoEngagement()

/** Returns once written (`onApplied`). */
private fun HistoryDbHelper.applySubscription(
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
    runBlocking { written.await() }
}

/** FlowNeuroEngine block list (excluded from ranking). */
fun HistoryDbHelper.isChannelBlocked(channelUrl: String?): Boolean {
    val channelId = channelUrlToId(channelUrl) ?: return false
    return runBlocking {
        ensureFlowNeuroInitialized()
        FlowNeuroEngine.getInstance(appContext).getBlockedChannels().contains(channelId)
    }
}

fun HistoryDbHelper.blockedChannelIds(): Set<String> =
    runBlocking {
        ensureFlowNeuroInitialized()
        FlowNeuroEngine.getInstance(appContext).getBlockedChannels()
    }

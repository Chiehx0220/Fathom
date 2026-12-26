package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.recommendation.FlowNeuroEngine
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.serverLog
import kotlinx.coroutines.CancellationException
import io.github.aedev.flow.data.model.Video as FlowVideo

/** Not interested, watched marks, channel blocks. */
internal class PhoneFeedback(
    private val phone: PhoneData,
) {
    // Native use case: shared learning, history, feed invalidation.
    private fun feedback() = phone.graph.videoFeedback()

    suspend fun markNotInterested(video: FlowVideo) = feedback().markNotInterested(video)

    suspend fun markWatched(video: FlowVideo) = feedback().markWatched(video)

    suspend fun markUnwatched(video: FlowVideo) = feedback().markUnwatched(video)

    /** Native block (`UC` ids): name kept, counted, feeds refreshed; else engine block list. */
    suspend fun blockChannel(
        channelUrl: String,
        name: String,
    ) {
        val channelId = channelUrlToId(channelUrl) ?: return
        val native =
            channelId.startsWith("UC") &&
                attempt("Block") { feedback().blockChannel(buildFlowVideoFromParams("", ClientVideoMeta("", name, null, channelUrl))) }
        if (!native) {
            phone.ensureFlowNeuroInitialized()
            FlowNeuroEngine.blockChannel(channelId)
        }
    }

    suspend fun unblockChannel(channelUrl: String) {
        val channelId = channelUrlToId(channelUrl) ?: return
        if (!attempt("Unblock") { feedback().unblockChannel(channelId) }) {
            phone.ensureFlowNeuroInitialized()
            FlowNeuroEngine.unblockChannel(channelId)
        }
    }
}

/** [action] runner; false and log on injection or use-case failure. */
private suspend fun attempt(
    what: String,
    action: suspend () -> Unit,
): Boolean =
    try {
        action()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        serverLog("$what through the feedback use case failed: ${e.message}")
        false
    }

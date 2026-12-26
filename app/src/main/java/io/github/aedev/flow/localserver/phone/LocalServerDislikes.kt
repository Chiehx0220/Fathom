package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.source.youTubeRepository
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

/** Return YouTube Dislike estimate; null counts when off/unanswered. */
@Serializable
internal class DislikesDto(
    val enabled: Boolean,
    val dislikes: Long? = null,
    val likes: Long? = null,
)

private const val DISLIKES_TIMEOUT_MS = 5_000L

/** `id` (video url): count query. */
internal fun RequestContext.handleApiDislikes(params: Query): DislikesDto {
    if (!dbHelper.isOn(PhoneToggle.RETURN_YOUTUBE_DISLIKE)) return DislikesDto(enabled = false)
    val videoId = params["id"]?.let(LocalServerMedia::getVideoId).orEmpty()
    if (videoId.isEmpty()) return DislikesDto(enabled = true)
    val repository = localServerEntryPoint(dbHelper.appContext).youTubeRepository()
    val counts = runBlocking { withTimeoutOrNull(DISLIKES_TIMEOUT_MS) { repository.returnYouTubeDislikeCounts(videoId) } }
    return DislikesDto(enabled = true, dislikes = counts?.dislikes, likes = counts?.likes)
}

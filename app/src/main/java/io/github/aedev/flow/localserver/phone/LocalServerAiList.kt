package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.contentfilter.aislist.AiVerdict
import io.github.aedev.flow.data.contentfilter.aislist.AllowedAiChannel
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.localserver.channelUrlToId
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.localServerEntryPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

@Serializable
internal class AiAllowedDto(
    val id: String,
    val name: String,
)

/** AiSList: size, allowlist, `verdicts` (channel to `warn`|`block`; absent: unlisted). */
@Serializable
internal class AiListDto(
    val channelCount: Int? = null,
    val updatedAt: Long = 0,
    val allowed: List<AiAllowedDto> = emptyList(),
    val verdicts: Map<String, String> = emptyMap(),
)

private const val MAX_CHANNELS = 100
private const val STATUS_TIMEOUT_MS = 3_000L

internal fun AiVerdict.wireName(): String? =
    when (this) {
        AiVerdict.WARN -> "warn"
        AiVerdict.BLOCK -> "block"
        AiVerdict.NONE -> null
    }

internal fun aiListChangeFlows(preferences: PlayerPreferences): List<Flow<Any?>> = listOf(preferences.aiListAllowed)

/** Params: `allow`+`name`/`disallow` allowlist edit, `channels` verdict query. */
internal fun RequestContext.handleApiAiList(params: Query): AiListDto {
    val repository = localServerEntryPoint(dbHelper.appContext).aiList()
    runBlocking {
        params["allow"]?.let { url ->
            channelUrlToId(url)?.let { id ->
                repository.allow(AllowedAiChannel(id = id, name = params["name"].orEmpty(), handle = id.takeIf { it.startsWith('@') }))
            }
        }
        params["disallow"]?.let { url -> channelUrlToId(url)?.let { repository.disallow(it) } }
    }
    val matcher = repository.currentMatcher()
    val verdicts =
        params["channels"]
            .orEmpty()
            .split(',')
            .filter(String::isNotBlank)
            .distinct()
            .take(MAX_CHANNELS)
            .mapNotNull { channel -> channelUrlToId(channel)?.let { matcher.verdict(it, null).wireName() }?.let { channel to it } }
            .toMap()
    return runBlocking {
        val status = withTimeoutOrNull(STATUS_TIMEOUT_MS) { repository.status.first() }
        AiListDto(
            channelCount = status?.channelCount,
            updatedAt = status?.updatedAtMs ?: 0,
            allowed = repository.allowedChannels.first().map { AiAllowedDto(channelIdToUrl(it.id), it.name) },
            verdicts = verdicts,
        )
    }
}

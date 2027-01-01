package io.github.aedev.flow.localserver.phone

import android.content.Context
import io.github.aedev.flow.bilibili.BilibiliBlockedException
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.localserver.api.Status
import io.github.aedev.flow.localserver.api.fail
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.source.ServiceSource
import io.github.aedev.flow.network.appTrafficUsesVpn
import io.github.aedev.flow.player.stream.PlaybackBlock
import io.github.aedev.flow.player.stream.RefusalKind
import io.github.aedev.flow.player.stream.YouTubeRefusal
import io.github.aedev.flow.utils.NetworkState
import kotlinx.serialization.Serializable

private const val BLOCKED_STATUS = 503
private val RESETTABLE = setOf(PlaybackBlock.BOT_WALL, PlaybackBlock.NETWORK_WALL)
private val RETRYABLE = RESETTABLE + setOf(PlaybackBlock.RATE_LIMITED, PlaybackBlock.LOGIN_REQUIRED)

/** Watch-page refusal payload; [net]: "vpn" | "wifi" | "mobile", network wall only. */
@Serializable
internal data class BlockDto(
    val kind: String,
    val reset: Boolean = false,
    val retry: Boolean = false,
    val net: String? = null,
    val claimant: String? = null,
)

@Serializable
internal class BlockedBody(
    val status: String = "error",
    val error: String,
    val block: BlockDto,
)

/** Precedence (in-app error panel parity): named refusal, viewer block, unavailability. */
internal fun blockDtoOf(
    block: PlaybackBlock?,
    refusal: YouTubeRefusal?,
    gone: Boolean,
    net: () -> String,
): BlockDto? =
    when {
        refusal != null && refusal.kind != RefusalKind.UNAVAILABLE -> {
            BlockDto(refusal.kind.name.lowercase(), claimant = refusal.claimant)
        }

        block != null -> {
            BlockDto(
                kind = block.name.lowercase(),
                reset = block in RESETTABLE,
                retry = block in RETRYABLE,
                net = if (block == PlaybackBlock.NETWORK_WALL) net() else null,
            )
        }

        gone || refusal != null -> {
            BlockDto("unavailable")
        }

        else -> {
            null
        }
    }

/** Bilibili risk control refusal: network wall, no session reset. */
internal fun bilibiliBlockOf(
    failure: Throwable?,
    net: () -> String,
): BlockDto? = if (failure is BilibiliBlockedException) BlockDto("network_wall", retry = true, net = net()) else null

internal fun networkLabel(context: Context): String =
    when {
        context.appTrafficUsesVpn() -> "vpn"
        NetworkState.isOnWifi(context) -> "wifi"
        else -> "mobile"
    }

/** [ServiceSource.watchInfo] with recorded-refusal override (503). */
internal suspend fun ServiceSource.watchInfoOrBlocked(mediaUrl: String): StreamInfo {
    val result = runCatching { watchInfo(mediaUrl) }
    playbackBlock(mediaUrl, result.exceptionOrNull())?.let {
        fail(BLOCKED_STATUS, BlockedBody(error = "Playback refused: ${it.kind}", block = it))
    }
    return result.getOrThrow()
}

internal suspend fun RequestContext.handleApiSessionReset(): Status {
    source.resetPlaybackSession()
    return Status("ok")
}

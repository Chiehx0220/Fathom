package io.github.aedev.flow.player.error

import android.content.Context
import io.github.aedev.flow.R
import io.github.aedev.flow.bilibili.BilibiliBlockedException
import io.github.aedev.flow.bilibili.BilibiliExplained
import io.github.aedev.flow.bilibili.BilibiliLiveNotStartedException
import io.github.aedev.flow.bilibili.BilibiliLiveRebroadcastException
import io.github.aedev.flow.network.appTrafficUsesVpn
import io.github.aedev.flow.utils.NetworkState

// VideoErrorMapper hook: live-room and risk control failures.
internal fun bilibiliError(
    error: BilibiliExplained,
    context: Context,
): VideoErrorMapper.VideoError =
    when (error) {
        is BilibiliBlockedException -> {
            VideoErrorMapper.VideoError(
                message = context.getString(R.string.error_bilibili_blocked),
                hint =
                    context.getString(
                        VideoErrorMapper.networkWallHint(onVpn = context.appTrafficUsesVpn(), onWifi = NetworkState.isOnWifi(context)),
                    ),
                isRetryable = true,
                isUserActionable = true,
            )
        }

        is BilibiliLiveNotStartedException -> {
            VideoErrorMapper.VideoError(
                message = context.getString(R.string.error_live_not_started),
                hint = context.getString(R.string.error_live_not_started_hint),
                isRetryable = true,
                isUserActionable = false,
            )
        }

        is BilibiliLiveRebroadcastException -> {
            VideoErrorMapper.VideoError(
                message = context.getString(R.string.error_live_rebroadcast),
                hint = context.getString(R.string.error_live_rebroadcast_hint),
                isRetryable = false,
                isUserActionable = false,
            )
        }
    }

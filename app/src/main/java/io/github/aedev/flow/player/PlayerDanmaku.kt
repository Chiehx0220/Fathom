package io.github.aedev.flow.player

import android.content.Context
import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.bilibili.BilibiliVideoInfo
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.player.danmaku.DanmakuComment
import io.github.aedev.flow.player.danmaku.DanmakuHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** [EnhancedPlayerManager] danmaku facade (lifecycle forwarding only). */
class PlayerDanmaku {
    private var handler: DanmakuHandler? = null

    // Stable pre-attach flows (no resubscription per read).
    private val noLiveRoom = MutableStateFlow<Long?>(null)
    private val noComments = MutableStateFlow<List<DanmakuComment>>(emptyList())

    fun attach(scope: CoroutineScope) {
        handler = DanmakuHandler(scope)
    }

    fun reset() = handler?.reset()

    fun load(
        api: BilibiliApi,
        info: BilibiliVideoInfo,
    ) {
        handler?.reset()
        handler?.loadBilibili(api, info)
    }

    /** Video load: Bilibili danmaku or clear. */
    fun onPlaybackLoaded(
        info: BilibiliVideoInfo?,
        context: Context?,
    ) {
        if (info != null && context != null) load(bilibiliApi(context), info) else reset()
    }

    /** [roomId]: live chat source room. */
    fun startLive(roomId: Long) = handler?.startLive(roomId)

    val liveRoom: StateFlow<Long?>
        get() = handler?.liveRoomId ?: noLiveRoom

    val comments: StateFlow<List<DanmakuComment>>
        get() = handler?.comments ?: noComments
}

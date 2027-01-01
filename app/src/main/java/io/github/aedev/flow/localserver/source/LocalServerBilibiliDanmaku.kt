package io.github.aedev.flow.localserver.source

import android.content.Context
import io.github.aedev.flow.bilibili.BilibiliDanmaku
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.localserver.api.Bullet
import io.github.aedev.flow.localserver.api.webName

/** Video danmaku for client overlay; empty if none. */
internal object LocalServerBilibiliDanmaku {
    suspend fun of(
        context: Context,
        mediaUrl: String,
    ): List<Bullet> {
        val api = bilibiliApi(context)
        val ref = BilibiliRef.Video.parse(LocalServerBilibili.videoIdOf(mediaUrl))
        return api.danmaku(api.videoInfo(ref.bvid, ref.part)).map { it.toBullet() }
    }

    private fun BilibiliDanmaku.toBullet() =
        Bullet(text, String.format("#%06X", argbColor and 0xFFFFFF), position.webName(), timeMs / 1000.0, relativeFontSize)
}

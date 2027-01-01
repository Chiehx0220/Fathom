package io.github.aedev.flow.localserver.source

import io.github.aedev.flow.bilibili.BilibiliDanmaku
import io.github.aedev.flow.bilibili.BilibiliLiveMessage
import io.github.aedev.flow.localserver.api.Bullet
import io.github.aedev.flow.localserver.api.webName

// Danmaku and live chat as overlay lines.

internal fun BilibiliDanmaku.toBullet() = Bullet(text, hex(argbColor), position.webName(), timeMs / 1000.0, relativeFontSize)

internal fun BilibiliLiveMessage.toBullet(): Bullet =
    when (this) {
        is BilibiliLiveMessage.Chat -> Bullet(text, hex(argbColor), position.webName())
        is BilibiliLiveMessage.SuperChat -> Bullet(text, hex(argbColor), "top")
    }

private fun hex(argb: Int) = String.format("#%06X", argb and 0xFFFFFF)

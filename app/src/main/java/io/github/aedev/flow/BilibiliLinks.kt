package io.github.aedev.flow

import io.github.aedev.flow.bilibili.BilibiliDeepLink
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.ui.BilibiliOffer
import io.github.aedev.flow.ui.IncomingLinks
import io.github.aedev.flow.ui.youtubeChannelRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** [MainActivity] hook. */
internal object BilibiliLinks {
    /** Bilibili link routing: shared text, b23.tv short links. */
    fun open(
        text: String,
        scope: CoroutineScope,
        links: IncomingLinks,
    ): Boolean {
        fun open(target: BilibiliRef) {
            BilibiliOffer.linkOpened()
            when (target) {
                is BilibiliRef.Video, is BilibiliRef.Live -> {
                    links.openVideo(target.id)
                }

                is BilibiliRef.Uploader -> {
                    links.openRoute(youtubeChannelRoute(target.id))
                }

                // Series: no link form.
                is BilibiliRef.Series -> {}
            }
        }
        BilibiliDeepLink.parse(text)?.let {
            open(it)
            return true
        }
        if (!BilibiliDeepLink.isShortLink(text)) return false
        scope.launch { BilibiliDeepLink.resolve(text)?.let { open(it) } }
        return true
    }
}

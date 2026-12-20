package io.github.aedev.flow.ui.screens.settings.about

import io.github.aedev.flow.R

internal data class Credit(
    val name: String,
    val roleRes: Int,
    val url: String,
)

// Fork-feature libraries (NewPipe Extractor listed by About screen).
internal val CREDITS =
    listOf(
        Credit("PipePipeExtractor", R.string.about_credit_pipepipe, "https://github.com/InfinityLoop1308/PipePipeExtractor"),
        Credit("localtube", R.string.about_credit_localtube, "https://github.com/diekaiju/localtube"),
        Credit("Video.js", R.string.about_credit_videojs, "https://videojs.org"),
        Credit("hls.js", R.string.about_credit_hlsjs, "https://github.com/video-dev/hls.js"),
    )

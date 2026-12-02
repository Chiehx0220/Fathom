package io.github.aedev.flow.localserver

// Async watch-page danmaku (Bilibili only).
internal fun RequestContext.handleDanmaku(params: Query) = DanmakuList(source.danmaku(getServiceId(params), params.required("id")))

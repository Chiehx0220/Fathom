package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext

// Async watch-page danmaku (Bilibili only).
internal suspend fun RequestContext.handleDanmaku(params: Query) =
    DanmakuList(source.of(getServiceId(params)).danmaku(params.required("id")))

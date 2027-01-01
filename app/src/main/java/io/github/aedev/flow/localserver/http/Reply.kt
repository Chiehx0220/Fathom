package io.github.aedev.flow.localserver.http

import java.io.OutputStream

/** Request response. */
internal interface Reply {
    /** Text body. */
    suspend fun send(
        code: Int,
        body: String,
        type: String,
        cacheControl: String? = null,
        setCookie: String? = null,
    )

    /** Fixed-length binary body. */
    suspend fun sendBytes(
        code: Int,
        body: ByteArray,
        type: String,
        headers: Map<String, String> = emptyMap(),
    )

    /** Streamed body; null [length]: unknown; [write] IOException: client gone. */
    suspend fun stream(
        code: Int,
        type: String,
        length: Long?,
        headers: Map<String, String> = emptyMap(),
        write: (OutputStream) -> Unit,
    )
}

package io.github.aedev.flow.bilibili

import io.github.aedev.flow.content.ServiceIds

/** Persisted Bilibili service id (subscriptions, history, playlists); PipePipeExtractor numbering for saved-data compatibility. */
const val BILIBILI_SERVICE_ID = 5

// Id-shape service detection (legacy rows: 0).

/** Video service id fallback: YouTube unless Bilibili id shape. */
fun serviceIdOfVideo(videoId: String): Int = serviceIdOfVideo(videoId, ServiceIds.YOUTUBE)

/** [saved] unless Bilibili id shape ("BV1xx?p=2"). */
fun serviceIdOfVideo(
    videoId: String,
    saved: Int,
): Int = if (BilibiliRef.isVideoId(videoId)) BILIBILI_SERVICE_ID else saved

/** Channel service id fallback: YouTube unless bare number (uploader mid). */
fun serviceIdOfChannel(channelId: String): Int = serviceIdOfChannel(channelId, ServiceIds.YOUTUBE)

/** [saved] unless bare number (uploader mid). */
fun serviceIdOfChannel(
    channelId: String,
    saved: Int,
): Int = if (BilibiliRef.Uploader.ofId(channelId.trim()) != null) BILIBILI_SERVICE_ID else saved

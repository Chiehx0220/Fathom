package io.github.aedev.flow.bilibili

import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.player.stream.BilibiliVideoMapper
import io.github.aedev.flow.utils.optional
import javax.inject.Inject
import javax.inject.Singleton

/** Video details by id; null for a non-Bilibili id (no request) or a failed lookup. */
@Singleton
class BilibiliVideoLookup
    @Inject
    constructor(
        private val api: BilibiliApi,
    ) {
        suspend fun video(id: String): Video? {
            val ref = BilibiliRef.ofVideoId(id) as? BilibiliRef.Video ?: return null
            return optional("Details of $id") { BilibiliVideoMapper.videoFromInfo(id, api.videoInfo(ref.bvid, ref.part)) }
        }
    }

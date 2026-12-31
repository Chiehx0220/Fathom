package io.github.aedev.flow.data.local

import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.serviceId

/** Home subscription/recommendation lane source; Subscriptions and Search unaffected. */
enum class HomeContentSourceFilter {
    MIX,
    YOUTUBE,
    BILIBILI,
    ;

    /** Null: MIX (unfiltered). */
    val serviceId: Int?
        get() =
            when (this) {
                MIX -> null
                YOUTUBE -> ServiceIds.YOUTUBE
                BILIBILI -> BILIBILI_SERVICE_ID
            }

    val isMix: Boolean get() = this == MIX

    fun allows(serviceId: Int): Boolean = this.serviceId?.let { it == serviceId } ?: true

    fun allows(video: Video): Boolean = allows(video.serviceId)

    companion object {
        fun fromStoredName(name: String?): HomeContentSourceFilter = entries.firstOrNull { it.name == name } ?: YOUTUBE
    }
}

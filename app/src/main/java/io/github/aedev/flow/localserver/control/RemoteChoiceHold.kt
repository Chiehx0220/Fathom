package io.github.aedev.flow.localserver.control

import java.util.concurrent.ConcurrentHashMap

internal const val CHOICE_HOLD_MS = 2500L

/** Optimistic phone-side settings. */
internal enum class RemoteChoice { QUALITY, RATE, DANMAKU, CAPTIONS, RATING }

/** Optimistic guard: report field ignored for [CHOICE_HOLD_MS] after command (in-flight report). */
internal class RemoteChoiceHold(
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val until = ConcurrentHashMap<RemoteChoice, Long>()

    fun hold(choice: RemoteChoice) {
        until[choice] = now() + CHOICE_HOLD_MS
    }

    private fun <T> resolve(
        choice: RemoteChoice,
        shown: T,
        reported: T,
    ): T = if (now() < (until[choice] ?: 0L)) shown else reported

    fun chosenQuality(
        reported: String?,
        shown: String,
    ): String = resolve(RemoteChoice.QUALITY, shown, reported?.takeIf { it.isNotEmpty() } ?: "auto")

    fun rate(
        reported: String?,
        shown: Float,
    ): Float = resolve(RemoteChoice.RATE, shown, reported?.toFloatOrNull()?.takeIf { it > 0f && it.isFinite() } ?: 1f)

    /** On/off choice; null: unsupported by the video. */
    fun switch(
        choice: RemoteChoice,
        reported: String?,
        shown: Boolean?,
    ): Boolean? = reported?.let { resolve(choice, shown, it == "1") }

    /** Null: no rating. */
    fun rating(
        reported: String?,
        shown: RemoteRating?,
    ): RemoteRating? =
        reported?.let {
            val value =
                when (it) {
                    "like" -> RemoteRating.LIKED
                    "dislike" -> RemoteRating.DISLIKED
                    else -> RemoteRating.NONE
                }
            resolve(RemoteChoice.RATING, shown, value)
        }
}

package io.github.aedev.flow.localserver.remote

import io.github.aedev.flow.localserver.control.RemoteChoice
import io.github.aedev.flow.localserver.control.RemoteRating
import io.github.aedev.flow.localserver.control.RemoteSession

// Command wire format; receiver: remote.js handle().
private const val QUALITY = "quality:"
private const val RATE = "rate:"
private const val DANMAKU = "danmaku:"
private const val CAPTIONS = "captions:"
private const val VOLUME = "volume:"
internal const val LIKE = "like"
internal const val DISLIKE = "dislike"

internal fun qualityCommand(id: String) = QUALITY + id

internal fun rateCommand(rate: Float) = RATE + rate

internal fun danmakuCommand(on: Boolean) = DANMAKU + if (on) 1 else 0

internal fun captionsCommand(on: Boolean) = CAPTIONS + if (on) 1 else 0

internal fun volumeCommand(step: Float) = VOLUME + step

/** Queue [command] with optimistic local state. */
internal fun sendRemoteCommand(command: String) {
    val now = RemoteSession.remoteState.value
    val hold = RemoteSession.choiceHold
    val shown =
        when {
            command == "play_pause" -> {
                now.copy(paused = !now.paused)
            }

            command == "mute" -> {
                now.copy(muted = !now.muted)
            }

            command == "fullscreen" -> {
                now.copy(fullscreen = !now.fullscreen)
            }

            command.startsWith(QUALITY) -> {
                hold.hold(RemoteChoice.QUALITY)
                now.copy(chosenQuality = command.removePrefix(QUALITY))
            }

            command.startsWith(RATE) -> {
                command.removePrefix(RATE).toFloatOrNull()?.let { rate ->
                    hold.hold(RemoteChoice.RATE)
                    now.copy(rate = rate)
                }
            }

            command.startsWith(DANMAKU) -> {
                hold.hold(RemoteChoice.DANMAKU)
                now.copy(danmaku = command == danmakuCommand(true))
            }

            command.startsWith(CAPTIONS) -> {
                hold.hold(RemoteChoice.CAPTIONS)
                now.copy(captions = command == captionsCommand(true))
            }

            command == LIKE || command == DISLIKE -> {
                hold.hold(RemoteChoice.RATING)
                val said = if (command == LIKE) RemoteRating.LIKED else RemoteRating.DISLIKED
                now.copy(rating = if (now.rating == said) RemoteRating.NONE else said)
            }

            else -> {
                null
            }
        }
    shown?.let(RemoteSession::updateRemoteState)
    RemoteSession.broadcast(command)
}

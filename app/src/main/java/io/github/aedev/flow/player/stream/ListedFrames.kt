package io.github.aedev.flow.player.stream

import io.github.aedev.flow.content.Frameset

/** Storyboard by listed sheet addresses and frame times; every sheet is a full grid, blank cells included. */
class ListedFrames(
    private val frames: Frameset,
) {
    fun tileAt(positionMs: Long): StoryboardTile? {
        val columns = frames.framesPerPageX
        val perSheet = columns * frames.framesPerPageY
        val frame = frames.frameAt(positionMs)
        val slot = frame % perSheet
        return StoryboardTile(
            sheetUrl = frames.urls.getOrNull(frame / perSheet) ?: return null,
            left = slot % columns * frames.frameWidth,
            top = slot / columns * frames.frameHeight,
            width = frames.frameWidth,
            height = frames.frameHeight,
            sheetWidth = columns * frames.frameWidth,
            sheetHeight = frames.framesPerPageY * frames.frameHeight,
        )
    }
}

fun List<Frameset>.toStoryboard(): List<StoryboardLevel> =
    mapIndexed { index, frames ->
        StoryboardLevel(
            index = index,
            thumbnailWidth = frames.frameWidth,
            thumbnailHeight = frames.frameHeight,
            frameCount = frames.totalCount,
            columns = frames.framesPerPageX,
            rows = frames.framesPerPageY,
            intervalMs = frames.durationPerFrame.toLong(),
            baseUrl = "",
            nameTemplate = "",
            signature = "",
            listedFrames = ListedFrames(frames),
        )
    }

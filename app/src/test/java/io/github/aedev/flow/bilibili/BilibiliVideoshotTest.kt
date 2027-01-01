package io.github.aedev.flow.bilibili

import io.github.aedev.flow.bilibili.fake.FakeBilibili
import io.github.aedev.flow.content.Frameset
import io.github.aedev.flow.player.stream.toStoryboard
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BilibiliVideoshotTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun parse(body: String) = json.decodeFromString<VideoshotResponse>(body).toFramesets()

    private fun assertNone(frames: List<Frameset>) = assertTrue(frames.isEmpty())

    private fun response(
        code: Int = 0,
        image: String = """["//bimp.hdslb.com/videoshotpvhdboss/a-0001.jpg"]""",
        index: String = "[0,0,5,10,16,21,27,32,38,43,49,54,60,65]",
        columns: Int = 10,
        rows: Int = 10,
        width: Int = 480,
        height: Int = 270,
    ) =
        """{"code":$code,"data":{"pvdata":"x.bin","img_x_len":$columns,"img_y_len":$rows,"img_x_size":$width,"img_y_size":$height,"image":$image,"index":$index}}"""

    @Test
    fun `a leading placeholder is dropped and the interval is the mean`() {
        val shot = parse(response()).last()
        assertEquals(13, shot.totalCount)
        assertEquals(5417, shot.durationPerFrame)
        assertEquals(10, shot.framesPerPageX)
        assertEquals(320, shot.frameWidth)
        assertEquals(180, shot.frameHeight)
    }

    @Test
    fun `protocol-relative sheet urls become https`() {
        assertEquals(listOf("https://bimp.hdslb.com/videoshotpvhdboss/a-0001.jpg@3200w.webp"), parse(response()).last().urls)
    }

    @Test
    fun `an absolute sheet url is kept`() {
        val shot = parse(response(image = """["https://i0.hdslb.com/bfs/videoshot/b.jpg"]""")).last()
        assertEquals(listOf("https://i0.hdslb.com/bfs/videoshot/b.jpg@3200w.webp"), shot.urls)
    }

    @Test
    fun `frames beyond the sheets are ignored`() {
        val shot = parse(response(columns = 2, rows = 2, index = "[0,0,1,2,3,4,5,6]")).last()
        assertEquals(4, shot.totalCount)
    }

    @Test
    fun `an error code has no previews`() {
        assertNone(parse(response(code = -400)))
    }

    @Test
    fun `no sheets means no previews`() {
        assertNone(parse(response(image = "[]")))
    }

    @Test
    fun `fewer than two frames cannot be spaced`() {
        assertNone(parse(response(index = "[0,0]")))
    }

    @Test
    fun `a missing data object has no previews`() {
        assertNone(parse("""{"code":0}"""))
    }

    @Test
    fun `an empty sheet grid has no previews`() {
        assertNone(parse(response(columns = 0)))
    }

    @Test
    fun `small frames keep the original sheet`() {
        val shot = parse(response(width = 160, height = 90)).single()
        assertEquals(listOf("https://bimp.hdslb.com/videoshotpvhdboss/a-0001.jpg"), shot.urls)
    }

    @Test
    fun `portrait frames are bounded by height`() {
        assertEquals(listOf(90 to 160, 180 to 320), parse(response(width = 270, height = 480)).map { it.frameWidth to it.frameHeight })
    }

    @Test
    fun `an uneven frame covers the time until the next one`() {
        val level = parse(response(index = "[0,0,7,13,16]", columns = 2, rows = 2)).toStoryboard().last()
        val lefts = listOf(0L, 6_999L, 7_000L, 12_999L, 13_000L, 99_000L).map { level.tileAt(it)!!.run { left / width + top / height * 2 } }
        assertEquals(listOf(0, 0, 1, 1, 2, 3), lefts)
    }

    @Test
    fun `the last sheet is cropped as a full grid`() {
        val sheets = """["//a.hdslb.com/1.jpg","//a.hdslb.com/2.jpg"]"""
        val level = parse(response(image = sheets, index = "[0,0,1,2,3,4]", columns = 2, rows = 2)).toStoryboard().last()
        val tile = level.tileAt(4_000)!!
        assertEquals("https://a.hdslb.com/2.jpg@640w.webp", tile.sheetUrl)
        assertEquals(2 * tile.height, tile.sheetHeight)
    }

    @Test
    fun `previews are read through the client`() =
        runBlocking<Unit> {
            val fake = FakeBilibili().serve(FakeBilibili.VIEW, "view.json").serve("api.bilibili.com/x/player/videoshot", "=" + response())
            val api = BilibiliApi(fake.session())
            val info = api.videoInfo("BV1GJ411x7h7")
            assertEquals(listOf(160, 320), api.videoshot(info).map { it.frameWidth })
        }
}

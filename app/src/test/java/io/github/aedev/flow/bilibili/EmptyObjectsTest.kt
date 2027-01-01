package io.github.aedev.flow.bilibili

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class EmptyObjectsTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    @Test
    fun `an uploader without a live room reads as no room`() {
        val response = json.decodeBilibili<LiveStatusByUidsResponse>("""{"code":0,"msg":"success","message":"success","data":[]}""")

        assertEquals(0, response.code)
        assertNull(response.data)
    }

    @Test
    fun `an empty array falls back to the default of an object at any depth`() {
        val rooms = json.decodeBilibili<RoomBaseInfoResponse>("""{"data":{"by_room_ids":[]}}""")
        assertEquals(emptyMap<String, Any>(), rooms.data?.byRoomIds)

        val lives = json.decodeBilibili<RecommendedLivesResponse>("""{"data":[{"roomid":7,"watched_show":[]}]}""")
        assertEquals(7L, lives.data?.single()?.roomid)
        assertNull(lives.data?.single()?.watchedShow)

        val lists = json.decodeBilibili<PlaylistListResponse>("""{"data":{"items_lists":[]}}""")
        assertEquals(PlaylistListResponse.Lists(), lists.data?.itemsLists)
    }

    @Test
    fun `lists stay lists and objects with content stay whole`() {
        assertEquals(emptyList<Any>(), json.decodeBilibili<RelatedResponse>("""{"data":[]}""").data)

        val status = json.decodeBilibili<LiveStatusByUidsResponse>("""{"data":{"71":{"room_id":5,"title":"On","unknown":[]}}}""")
        assertEquals(LiveStatusByUidsResponse.Room(title = "On", roomId = 5), status.data?.get("71"))
    }

    @Test
    fun `an array with content where an object belongs is still unreadable`() {
        assertThrows(BilibiliContentNotAvailableException::class.java) {
            json.decodeBilibili<LiveStatusByUidsResponse>("""{"data":[1]}""")
        }
    }
}

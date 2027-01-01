package io.github.aedev.flow.localserver.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class RemotePlacesTest {
    @Test
    fun `nothing stored gives the default order`() {
        assertEquals(RemotePlace.entries, placesFrom(null))
        assertEquals(RemotePlace.entries, placesFrom(""))
    }

    @Test
    fun `an arranged order survives storing`() {
        val arranged = RemotePlace.entries.reversed()
        assertEquals(arranged, placesFrom(arranged.stored()))
    }

    @Test
    fun `unknown and repeated names are dropped, missing places follow`() {
        val order = placesFrom("SHORTS,GONE,SHORTS,LIBRARY")
        assertEquals(listOf(RemotePlace.SHORTS, RemotePlace.LIBRARY, RemotePlace.SUBSCRIPTIONS), order.take(3))
        assertEquals(RemotePlace.entries.toSet(), order.toSet())
        assertEquals(RemotePlace.entries.size, order.size)
    }
}

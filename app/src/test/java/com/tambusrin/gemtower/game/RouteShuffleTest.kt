package com.tambusrin.gemtower.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RouteShuffleTest {

    @Test
    fun routeIsPermutationOfCheckpoints() {
        repeat(20) { seed ->
            val g = Game(Random(1), Random(seed))
            assertEquals(Game.START, g.waypoints.first())
            assertEquals(Game.END, g.waypoints.last())
            assertEquals(Game.CHECKPOINTS.toSet(), g.waypoints.subList(1, g.waypoints.size - 1).toSet())
            assertEquals(Game.WAYPOINTS.size, g.waypoints.size)
            // 경로가 섞인 순서대로 체크포인트를 지남
            var idx = 0
            for (c in g.groundPath) if (idx < g.waypoints.size && c == g.waypoints[idx]) idx++
            assertEquals(g.waypoints.size, idx)
        }
    }

    @Test
    fun routeVariesBetweenGames() {
        val orders = (0 until 30).map { Game(Random(1), Random(it)).waypoints }.toSet()
        assertTrue(orders.size > 5)
    }

    @Test
    fun noRouteRngKeepsDefaultOrder() {
        assertEquals(Game.WAYPOINTS, Game(Random(1), null).waypoints)
    }

    @Test
    fun saveAndLoadKeepsRoute() {
        val g = Game(Random(1), Random(7))
        val saved = g.saveState()!!
        val h = Game(Random(2), Random(99))
        assertTrue(h.loadState(saved))
        assertEquals(g.waypoints, h.waypoints)
        assertEquals(g.groundPath, h.groundPath)
    }

    @Test
    fun oldSaveWithoutRouteUsesDefaultOrder() {
        val saved = Game(Random(1), Random(7)).saveState()!!
            .lineSequence().filterNot { it.startsWith("route=") }.joinToString("\n")
        val h = Game(Random(2), Random(99))
        assertTrue(h.loadState(saved))
        assertEquals(Game.WAYPOINTS, h.waypoints)
    }
}

package com.example.altgraph

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HorizonRoundaboutsTest {
    private fun circle(radius: Double = 11.0, latitude: Double = 53.5): List<GeoPoint> = (0..24).map {
        val angle = 2.0 * Math.PI * it / 24
        GeoPoint(latitude + radius * sin(angle) / 111320.0,
            -6.5 + radius * cos(angle) / (111320.0 * cos(Math.toRadians(latitude))))
    }

    private fun road(points: List<GeoPoint>, kind: String = "residential") =
        RoadSegment(points, null, null, kind, false, false, false, false)

    @Test fun recognisesClosedAndTwoPieceUnlabelledRings() {
        val points = circle()
        assertEquals(1, recogniseHorizonRings(listOf(road(points))).size)
        val split = recogniseHorizonRings(listOf(road(points.take(13)), road(points.drop(12))))
        assertEquals(1, split.size)
        assertEquals(2, split.single().roads.size)
    }

    @Test fun recognisesChainsOfUpToTenPieces() {
        val points = circle()
        val pieces = (0 until 8).map { road(points.subList(it * 3, it * 3 + 4)) }
        assertEquals(8, recogniseHorizonRings(pieces, points[17]).single().roads.size)
        val tooMany = (0 until 12).map { road(points.subList(it * 2, it * 2 + 3)) }
        assertTrue(recogniseHorizonRings(tooMany).isEmpty())
    }

    @Test fun recognisedDirectionsDoNotMutateSharedRoads() {
        val points = circle()
        val ringRoad = road(points)
        val ordinary = road(listOf(offset(points[0], 90.0, 100.0), points[0]))
        val fastRoads = enforceRingDirections(listOf(ringRoad, ordinary), recogniseHorizonRings(listOf(ringRoad)))
        assertTrue(fastRoads[0].oneway)
        assertFalse(ringRoad.oneway)
        assertTrue(fastRoads[1] === ordinary)
    }

    @Test fun excludesPathsAndNonCircularLoops() {
        assertEquals(0, recogniseHorizonRings(listOf(road(circle(), "cycleway"))).size)
        assertEquals(0, recogniseHorizonRings(listOf(road(circle(radius = 1.0)))).size)
        val squashed = circle().map { GeoPoint(53.5 + (it.lat - 53.5) * 0.3, it.lng) }
        assertEquals(0, recogniseHorizonRings(listOf(road(squashed))).size)
    }

    @Test fun findsNearbyPieceAtHighLatitude() {
        val points = circle(latitude = 84.0)
        val second = points.drop(6).toMutableList()
        second[0] = GeoPoint(second[0].lat, second[0].lng + 2.0 / (111320.0 * cos(Math.toRadians(84.0))))
        val rings = recogniseHorizonRings(listOf(road(points.take(7)), road(second)))
        assertEquals(1, rings.size)
    }

    @Test fun rejectsSharpTurnAtChainClosure() {
        val points = circle()
        val first = road(points.take(13))
        val second = road(points.drop(12) + listOf(points[1], points[0]))
        assertEquals(0, recogniseHorizonRings(listOf(first, second)).size)
    }

    private fun offset(point: GeoPoint, bearing: Double, distance: Double): GeoPoint {
        val angle = Math.toRadians(bearing)
        return GeoPoint(point.lat + distance * cos(angle) / 111320.0,
            point.lng + distance * sin(angle) / (111320.0 * cos(Math.toRadians(point.lat))))
    }

    @Test fun choosesExitByPriorityAndKeepsRingVertices() {
        val points = circle()
        val ringRoads = listOf(road(points.take(13)), road(points.drop(12)))
        val ring = recogniseHorizonRings(ringRoads).single()
        val entry = road(listOf(offset(points[21], 121.0, 100.0), points[21]))
        val west = road(listOf(points[14], offset(points[14], 250.0, 100.0)))
        val residential = road(listOf(points[9], offset(points[9], 312.0, 100.0)))
        val roads = ringRoads + listOf(entry, west, residential)
        val left = routeHorizonRing(ring, points[21], entry, 301.0, roads, 0)
        val least = routeHorizonRing(ring, points[21], entry, 301.0, roads, 2)
        assertEquals(west.points.last(), left.exitRoad!!.points.last())
        assertEquals(residential.points.last(), least.exitRoad!!.points.last())
        assertTrue(left.guessed)
        assertTrue(least.guessed)
        assertTrue(left.ringPath.size > 2)
        assertTrue(left.ringPath.all { p -> points.any { it.distanceTo(p) < 0.1 } })
    }

    @Test fun nameAndNumberMatchTakePriorityAndAreNotGuesses() {
        val points = circle()
        val ringRoad = road(points)
        val ring = recogniseHorizonRings(listOf(ringRoad)).single()
        val entry = RoadSegment(listOf(offset(points[21], 121.0, 100.0), points[21]), "Main", "R1",
            "residential", false, false, false, false)
        val sameRef = RoadSegment(listOf(points[14], offset(points[14], 250.0, 100.0)), null, "R1",
            "residential", false, false, false, false)
        val sameName = RoadSegment(listOf(points[9], offset(points[9], 312.0, 100.0)), "Main", null,
            "residential", false, false, false, false)
        val result = routeHorizonRing(ring, points[21], entry, 301.0, listOf(ringRoad, entry, sameRef, sameName), 0)
        assertEquals("Main", result.exitRoad!!.name)
        assertFalse(result.guessed)
        val refResult = routeHorizonRing(ring, points[21], entry, 301.0, listOf(ringRoad, entry, sameRef), 2)
        assertEquals("R1", refResult.exitRoad!!.ref)
        assertFalse(refResult.guessed)
        val noExit = routeHorizonRing(ring, points[21], entry, 301.0, listOf(ringRoad, entry), 0)
        assertNull(noExit.exitRoad)
        assertEquals(1, noExit.ringPath.size)
    }

    @Test fun ringEntryUsesDistanceToSegment() {
        val points = circle().filterIndexed { index, _ -> index % 3 == 0 }
        val ring = recogniseHorizonRings(listOf(road(points))).single()
        val mid = GeoPoint((points[0].lat + points[1].lat) / 2.0, (points[0].lng + points[1].lng) / 2.0)
        assertTrue(points.minOf { it.distanceTo(mid) } > 3.0)
        assertEquals(ring, touchingHorizonRing(mid, listOf(ring)))
        assertNull(touchingHorizonRing(offset(mid, 90.0, 4.0), listOf(ring)))
    }
}

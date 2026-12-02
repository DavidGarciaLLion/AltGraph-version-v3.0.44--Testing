package com.example.altgraph

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.atan2
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FastRoundaboutIntegrationTest {
    private fun offset(point: GeoPoint, bearing: Double, distance: Double): GeoPoint {
        val angle = Math.toRadians(bearing)
        return GeoPoint(point.lat + distance * cos(angle) / 111320.0,
            point.lng + distance * sin(angle) / (111320.0 * cos(Math.toRadians(point.lat))))
    }

        @Test fun recordsEveryCompletedFastRequest() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val prefs = AppPreferences.getInstance(context)
            val oldLat = prefs.horizonLastLat
            val oldLng = prefs.horizonLastLng
            val file = java.io.File.createTempFile("horizon-test-", ".txt", context.cacheDir)
            try {
                val start = GeoPoint(53.5, -6.5)
                val road = road(listOf(offset(start, 180.0, 100.0), offset(start, 0.0, 300.0)))
                val source = HorizonRoadSource { _, _ -> listOf(road) }
                val predictor = RoadHorizonPredictor(context, source, HorizonLog(file)).apply { ignoreMissingTerrain = true }
                assertNotNull(predictor.predictHorizon(start.lat, start.lng, 0.0, 150.0, 5.0, 2.0, 0, true))
                val far = offset(start, 90.0, 1000.0)
                assertNull(predictor.predictHorizon(far.lat, far.lng, 0.0, 150.0, 5.0, 2.0, 0, true))
                val deadline = System.currentTimeMillis() + 5000
                while (file.readLines().size < 2 && System.currentTimeMillis() < deadline) Thread.sleep(20)
                val lines = file.readLines()
                assertEquals(2, lines.size)
                assertTrue(lines.all { it.contains("stop=") && it.contains("heading=") && it.contains("ring=") })
                assertTrue(lines[0].contains("stop=reached distance"))
                assertTrue(lines[1].contains("stop=no match"))
            } finally {
                file.delete()
                prefs.horizonLastLat = oldLat
                prefs.horizonLastLng = oldLng
            }
    }

    private fun road(points: List<GeoPoint>, ring: Boolean = false) =
        RoadSegment(points, null, null, "residential", false, ring, false, false)

    @Test fun splitApproachEntersUnlabelledRingInDrawnDirection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = AppPreferences.getInstance(context)
        val oldMode = prefs.horizonJunctionMode
        val oldLat = prefs.horizonLastLat
        val oldLng = prefs.horizonLastLng
        try {
            prefs.horizonJunctionMode = 2
            val centre = GeoPoint(53.5, -6.5)
            val ringPoints = (0..24).map {
                val angle = 2.0 * Math.PI * it / 24
                GeoPoint(centre.lat + 20.0 * sin(angle) / 111320.0,
                    centre.lng + 20.0 * cos(angle) / (111320.0 * cos(Math.toRadians(centre.lat))))
            }
            val entry = ringPoints[18]
            val split = offset(offset(centre, 270.0, 26.0), 180.0, 35.0)
            assertEquals(30.0, split.distanceTo(entry), 0.5)
            val rider = offset(split, 135.0, 45.0)
            val approach = road(listOf(offset(split, 135.0, 90.0), split))
            val entryArm = RoadSegment(listOf(split, entry), null, null, "residential", true, false, false, false)
            val returnArm = RoadSegment(listOf(ringPoints[16], split), null, null, "residential", true, false, false, false)
            val exit = road(listOf(ringPoints[23], offset(ringPoints[23], 90.0, 100.0)))
            val ring = road(ringPoints)
            val source = HorizonRoadSource { _, _ -> listOf(approach, entryArm, returnArm, ring, exit) }
            val predictor = RoadHorizonPredictor(context, source).apply { ignoreMissingTerrain = true }
            val result = predictor.predictHorizon(rider.lat, rider.lng, 315.0, 140.0, 1.0, 2.0, 0, true)
            assertNotNull(predictor.lastFail, result)
            assertTrue(result!!.ringEntered)
            val path = result.coordinates.map { (lat, lng) -> GeoPoint(lat, lng) }
            val armMidpoint = GeoPoint((split.lat + entry.lat) / 2.0, (split.lng + entry.lng) / 2.0)
            assertTrue("The path must use the entry arm", path.any { it.distanceTo(armMidpoint) < 1.5 })
            val entryIndex = path.indexOfFirst { it.distanceTo(entry) < 1.5 }
            assertTrue("The path must reach the ring entry", entryIndex >= 0)
            val exitIndex = path.indexOfFirst { it.distanceTo(ringPoints[23]) < 1.5 }
            assertTrue("The path must follow the ring to its exit", exitIndex > entryIndex)
            val ringPath = path.subList(entryIndex, exitIndex + 1)
            fun angle(point: GeoPoint): Double = atan2(
                point.lat - centre.lat,
                (point.lng - centre.lng) * cos(Math.toRadians(centre.lat))
            )
            for ((a, b) in ringPath.zipWithNext()) {
                val advance = (angle(b) - angle(a) + 3.0 * Math.PI) % (2.0 * Math.PI) - Math.PI
                assertTrue("Ring travel must follow its drawn direction: $advance", advance >= -0.001)
            }
        } finally {
            prefs.horizonJunctionMode = oldMode
            prefs.horizonLastLat = oldLat
            prefs.horizonLastLng = oldLng
        }
    }

    @Test fun followsTwoPieceRingAndChoosesRequestedExit() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = AppPreferences.getInstance(context)
        val oldMode = prefs.horizonJunctionMode
        val oldLat = prefs.horizonLastLat
        val oldLng = prefs.horizonLastLng
        try {
            val centre = GeoPoint(53.5, -6.5)
            val points = (0..24).map {
                val a = 2.0 * Math.PI * it / 24
                GeoPoint(centre.lat + 11.0 * sin(a) / 111320.0,
                    centre.lng + 11.0 * cos(a) / (111320.0 * cos(Math.toRadians(centre.lat))))
            }
            val entry = road(listOf(offset(points[21], 121.0, 100.0), points[21]))
            val west = road(listOf(points[14], offset(points[14], 250.0, 100.0)))
            val straight = road(listOf(points[9], offset(points[9], 312.0, 100.0)))
            val rider = offset(points[21], 121.0, 40.0)
            for (labelled in listOf(false, true)) {
                val ring = listOf(road(points.take(13), labelled), road(points.drop(12), labelled))
                val all = ring + listOf(entry, west, straight)
                val source = HorizonRoadSource { _, _ -> all }
                for ((mode, exit) in listOf(0 to west, 2 to straight)) {
                    prefs.horizonJunctionMode = mode
                    val predictor = RoadHorizonPredictor(context, source).apply { ignoreMissingTerrain = true }
                    val result = predictor.predictHorizon(rider.lat, rider.lng, 301.0, 150.0, 5.0, 2.0, 0, true)
                    assertNotNull("labelled=$labelled mode=$mode ${predictor.lastFail}", result)
                    assertTrue(result!!.ringEntered)
                    assertTrue(result.guessFromMeters >= 0.0)
                    val expected = offset(exit.points.first(), exit.points.first().bearingTo(exit.points.last()), 30.0)
                    assertTrue("selected exit $mode", result.coordinates.any { (lat, lng) ->
                        GeoPoint(lat, lng).distanceTo(expected) < 6.0
                    })
                    assertTrue("path crosses island", result.coordinates.none { (lat, lng) ->
                        GeoPoint(lat, lng).distanceTo(centre) < 8.0
                    })
                }
                val sourceNoExit = HorizonRoadSource { _, _ -> ring + entry }
                val predictor = RoadHorizonPredictor(context, sourceNoExit).apply { ignoreMissingTerrain = true }
                val result = predictor.predictHorizon(rider.lat, rider.lng, 301.0, 150.0, 5.0, 2.0, 0, true)
                assertNotNull(predictor.lastFail, result)
                assertEquals(RoadHorizonPredictor.StopReason.JUNCTION, result!!.stopReason)
                assertTrue(result.ringEntered)
                assertTrue(result.totalDistanceMeters < 45.0)
                val closer = offset(points[21], 121.0, 10.0)
                val short = RoadHorizonPredictor(context, sourceNoExit).apply { ignoreMissingTerrain = true }
                    .predictHorizon(closer.lat, closer.lng, 301.0, 150.0, 25.0, 2.0, 0, true)
                assertNotNull("A ring stop within one sample interval must still be represented", short)
                assertEquals(RoadHorizonPredictor.StopReason.JUNCTION, short!!.stopReason)
                assertTrue(short.sampleStepMeters!! < 25.0)
                assertTrue(GeoPoint(short.coordinates.last().first, short.coordinates.last().second).distanceTo(points[21]) < 0.1)
                val atEntry = RoadHorizonPredictor(context, sourceNoExit).apply { ignoreMissingTerrain = true }
                assertNull(atEntry.predictHorizon(points[21].lat, points[21].lng, 301.0, 150.0, 25.0, 2.0, 0, true))
                assertEquals(RoadHorizonPredictor.StopReason.JUNCTION, atEntry.lastStopReason)
                if (labelled) {
                    val incompleteSource = HorizonRoadSource { _, _ -> listOf(ring.last(), entry, west) }
                    val incomplete = RoadHorizonPredictor(context, incompleteSource).apply { ignoreMissingTerrain = true }
                        .predictHorizon(rider.lat, rider.lng, 301.0, 150.0, 5.0, 2.0, 0, true)
                    assertNotNull(incomplete)
                    assertEquals(RoadHorizonPredictor.StopReason.JUNCTION, incomplete!!.stopReason)
                    assertTrue(incomplete.totalDistanceMeters < 45.0)
                }
            }
        } finally {
            prefs.horizonJunctionMode = oldMode
            prefs.horizonLastLat = oldLat
            prefs.horizonLastLng = oldLng
        }
    }

    @Test fun ordinaryJunctionsAndOriginalModeKeepTheirExistingPaths() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val prefs = AppPreferences.getInstance(context)
            val oldMode = prefs.horizonJunctionMode
            val oldLat = prefs.horizonLastLat
            val oldLng = prefs.horizonLastLng
            try {
                prefs.horizonJunctionMode = 0
                val junction = GeoPoint(53.5, -6.5)
                val rider = offset(junction, 180.0, 60.0)
                val incoming = road(listOf(offset(junction, 180.0, 120.0), junction))
                val straight = road(listOf(junction, offset(junction, 0.0, 120.0)))
                val left = road(listOf(junction, offset(junction, 270.0, 120.0)))
                val right = road(listOf(junction, offset(junction, 90.0, 120.0)))
                val fork = road(listOf(junction, offset(junction, 330.0, 120.0)))
                val staggered = road(listOf(offset(junction, 0.0, 15.0), offset(junction, 0.0, 150.0)))
                val scenarios = listOf(
                    listOf(incoming, left, right), listOf(incoming, straight, fork),
                    listOf(incoming, straight, left, right), listOf(incoming, staggered, left)
                )
                for (roads in scenarios) {
                    for (fast in listOf(false, true)) {
                        fun calculate(ringLookup: Boolean): RoadHorizonPredictor.HorizonResult? {
                            val source = HorizonRoadSource { _, radius ->
                                if (!ringLookup && radius == 250.0) emptyList() else roads
                            }
                            return RoadHorizonPredictor(context, source).apply { ignoreMissingTerrain = true }
                                .predictHorizon(rider.lat, rider.lng, 0.0, 150.0, 5.0, 2.0, 0, fast)
                        }
                        val baseline = calculate(false)
                        val updated = calculate(true)
                        assertNotNull(baseline)
                        assertNotNull(updated)
                        assertEquals(baseline!!.coordinates, updated!!.coordinates)
                        assertEquals(baseline.guessFromMeters, updated.guessFromMeters, 0.001)
                        assertEquals(baseline.elevations, updated.elevations)
                    }
                }
            } finally {
                prefs.horizonJunctionMode = oldMode
                prefs.horizonLastLat = oldLat
                prefs.horizonLastLng = oldLng
        }
    }
}

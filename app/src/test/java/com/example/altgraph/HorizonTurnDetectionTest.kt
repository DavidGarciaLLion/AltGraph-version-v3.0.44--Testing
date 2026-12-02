package com.example.altgraph

import java.util.concurrent.Executor
import org.junit.Assert.*
import org.junit.Test

class HorizonTurnDetectionTest {
    private val unit = 1.0 / 111320.0
    private fun point(east: Double, north: Double) = GeoPoint(0.1 + north * unit, east * unit)
    private fun coords(vararg points: GeoPoint) = points.map { it.lat to it.lng }

    @Test fun courseIgnoresSmallGpsMovement() {
        val detector = HorizonTurnDetector()
        detector.update(point(0.0, 0.0))
        detector.update(point(7.9, 0.0))
        assertNull(detector.recentHeading)
        detector.update(point(8.1, 0.0))
        assertEquals(90.0, detector.recentHeading!!, 0.1)
        detector.update(point(8.1, -3.0))
        assertEquals(90.0, detector.recentHeading!!, 0.1)
    }

    @Test fun turnAndUTurnReleaseTheOldPathAfterOneDirectionFix() {
        val straight = coords(point(0.0, -100.0), point(0.0, 100.0))
        assertNotNull(matchingHorizonPosition(point(0.0, 0.0), straight, 0.0, 0.5, 200.0))
        assertNotNull(matchingHorizonPosition(point(0.0, 0.0), straight, 59.9, 0.5, 200.0))
        assertNull(matchingHorizonPosition(point(0.0, 0.0), straight, 60.1, 0.5, 200.0))
        assertNull(matchingHorizonPosition(point(9.0, 0.0), straight, 90.0, 0.5, 200.0))
        assertNull(matchingHorizonPosition(point(0.0, -9.0), straight, 180.0, 0.5, 200.0))
    }

    @Test fun junctionTurnReleasesOldRoadAndSelectsNewRoad() {
        val oldRoad = road(point(0.0, -100.0), point(0.0, 100.0))
        val newRoad = road(point(-100.0, 0.0), point(100.0, 0.0))
        val detector = HorizonTurnDetector()
        detector.update(point(0.0, -20.0))
        detector.update(point(0.0, 0.0))
        val oldPath = coords(*oldRoad.points.toTypedArray())
        assertNotNull(matchingHorizonPosition(point(0.0, 0.0), oldPath, detector.recentHeading!!, 0.5, 200.0))

        detector.update(point(9.0, 0.0))
        val heading = detector.recentHeading!!
        assertNull(matchingHorizonPosition(point(9.0, 0.0), oldPath, heading, 0.5, 200.0))
        assertSame(newRoad, selectFastRoad(point(9.0, 0.0), heading, listOf(oldRoad, newRoad))?.road)
        assertNotNull(matchingHorizonPosition(point(9.0, 0.0),
            coords(*newRoad.points.toTypedArray()), heading, 0.5, 200.0))
    }

    @Test fun holdsBendsAndNearbyParallelRoadButNotBeyondRadius() {
        val curved = coords(point(0.0, 0.0), point(0.0, 20.0), point(20.0, 20.0), point(40.0, 20.0))
        assertNotNull(matchingHorizonPosition(point(0.0, 15.0), curved, 0.0, 0.0, 20.0))
        assertNotNull(matchingHorizonPosition(point(10.0, 20.0), curved, 90.0, 0.75, 20.0))
        val straight = coords(point(0.0, -100.0), point(0.0, 100.0))
        assertNotNull(matchingHorizonPosition(point(44.0, 0.0), straight, 0.0, 0.5, 200.0))
        assertNull(matchingHorizonPosition(point(46.0, 0.0), straight, 0.0, 0.5, 200.0))
    }

    @Test fun holdsAlignedSwitchbackInsteadOfNearestWrongWaySegment() {
        val road = coords(point(0.0, 0.0), point(0.0, 100.0), point(10.0, 100.0), point(10.0, 0.0))
        val position = matchingHorizonPosition(point(9.0, 40.0), road, 0.0, 0.4, 100.0)
        assertNotNull(position)
        assertTrue(position!! < 1.0)
    }

    @Test fun ignoresDuplicateSegmentsAndWrapsHeadings() {
        assertNull(matchingHorizonPosition(point(0.0, 0.0), coords(point(0.0, 0.0), point(0.0, 0.0)), 0.0, 0.0, 20.0))
        assertEquals(2.0, headingDifference(359.0, 1.0), 0.001)
    }

    private fun road(a: GeoPoint, b: GeoPoint, kind: String = "residential", oneway: Boolean = false) =
        RoadSegment(listOf(a, b), kind, null, kind, oneway, false, false, false)

    @Test fun selectsAlignedRoadAndRespectsOneWayAndSnapRadius() {
        val east = road(point(-100.0, 0.0), point(100.0, 0.0), oneway = true)
        val north = road(point(0.0, -100.0), point(0.0, 100.0))
        assertSame(east, selectFastRoad(point(1.0, 0.0), 90.0, listOf(north, east))?.road)
        assertNull(selectFastRoad(point(1.0, 0.0), 270.0, listOf(east)))
        assertNull(selectFastRoad(point(0.0, 36.0), 90.0, listOf(east)))
    }

    @Test fun prefersRoadOverNearbyFootpath() {
        val main = road(point(0.0, -100.0), point(0.0, 100.0))
        val path = road(point(5.0, -100.0), point(5.0, 100.0), "footway")
        assertSame(main, selectFastRoad(point(4.0, 0.0), 0.0, listOf(path, main))?.road)
    }

    @Test fun workerDiscardsOldResultsAndConflatesPendingRequests() {
        val queue = ArrayDeque<Runnable>()
        val computed = mutableListOf<Int>()
        lateinit var worker: LatestHorizonWorker<Int, Int>
        var second = 0L
        var third = 0L
        worker = LatestHorizonWorker(Executor { queue.add(it) }) { input ->
            computed.add(input)
            if (input == 1) {
                second = worker.request(2)
                third = worker.request(3)
            }
            input * 10
        }
        val first = worker.request(1)
        queue.removeFirst().run()
        assertEquals(listOf(1, 3), computed)
        assertNull(worker.take(first))
        assertNull(worker.take(second))
        assertEquals(HorizonWorkResult.Success(30), worker.take(third))
    }

    @Test fun workerReportsFailuresAndInvalidatesRunningResults() {
        val queue = ArrayDeque<Runnable>()
        lateinit var worker: LatestHorizonWorker<Int, Int>
        worker = LatestHorizonWorker(Executor { queue.add(it) }) { input ->
            if (input == 1) worker.invalidate()
            if (input == 2) throw IllegalStateException("prediction failed")
            input
        }
        val invalidated = worker.request(1)
        queue.removeFirst().run()
        assertNull(worker.take(invalidated))
        val failed = worker.request(2)
        queue.removeFirst().run()
        val result = worker.take(failed)
        assertTrue(result is HorizonWorkResult.Failure)
        assertEquals("prediction failed", (result as HorizonWorkResult.Failure).error.message)
        val recovered = worker.request(3)
        queue.removeFirst().run()
        assertEquals(HorizonWorkResult.Success(3), worker.take(recovered))
    }

    @Test fun workerReportsPendingRequestsThatNeverRun() {
        val queue = ArrayDeque<Runnable>()
        val superseded = mutableListOf<Int>()
        val worker = LatestHorizonWorker<Int, Int>(Executor { queue.add(it) }, { superseded.add(it) }) { it }
        worker.request(1)
        worker.request(2)
        worker.invalidate()
        queue.removeFirst().run()
        assertEquals(listOf(1, 2), superseded)
    }
}

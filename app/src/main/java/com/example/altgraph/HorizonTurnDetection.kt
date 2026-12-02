package com.example.altgraph

import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

internal fun headingDifference(a: Double, b: Double): Double =
    abs((a - b + 540.0) % 360.0 - 180.0)

internal fun matchingHorizonPosition(
    point: GeoPoint,
    coordinates: List<Pair<Double, Double>>,
    heading: Double,
    previousStep: Double,
    stepMeters: Double
): Double? {
    val latScale = 111320.0
    val lngScale = latScale * cos(Math.toRadians(point.lat))
    var closest = Double.POSITIVE_INFINITY
    var position: Double? = null
    for (i in 0 until coordinates.size - 1) {
        if ((i + 1 - previousStep) * stepMeters < -60.0) continue
        if ((i - previousStep) * stepMeters > 400.0) break
        val a = GeoPoint(coordinates[i].first, coordinates[i].second)
        val b = GeoPoint(coordinates[i + 1].first, coordinates[i + 1].second)
        if (a.distanceTo(b) < 0.01 || headingDifference(heading, a.bearingTo(b)) > 60.0) continue
        val ax = (a.lng - point.lng) * lngScale
        val ay = (a.lat - point.lat) * latScale
        val dx = (b.lng - a.lng) * lngScale
        val dy = (b.lat - a.lat) * latScale
        val t = (-(ax * dx + ay * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
        val distance = hypot(ax + t * dx, ay + t * dy)
        if (distance <= 45.0 && distance < closest &&
            !(i == coordinates.size - 2 && t >= 1.0 && distance > 2.5)) {
            closest = distance
            position = i + t
        }
    }
    return position
}

internal class HorizonTurnDetector {
    private var anchor: GeoPoint? = null
    var recentHeading: Double? = null
        private set

    fun reset() {
        anchor = null
        recentHeading = null
    }

    fun update(point: GeoPoint) {
        val previous = anchor
        if (previous == null) {
            anchor = point
            return
        }
        if (previous.distanceTo(point) < 8.0) return
        recentHeading = previous.bearingTo(point)
        anchor = point
    }
}

internal data class FastRoadSnap(val road: RoadSegment, val index: Int, val forward: Boolean)

internal fun selectFastRoad(point: GeoPoint, heading: Double, roads: List<RoadSegment>): FastRoadSnap? {
    val minorKinds = setOf("service", "track", "path", "footway", "pedestrian", "bridleway", "steps")
    val latScale = 111320.0
    val lngScale = latScale * cos(Math.toRadians(point.lat))
    var best: FastRoadSnap? = null
    var bestScore = Double.POSITIVE_INFINITY
    for (road in roads) {
        for (i in 0 until road.points.size - 1) {
            val a = road.points[i]
            val b = road.points[i + 1]
            if (a.distanceTo(b) < 0.01) continue
            val ax = (a.lng - point.lng) * lngScale
            val ay = (a.lat - point.lat) * latScale
            val dx = (b.lng - a.lng) * lngScale
            val dy = (b.lat - a.lat) * latScale
            val t = (-(ax * dx + ay * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
            val distance = hypot(ax + t * dx, ay + t * dy)
            if (distance > 35.0) continue
            val off = headingDifference(heading, a.bearingTo(b))
            val forward = off <= 90.0
            if (!forward && (road.oneway || road.isRoundabout)) continue
            val angle = if (forward) off else 180.0 - off
            if (angle > 50.0) continue
            val score = distance + angle * 0.3 + if (road.kind in minorKinds) 8.0 else 0.0
            if (score < bestScore) {
                bestScore = score
                best = FastRoadSnap(road, i, forward)
            }
        }
    }
    return best
}

internal sealed interface HorizonWorkResult<out T> {
    data class Success<T>(val value: T) : HorizonWorkResult<T>
    data class Failure(
        val error: Exception,
        val stopReason: RoadHorizonPredictor.StopReason = RoadHorizonPredictor.StopReason.NO_MATCH
    ) : HorizonWorkResult<Nothing>
}

internal class LatestHorizonWorker<I, O>(
    private val executor: Executor,
    private val onSuperseded: (I) -> Unit = {},
    private val compute: (I) -> O
) {
    private var generation = 0L
    private var pending: Pair<Long, I>? = null
    private var completed: Pair<Long, HorizonWorkResult<O>>? = null
    private var running = false

    @Synchronized fun request(input: I): Long {
        val id = ++generation
        pending?.let { onSuperseded(it.second) }
        pending = id to input
        completed = null
        if (!running) {
            running = true
            executor.execute { drain() }
        }
        return id
    }

    @Synchronized fun invalidate() {
        generation++
        pending?.let { onSuperseded(it.second) }
        pending = null
        completed = null
    }

    @Synchronized fun take(id: Long): HorizonWorkResult<O>? {
        val result = completed ?: return null
        if (result.first != id) return null
        completed = null
        return result.second
    }

    private fun drain() {
        while (true) {
            val work = synchronized(this) {
                val next = pending
                if (next == null) {
                    running = false
                    return
                }
                pending = null
                next
            }
            val result = try {
                HorizonWorkResult.Success(compute(work.second))
            } catch (e: Exception) {
                HorizonWorkResult.Failure(e)
            }
            synchronized(this) {
                if (work.first == generation) completed = work.first to result
            }
        }
    }
}

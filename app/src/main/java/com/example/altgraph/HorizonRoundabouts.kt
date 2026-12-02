package com.example.altgraph

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot

internal data class HorizonRing(val roads: List<RoadSegment>, val points: List<GeoPoint>)

internal data class HorizonRingRoute(
    val ringPath: List<GeoPoint>,
    val exitRoad: RoadSegment?,
    val guessed: Boolean
)

private data class RingProjection(val point: GeoPoint, val segment: Int, val fraction: Double, val distance: Double)

private fun ringProjection(point: GeoPoint, points: List<GeoPoint>): RingProjection {
    val scale = cos(Math.toRadians(point.lat))
    var best: RingProjection? = null
    for (i in 0 until points.lastIndex) {
        val a = points[i]
        val b = points[i + 1]
        val dx = (b.lng - a.lng) * scale
        val dy = b.lat - a.lat
        val squared = dx * dx + dy * dy
        val t = if (squared == 0.0) 0.0 else
            (((point.lng - a.lng) * scale * dx + (point.lat - a.lat) * dy) / squared).coerceIn(0.0, 1.0)
        val projected = GeoPoint(a.lat + t * (b.lat - a.lat), a.lng + t * (b.lng - a.lng))
        val candidate = RingProjection(projected, i, t, point.distanceTo(projected))
        if (best == null || candidate.distance < best.distance) best = candidate
    }
    return requireNotNull(best)
}

internal fun touchingHorizonRing(point: GeoPoint, rings: List<HorizonRing>): HorizonRing? =
    rings.map { it to ringProjection(point, it.points).distance }
        .filter { it.second <= 3.0 }.minByOrNull { it.second }?.first

internal fun touchingTaggedRoundabout(point: GeoPoint, roads: List<RoadSegment>): GeoPoint? =
    roads.asSequence().filter { it.isRoundabout && it.points.size >= 2 }
        .map { ringProjection(point, it.points) }
        .filter { it.distance <= 3.0 }.minByOrNull { it.distance }?.point

internal fun enforceRingDirections(roads: List<RoadSegment>, rings: List<HorizonRing>): List<RoadSegment> {
    val pieces = rings.flatMap { it.roads }.map { it.points }.toSet()
    return roads.map { road ->
        if (road.points in pieces) RoadSegment(road.points, road.name, road.ref, road.kind,
            true, true, road.isBridge, road.isTunnel) else road
    }
}

internal fun ringSegmentIsFlat(ring: HorizonRing, from: GeoPoint, to: GeoPoint): Boolean {
    val midpoint = GeoPoint((from.lat + to.lat) / 2.0, (from.lng + to.lng) / 2.0)
    val road = ring.roads.minByOrNull { ringProjection(midpoint, it.points).distance } ?: return false
    return road.isBridge || road.isTunnel
}

internal fun routeHorizonRing(
    ring: HorizonRing, junction: GeoPoint, entryRoad: RoadSegment, entryBearing: Double,
    roads: List<RoadSegment>, junctionMode: Int
): HorizonRingRoute {
    val points = ring.points
    val entry = ringProjection(junction, points)
    val lengths = DoubleArray(points.size)
    for (i in 1 until points.size) lengths[i] = lengths[i - 1] + points[i - 1].distanceTo(points[i])
    val total = lengths.last()
    val entryDistance = lengths[entry.segment] + entry.fraction * (lengths[entry.segment + 1] - lengths[entry.segment])
    val centre = GeoPoint(points.dropLast(1).map { it.lat }.average(), points.dropLast(1).map { it.lng }.average())

    data class Exit(val projection: RingProjection, val distance: Double, val road: RoadSegment, val turn: Double, val match: Int)
    val exits = mutableListOf<Exit>()
    for (road in roads) {
        fun containsPath(container: List<GeoPoint>, part: List<GeoPoint>): Boolean =
            part.size >= 2 && container.windowed(part.size).any { it == part || it == part.reversed() }
        if (ring.roads.any { it.points == road.points } || road.points == entryRoad.points ||
            road.points == entryRoad.points.reversed() || containsPath(road.points, entryRoad.points) ||
            containsPath(entryRoad.points, road.points)) continue
        for (i in road.points.indices) {
            val contact = ringProjection(road.points[i], points)
            if (contact.distance > 3.0) continue
            for (forward in listOf(true, false)) {
                if (!forward && road.oneway) continue
                val oriented = if (forward) road.points.drop(i) else road.points.take(i + 1).reversed()
                if (oriented.size < 2) continue
                val target = oriented.drop(1).firstOrNull { it.distanceTo(contact.point) >= 8.0 } ?: oriented.last()
                if (target.distanceTo(contact.point) < 1.0) continue
                val scale = cos(Math.toRadians(centre.lat))
                val rx = (contact.point.lng - centre.lng) * scale
                val ry = contact.point.lat - centre.lat
                val dx = (target.lng - contact.point.lng) * scale
                val dy = target.lat - contact.point.lat
                if (rx * dx + ry * dy <= 0.0 || hypot(dx, dy) == 0.0) continue
                val bearing = contact.point.bearingTo(target)
                val turn = (bearing - entryBearing + 540.0) % 360.0 - 180.0
                if (abs(turn) > 120.0) continue
                val match = when {
                    !entryRoad.name.isNullOrBlank() && entryRoad.name.equals(road.name, ignoreCase = true) -> 0
                    !entryRoad.ref.isNullOrBlank() && entryRoad.ref.equals(road.ref, ignoreCase = true) -> 1
                    else -> 2
                }
                val position = lengths[contact.segment] + contact.fraction * (lengths[contact.segment + 1] - lengths[contact.segment])
                val distance = (position - entryDistance + total) % total
                exits += Exit(contact, distance, RoadSegment(
                    listOf(contact.point) + oriented.drop(1), road.name, road.ref, road.kind,
                    road.oneway, road.isRoundabout, road.isBridge, road.isTunnel
                ), turn, match)
            }
        }
    }
    val chosen = exits.minWithOrNull(compareBy<Exit> { it.match }.thenBy {
        if (it.match < 2 || junctionMode != 0) 0 else when {
            it.turn < -25.0 -> 0
            abs(it.turn) <= 25.0 -> 1
            else -> 2
        }
    }.thenBy { abs(it.turn) }.thenBy { it.distance })
        ?: return HorizonRingRoute(listOf(entry.point), null, false)

    val path = mutableListOf(entry.point)
    val vertices = (1..points.lastIndex).map { index ->
        val position = lengths[index]
        val distance = (position - entryDistance + total) % total
        distance to points[index]
    }.sortedBy { it.first }
    for ((distance, point) in vertices) {
        if (distance > 0.001 && distance < chosen.distance && path.last().distanceTo(point) > 0.01) path += point
    }
    if (path.last().distanceTo(chosen.projection.point) > 0.01) path += chosen.projection.point
    return HorizonRingRoute(path, chosen.road, chosen.match == 2)
}

// Ring recognition uses Road Ahead's approach; its Apache 2.0 licence and notice are included in assets.
internal fun recogniseHorizonRings(roads: List<RoadSegment>, near: GeoPoint? = null, nearMeters: Double = 3.0): List<HorizonRing> {
    val excluded = setOf("cycleway", "path", "footway", "pedestrian", "bridleway", "track", "service")
    val eligible = roads.filter { it.kind !in excluded && it.points.size >= 2 }
    val buckets = HashMap<Pair<Int, Int>, MutableList<Int>>()
    fun bucket(p: GeoPoint): Pair<Int, Int> =
        Pair(kotlin.math.floor(p.lat * 10000).toInt(), kotlin.math.floor(p.lng * 10000).toInt())
    eligible.forEachIndexed { index, road ->
        buckets.getOrPut(bucket(road.points.first())) { mutableListOf() }.add(index)
    }
    val result = mutableListOf<HorizonRing>()
    val recognised = HashSet<Int>()
    fun isCircular(points: List<GeoPoint>): Boolean {
        if (points.size < 4 || points.first().distanceTo(points.last()) > 3.0) return false
        val length = points.zipWithNext().sumOf { (a, b) -> a.distanceTo(b) }
        if (length !in 20.0..400.0) return false
        val distinct = points.dropLast(1)
        val centre = GeoPoint(distinct.map { it.lat }.average(), distinct.map { it.lng }.average())
        val radii = distinct.map { it.distanceTo(centre) }
        val mean = radii.average()
        return mean > 0.0 && radii.all { abs(it - mean) <= mean * 0.35 }
    }
    fun nearbyStart(p: GeoPoint): Sequence<Int> {
        val (lat, lng) = bucket(p)
        val longitudeBuckets = ceil(3.0 / (111000.0 * cos(Math.toRadians(abs(p.lat) + 0.00003)).coerceAtLeast(0.00001)) * 10000.0).toInt()
        return (-1..1).asSequence().flatMap { dy ->
            (-longitudeBuckets..longitudeBuckets).asSequence().flatMap { dx ->
                buckets[Pair(lat + dy, lng + dx)].orEmpty().asSequence()
            }
        }
    }
    fun search(chain: MutableList<Int>, path: List<GeoPoint>, length: Double): Boolean {
        if (path.first().distanceTo(path.last()) <= 3.0) {
            val first = path.zipWithNext().firstOrNull { (a, b) -> a.distanceTo(b) >= 0.1 }
            val last = path.zipWithNext().lastOrNull { (a, b) -> a.distanceTo(b) >= 0.1 }
            val smoothClosure = chain.size == 1 || (first != null && last != null &&
                headingDifference(last.first.bearingTo(last.second), first.first.bearingTo(first.second)) < 60.0)
            if (smoothClosure && isCircular(path)) {
                result += HorizonRing(chain.map { eligible[it] }, path)
                recognised.addAll(chain)
                return true
            }
        }
        if (chain.size >= 10 || length > 400.0) return false
        val previous = path[path.lastIndex - 1].bearingTo(path.last())
        for (next in nearbyStart(path.last())) {
            if (next in chain || next in recognised) continue
            val road = eligible[next]
            if (road.points.first().distanceTo(path.last()) > 3.0) continue
            val first = road.points.zipWithNext().firstOrNull { (a, b) -> a.distanceTo(b) >= 0.1 } ?: continue
            if (headingDifference(previous, first.first.bearingTo(first.second)) >= 60.0) continue
            val gap = road.points.first().distanceTo(path.last())
            if (length + gap + road.lengthMeters > 400.0) continue
            chain.add(next)
            val joined = if (gap < 0.1) path + road.points.drop(1) else path + road.points
            if (search(chain, joined, length + gap + road.lengthMeters)) return true
            chain.removeAt(chain.lastIndex)
        }
        return false
    }
    eligible.forEachIndexed { index, road ->
        if (index !in recognised && road.lengthMeters <= 400.0 &&
            (near == null || ringProjection(near, road.points).distance <= nearMeters)) {
            search(mutableListOf(index), road.points, road.lengthMeters)
        }
    }
    return result
}

package com.example.altgraph

data class HorizonRoadMarkers(
    val guessWindowMeters: Double?,
    val endWindowMeters: Double?,
    val endRiderMeters: Double?,
    val guessRiderMeters: Double? = null,
    val endIsUncertain: Boolean
) {
    constructor(
        guessWindowMeters: Double?,
        endWindowMeters: Double?,
        endRiderMeters: Double?,
        guessRiderMeters: Double? = null
    ) : this(guessWindowMeters, endWindowMeters, endRiderMeters, guessRiderMeters, false)
}

data class HorizonProfileRange(val start: Double, val end: Double) {
    fun contains(distance: Double): Boolean = distance in start..end
    fun containsSegment(startDistance: Double, endDistance: Double): Boolean =
        startDistance >= start && endDistance <= end
}

internal data class CompactHorizonWindow(val trim: Int, val startIndex: Double, val sampleCount: Int)

internal fun compactHorizonWindow(startIndex: Double, availableSamples: Int): CompactHorizonWindow {
    val trim = kotlin.math.floor(-startIndex).toInt().coerceAtLeast(0)
    val adjustedStart = startIndex + trim
    val count = kotlin.math.ceil(availableSamples - adjustedStart).toInt().coerceAtLeast(3) + 1
    return CompactHorizonWindow(trim, adjustedStart, count)
}

internal fun horizonProfileRange(availableStart: Double, availableEnd: Double, windowStart: Double, windowLength: Double): HorizonProfileRange {
    val start = (availableStart - windowStart).coerceIn(0.0, windowLength)
    val end = (availableEnd - windowStart).coerceIn(0.0, windowLength)
    return HorizonProfileRange(start, maxOf(start, end))
}

internal fun sampledHorizonProfileRange(
    availableStart: Double, availableEnd: Double, windowStart: Double, windowLength: Double, sampleStep: Double
): HorizonProfileRange {
    val range = horizonProfileRange(availableStart, availableEnd, windowStart, windowLength)
    val start = (kotlin.math.ceil(range.start / sampleStep) * sampleStep).coerceAtMost(windowLength)
    val end = kotlin.math.floor(range.end / sampleStep) * sampleStep
    return HorizonProfileRange(start, maxOf(start, end))
}

internal fun horizonDistanceReliable(
    positionMatched: Boolean, refreshFailed: Boolean, fixAgeMillis: Long, endpointDistanceMeters: Double? = null
): Boolean = positionMatched && !refreshFailed && fixAgeMillis in 0..15000 &&
    (endpointDistanceMeters == null || endpointDistanceMeters <= 2.5)

internal fun showLegacyHorizonGuess(markEnabled: Boolean, iconsEnabled: Boolean, isFor3D: Boolean): Boolean =
    markEnabled && !(iconsEnabled && isFor3D)

internal fun horizonRoadMarkers(
    enabled: Boolean,
    guessMeters: Double,
    endMeters: Double?,
    windowStartMeters: Double,
    riderMeters: Double,
    windowLengthMeters: Double,
    distanceReliable: Boolean = true,
    endIsUncertain: Boolean = false
): HorizonRoadMarkers {
    fun visible(distance: Double?): Double? {
        if (!enabled || distance == null || distance < riderMeters) return null
        return (distance - windowStartMeters).takeIf { it in 0.0..windowLengthMeters }
    }
    val guessWindow = visible(guessMeters.takeIf { it >= 0.0 })
    val endWindow = visible(endMeters)
    return HorizonRoadMarkers(
        guessWindow,
        endWindow,
        if (distanceReliable && endWindow != null && endMeters != null) endMeters - riderMeters else null,
        if (distanceReliable && guessWindow != null) guessMeters - riderMeters else null,
        endIsUncertain
    )
}

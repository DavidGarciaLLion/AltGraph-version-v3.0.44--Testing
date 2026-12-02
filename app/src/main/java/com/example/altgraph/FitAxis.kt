package com.example.altgraph

internal data class FitAxisTarget(val min: Float, val span: Float)

internal enum class FitAxisMode { MANUAL, AUTOMATIC }

internal enum class FitAxisPreset(val minimumMeters: Float, val distanceFactor: Float, val padding: Float) {
    MOST_DETAIL(20f, 0.01f, 1.1f),
    MORE_DETAIL(30f, 0.015f, 1.1f),
    ROAD_AHEAD(40f, 0.02f, 1.2f),
    GENTLER(60f, 0.025f, 1.2f),
    FLATTER(80f, 0.03f, 1.3f)
}

internal fun fitAxisTarget(
    minElevation: Float,
    maxElevation: Float,
    distanceMeters: Float,
    preset: FitAxisPreset,
    exaggeration: Int
): FitAxisTarget {
    val range = (maxElevation - minElevation).coerceAtLeast(0f)
    val minimumSpan = maxOf(preset.minimumMeters, distanceMeters * preset.distanceFactor)
    val selectedSpan = maxOf(range, minimumSpan) * preset.padding * (15f / exaggeration.coerceAtLeast(1))
    val span = maxOf(selectedSpan, range / 0.9f)
    val axisMin = minOf(maxElevation - span * 0.4f, minElevation - span * 0.05f)
    return FitAxisTarget(axisMin, span)
}

internal fun automaticFitAxisTarget(minElevation: Float, maxElevation: Float, distanceMeters: Float): FitAxisTarget {
    val range = (maxElevation - minElevation).coerceAtLeast(0f)
    val span = maxOf(range, 40f, distanceMeters * 0.02f) * 1.2f
    val centredMin = (minElevation + maxElevation - span) / 2f
    val shift = minOf(span * 0.1f, (minElevation - centredMin - span * 0.05f).coerceAtLeast(0f))
    return FitAxisTarget(centredMin + shift, span)
}

internal fun advanceAutomaticFitAxis(
    current: FitAxisTarget,
    target: FitAxisTarget,
    minElevation: Float,
    maxElevation: Float,
    elapsedSeconds: Float
): FitAxisTarget {
    val fraction = 1f - kotlin.math.exp(-elapsedSeconds.coerceIn(0f, 1.5f) / 2f)
    val currentMax = current.min + current.span
    val targetMax = target.min + target.span
    val margin = target.span * 0.02f
    val min = minOf(current.min + (target.min - current.min) * fraction, minElevation - margin)
    val max = maxOf(currentMax + (targetMax - currentMax) * fraction, maxElevation + margin)
    return FitAxisTarget(min, max - min)
}

package com.example.altgraph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FitAxisTest {
    @Test fun scalesWithZoomAndPlacesTheProfileLower() {
        for (distance in listOf(1000f, 2000f)) {
            val axis = fitAxisTarget(100f, 120f, distance, FitAxisPreset.ROAD_AHEAD, 15)
            assertEquals(48f, axis.span, 0.001f)
            assertEquals(97.6f, axis.min, 0.001f)
        }
        val wide = fitAxisTarget(100f, 120f, 3000f, FitAxisPreset.ROAD_AHEAD, 15)
        assertEquals(72f, wide.span, 0.001f)
        assertEquals(91.2f, wide.min, 0.001f)
    }

    @Test fun expandsForLargerElevationRangesAndHandlesBelowSeaLevel() {
        val axis = fitAxisTarget(-20f, 100f, 1000f, FitAxisPreset.ROAD_AHEAD, 15)
        assertEquals(144f, axis.span, 0.001f)
        assertEquals(-27.2f, axis.min, 0.001f)
    }

    @Test fun presetsProduceDistinctIncreasingSpansOnFlatTerrain() {
        val spans = FitAxisPreset.values().map { fitAxisTarget(100f, 100f, 2000f, it, 15).span }
        val expected = listOf(22f, 33f, 48f, 72f, 104f)
        assertEquals(expected.size, spans.size)
        spans.forEachIndexed { index, span -> assertEquals(expected[index], span, 0.001f) }
    }

    @Test fun exaggerationChangesSpanWithoutClippingTheElevationRange() {
        val gentle = fitAxisTarget(100f, 120f, 2000f, FitAxisPreset.ROAD_AHEAD, 8)
        val normal = fitAxisTarget(100f, 120f, 2000f, FitAxisPreset.ROAD_AHEAD, 15)
        val exaggerated = fitAxisTarget(100f, 120f, 2000f, FitAxisPreset.ROAD_AHEAD, 40)
        assertTrue(gentle.span > normal.span)
        assertTrue(normal.span > exaggerated.span)
        for (axis in listOf(gentle, normal, exaggerated)) {
            assertTrue(axis.min < 100f)
            assertTrue(axis.min + axis.span > 120f)
        }
    }

    @Test fun automaticFitPlacesFlatTerrainLowerWithoutChangingItsScale() {
        val flat = automaticFitAxisTarget(100f, 100f, 3000f)
        assertEquals(72f, flat.span, 0.001f)
        assertEquals(0.4f, (100f - flat.min) / flat.span, 0.001f)
    }

    @Test fun automaticFitLimitsTheShiftToProtectMountainousTerrain() {
        val mountain = automaticFitAxisTarget(-30f, 170f, 1000f)
        assertEquals(240f, mountain.span, 0.001f)
        assertEquals(0.05f, (-30f - mountain.min) / mountain.span, 0.001f)
        assertTrue((mountain.min + mountain.span - 170f) / mountain.span >= 0.05f)
    }

    @Test fun automaticFitExpandsImmediatelyForNewPeaksAndValleys() {
        val current = automaticFitAxisTarget(100f, 110f, 1000f)
        val target = automaticFitAxisTarget(30f, 180f, 1000f)
        val next = advanceAutomaticFitAxis(current, target, 30f, 180f, 0.1f)
        assertTrue(next.min < 30f)
        assertTrue(next.min + next.span > 180f)
    }

    @Test fun automaticFitRecentresAndContractsGradually() {
        val current = FitAxisTarget(0f, 300f)
        val target = automaticFitAxisTarget(100f, 110f, 1000f)
        var next = advanceAutomaticFitAxis(current, target, 100f, 110f, 0.1f)
        assertTrue(next.span < current.span)
        assertTrue(next.span > target.span)
        assertTrue(next.min > current.min)
        repeat(200) { next = advanceAutomaticFitAxis(next, target, 100f, 110f, 0.1f) }
        assertEquals(target.min, next.min, 0.02f)
        assertEquals(target.span, next.span, 0.02f)
    }
}

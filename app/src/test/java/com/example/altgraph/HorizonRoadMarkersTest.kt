package com.example.altgraph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HorizonRoadMarkersTest {
    @Test fun veryShortProfileKeepsItsPositionWithoutAllocatingTheUnknownWindow() {
        val originalStart = -20000.4
        val window = compactHorizonWindow(originalStart, 4)
        assertTrue(window.sampleCount <= 6)
        assertEquals(-0.4, window.startIndex, 0.0001)
        val step = 0.01
        val originalOffset = 0.006
        val newOffset = originalOffset - window.trim * step
        val originalPosition = (1.0 - originalStart) * step - originalOffset
        val compactPosition = (1.0 - window.startIndex) * step - newOffset
        assertEquals(originalPosition, compactPosition, 0.000001)
    }

    @Test fun newIconsReplaceLegacyGuessOnlyOn3d() {
        assertFalse(showLegacyHorizonGuess(true, true, true))
        assertTrue(showLegacyHorizonGuess(true, true, false))
        assertTrue(showLegacyHorizonGuess(true, false, true))
        assertFalse(showLegacyHorizonGuess(false, false, true))
    }

    @Test fun shiftsWithRiderAndWindow() {
        val markers = horizonRoadMarkers(true, 450.0, 900.0, 200.0, 300.0, 1000.0)
        assertEquals(250.0, markers.guessWindowMeters!!, 0.001)
        assertEquals(150.0, markers.guessRiderMeters!!, 0.001)
        assertEquals(700.0, markers.endWindowMeters!!, 0.001)
        assertEquals(600.0, markers.endRiderMeters!!, 0.001)
        val panned = horizonRoadMarkers(true, 450.0, 900.0, 400.0, 300.0, 1000.0)
        assertEquals(500.0, panned.endWindowMeters!!, 0.001)
        assertEquals(600.0, panned.endRiderMeters!!, 0.001)
        assertEquals(150.0, panned.guessRiderMeters!!, 0.001)
    }

    @Test fun hidesDisabledPassedAndOutsideWindow() {
        val disabled = horizonRoadMarkers(false, 450.0, 900.0, 0.0, 100.0, 1000.0)
        assertNull(disabled.guessWindowMeters)
        assertNull(disabled.endWindowMeters)
        val passed = horizonRoadMarkers(true, 450.0, 900.0, 200.0, 500.0, 500.0)
        assertNull(passed.guessWindowMeters)
        assertNull(passed.endWindowMeters)
        assertNull(passed.endRiderMeters)
    }

    @Test fun absentGuessAndUnknownEndAreNotMarked() {
        val markers = horizonRoadMarkers(true, -1.0, null, 0.0, 0.0, 1000.0)
        assertNull(markers.guessWindowMeters)
        assertNull(markers.endWindowMeters)
    }

    @Test fun unreliableDistancesDoNotRemoveMarkers() {
        val markers = horizonRoadMarkers(true, 450.0, 900.0, 200.0, 300.0, 1000.0, false)
        assertEquals(250.0, markers.guessWindowMeters!!, 0.001)
        assertEquals(700.0, markers.endWindowMeters!!, 0.001)
        assertNull(markers.guessRiderMeters)
        assertNull(markers.endRiderMeters)
        assertTrue(horizonDistanceReliable(true, false, 15000))
        assertFalse(horizonDistanceReliable(true, false, 15001))
        assertFalse(horizonDistanceReliable(true, true, 0))
        assertFalse(horizonDistanceReliable(false, false, 0))
        assertFalse(horizonDistanceReliable(true, false, -1))
        assertTrue(horizonDistanceReliable(true, false, 0, 2.5))
        assertFalse(horizonDistanceReliable(true, false, 0, 2.6))
    }

    @Test fun profileRangesExcludeUnavailableSamples() {
        assertEquals(HorizonProfileRange(0.0, 700.0), horizonProfileRange(100.0, 900.0, 200.0, 1000.0))
        assertEquals(HorizonProfileRange(200.0, 500.0), horizonProfileRange(100.0, 900.0, -100.0, 500.0))
        assertEquals(HorizonProfileRange(50.0, 350.0), sampledHorizonProfileRange(110.0, 489.0, 100.0, 1000.0, 50.0))
        val short = sampledHorizonProfileRange(110.0, 130.0, 100.0, 1000.0, 50.0)
        assertEquals(short.start, short.end, 0.001)
        assertFalse(HorizonProfileRange(0.0, 700.0).containsSegment(650.0, 750.0))
    }
}

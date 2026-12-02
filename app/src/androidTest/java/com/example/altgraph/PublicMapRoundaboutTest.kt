package com.example.altgraph

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PublicMapRoundaboutTest {
    @Test fun predictsNearReportedRoundaboutUsingRealMap() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val map = File(context.getExternalFilesDir(null), "horizon-public-map-test-919b68ee.map")
        assumeTrue("Public replay map is not installed", map.isFile)
        val prefs = AppPreferences.getInstance(context)
        val oldLat = prefs.horizonLastLat
        val oldLng = prefs.horizonLastLng
        val reader = KarooMapReader(listOf(map))
        try {
            val point = GeoPoint(53.528632, -6.578748)
            assertTrue(reader.getRoadsNear(point, 250.0).isNotEmpty())
            val start = System.nanoTime()
            val predictor = RoadHorizonPredictor(context, reader).apply { ignoreMissingTerrain = true }
            val result = predictor.predictHorizon(point.lat, point.lng, 301.0, 300.0, 25.0, 1.7, 0, true)
            val elapsedSeconds = (System.nanoTime() - start) / 1e9
            assertNotNull(predictor.lastFail, result)
            assertTrue("Prediction took $elapsedSeconds seconds", elapsedSeconds < 15.0)
        } finally {
            reader.close()
            prefs.horizonLastLat = oldLat
            prefs.horizonLastLng = oldLng
        }
    }
}

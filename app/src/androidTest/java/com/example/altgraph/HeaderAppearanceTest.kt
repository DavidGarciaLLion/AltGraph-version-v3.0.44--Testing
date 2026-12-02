package com.example.altgraph

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HeaderAppearanceTest {
    private fun render(scheme: ProfileColorScheme, route: Boolean, speedKey: String,
        shading: Boolean = true, speed: Double = 7.8): Bitmap {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val prefs = AppPreferences.getInstance(context)
        val previousKeys = listOf(prefs.headerStat1, prefs.headerStat2, prefs.headerStat3)
        val previousNoRoute = (1..3).map { prefs.headerStatNoRoute(it) }
        val oldScheme = prefs.profileColorScheme
        val oldLight = prefs.chartLightBackground
        val oldUnits = prefs.useImperialUnits
        val oldShading = prefs.roadAheadStyleShading
        lateinit var bitmap: Bitmap
        try {
            val keys = listOf(AppPreferences.HEADER_STAT_CURRENT, AppPreferences.HEADER_STAT_MAX, speedKey)
            prefs.headerStat1 = keys[0]
            prefs.headerStat2 = keys[1]
            prefs.headerStat3 = keys[2]
            keys.forEachIndexed { index, key -> prefs.setHeaderStatNoRoute(index + 1, key) }
            prefs.profileColorScheme = scheme
            prefs.chartLightBackground = false
            prefs.useImperialUnits = false
            prefs.roadAheadStyleShading = shading
            FontHelper.init(context)
            instrumentation.runOnMainSync {
                val view = Altimetria3DView(context).apply {
                    hasLoadedRoute = route
                    isHorizonProfile = !route
                    currentSpeedMs = speed
                    headerSensors = HeaderSensors(karooSpeed = speed)
                    showGearBadge = false
                    gearWallEnabled = false
                    update3DData(
                        blocks = List(4) { 8f },
                        elevation = 100.0,
                        maxElev = 200.0,
                        grade = 2.0,
                        visibleMaxGrade = 8.0,
                        remainingDist = 0.0,
                        fontFamilyKey = "landasans",
                        lookaheadMeters = 1000,
                        showCotas = false,
                        showRamps = false,
                        showHairpins = false,
                        showPois = false,
                        showZoomControls = false,
                        showRouteName = false,
                        showHeaderStats = true,
                        showGradeStats = true,
                        panButtonsPosition = "none"
                    )
                }
                view.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, 480, 400)
                bitmap = Bitmap.createBitmap(480, 400, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
            }
        } finally {
            prefs.headerStat1 = previousKeys[0]
            prefs.headerStat2 = previousKeys[1]
            prefs.headerStat3 = previousKeys[2]
            previousNoRoute.forEachIndexed { index, key -> prefs.setHeaderStatNoRoute(index + 1, key) }
            prefs.profileColorScheme = oldScheme
            prefs.chartLightBackground = oldLight
            prefs.useImperialUnits = oldUnits
            prefs.roadAheadStyleShading = oldShading
        }
        return bitmap
    }

    private fun pixels(bitmap: Bitmap, fromX: Int, toX: Int, color: Int): Int =
        (60 until 110).sumOf { y -> (fromX until toX).count { x -> bitmap.getPixel(x, y) == color } }

    @Test fun currentAndMaxUseTheSameUnoutlinedColorsInBothSchemesAndModes() {
        for (scheme in ProfileColorScheme.entries) for (route in listOf(false, true)) {
            val image = render(scheme, route, AppPreferences.HEADER_STAT_KAROO_SPEED)
            assertTrue("Current gradient must be dark green", pixels(image, 20, 160, Color.rgb(56, 142, 60)) > 20)
            assertTrue("Max gradient must be dark orange", pixels(image, 165, 310, Color.rgb(230, 81, 0)) > 20)
            assertTrue("Current gradient must not have a white border", pixels(image, 20, 160, Color.WHITE) == 0)
            assertTrue("Max gradient must not have a white border", pixels(image, 165, 310, Color.WHITE) == 0)
        }
        for (route in listOf(false, true)) {
            val on = render(ProfileColorScheme.WAHOO, route, AppPreferences.HEADER_STAT_KAROO_SPEED, shading = true)
            val off = render(ProfileColorScheme.WAHOO, route, AppPreferences.HEADER_STAT_KAROO_SPEED, shading = false)
            assertTrue("Header changes must not depend on shading",
                (0 until 110).all { y -> (0 until 480).all { x -> on.getPixel(x, y) == off.getPixel(x, y) } })
        }
    }

    @Test fun karooSpeedIsBolderAndLargerThanTheEquivalentOrdinarySpeed() {
        val karoo = render(ProfileColorScheme.ALTGRAPH, true, AppPreferences.HEADER_STAT_KAROO_SPEED)
        val ordinary = render(ProfileColorScheme.ALTGRAPH, true, AppPreferences.HEADER_STAT_SPEED)
        val karooInk = pixels(karoo, 320, 460, Color.WHITE)
        val ordinaryInk = pixels(ordinary, 320, 460, Color.WHITE)
        assertTrue("Karoo values should be visibly bolder and larger: $karooInk vs $ordinaryInk",
            karooInk > ordinaryInk * 1.15)
    }
}

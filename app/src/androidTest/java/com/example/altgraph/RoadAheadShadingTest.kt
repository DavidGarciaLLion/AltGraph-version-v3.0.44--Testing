package com.example.altgraph

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoadAheadShadingTest {
    private fun render(
        enabled: Boolean, horizon: Boolean = true, route: Boolean = false,
        guess: Double? = null, light: Boolean = false, labels: Boolean = false,
        rider: Float = 0.25f, poster: Boolean = false, beacon: Boolean = true,
        style: AltimetriaStyle = AltimetriaStyle.CLASSIC
    ): Bitmap {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val prefs = AppPreferences.getInstance(instrumentation.targetContext)
        val oldEnabled = prefs.roadAheadStyleShading
        val oldLight = prefs.chartLightBackground
        val oldStyle = prefs.chartLightStyle
        lateinit var bitmap: Bitmap
        try {
            prefs.roadAheadStyleShading = enabled
            prefs.chartLightBackground = light
            prefs.chartLightStyle = if (poster) "poster" else "classic"
            instrumentation.runOnMainSync {
                val view = Altimetria3DView(instrumentation.targetContext).apply {
                    isHorizonProfile = horizon
                    hasLoadedRoute = route
                    horizonGuessWindowMeters = guess
                    horizonProfileRange = if (horizon && !route) HorizonProfileRange(0.0, 1000.0) else null
                    flatProfile = false
                    showGearBadge = false
                    gearWallEnabled = false
                    update3DData(
                        blocks = List(4) { 8f },
                        elevation = 100.0,
                        maxElev = 200.0,
                        grade = 8.0,
                        remainingDist = 0.0,
                        lookaheadMeters = 1000,
                        showCotas = false,
                        showRamps = false,
                        showMaxGrade = false,
                        showHairpins = false,
                        showPois = false,
                        showZoomControls = false,
                        riderProgress = rider,
                        subBlocks = List(4) { 8f },
                        subBlockSizeMeters = 250.0,
                        majorBlockSizeMeters = 250.0,
                        profileElevations = List(5) { 100f + 20f * it },
                        showBlockPercentages = labels,
                        altimetriaStyle = style,
                        showHeaderStats = false,
                        showRouteName = false,
                        showGradeStats = false,
                        panButtonsPosition = "none",
                        showRiderBeacon = beacon
                    )
                }
                view.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, 480, 400)
                bitmap = Bitmap.createBitmap(480, 400, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
            }
        } finally {
            prefs.roadAheadStyleShading = oldEnabled
            prefs.chartLightBackground = oldLight
            prefs.chartLightStyle = oldStyle
        }
        return bitmap
    }

    private fun equalPixels(a: Bitmap, b: Bitmap, fromX: Int = 0, toX: Int = a.width,
        fromY: Int = 0, toY: Int = a.height): Boolean =
        (fromY until toY).all { y -> (fromX until toX).all { x -> a.getPixel(x, y) == b.getPixel(x, y) } }

    @Test fun switchOffAndOtherStylesPreserveExistingDrawing() {
        assertTrue(equalPixels(render(false, horizon = true, guess = 600.0),
            render(false, horizon = true)))
        for (route in listOf(false, true)) {
            assertTrue("Other styles must not use Classic shading",
                equalPixels(render(false, route = route, style = AltimetriaStyle.GLOBAL_ISOMETRIC),
                    render(true, route = route, style = AltimetriaStyle.GLOBAL_ISOMETRIC)))
        }
    }

    @Test fun riddenShadingWorksWithAndWithoutARoute() {
        for ((horizon, route) in listOf(false to true, false to false, true to false)) {
            for (light in listOf(false, true)) {
                val shaded = render(true, horizon = horizon, route = route, light = light)
                val shadedLabels = render(true, horizon = horizon, route = route, light = light, labels = true)
                val original = render(false, horizon = horizon, route = route, light = light)
                assertTrue("Ridden labels must disappear in both route modes",
                    equalPixels(shaded, shadedLabels, 0, 115))
                assertTrue("The road ahead must be unchanged without a guess",
                    equalPixels(shaded, original, 145, 460, 240, 280))
                assertFalse("The ridden face must change when shading is enabled",
                    equalPixels(shaded, original, 20, 100, 240, 280))
                assertTrue("An overlapping label must be hidden in both route modes",
                    equalPixels(render(true, horizon = horizon, route = route, light = light, rider = 0.125f),
                        render(true, horizon = horizon, route = route, light = light, rider = 0.125f, labels = true),
                        0, 110))
            }
        }
        assertTrue("Loaded routes must not display horizon guess shading",
            equalPixels(render(true, horizon = false, route = true),
                render(true, horizon = true, route = true, guess = 600.0)))
    }

    @Test fun riddenFaceIsGreyAndHasNoPercentageLabels() {
        val noLabels = render(true)
        val labels = render(true, labels = true)
        var grey = 0
        for (y in 0 until 400) for (x in 0 until 115) {
            if (noLabels.getPixel(x, y) == Color.rgb(38, 43, 48)) grey++
            assertEquals("Ridden labels must not be drawn", noLabels.getPixel(x, y), labels.getPixel(x, y))
        }
        assertTrue("The ridden face must contain solid grey", grey > 500)
        assertTrue("Ahead must be unchanged without a guess",
            equalPixels(render(false), noLabels, 145, 460, 240, 280))
        for (light in listOf(false, true)) {
            assertTrue("A label straddling the rider must be completely hidden (light=$light)",
                equalPixels(render(true, rider = 0.125f, light = light),
                    render(true, rider = 0.125f, light = light, labels = true), 0, 110))
        }
    }

    @Test fun guessedFaceIsDimmedAndSplitInsideBlock() {
        for ((light, poster) in listOf(false to false, true to false, true to true)) {
            val full = render(true, light = light, poster = poster)
            val guess = render(true, guess = 600.0, light = light, poster = poster)
            assertTrue("Before the guess must be unchanged", equalPixels(full, guess, 145, 270, 240, 280))
            var matching = 0
            for (y in 210 until 280) for (x in 320 until 450) {
                if (poster && (-1..1).any { dy -> (-1..1).any { dx ->
                        val c = full.getPixel(x + dx, y + dy)
                        Color.red(c) > 2 || Color.green(c) > 2 || Color.blue(c) > 2
                    } }) continue
                val a = full.getPixel(x, y)
                val b = guess.getPixel(x, y)
                fun expected(v: Int) = if (light) (v + 255) / 2 else v / 2
                val tolerance = if (light) 2 else 1
                assertTrue("Red at $x,$y (light=$light, poster=$poster): $a -> $b", kotlin.math.abs(Color.red(b) - expected(Color.red(a))) <= tolerance)
                assertTrue("Green at $x,$y (light=$light, poster=$poster): $a -> $b", kotlin.math.abs(Color.green(b) - expected(Color.green(a))) <= tolerance)
                assertTrue("Blue at $x,$y (light=$light, poster=$poster): $a -> $b", kotlin.math.abs(Color.blue(b) - expected(Color.blue(a))) <= tolerance)
                matching++
            }
            assertTrue("Enough face interior must be checked", matching > if (poster) 500 else 9000)
        }
        assertTrue("A guess behind the rider must dim from the rider",
            equalPixels(render(true, guess = 0.0), render(true, guess = -20.0)))
    }

    @Test fun guessAddsTickAndDimsPercentageText() {
        val full = render(true, labels = true)
        val fullNoLabels = render(true)
        val guessed = render(true, guess = 600.0, labels = true)
        val guessedNoLabels = render(true, guess = 600.0)
        var dimmedText = 0
        for (y in 40 until 300) for (x in 330 until 455) {
            val a = full.getPixel(x, y)
            val b = guessed.getPixel(x, y)
            if (a != fullNoLabels.getPixel(x, y) && b != guessedNoLabels.getPixel(x, y) &&
                Color.red(a) > 200 && Color.green(a) > 200 && Color.blue(a) > 200 &&
                kotlin.math.abs(Color.red(b) - Color.red(a) / 2) <= 2 &&
                kotlin.math.abs(Color.green(b) - Color.green(a) / 2) <= 2 &&
                kotlin.math.abs(Color.blue(b) - Color.blue(a) / 2) <= 2) {
                dimmedText++
            }
        }
        assertTrue("Guess labels must use dimmed text", dimmedText > 5)
        var tickPixels = 0
        for (y in 80 until 230) for (x in 286..291) {
            if (guessedNoLabels.getPixel(x, y) == Color.WHITE &&
                fullNoLabels.getPixel(x, y) != Color.WHITE) tickPixels++
        }
        assertTrue("A white tick must mark the guess", tickPixels > 5)
    }

    @Test fun beaconCanBeReplacedByAWhiteDotOnTheProfile() {
        for (route in listOf(false, true)) {
            val beacon = render(true, horizon = !route, route = route)
            val dot = render(true, horizon = !route, route = route, beacon = false)
            assertTrue("Disabling the beacon must not change the road ahead",
                equalPixels(beacon, dot, 170, 470))
            val dotCenter = (100 until 320).any { y -> (80 until 160).any { x ->
                dot.getPixel(x, y) == Color.WHITE &&
                    dot.getPixel(x - 2, y) == Color.WHITE && dot.getPixel(x + 2, y) == Color.WHITE &&
                    dot.getPixel(x, y - 2) == Color.WHITE && dot.getPixel(x, y + 2) == Color.WHITE &&
                    beacon.getPixel(x, y) != Color.WHITE
            } }
            assertTrue("A small white dot must replace the pin at the rider", dotCenter)
            val cyan = Color.rgb(56, 189, 248)
            assertTrue("The original beacon and stem remain available",
                (100 until 320).sumOf { y -> (80 until 160).count { x -> beacon.getPixel(x, y) == cyan } } > 10)
            assertEquals("The dot must not retain the cyan pin or stem", 0,
                (100 until 320).sumOf { y -> (80 until 160).count { x -> dot.getPixel(x, y) == cyan } })
        }
        val globalBeacon = render(true, style = AltimetriaStyle.GLOBAL_ISOMETRIC)
        val globalDot = render(true, beacon = false, style = AltimetriaStyle.GLOBAL_ISOMETRIC)
        val addedWhite = (0 until 400).sumOf { y -> (0 until 480).count { x ->
            globalDot.getPixel(x, y) == Color.WHITE && globalBeacon.getPixel(x, y) != Color.WHITE
        } }
        assertTrue("Global 3D must also replace the beacon with a white dot", addedWhite > 5)
        val lightDot = render(true, light = true, beacon = false)
        val outlinedWhiteDot = (100 until 320).any { y -> (80 until 160).any { x ->
            lightDot.getPixel(x, y) == Color.WHITE && lightDot.getPixel(x + 6, y) == Color.BLACK
        } }
        assertTrue("The white dot needs a dark edge on the light theme", outlinedWhiteDot)
    }

    private fun marker(enabled: Boolean, route: Boolean, imperial: Boolean, end: Boolean,
        uncertain: Boolean, distance: Double, x: Float = 240f): Bitmap {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val prefs = AppPreferences.getInstance(instrumentation.targetContext)
        val oldEnabled = prefs.roadAheadStyleShading
        val oldUnits = prefs.useImperialUnits
        lateinit var bitmap: Bitmap
        try {
            prefs.roadAheadStyleShading = enabled
            prefs.useImperialUnits = imperial
            instrumentation.runOnMainSync {
                val view = Altimetria3DView(instrumentation.targetContext).apply {
                    isHorizonProfile = true
                    hasLoadedRoute = route
                }
                bitmap = Bitmap.createBitmap(480, 400, Bitmap.Config.ARGB_8888)
                val method = Altimetria3DView::class.java.getDeclaredMethod(
                    "drawHorizonMarker", Canvas::class.java, Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType, Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType, Boolean::class.javaPrimitiveType,
                    Double::class.javaObjectType, Boolean::class.javaPrimitiveType)
                method.isAccessible = true
                method.invoke(view, Canvas(bitmap), x, 260f, 480f, 400f, end, distance, uncertain)
            }
        } finally {
            prefs.roadAheadStyleShading = oldEnabled
            prefs.useImperialUnits = oldUnits
        }
        return bitmap
    }

    @Test fun compactMarkerDistancesHaveCenteredNumbersAndRaisedUnits() {
        val compact = marker(true, false, false, false, false, 350.0)
        val old = marker(false, false, false, false, false, 350.0)
        val paint = Paint().apply { textSize = 28f * 0.85f; typeface = Typeface.DEFAULT_BOLD }
        val split = (240f + paint.measureText("350") / 2f + 1f).toInt()
        fun whitePixels(bitmap: Bitmap, fromX: Int, toX: Int): List<Pair<Int, Int>> =
            (160 until 214).flatMap { y -> (fromX until toX).mapNotNull { x ->
                val c = bitmap.getPixel(x, y)
                if (Color.alpha(c) > 200 && Color.red(c) > 200 && Color.green(c) > 200 && Color.blue(c) > 200) x to y else null
            } }
        val number = whitePixels(compact, 180, split)
        val unit = whitePixels(compact, split, 320)
        val previous = whitePixels(old, 170, 310)
        assertTrue("Number and unit must both be visible", number.isNotEmpty() && unit.isNotEmpty())
        val center = (number.minOf { it.first } + number.maxOf { it.first }) / 2f
        assertTrue("Number must be centred over the badge: $center", kotlin.math.abs(center - 240f) <= 2f)
        val numberHeight = number.maxOf { it.second } - number.minOf { it.second } + 1
        val unitHeight = unit.maxOf { it.second } - unit.minOf { it.second } + 1
        val oldHeight = previous.maxOf { it.second } - previous.minOf { it.second } + 1
        assertTrue("Number must be smaller than before", numberHeight.toFloat() / oldHeight in 0.75f..0.90f)
        assertTrue("Unit must be smaller and raised", unitHeight < numberHeight * 0.8f &&
            unit.maxOf { it.second } < number.maxOf { it.second })
        for ((imperial, distance) in listOf(false to 350.0, false to 2500.0, true to 350.0, true to 2500.0)) {
            for ((end, uncertain) in listOf(false to false, true to false, true to true)) {
                for (x in listOf(1f, 240f, 479f)) {
                    val image = marker(true, false, imperial, end, uncertain, distance, x)
                    assertTrue("Distance label must fit for marker at $x", whitePixels(image, 0, 480).size > 15)
                }
                assertTrue("Route mode must retain the old marker",
                    equalPixels(marker(false, true, imperial, end, uncertain, distance),
                        marker(true, true, imperial, end, uncertain, distance)))
            }
        }
    }

}

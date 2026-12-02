package com.example.altgraph

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UnknownProfileLineTest {
    private fun render(range: HorizonProfileRange, style: AltimetriaStyle): Bitmap {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var bitmap: Bitmap
        instrumentation.runOnMainSync {
            val view = Altimetria3DView(instrumentation.targetContext).apply {
                horizonProfileRange = range
                flatProfile = true
                showGearBadge = false
                gearWallEnabled = false
                update3DData(
                    blocks = List(20) { 1f },
                    elevation = 100.0,
                    maxElev = 200.0,
                    grade = 0.0,
                    remainingDist = 0.0,
                    lookaheadMeters = 1000,
                    showCotas = false,
                    showRamps = false,
                    showMaxGrade = false,
                    showHairpins = false,
                    showPois = false,
                    showZoomControls = false,
                    riderProgress = -1f,
                    subBlocks = List(20) { 1f },
                    subBlockSizeMeters = 50.0,
                    majorBlockSizeMeters = 100.0,
                    profileElevations = List(21) { 100f + it * 0.5f },
                    showBlockPercentages = false,
                    altimetriaStyle = style,
                    showHeaderStats = false,
                    showRouteName = false,
                    showGradeStats = false,
                    panButtonsPosition = "none"
                )
            }
            view.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, 480, 400)
            bitmap = Bitmap.createBitmap(480, 400, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
        }
        return bitmap
    }

    @Test fun emptyProfileDoesNotInventAContinuation() {
        for (style in listOf(AltimetriaStyle.CLASSIC, AltimetriaStyle.GLOBAL_ISOMETRIC)) {
            val bitmap = render(HorizonProfileRange(0.0, 0.0), style)
            val y = (400 * 0.68f).toInt()
            val line = (25 until 460).map { x ->
                val color = bitmap.getPixel(x, y)
                Color.red(color) in 130..180 && Color.green(color) in 140..190 && Color.blue(color) in 150..200
            }
            assertEquals("$style should not draw a line without a known profile", 0, line.count { it })
        }
    }

    @Test fun partialProfileShowsDashesWhileCompleteProfileDoesNot() {
        fun maximumGreyPixelsOnRow(bitmap: Bitmap): Int =
            (40 until 360).maxOf { y ->
                (300 until 470).count { x -> bitmap.getPixel(x, y) == Color.rgb(156, 163, 175) }
            }
        for (style in listOf(AltimetriaStyle.CLASSIC, AltimetriaStyle.GLOBAL_ISOMETRIC)) {
            val partial = maximumGreyPixelsOnRow(render(HorizonProfileRange(0.0, 400.0), style))
            val full = maximumGreyPixelsOnRow(render(HorizonProfileRange(0.0, 1000.0), style))
            assertTrue("$style should continue the partial profile with grey dashes: $partial", partial > 20)
            assertEquals("$style should not show a dashed continuation for a complete profile", 0, full)
        }
    }
}

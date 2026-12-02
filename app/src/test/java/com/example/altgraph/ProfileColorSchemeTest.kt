package com.example.altgraph

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileColorSchemeTest {
    @Test fun roundingBlockGradesIsSymmetricAndPreservesLegacyFormattingWhenOff() {
        val cases = listOf(4.4f to "4%", 4.5f to "5%", -4.4f to "-4%",
            -4.5f to "-5%", -0.3f to "0%", -0.5f to "-1%", 0.5f to "1%")
        cases.forEach { (grade, expected) ->
            assertEquals(expected, formatBlockGrade(grade, rounded = true, wide = true))
            assertEquals(expected, formatBlockGrade(grade, rounded = true, wide = false))
        }
        assertEquals("%.1f%%".format(4.4f), formatBlockGrade(4.4f, rounded = false, wide = true))
        assertEquals("%.0f%%".format(4.4f), formatBlockGrade(4.4f, rounded = false, wide = false))
        assertEquals("%.0f%%".format(4.1f), formatBlockGrade(4.1f, rounded = false, wide = true))
    }

    @Test fun wahooUsesTheAgreedGradeBands() {
        val cases = listOf(
            -10.0 to "#46505C", -5.0 to "#46505C",
            -4.99 to "#697783", -0.01 to "#697783",
            0.0 to "#87C69B", 1.99 to "#87C69B",
            2.0 to "#1A8C3A", 3.99 to "#1A8C3A",
            4.0 to "#FEFF00", 7.99 to "#FEFF00",
            8.0 to "#FF5501", 11.99 to "#FF5501",
            12.0 to "#AA0200", 19.99 to "#AA0200",
            20.0 to "#540000", 25.0 to "#540000"
        )
        cases.forEach { (grade, color) ->
            assertEquals("grade $grade", color, GradeColorScale.getColorHex(grade, ProfileColorScheme.WAHOO))
        }
    }

    @Test fun altgraphRemainsTheDefaultAndUsesItsExistingBands() {
        assertEquals(ProfileColorScheme.ALTGRAPH, ProfileColorScheme.fromKey(null))
        assertEquals(ProfileColorScheme.WAHOO, ProfileColorScheme.fromKey("wahoo"))
        assertEquals("#0072CE", GradeColorScale.getColorHex(-2.0))
        assertEquals("#388E3C", GradeColorScale.getColorHex(2.0, ProfileColorScheme.ALTGRAPH))
        assertEquals("#FBC02D", GradeColorScale.getColorHex(3.0))
        assertEquals("#B71C1C", GradeColorScale.getColorHex(17.0))
        assertEquals("#000000", GradeColorScale.getColorHex(17.01))
    }

    @Test fun headerGradientColorsFollowSelectedScheme() {
        val grades = listOf(-10.0, -5.0, -4.99, -0.01, 0.0, 1.99, 2.0, 3.99,
            4.0, 7.99, 8.0, 11.99, 12.0, 17.0, 19.99, 20.0, 25.0)
        grades.forEach { grade ->
            assertEquals(GradeColorScale.getColorHex(grade, ProfileColorScheme.WAHOO),
                GradeColorScale.getTelemetryColorHex(grade, ProfileColorScheme.WAHOO))
        }
        assertEquals("#B71C1C", GradeColorScale.getTelemetryColorHex(17.0, ProfileColorScheme.ALTGRAPH))
        assertEquals("#FFFFFF", GradeColorScale.getTelemetryColorHex(17.01, ProfileColorScheme.ALTGRAPH))
        assertEquals("#0072CE", GradeColorScale.getTelemetryColorHex(-2.0, ProfileColorScheme.ALTGRAPH))
    }

    @Test fun currentAndMaxHeadersUseTheApprovedBands() {
        val cases = listOf(
            -20.0 to "#004B87", -0.01 to "#004B87",
            0.0 to "#388E3C", 2.99 to "#388E3C",
            3.0 to "#B58900", 4.99 to "#B58900",
            5.0 to "#E65100", 9.99 to "#E65100",
            10.0 to "#B71C1C", 17.0 to "#B71C1C",
            17.01 to "#FFFFFF"
        )
        cases.forEach { (grade, color) ->
            assertEquals("grade $grade", color, GradeColorScale.getCurrentMaxHeaderColorHex(grade))
        }
    }
}

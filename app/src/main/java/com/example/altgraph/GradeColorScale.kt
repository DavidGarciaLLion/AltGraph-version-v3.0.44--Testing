package com.example.altgraph

import android.graphics.Color
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

internal fun formatBlockGrade(grade: Float, rounded: Boolean, wide: Boolean): String {
    if (rounded) {
        val magnitude = floor(abs(grade).toDouble() + 0.5).toInt()
        val value = if (grade < 0f) -magnitude else magnitude
        return "$value%"
    }
    return if (wide && abs(grade - grade.roundToInt()) >= 0.15f) "%.1f%%".format(grade)
        else "%.0f%%".format(grade)
}

enum class ProfileColorScheme(val key: String) {
    ALTGRAPH("altgraph"),
    WAHOO("wahoo");

    companion object {
        fun fromKey(key: String?): ProfileColorScheme = entries.find { it.key == key } ?: ALTGRAPH
    }
}

object GradeColorScale {

    /**
     * Obtiene el código hexadecimal del color según la pendiente:
     * - < 0%: Gris claro tirando a blanco
     * - 0% a 3%: Verde
     * - 3% a 5%: Amarillo
     * - 5% a 8%: Naranja
     * - 8% a 10%: Marrón oscuro
     * - 10% a 13%: Rojo
     * - 13% a 17%: Granate
     * - > 17%: Negro
     */
    fun getColorHex(grade: Double, scheme: ProfileColorScheme = ProfileColorScheme.ALTGRAPH): String {
        if (scheme == ProfileColorScheme.WAHOO) {
            return when {
                grade <= -5.0 -> "#46505C"
                grade < 0.0 -> "#697783"
                grade < 2.0 -> "#87C69B"
                grade < 4.0 -> "#1A8C3A"
                grade < 8.0 -> "#FEFF00"
                grade < 12.0 -> "#FF5501"
                grade < 20.0 -> "#AA0200"
                else -> "#540000"
            }
        }
        return when {
            grade <= -10.0 -> "#041E42" // Descenso pronunciado (Azul marino muy oscuro)
            grade <= -5.0 -> "#004B87" // Descenso medio (Azul oscuro)
            grade <= -2.0 -> "#0072CE" // Descenso suave (Azul medio)
            grade < 0.0 -> "#41B6E6" // Falso llano bajada (Azul claro celeste)
            grade < 3.0 -> "#388E3C" // Verde bosque intenso (sin ser flúor)
            grade < 5.0 -> "#FBC02D" // Amarillo fuerte
            grade < 8.0 -> "#F57C00" // Naranja intenso
            grade < 10.0 -> "#E65100" // Naranja oscuro / teja
            grade < 13.0 -> "#D32F2F" // Rojo intenso
            grade <= 17.0 -> "#B71C1C" // Granate rojo oscuro
            else -> "#000000"        // Negro (> 17%)
        }
    }

    /**
     * Color scale specifically for climbs (White to Intense Red).
     * Descents remain blue.
     */
    fun getClimbColorHex(grade: Double): String {
        return when {
            grade <= -10.0 -> "#041E42" // Descenso pronunciado
            grade <= -5.0 -> "#004B87" // Descenso medio
            grade <= -2.0 -> "#0072CE" // Descenso suave
            grade < 0.0 -> "#41B6E6" // Falso llano bajada
            grade < 3.0 -> "#FFFFFF" // Blanco llano
            grade < 5.0 -> "#FEF08A" // Amarillo muy pálido
            grade < 8.0 -> "#FACC15" // Amarillo fuerte
            grade < 10.0 -> "#FB923C" // Naranja
            grade < 13.0 -> "#EA580C" // Naranja oscuro / Rojo claro
            grade <= 17.0 -> "#DC2626" // Rojo intenso
            else -> "#7F1D1D"        // Rojo muy oscuro / Granate oscuro (> 17%)
        }
    }

    /**
     * Color para telemetría de texto sobre fondo oscuro (evita texto negro sobre fondo negro)
     */
    internal fun getTelemetryColorHex(grade: Double, scheme: ProfileColorScheme): String =
        if (scheme == ProfileColorScheme.ALTGRAPH && grade > 17.0) "#FFFFFF"
        else getColorHex(grade, scheme)

    internal fun getCurrentMaxHeaderColorHex(grade: Double): String = when {
        grade < 0.0 -> "#004B87"
        grade < 3.0 -> "#388E3C"
        grade < 5.0 -> "#B58900"
        grade < 10.0 -> "#E65100"
        grade <= 17.0 -> "#B71C1C"
        else -> "#FFFFFF"
    }

    fun getTelemetryColor(grade: Double, scheme: ProfileColorScheme = ProfileColorScheme.ALTGRAPH): Int =
        Color.parseColor(getTelemetryColorHex(grade, scheme))
}

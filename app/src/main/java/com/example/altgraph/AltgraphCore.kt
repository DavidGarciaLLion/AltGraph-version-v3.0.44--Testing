package com.example.altgraph

import android.content.Context
import android.util.Log
import io.hammerhead.karooext.models.DataType
import kotlin.math.roundToInt

data class HeaderSensors(
    val power: Double? = null,
    val heartRate: Double? = null,
    val cadence: Double? = null,
    val karooAscent: Double? = null,
    val karooGrade: Double? = null,
    val normalizedPower: Double? = null,
    val karooElevation: Double? = null,
    val karooSpeed: Double? = null,
    val karooDistance: Double? = null,
    val powerToWeight: Double? = null,
    val averagePower: Double? = null,
    val heartRateZone: Int? = null
)

internal fun heartRateZoneColor(heartRate: Double?, zone: Int?): Int? {
    if (heartRate == null) return null
    return when (zone) {
        1 -> 0xFF7CF0B0.toInt()
        2 -> 0xFF43B97F.toInt()
        3 -> 0xFFF6DF3F.toInt()
        4 -> 0xFFEE8B62.toInt()
        5 -> 0xFFD62828.toInt()
        else -> null
    }
}

internal fun formatHeaderSensor(value: Double?, unit: String): String =
    value?.let { "${it.roundToInt()} $unit" } ?: "--"

internal fun formatPowerToWeight(value: Double?): String =
    value?.let { "%.2f W/kg".format(it) } ?: "--"

internal fun usesHeaderSensorData(keys: List<String>): Boolean =
    keys.any { it in AppPreferences.SENSOR_HEADER_STAT_KEYS }

/** Foto inmutable del estado compartido; las vistas la leen sin tocar el calculador. */
data class Snapshot(
    val strategy: StrategyData,
    val currentElevation: Double,
    val instantBarometricGrade: Double,
    // ELEVATION_GRADE tal cual llega del stream (instantBarometricGrade lo mezcla además con la EMA de elevación)
    val rawGrade: Double,
    val currentHeading: Double,
    val currentSpeed: Double,
    val rideAverageSpeed: Double,
    val currentRouteDistance: Double,
    val routeTotalLength: Double,
    val isNavigatingRoute: Boolean,
    val zoneColor: String,
    val routeClimbs: List<RouteClimb>,
    // Hueco con el fantasma de KGhost (null si KGhost no publica)
    val ghostGap: GhostGap? = null,
    // El Ghost ya cruzó la meta (ghostGap pasa a null)
    val ghostFinished: Boolean = false,
    // W'bal: batería anaeróbica actual (julios). Null si no hay potenciómetro o FTP=0.
    val wbal: Double? = null,
    // Distancia desde posición actual (metros) donde W'bal llega a 0 al ritmo actual. Null = no aplica.
    val wbalFailureMeters: Double? = null,
    // Hay ruta cargada (trazado o perfil), no solo "navegando"
    val hasRoute: Boolean = false,
    val rideDistanceM: Double = 0.0,
    val rideAscentM: Double = 0.0,
    val headerSensors: HeaderSensors = HeaderSensors()
)

/**
 * Lógica pura (sin hilos ni Karoo). Sin sincronización interna: quien la usa
 * garantiza que siempre se llama desde el mismo hilo.
 */
class AltgraphCore(val calculator: AltimetriaStrategyCalculator = AltimetriaStrategyCalculator()) {

    private var headerSensors = HeaderSensors()

    fun updateHeaderSensor(type: String, values: Map<String, Double>) {
        val raw = when (type) {
            DataType.Type.POWER -> values[DataType.Field.SINGLE]
            DataType.Type.HEART_RATE -> values[DataType.Field.HEART_RATE] ?: values[DataType.Field.SINGLE]
            DataType.Type.HR_ZONE -> values[DataType.Field.HR_ZONE] ?: values[DataType.Field.SINGLE]
            DataType.Type.CADENCE -> values[DataType.Field.CADENCE] ?: values[DataType.Field.SINGLE]
            DataType.Type.ELEVATION_GAIN -> values[DataType.Field.ELEVATION_GAIN] ?: values[DataType.Field.SINGLE]
            DataType.Type.ELEVATION_GRADE -> values[DataType.Field.ELEVATION_GRADE] ?: values[DataType.Field.SINGLE]
            DataType.Type.NORMALIZED_POWER -> values[DataType.Field.NORMALIZED_POWER] ?: values[DataType.Field.SINGLE]
            DataType.Type.PRESSURE_ELEVATION_CORRECTION -> values[DataType.Field.PRESSURE_ELEVATION] ?: values[DataType.Field.SINGLE]
            DataType.Type.SPEED -> values[DataType.Field.SPEED] ?: values[DataType.Field.SINGLE]
            DataType.Type.DISTANCE -> values[DataType.Field.DISTANCE] ?: values[DataType.Field.SINGLE]
            DataType.Type.POWER_TO_WEIGHT -> values[DataType.Field.POWER_TO_WEIGHT] ?: values[DataType.Field.SINGLE]
            DataType.Type.AVERAGE_POWER -> values[DataType.Field.AVERAGE_POWER] ?: values[DataType.Field.SINGLE]
            else -> return
        }
        val allowNegative = type == DataType.Type.ELEVATION_GRADE || type == DataType.Type.PRESSURE_ELEVATION_CORRECTION
        val valid = raw?.takeIf { it.isFinite() && (allowNegative || it >= 0.0) }
        if (raw != null && valid == null) Log.w("AltgraphCore", "Invalid sensor value for $type: $raw")
        headerSensors = when (type) {
            DataType.Type.POWER -> headerSensors.copy(power = valid)
            DataType.Type.HEART_RATE -> headerSensors.copy(heartRate = valid?.takeIf { it > 0.0 })
            DataType.Type.HR_ZONE -> headerSensors.copy(
                heartRateZone = valid?.takeIf { it in 1.0..5.0 }?.roundToInt()
            )
            DataType.Type.CADENCE -> headerSensors.copy(cadence = valid)
            DataType.Type.ELEVATION_GAIN -> headerSensors.copy(karooAscent = valid)
            DataType.Type.ELEVATION_GRADE -> headerSensors.copy(karooGrade = valid)
            DataType.Type.NORMALIZED_POWER -> headerSensors.copy(normalizedPower = valid)
            DataType.Type.PRESSURE_ELEVATION_CORRECTION -> headerSensors.copy(karooElevation = valid)
            DataType.Type.SPEED -> headerSensors.copy(karooSpeed = valid)
            DataType.Type.DISTANCE -> headerSensors.copy(karooDistance = valid)
            DataType.Type.POWER_TO_WEIGHT -> headerSensors.copy(powerToWeight = valid)
            DataType.Type.AVERAGE_POWER -> headerSensors.copy(averagePower = valid)
            else -> headerSensors
        }
    }

    fun clearHeaderSensor(type: String) {
        headerSensors = when (type) {
            DataType.Type.POWER -> headerSensors.copy(power = null)
            DataType.Type.HEART_RATE -> headerSensors.copy(heartRate = null)
            DataType.Type.HR_ZONE -> headerSensors.copy(heartRateZone = null)
            DataType.Type.CADENCE -> headerSensors.copy(cadence = null)
            DataType.Type.ELEVATION_GAIN -> headerSensors.copy(karooAscent = null)
            DataType.Type.ELEVATION_GRADE -> headerSensors.copy(karooGrade = null)
            DataType.Type.NORMALIZED_POWER -> headerSensors.copy(normalizedPower = null)
            DataType.Type.PRESSURE_ELEVATION_CORRECTION -> headerSensors.copy(karooElevation = null)
            DataType.Type.SPEED -> headerSensors.copy(karooSpeed = null)
            DataType.Type.DISTANCE -> headerSensors.copy(karooDistance = null)
            DataType.Type.POWER_TO_WEIGHT -> headerSensors.copy(powerToWeight = null)
            DataType.Type.AVERAGE_POWER -> headerSensors.copy(averagePower = null)
            else -> headerSensors
        }
    }

    fun clearHeaderSensors() { headerSensors = HeaderSensors() }

    var mapZoomLevel: Double? = null
    var pan3dMeters: Double = 0.0
    var rawGrade: Double = 0.0
    // Últimas partes del hueco de KGhost (tiempo y distancia); null = sin dato
    var kghostTime: GapPart? = null
    var kghostDist: GapPart? = null
    private var ghostFinished = false
    // W'bal: se acumula con cada tick (1 Hz). Se resetea cuando Power==0 o al inicio.
    private var wbalJoules: Double? = null  // null = sin potenciómetro todavía

    /** Único punto que avanza el calculador (una vez por segundo). */
    fun tick(context: Context?, ftp: Int = 250, wPrime: Int = 20000): Snapshot {
        calculator.mapZoomLevel = null
        calculator.manualPanOffsetMeters = 0.0
        val prefs = context?.let { AppPreferences.getInstance(it) }
        if (prefs?.fasterTurnDetection == true) {
            if (prefs.horizonTarget == 2) calculator.viewWidth = 0
            else if (prefs.horizonTarget == 1 && calculator.viewWidth <= 0) calculator.viewWidth = 480
        }
        val strategy = calculator.calculateStrategy(context, advance = true)
        val power = strategy.currentPower

        // W'bal: integración de Skiba (1 segundo por tick)
        val wbal: Double?
        val wbalFailureMeters: Double?
        if (power > 0.0 && ftp > 0) {
            val surplus = power - ftp  // positivo = sobre umbral (gasta W'); negativo = recupera
            val current = wbalJoules ?: wPrime.toDouble()
            val next = if (surplus > 0) {
                (current - surplus).coerceAtLeast(0.0)
            } else {
                // Recuperación exponencial: Wbal_rec = W' - (W' - Wbal) * e^(-surplus/tau)
                // tau ≈ 546 s (valor estándar de Skiba 2012). surplus es negativo aquí.
                val tau = 546.0
                val deficit = wPrime - current
                wPrime - deficit * kotlin.math.exp(surplus / tau)
            }
            wbalJoules = next
            wbal = next

            // Proyección de fallo: si hay déficit activo y subBlocks disponibles
            if (surplus > 0 && next < wPrime) {
                // Metros hasta agotar el W'bal restante al ritmo de gasto actual
                wbalFailureMeters = next / surplus.coerceAtLeast(1.0)
            } else {
                wbalFailureMeters = null
            }
        } else {
            // Sin potenciómetro o parado: no actualizamos ni mostramos
            wbal = wbalJoules  // mantiene el último valor conocido
            wbalFailureMeters = null
        }

        val rawGap = combineGhostGap(kghostTime, kghostDist)
        val routeTotal = if (calculator.routePoints.isNotEmpty()) calculator.routePoints.last().distance else 0.0
        val riderDist = calculator.currentRouteDistance
        val gapDist = rawGap?.distM
        if (gapDist != null && routeTotal > 0.0) {
            val ghostPos = riderDist - gapDist
            if (ghostPos >= routeTotal - 30.0) {
                ghostFinished = true
            } else if (riderDist < 200.0 && ghostPos < routeTotal - 200.0) {
                ghostFinished = false
            }
        }

        return Snapshot(
            strategy = strategy,
            currentElevation = calculator.currentElevation,
            instantBarometricGrade = calculator.instantBarometricGrade,
            rawGrade = rawGrade,
            currentHeading = calculator.currentHeading,
            currentSpeed = calculator.currentSpeed,
            rideAverageSpeed = calculator.rideAverageSpeed,
            currentRouteDistance = calculator.currentRouteDistance,
            routeTotalLength = routeTotal,
            isNavigatingRoute = calculator.isNavigatingRoute,
            zoneColor = calculator.getZoneColor(calculator.currentElevation),
            routeClimbs = calculator.routeClimbs.toList(),
            // Con el Ghost ya en meta no se muestra ni se anuncia más hueco
            ghostGap = if (ghostFinished) null else rawGap,
            ghostFinished = ghostFinished,
            wbal = wbal,
            wbalFailureMeters = wbalFailureMeters,
            hasRoute = calculator.isNavigatingRoute &&
                (calculator.routePoints.isNotEmpty() || calculator.routeElevationProfile.isNotEmpty()),
            rideDistanceM = calculator.rideDistanceM,
            rideAscentM = calculator.rideAscentM,
            headerSensors = headerSensors
        )
    }

    fun strategyForRouteBar(context: Context?, viewWidth: Int, base: Snapshot): StrategyData {
        // La posición GPS llega a 1 Hz: a velocidad alta la barra daba saltos de varios metros.
        // Entre fixes se extrapola la distancia con la velocidad (limitada a 2,5 s) y se recalcula la vista.
        val speed = calculator.currentSpeed
        val extra = if (speed > 1.0) {
            val elapsed = (System.currentTimeMillis() - calculator.lastLocationMs) / 1000.0
            (speed * elapsed.coerceIn(0.0, 2.5))
        } else 0.0
        if (mapZoomLevel == null && extra <= 0.0) return base.strategy
        if (mapZoomLevel != null) {
            calculator.viewWidth = viewWidth
            calculator.mapZoomLevel = mapZoomLevel
        }
        val saved = calculator.currentRouteDistance
        val total = calculator.routePoints.lastOrNull()?.distance ?: Double.MAX_VALUE
        val shifted = if (saved > 0.0) (saved + extra).coerceAtMost(total) else saved
        calculator.currentRouteDistance = shifted
        try {
            return calculator.calculateStrategy(context, advance = false)
        } finally {
            // Si un fix GPS llegó mientras tanto, se respeta el valor nuevo
            if (calculator.currentRouteDistance == shifted) calculator.currentRouteDistance = saved
            calculator.mapZoomLevel = null
        }
    }

    fun strategyFor3D(context: Context?, base: Snapshot): StrategyData {
        val navigating = calculator.isNavigatingRoute &&
            (calculator.routePoints.isNotEmpty() || calculator.routeElevationProfile.isNotEmpty())
        val prefs = context?.let { AppPreferences.getInstance(it) }
        // Horizonte Táctico: el zoom lo fija el usuario (botones o toque en la gráfica) salvo que se ligue al zoom del radar/mapa
        val horizonFree = !navigating && prefs?.roadHorizonEnabled == true
        val horizonManual = horizonFree && prefs?.horizonMatchRadarZoom == false
        val mirrorMap3D = (prefs?.match3dToRadarZoom ?: false) || (horizonFree && !horizonManual)

        val fast3dOnly = horizonFree && prefs?.fasterTurnDetection == true && prefs.horizonTarget == 2
        val needsRecalc = pan3dMeters != 0.0 || (mirrorMap3D && mapZoomLevel != null) || horizonManual || fast3dOnly
        if (!needsRecalc && !navigating) return base.strategy
        calculator.manualPanOffsetMeters = pan3dMeters
        calculator.horizonManualZoom = horizonManual
        if (horizonManual || fast3dOnly) calculator.viewWidth = 0
        if (mirrorMap3D && mapZoomLevel != null) {
            calculator.mapZoomLevel = mapZoomLevel
            calculator.viewWidth = 0 // 3D usa el ancho por defecto de pantalla completa (480)
        }
        try {
            return calculator.calculateStrategy(context, advance = false, alignGrid = true)
        } finally {
            calculator.manualPanOffsetMeters = 0.0
            calculator.horizonManualZoom = false
            calculator.mapZoomLevel = null
        }
    }

    fun climbStrategy(climb: RouteClimb, start: Double?, length: Double?): StrategyData =
        calculator.getStrategyDataForClimb(climb, start, length)
        
    fun getFullRouteCoords(): List<Pair<Double, Double>> {
        return calculator.routePoints.map { Pair(it.latitude, it.longitude) }
    }

    fun getFullProfileElevations(): FloatArray {
        val pts = if (calculator.routeElevationProfile.isNotEmpty()) {
            calculator.routeElevationProfile
        } else {
            calculator.routePoints.map { com.example.altgraph.ElevationPolylineDecoder.ElevationPoint(it.distance, it.elevation) }
        }
        val count = pts.size
        if (count == 0) return FloatArray(0)
        
        val maxPoints = 1000
        if (count <= maxPoints) {
            return FloatArray(count) { pts[it].elevation.toFloat() }
        }
        
        val result = FloatArray(maxPoints)
        for (i in 0 until maxPoints) {
            val idx = (i * count) / maxPoints
            result[i] = pts[idx].elevation.toFloat()
        }
        return result
    }
}

/** Holders activos del tick; se llama desde hilos Binder. */
class TickGate {
    private val holders = mutableSetOf<Any>()

    @Synchronized
    fun add(token: Any): Boolean = holders.add(token) && holders.size == 1

    @Synchronized
    fun remove(token: Any): Boolean = holders.remove(token) && holders.isEmpty()

    val isActive: Boolean @Synchronized get() = holders.isNotEmpty()
}

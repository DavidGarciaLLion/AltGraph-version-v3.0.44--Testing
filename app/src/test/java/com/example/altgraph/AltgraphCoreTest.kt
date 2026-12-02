package com.example.altgraph

import io.hammerhead.karooext.models.OnNavigationState
import io.hammerhead.karooext.models.DataType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class AltgraphCoreTest {

    @Test
    fun heartRateZoneFollowsKarooStreamAndClearsOnLoss() {
        val core = AltgraphCore()
        assertTrue(DataType.Type.HR_ZONE in NavigationSync.STREAM_TYPES)
        assertTrue(usesHeaderSensorData(listOf(AppPreferences.HEADER_STAT_HEART_RATE)))
        core.updateHeaderSensor(DataType.Type.HEART_RATE, mapOf(DataType.Field.HEART_RATE to 142.0))
        core.updateHeaderSensor(DataType.Type.HR_ZONE, mapOf(DataType.Field.HR_ZONE to 3.0))
        var sensors = core.tick(null).headerSensors
        assertEquals(3, sensors.heartRateZone)
        assertEquals(0xFFF6DF3F.toInt(), heartRateZoneColor(sensors.heartRate, sensors.heartRateZone))
        core.updateHeaderSensor(DataType.Type.HR_ZONE, mapOf(DataType.Field.SINGLE to 5.0))
        assertEquals(5, core.tick(null).headerSensors.heartRateZone)
        core.clearHeaderSensor(DataType.Type.HR_ZONE)
        sensors = core.tick(null).headerSensors
        assertNull(sensors.heartRateZone)
        assertNull(heartRateZoneColor(sensors.heartRate, sensors.heartRateZone))
        core.updateHeaderSensor(DataType.Type.HR_ZONE, mapOf(DataType.Field.HR_ZONE to 2.0))
        core.clearHeaderSensor(DataType.Type.HEART_RATE)
        sensors = core.tick(null).headerSensors
        assertNull(heartRateZoneColor(sensors.heartRate, sensors.heartRateZone))
        core.clearHeaderSensors()
        assertEquals(HeaderSensors(), core.tick(null).headerSensors)
    }

    @Test
    fun heartRateZoneRejectsInvalidOrUnavailableReadings() {
        val core = AltgraphCore()
        for (invalid in listOf(-1.0, 0.0, 6.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            core.updateHeaderSensor(DataType.Type.HR_ZONE, mapOf(DataType.Field.HR_ZONE to invalid))
            assertNull(core.tick(null).headerSensors.heartRateZone)
        }
        core.updateHeaderSensor(DataType.Type.HR_ZONE, emptyMap())
        assertNull(core.tick(null).headerSensors.heartRateZone)
    }

    @Test
    fun karooSpeedDistanceAndPowerFieldsFollowSdkStreams() {
        val core = AltgraphCore()
        core.updateHeaderSensor(DataType.Type.SPEED, mapOf(DataType.Field.SPEED to 10.0))
        core.updateHeaderSensor(DataType.Type.DISTANCE, mapOf(DataType.Field.DISTANCE to 12500.0))
        core.updateHeaderSensor(DataType.Type.POWER_TO_WEIGHT, mapOf(DataType.Field.POWER_TO_WEIGHT to 2.75))
        core.updateHeaderSensor(DataType.Type.AVERAGE_POWER, mapOf(DataType.Field.AVERAGE_POWER to 195.0))
        val sensors = core.tick(null).headerSensors
        assertEquals(10.0, sensors.karooSpeed!!, 0.0)
        assertEquals(12500.0, sensors.karooDistance!!, 0.0)
        assertEquals(2.75, sensors.powerToWeight!!, 0.0)
        assertEquals(195.0, sensors.averagePower!!, 0.0)
        assertEquals("%.2f W/kg".format(2.75), formatPowerToWeight(sensors.powerToWeight))
        assertEquals("195 W", formatHeaderSensor(sensors.averagePower, "W"))
        assertTrue(DataType.Type.POWER_TO_WEIGHT in NavigationSync.STREAM_TYPES)
        assertTrue(DataType.Type.AVERAGE_POWER in NavigationSync.STREAM_TYPES)
    }

    @Test
    fun karooSpeedDistanceAndPowerHandleZeroInvalidAndLoss() {
        val core = AltgraphCore()
        val types = listOf(DataType.Type.SPEED, DataType.Type.DISTANCE, DataType.Type.POWER_TO_WEIGHT, DataType.Type.AVERAGE_POWER)
        types.forEach { core.updateHeaderSensor(it, mapOf(DataType.Field.SINGLE to 0.0)) }
        assertEquals(HeaderSensors(karooSpeed = 0.0, karooDistance = 0.0, powerToWeight = 0.0, averagePower = 0.0),
            core.tick(null).headerSensors)
        core.updateHeaderSensor(DataType.Type.SPEED, mapOf(DataType.Field.SPEED to -1.0))
        core.updateHeaderSensor(DataType.Type.DISTANCE, mapOf(DataType.Field.DISTANCE to Double.NaN))
        core.updateHeaderSensor(DataType.Type.POWER_TO_WEIGHT, emptyMap())
        core.clearHeaderSensor(DataType.Type.AVERAGE_POWER)
        assertEquals(HeaderSensors(), core.tick(null).headerSensors)
        assertEquals("--", formatPowerToWeight(null))
    }

    @Test
    fun karooFieldsAreAvailableAndTriggerRedrawForBothRouteModes() {
        val keys = listOf(AppPreferences.HEADER_STAT_KAROO_ASCENT, AppPreferences.HEADER_STAT_KAROO_GRADE,
            AppPreferences.HEADER_STAT_NORMALIZED_POWER, AppPreferences.HEADER_STAT_KAROO_ELEVATION,
            AppPreferences.HEADER_STAT_KAROO_SPEED, AppPreferences.HEADER_STAT_KAROO_DISTANCE,
            AppPreferences.HEADER_STAT_POWER_TO_WEIGHT, AppPreferences.HEADER_STAT_AVERAGE_POWER)
        for (key in keys) {
            assertTrue(key in AppPreferences.HEADER_STAT_KEYS)
            assertTrue(key in AppPreferences.NOROUTE_STAT_KEYS)
            assertTrue(usesHeaderSensorData(listOf(key)))
        }
        assertFalse(usesHeaderSensorData(listOf(AppPreferences.HEADER_STAT_CURRENT)))
    }

    @Test
    fun karooHeaderMetricsUseDeviceFieldsAndPreserveNegativeElevationAndGrade() {
        val core = AltgraphCore()
        core.updateHeaderSensor(DataType.Type.ELEVATION_GAIN, mapOf(DataType.Field.ELEVATION_GAIN to 725.0))
        core.updateHeaderSensor(DataType.Type.ELEVATION_GRADE, mapOf(DataType.Field.ELEVATION_GRADE to -6.5))
        core.updateHeaderSensor(DataType.Type.NORMALIZED_POWER, mapOf(DataType.Field.NORMALIZED_POWER to 243.0))
        core.updateHeaderSensor(DataType.Type.PRESSURE_ELEVATION_CORRECTION, mapOf(DataType.Field.PRESSURE_ELEVATION to -12.0))
        val sensors = core.tick(null).headerSensors
        assertEquals(725.0, sensors.karooAscent!!, 0.0)
        assertEquals(-6.5, sensors.karooGrade!!, 0.0)
        assertEquals(243.0, sensors.normalizedPower!!, 0.0)
        assertEquals(-12.0, sensors.karooElevation!!, 0.0)
        assertEquals("243 W", formatHeaderSensor(sensors.normalizedPower, "W"))
        assertTrue(DataType.Type.ELEVATION_GAIN in NavigationSync.STREAM_TYPES)
        assertTrue(DataType.Type.NORMALIZED_POWER in NavigationSync.STREAM_TYPES)
    }

    @Test
    fun karooHeaderMetricsHandleFallbackZeroInvalidAndStreamLoss() {
        val core = AltgraphCore()
        val types = listOf(DataType.Type.ELEVATION_GAIN, DataType.Type.ELEVATION_GRADE,
            DataType.Type.NORMALIZED_POWER, DataType.Type.PRESSURE_ELEVATION_CORRECTION)
        types.forEach { core.updateHeaderSensor(it, mapOf(DataType.Field.SINGLE to 0.0)) }
        assertEquals(HeaderSensors(karooAscent = 0.0, karooGrade = 0.0, normalizedPower = 0.0, karooElevation = 0.0),
            core.tick(null).headerSensors)
        core.updateHeaderSensor(DataType.Type.ELEVATION_GAIN, mapOf(DataType.Field.ELEVATION_GAIN to -1.0))
        core.updateHeaderSensor(DataType.Type.NORMALIZED_POWER, mapOf(DataType.Field.NORMALIZED_POWER to Double.NaN))
        core.updateHeaderSensor(DataType.Type.ELEVATION_GRADE, emptyMap())
        core.clearHeaderSensor(DataType.Type.PRESSURE_ELEVATION_CORRECTION)
        assertEquals(HeaderSensors(), core.tick(null).headerSensors)
        core.updateHeaderSensor(DataType.Type.NORMALIZED_POWER, mapOf(DataType.Field.NORMALIZED_POWER to 220.0))
        core.clearHeaderSensors()
        assertNull(core.tick(null).headerSensors.normalizedPower)
    }

    @Test
    fun offRouteHeaderSensorsFollowStreamsAndClearOnLoss() {
        val core = AltgraphCore()
        assertEquals(HeaderSensors(), core.tick(null).headerSensors)
        core.updateHeaderSensor(DataType.Type.POWER, mapOf(DataType.Field.SINGLE to 215.0))
        core.updateHeaderSensor(DataType.Type.HEART_RATE, mapOf(DataType.Field.SINGLE to 142.0))
        core.updateHeaderSensor(DataType.Type.CADENCE, mapOf(DataType.Field.CADENCE to 87.0))
        val snap = core.tick(null)
        assertEquals(HeaderSensors(215.0, 142.0, 87.0), snap.headerSensors)
        assertEquals("215 W", formatHeaderSensor(snap.headerSensors.power, "W"))
        assertEquals("142 bpm", formatHeaderSensor(snap.headerSensors.heartRate, "bpm"))
        assertEquals("87 rpm", formatHeaderSensor(snap.headerSensors.cadence, "rpm"))

        core.clearHeaderSensor(DataType.Type.HEART_RATE)
        assertEquals(HeaderSensors(215.0, null, 87.0), core.tick(null).headerSensors)
        core.clearHeaderSensors()
        assertEquals(HeaderSensors(), core.tick(null).headerSensors)
        assertEquals("--", formatHeaderSensor(core.tick(null).headerSensors.power, "W"))
    }

    @Test
    fun offRouteHeaderSensorsDistinguishZeroFromMissing() {
        val core = AltgraphCore()
        core.updateHeaderSensor(DataType.Type.POWER, mapOf(DataType.Field.SINGLE to 0.0))
        core.updateHeaderSensor(DataType.Type.CADENCE, mapOf(DataType.Field.SINGLE to 0.0))
        core.updateHeaderSensor(DataType.Type.HEART_RATE, mapOf(DataType.Field.SINGLE to 0.0))
        assertEquals(HeaderSensors(0.0, null, 0.0), core.tick(null).headerSensors)
        assertEquals("0 W", formatHeaderSensor(core.tick(null).headerSensors.power, "W"))
        core.updateHeaderSensor(DataType.Type.POWER, emptyMap())
        core.updateHeaderSensor(DataType.Type.CADENCE, mapOf(DataType.Field.CADENCE to Double.NaN))
        assertEquals(HeaderSensors(), core.tick(null).headerSensors)
    }

    private fun accumulated(c: AltimetriaStrategyCalculator): Double {
        val f = AltimetriaStrategyCalculator::class.java.getDeclaredField("liveDistanceAccumulated")
        f.isAccessible = true
        return (f.get(c) as Number).toDouble()
    }

    @Test
    fun tickAdvancesOncePerTickRegardlessOfReaders() {
        val core = AltgraphCore()
        core.calculator.currentSpeed = 10.0
        val snap = core.tick(null)
        val dist = accumulated(core.calculator)

        core.mapZoomLevel = 14.0
        core.pan3dMeters = 500.0
        repeat(3) {
            Thread.sleep(50)
            core.strategyForRouteBar(null, 120, snap)
            core.strategyFor3D(null, snap)
        }
        assertEquals(dist, accumulated(core.calculator), 0.0)
    }

    @Test
    fun snapshotCarriesRawGradeUnblended() {
        val core = AltgraphCore()
        core.rawGrade = 6.5
        core.calculator.updateLiveGrade(2.0)
        val snap = core.tick(null)
        assertEquals(6.5, snap.rawGrade, 0.0)
    }

    private fun withRoute(c: AltimetriaStrategyCalculator) {
        val poly = PolylineCodec.encode(listOf(40.0 to -3.0, 40.0225 to -3.0, 40.045 to -3.0), 1e5)
        NavigationSync.applyNavigation(
            c,
            OnNavigationState.NavigationState.NavigatingRoute(
                routePolyline = poly, routeDistance = 5000.0, routeElevationPolyline = null,
                rejoinPolyline = null, rejoinDistance = null, name = "T", reversed = false,
                breadcrumb = false, pois = emptyList(), climbs = emptyList()
            )
        )
    }

    @Test
    fun routeBarZoomDoesNotLeakIntoTick() {
        val core = AltgraphCore()
        val twin = AltimetriaStrategyCalculator()
        withRoute(core.calculator)
        withRoute(twin)
        val snap = core.tick(null)
        twin.calculateStrategy(null) // mismo número de ticks que el core
        core.mapZoomLevel = 14.0
        val zoomed = core.strategyForRouteBar(null, 120, snap)
        assertNull(core.calculator.mapZoomLevel)
        // El zoom cambia de verdad la estrategia (la igualdad de abajo no es trivial)
        assertNotEquals(snap.strategy, zoomed)
        // Un zoom que se quedara en el calculador no debe colarse en el tick
        core.calculator.mapZoomLevel = 14.0
        assertEquals(twin.calculateStrategy(null), core.tick(null).strategy)
        assertNull(core.calculator.mapZoomLevel)
    }

    @Test
    fun panLeftOnCalculatorDoesNotLeakIntoTick() {
        val core = AltgraphCore()
        val twin = AltimetriaStrategyCalculator()
        withRoute(core.calculator)
        withRoute(twin)
        core.tick(null)
        twin.calculateStrategy(null)
        core.calculator.manualPanOffsetMeters = 700.0
        assertEquals(twin.calculateStrategy(null), core.tick(null).strategy)
        assertEquals(0.0, core.calculator.manualPanOffsetMeters, 0.0)
    }

    @Test
    fun panOnlyAffects3D() {
        val core = AltgraphCore()
        val poly = PolylineCodec.encode(listOf(40.0 to -3.0, 40.0225 to -3.0, 40.045 to -3.0), 1e5)
        NavigationSync.applyNavigation(
            core.calculator,
            OnNavigationState.NavigationState.NavigatingRoute(
                routePolyline = poly, routeDistance = 5000.0, routeElevationPolyline = null,
                rejoinPolyline = null, rejoinDistance = null, name = "T", reversed = false,
                breadcrumb = false, pois = emptyList(), climbs = emptyList()
            )
        )
        val snap = core.tick(null)
        core.calculator.currentRouteDistance = 1500.0
        val base = core.strategyFor3D(null, snap).windowStartMeters
        core.pan3dMeters = -100.0
        val s3d = core.strategyFor3D(null, snap)
        assertNotEquals(base, s3d.windowStartMeters, 0.0)
        assertEquals(0.0, core.calculator.manualPanOffsetMeters, 0.0)
    }

    @Test
    fun anchoredBeaconStaysAtFixedFractionOfWindow() {
        val core = AltgraphCore()
        withRoute(core.calculator)
        val snap = core.tick(null)
        var checked = 0
        for (d in 0..5000 step 25) {
            core.calculator.currentRouteDistance = d.toDouble()
            val s = core.calculator.calculateStrategy(null)
            assertEquals("d=$d", true, s.riderProgress in 0f..0.96f)
            if (s.windowStartMeters > 0.0 && s.windowStartMeters + s.windowLengthMeters < 4900.0) {
                // Con la ventana en movimiento la baliza queda fija en pantalla (20% por defecto)
                assertEquals("d=$d", 0.2, s.riderProgress.toDouble(), 1e-3)
                checked++
            }
        }
        assertEquals(snap.strategy.riderProgress >= 0f, true)
        assertEquals(true, checked >= 1)
    }

    @Test
    fun routeAscentCountsOnlyClimbing() {
        val c = AltimetriaStrategyCalculator()
        c.routeElevationProfile = listOf(
            ElevationPolylineDecoder.ElevationPoint(0.0, 0.0),
            ElevationPolylineDecoder.ElevationPoint(100.0, 10.0),
            ElevationPolylineDecoder.ElevationPoint(200.0, 5.0),
            ElevationPolylineDecoder.ElevationPoint(300.0, 15.0)
        )
        assertEquals(20.0, c.routeAscentBetween(0.0, 300.0)!!, 1e-9)
        assertEquals(10.0, c.routeAscentBetween(150.0, 300.0)!!, 1e-9)
        assertEquals(0.0, c.routeAscentBetween(300.0, 300.0)!!, 1e-9)
    }

    @Test
    fun gearGradeComesFromRouteAheadOfRider() {
        val core = AltgraphCore()
        withRoute(core.calculator)
        core.tick(null)
        core.calculator.currentRouteDistance = 1500.0
        val s = core.calculator.calculateStrategy(null, advance = false)
        assertEquals(true, s.gearGrade != null)
    }

    @Test
    fun alignedGridDoesNotDependOnRiderPosition() {
        val core = AltgraphCore()
        withRoute(core.calculator)
        core.tick(null)
        for (d in 1000..3000 step 37) {
            core.calculator.currentRouteDistance = d.toDouble()
            val plain = core.calculator.calculateStrategy(null, advance = false)
            val s = core.calculator.calculateStrategy(null, advance = false, alignGrid = true)
            assertEquals("d=$d", 0.0, plain.gridOffsetMeters, 0.0)
            assertEquals("d=$d", plain.windowStartMeters, s.windowStartMeters, 1e-6)
            val gridStart = s.windowStartMeters - s.gridOffsetMeters
            val steps = gridStart / s.subBlockSizeMeters
            assertEquals("d=$d", 0.0, steps - Math.rint(steps), 1e-6)
            assertEquals("d=$d", true, s.gridOffsetMeters >= 0.0 && s.gridOffsetMeters < s.majorBlockSizeMeters + 1e-6)
            // La rejilla alineada incluye bloques extra a la izquierda: la baliza sigue en su sitio relativo a la ventana
            assertEquals("d=$d", plain.riderProgress.toDouble(), s.riderProgress.toDouble(), 1e-6)
        }
    }

    @Test
    fun ghostGapNullWithoutKGhost() {
        assertNull(AltgraphCore().tick(null).ghostGap)
    }

    @Test
    fun ghostGapFromParts() {
        val core = AltgraphCore()
        core.kghostTime = GapPart(-8.0, false)
        core.kghostDist = GapPart(-30.0, false)
        assertEquals(GhostGap(-8.0, -30.0, false), core.tick(null).ghostGap)
    }

    @Test
    fun clearedPartReachesSnapshot() {
        val core = AltgraphCore()
        core.kghostTime = GapPart(-8.0, false)
        core.kghostDist = GapPart(-30.0, false)
        assertEquals(GhostGap(-8.0, -30.0, false), core.tick(null).ghostGap)
        core.kghostTime = null
        core.kghostDist = null
        assertNull(core.tick(null).ghostGap)
    }
}

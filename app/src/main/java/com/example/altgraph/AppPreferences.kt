package com.example.altgraph

import android.content.Context
import android.content.SharedPreferences

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    init { Units.imperialFlag = prefs.getBoolean(KEY_USE_IMPERIAL_UNITS, false) }

    /** Copia de todos los ajustes, para detectar si algo cambió entre frames. */
    val snapshot: Map<String, *> get() = prefs.all

    var fontFamilyKey: String
        get() = prefs.getString(KEY_FONT_FAMILY, "sans-serif-condensed") ?: "sans-serif-condensed"
        set(value) = prefs.edit().putString(KEY_FONT_FAMILY, value).apply()

    var blockSizeMeters: Double
        get() = prefs.getFloat(KEY_BLOCK_SIZE, 100.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_BLOCK_SIZE, value.toFloat()).apply()

    var thresholdAttackPct: Double
        get() = prefs.getFloat(KEY_THRESHOLD_ATTACK, 10.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_THRESHOLD_ATTACK, value.toFloat()).apply()

    var targetVam: Int
        get() = prefs.getInt(KEY_TARGET_VAM, 900)
        set(value) = prefs.edit().putInt(KEY_TARGET_VAM, value).apply()

    var attackAlertEnabled: Boolean
        get() = prefs.getBoolean(KEY_ATTACK_ALERT_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ATTACK_ALERT_ENABLED, value).apply()

    var asphaltFactor: Double
        get() = prefs.getFloat(KEY_ASPHALT_FACTOR, 0.5f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_ASPHALT_FACTOR, value.toFloat()).apply()

    var fontSize3dScale: Float
        get() = prefs.getFloat(KEY_FONT_SIZE_3D_SCALE, 1.0f)
        set(value) = prefs.edit().putFloat(KEY_FONT_SIZE_3D_SCALE, value).apply()

    var showBlockPercentages: Boolean
        get() = prefs.getBoolean(KEY_SHOW_BLOCK_PERCENTAGES, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_BLOCK_PERCENTAGES, value).apply()

    var lookaheadMeters3d: Int
        get() = prefs.getInt(KEY_LOOKAHEAD_METERS_3D, 350)
        set(value) = prefs.edit().putInt(KEY_LOOKAHEAD_METERS_3D, value).apply()

    var showGearBadge: Boolean
        get() = prefs.getBoolean(KEY_SHOW_GEAR_BADGE, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_GEAR_BADGE, value).apply()

    var show3dCotas: Boolean
        get() = prefs.getBoolean(KEY_SHOW_3D_COTAS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_3D_COTAS, value).apply()

    var show3dRamps: Boolean
        get() = prefs.getBoolean(KEY_SHOW_3D_RAMPS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_3D_RAMPS, value).apply()

    var showMaxGradient: Boolean
        get() = prefs.getBoolean(KEY_SHOW_MAX_GRADIENT, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_MAX_GRADIENT, value).apply()

    var show3dScaleBar: Boolean
        get() = prefs.getBoolean(KEY_SHOW_3D_SCALE_BAR, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_3D_SCALE_BAR, value).apply()

    var showClimbScaleBar: Boolean
        get() = prefs.getBoolean(KEY_SHOW_CLIMB_SCALE_BAR, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_CLIMB_SCALE_BAR, value).apply()

    var adaptGradeTextColors: Boolean
        get() = prefs.getBoolean(KEY_ADAPT_GRADE_TEXT, false)
        set(value) = prefs.edit().putBoolean(KEY_ADAPT_GRADE_TEXT, value).apply()

    var showNextResupply: Boolean
        get() = prefs.getBoolean(KEY_SHOW_NEXT_RESUPPLY, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_NEXT_RESUPPLY, value).apply()

    var showClimbDifficulty: Boolean
        get() = prefs.getBoolean(KEY_SHOW_CLIMB_DIFFICULTY, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_CLIMB_DIFFICULTY, value).apply()

    var showEta: Boolean
        get() = prefs.getBoolean(KEY_SHOW_ETA, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_ETA, value).apply()

    var showAscentPace: Boolean
        get() = prefs.getBoolean(KEY_SHOW_ASCENT_PACE, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_ASCENT_PACE, value).apply()

    // Unidades de los textos de las gráficas: false = métricas (m, km), true = imperiales (ft, mi)
    var useImperialUnits: Boolean
        get() = prefs.getBoolean(KEY_USE_IMPERIAL_UNITS, false)
        set(value) { prefs.edit().putBoolean(KEY_USE_IMPERIAL_UNITS, value).apply(); Units.imperialFlag = value }

    // Leyenda "Cada bloque = X / Cada sub-bloque = Y" bajo la gráfica 3D; sin ella el perfil gana ese espacio
    var show3dBlockLegend: Boolean
        get() = prefs.getBoolean(KEY_SHOW_3D_BLOCK_LEGEND, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_3D_BLOCK_LEGEND, value).apply()

    var show3dRouteName: Boolean
        get() = prefs.getBoolean(KEY_SHOW_3D_ROUTE_NAME, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_3D_ROUTE_NAME, value).apply()

    var show3dHeaderStats: Boolean
        get() = prefs.getBoolean(KEY_SHOW_3D_HEADER_STATS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_3D_HEADER_STATS, value).apply()

    // Métrica de cada una de las tres columnas del encabezado 3D (HEADER_STAT_*)
    var headerStat1: String
        get() = prefs.getString(KEY_HEADER_STAT_1, HEADER_STAT_CURRENT) ?: HEADER_STAT_CURRENT
        set(value) = prefs.edit().putString(KEY_HEADER_STAT_1, value).apply()

    var headerStat2: String
        get() = prefs.getString(KEY_HEADER_STAT_2, HEADER_STAT_AVG) ?: HEADER_STAT_AVG
        set(value) = prefs.edit().putString(KEY_HEADER_STAT_2, value).apply()

    var headerStat3: String
        get() = prefs.getString(KEY_HEADER_STAT_3, HEADER_STAT_MAX) ?: HEADER_STAT_MAX
        set(value) = prefs.edit().putString(KEY_HEADER_STAT_3, value).apply()

    // Campos 4 y 5: solo se ven en apaisado
    var headerStat4: String
        get() = prefs.getString(KEY_HEADER_STAT_4, HEADER_STAT_NONE) ?: HEADER_STAT_NONE
        set(value) = prefs.edit().putString(KEY_HEADER_STAT_4, value).apply()

    var headerStat5: String
        get() = prefs.getString(KEY_HEADER_STAT_5, HEADER_STAT_NONE) ?: HEADER_STAT_NONE
        set(value) = prefs.edit().putString(KEY_HEADER_STAT_5, value).apply()

    // Campos del encabezado 3D cuando no hay ruta cargada (Road Horizon): 1-3 en vertical, 1-5 en apaisado
    fun headerStatNoRoute(slot: Int): String =
        prefs.getString("header_noroute_$slot", NOROUTE_DEFAULTS[slot - 1]) ?: NOROUTE_DEFAULTS[slot - 1]

    fun setHeaderStatNoRoute(slot: Int, value: String) {
        prefs.edit().putString("header_noroute_$slot", value).apply()
    }

    var showRouteCompass: Boolean
        get() = prefs.getBoolean(KEY_SHOW_ROUTE_COMPASS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_ROUTE_COMPASS, value).apply()

    var rotate90Clockwise: Boolean
        get() = prefs.getBoolean(KEY_ROTATE_90_CW, false)
        set(value) = prefs.edit().putBoolean(KEY_ROTATE_90_CW, value).apply()

    var visibleBlocksCount: Int
        get() = prefs.getInt(KEY_VISIBLE_BLOCKS_COUNT, 5)
        set(value) = prefs.edit().putInt(KEY_VISIBLE_BLOCKS_COUNT, value.coerceIn(1, 10)).apply()

    var rampMinSlopePct: Double
        get() = prefs.getFloat(KEY_RAMP_MIN_SLOPE, 10.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_RAMP_MIN_SLOPE, value.toFloat()).apply()

    var rampMaxSlopePct: Double
        get() = prefs.getFloat(KEY_RAMP_MAX_SLOPE, 15.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_RAMP_MAX_SLOPE, value.toFloat()).apply()

    var useTopographicCalculation: Boolean
        get() = prefs.getBoolean(KEY_USE_TOPOGRAPHIC_CALCULATION, false)
        set(value) = prefs.edit().putBoolean(KEY_USE_TOPOGRAPHIC_CALCULATION, value).apply()

    var showHairpins: Boolean
        get() = prefs.getBoolean(KEY_SHOW_HAIRPINS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_HAIRPINS, value).apply()

    var gearChainrings: String
        get() = prefs.getString(KEY_GEAR_CHAINRINGS, GearAdvisor.DEFAULT_CHAINRINGS) ?: GearAdvisor.DEFAULT_CHAINRINGS
        set(value) = prefs.edit().putString(KEY_GEAR_CHAINRINGS, value).apply()

    var gearCassette: String
        get() = prefs.getString(KEY_GEAR_CASSETTE, GearAdvisor.DEFAULT_CASSETTE) ?: GearAdvisor.DEFAULT_CASSETTE
        set(value) = prefs.edit().putString(KEY_GEAR_CASSETTE, value).apply()

    var beaconColor: Int
        get() = prefs.getInt(KEY_BEACON_COLOR, 0xFF38BDF8.toInt())
        set(value) = prefs.edit().putInt(KEY_BEACON_COLOR, value).apply()

    var beaconSize: String
        get() = prefs.getString(KEY_BEACON_SIZE, "medium") ?: "medium"
        set(value) = prefs.edit().putString(KEY_BEACON_SIZE, value).apply()

    var beaconShape: String
        get() = prefs.getString(KEY_BEACON_SHAPE, "circle") ?: "circle"
        set(value) = prefs.edit().putString(KEY_BEACON_SHAPE, value).apply()

    var showRiderBeacon: Boolean
        get() = prefs.getBoolean(KEY_SHOW_RIDER_BEACON, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_RIDER_BEACON, value).apply()

    // Puntos de interés: interruptor general y tipos de Hammerhead visibles (por defecto todos)
    var showPois: Boolean
        get() = prefs.getBoolean(KEY_SHOW_POIS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_POIS, value).apply()

    var poiTypesEnabled: Set<String>
        get() = prefs.getStringSet(KEY_POI_TYPES_ENABLED, null) ?: PoiTypes.keys.toSet()
        set(value) = prefs.edit().putStringSet(KEY_POI_TYPES_ENABLED, value.toSet()).apply()

    var show3dZoomControls: Boolean
        get() = prefs.getBoolean(KEY_SHOW_3D_ZOOM, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_3D_ZOOM, value).apply()

    // Perfil en 2D: el gráfico 3D se dibuja sin profundidad isométrica
    var flatProfile3d: Boolean
        get() = prefs.getBoolean("flat_profile_3d", false)
        set(value) = prefs.edit().putBoolean("flat_profile_3d", value).apply()

    // Líneas separadoras de bloques dentro del perfil 3D (activadas por defecto)
    var showBlockLines3d: Boolean
        get() = prefs.getBoolean("show_block_lines_3d", true)
        set(value) = prefs.edit().putBoolean("show_block_lines_3d", value).apply()

    // Líneas verticales de las cotas de altitud en el perfil 3D (activadas por defecto)
    var showCotaLines3d: Boolean
        get() = prefs.getBoolean("show_cota_lines_3d", true)
        set(value) = prefs.edit().putBoolean("show_cota_lines_3d", value).apply()

    // Botones de zoom del Horizonte Táctico (sin ruta). Hasta que se elija, hereda el ajuste anterior, que era único para 3D
    var showHorizonZoomControls: Boolean
        get() = prefs.getBoolean(KEY_SHOW_HORIZON_ZOOM, prefs.getBoolean(KEY_SHOW_3D_ZOOM, true))
        set(value) = prefs.edit().putBoolean(KEY_SHOW_HORIZON_ZOOM, value).apply()

    // Horizonte Táctico: el zoom visible sigue el del mapa/radar (sin botones de zoom)
    var horizonMatchRadarZoom: Boolean
        get() = prefs.getBoolean("horizon_match_radar_zoom", false)
        set(value) = prefs.edit().putBoolean("horizon_match_radar_zoom", value).apply()

    // Botones de zoom del Visor de Puertos
    var showClimbZoomControls: Boolean
        get() = prefs.getBoolean(KEY_SHOW_CLIMB_ZOOM, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_CLIMB_ZOOM, value).apply()

    // Sincronizar el zoom del mapa global 3D con el zoom del radar altimétrico / mapa
    var match3dToRadarZoom: Boolean
        get() = prefs.getBoolean(KEY_MATCH_3D_TO_RADAR_ZOOM, false)
        set(value) = prefs.edit().putBoolean(KEY_MATCH_3D_TO_RADAR_ZOOM, value).apply()

    var panButtonsPosition: String
        get() = prefs.getString(KEY_PAN_BUTTONS_POSITION, "bottom") ?: "bottom"
        set(value) = prefs.edit().putString(KEY_PAN_BUTTONS_POSITION, value).apply()

    var customMapProvider: String
        get() = prefs.getString(KEY_CUSTOM_MAP_PROVIDER, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CUSTOM_MAP_PROVIDER, value).apply()

    var altimetriaStyle: AltimetriaStyle
        get() {
            val key = prefs.getString(KEY_ALTIMETRIA_STYLE, AltimetriaStyle.CLASSIC.key) ?: AltimetriaStyle.CLASSIC.key
            return AltimetriaStyle.fromKey(key)
        }
        set(value) = prefs.edit().putString(KEY_ALTIMETRIA_STYLE, value.key).apply()

    var climbAltimetriaStyle: AltimetriaStyle
        get() {
            val key = prefs.getString(KEY_CLIMB_ALTIMETRIA_STYLE, AltimetriaStyle.CLASSIC.key) ?: AltimetriaStyle.CLASSIC.key
            return AltimetriaStyle.fromKey(key)
        }
        set(value) = prefs.edit().putString(KEY_CLIMB_ALTIMETRIA_STYLE, value.key).apply()

    var profileColorScheme: ProfileColorScheme
        get() = ProfileColorScheme.fromKey(prefs.getString(KEY_PROFILE_COLOR_SCHEME, ProfileColorScheme.ALTGRAPH.key))
        set(value) = prefs.edit().putString(KEY_PROFILE_COLOR_SCHEME, value.key).apply()

    var chartFitAxis: Boolean
        get() = prefs.getBoolean(KEY_CHART_FIT_AXIS, false)
        set(value) = prefs.edit().putBoolean(KEY_CHART_FIT_AXIS, value).apply()

    var fasterTurnDetection: Boolean
        get() = prefs.getBoolean("test_faster_turn_detection", false)
        set(value) = prefs.edit().putBoolean("test_faster_turn_detection", value).apply()

    var horizonRoadMarkers: Boolean
        get() = prefs.getBoolean("test_horizon_road_markers", false)
        set(value) = prefs.edit().putBoolean("test_horizon_road_markers", value).apply()

    var roadAheadStyleShading: Boolean
        get() = prefs.getBoolean("test_road_ahead_style_shading", true)
        set(value) = prefs.edit().putBoolean("test_road_ahead_style_shading", value).apply()

    internal var fitAxisMode: FitAxisMode
        get() = if (prefs.getBoolean("test_fit_axis_automatic", false)) FitAxisMode.AUTOMATIC else FitAxisMode.MANUAL
        set(value) = prefs.edit().putBoolean("test_fit_axis_automatic", value == FitAxisMode.AUTOMATIC).apply()

    internal var fitAxisPreset: FitAxisPreset
        get() = FitAxisPreset.values()[prefs.getInt("test_fit_axis_preset", FitAxisPreset.ROAD_AHEAD.ordinal).coerceIn(0, FitAxisPreset.values().lastIndex)]
        set(value) = prefs.edit().putInt("test_fit_axis_preset", value.ordinal).apply()

    var showExaggerationTag: Boolean
        get() = prefs.getBoolean(KEY_SHOW_EXAGGERATION_TAG, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_EXAGGERATION_TAG, value).apply()

    // Factor de exageración vertical del eje ajustado (x15 por defecto, como hasta ahora)
    var chartExaggeration: Int
        get() = prefs.getInt("chart_exaggeration", 15)
        set(value) = prefs.edit().putInt("chart_exaggeration", value).apply()

    var chartLightBackground: Boolean
        get() = prefs.getBoolean(KEY_CHART_LIGHT_BG, false)
        set(value) = prefs.edit().putBoolean(KEY_CHART_LIGHT_BG, value).apply()

    // Variante del fondo blanco: "classic" (filtro invertido, como siempre) o "poster" (cuerpo negro, cresta de color, bloques dorados)
    var chartLightStyle: String
        get() = prefs.getString(KEY_CHART_LIGHT_STYLE, "classic") ?: "classic"
        set(value) = prefs.edit().putString(KEY_CHART_LIGHT_STYLE, value).apply()

    // Horizonte Táctico 3D (Previsión de perfil sin ruta cargada mediante MDT y carreteras offline)
    var roadHorizonEnabled: Boolean
        get() = prefs.getBoolean(KEY_ROAD_HORIZON_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ROAD_HORIZON_ENABLED, value).apply()

    // Dibujar en el mapa el trazado previsto del Road Horizon cuando no hay ruta (requiere Elite)
    var horizonMapSmooth: Boolean
        get() = prefs.getBoolean("horizon_map_smooth", false)
        set(value) = prefs.edit().putBoolean("horizon_map_smooth", value).apply()

    var horizonMapLine: Boolean
        get() = prefs.getBoolean("horizon_map_line", true)
        set(value) = prefs.edit().putBoolean("horizon_map_line", value).apply()

    // Zoom del horizonte sin ruta (metros, de 500 en 500) y tamaño de subbloque (50/100/250/500)
    var horizonDistanceM: Int
        get() = prefs.getInt("road_horizon_distance_m", 2000)
        set(value) = prefs.edit().putInt("road_horizon_distance_m", value).apply()

    // Distancia visible del Horizonte Táctico (zoom) elegida con los botones o tocando la gráfica; 0 = la distancia predictiva
    var horizonViewM: Int
        get() = prefs.getInt("road_horizon_view_m", 0)
        set(value) = prefs.edit().putInt("road_horizon_view_m", value).apply()

    var speedZoomEnabled: Boolean
        get() = prefs.getBoolean("speed_zoom_enabled", false)
        set(value) = prefs.edit().putBoolean("speed_zoom_enabled", value).apply()

    var horizonSubBlockM: Int
        get() = prefs.getInt("road_horizon_subblock_m", 50)
        set(value) = prefs.edit().putInt("road_horizon_subblock_m", value).apply()

    // Opciones avanzadas del Horizonte Táctico 3D (solo sin ruta cargada)
    var horizonJunctionMode: Int // 0 = izquierda>recto>derecha, 1 = misma calle por nombre, 2 = menor giro
        get() = prefs.getInt("road_horizon_junction_mode", 0)
        set(value) = prefs.edit().putInt("road_horizon_junction_mode", value).apply()

    var horizonSmoothing: Int // 0 = bajo (30 m), 1 = medio (60 m), 2 = alto (120 m)
        get() = prefs.getInt("road_horizon_smoothing", 1)
        set(value) = prefs.edit().putInt("road_horizon_smoothing", value).apply()

    var horizonDownloadRadiusKm: Int
        get() = prefs.getInt("road_horizon_dl_radius_km", 30)
        set(value) = prefs.edit().putInt("road_horizon_dl_radius_km", value).apply()

    var horizonMobileData: Boolean
        get() = prefs.getBoolean("road_horizon_mobile_data", false)
        set(value) = prefs.edit().putBoolean("road_horizon_mobile_data", value).apply()

    // URL alternativa de la lista de provincias: solo se puede fijar en builds de depuración (pruebas sin publicar)
    var terrainIndexUrl: String
        get() = prefs.getString("terrain_index_url", "") ?: ""
        set(value) = prefs.edit().putString("terrain_index_url", value).apply()

    var horizonBaroCalib: Boolean
        get() = prefs.getBoolean("road_horizon_baro_calib", true)
        set(value) = prefs.edit().putBoolean("road_horizon_baro_calib", value).apply()

    var horizonMaxGradePct: Int
        get() = prefs.getInt("road_horizon_max_grade", 30)
        set(value) = prefs.edit().putInt("road_horizon_max_grade", value).apply()

    var horizonPreferCycleway: Boolean
        get() = prefs.getBoolean("road_horizon_prefer_cycleway", false)
        set(value) = prefs.edit().putBoolean("road_horizon_prefer_cycleway", value).apply()

    var horizonMarkGuess: Boolean
        get() = prefs.getBoolean("road_horizon_mark_guess", true)
        set(value) = prefs.edit().putBoolean("road_horizon_mark_guess", value).apply()

    var horizonAlertPct: Int // 0 = sin aviso
        get() = prefs.getInt("road_horizon_alert_pct", 0)
        set(value) = prefs.edit().putInt("road_horizon_alert_pct", value).apply()

    var horizonHeadingMode: Int // 0 = calle más cercana parado, 1 = orientación del GPS
        get() = prefs.getInt("road_horizon_heading_mode", 0)
        set(value) = prefs.edit().putInt("road_horizon_heading_mode", value).apply()

    var horizonTarget: Int // 0 = radar y 3D, 1 = solo radar, 2 = solo 3D
        get() = prefs.getInt("road_horizon_target", 0)
        set(value) = prefs.edit().putInt("road_horizon_target", value).apply()

    var horizonLastLat: Float
        get() = prefs.getFloat("road_horizon_last_lat", 0f)
        set(value) = prefs.edit().putFloat("road_horizon_last_lat", value).apply()

    var horizonLastLng: Float
        get() = prefs.getFloat("road_horizon_last_lng", 0f)
        set(value) = prefs.edit().putFloat("road_horizon_last_lng", value).apply()

    // Días sin usar tras los que se borra el terreno de 30 m descargado (0 = nunca)
    var horizonAutoCleanDays: Int
        get() = prefs.getInt("road_horizon_autoclean_days", 90)
        set(value) = prefs.edit().putInt("road_horizon_autoclean_days", value).apply()

    fun resetHorizonOptions() {
        prefs.edit()
            .remove("road_horizon_autoclean_days")
            .remove("road_horizon_distance_m").remove("road_horizon_subblock_m").remove("road_horizon_junction_mode")
            .remove("road_horizon_smoothing").remove("road_horizon_dl_radius_km").remove("road_horizon_mobile_data")
            .remove("road_horizon_mark_guess").remove("road_horizon_alert_pct").remove("road_horizon_heading_mode")
            .remove("road_horizon_target").remove("road_horizon_max_grade").remove("road_horizon_baro_calib").remove("road_horizon_prefer_cycleway").apply()
    }

    // --- PRO FEATURES (NIVEL SDK MÁXIMO) ---
    var smartZoomEnabled: Boolean
        get() = prefs.getBoolean(KEY_SMART_ZOOM_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SMART_ZOOM_ENABLED, value).apply()

    var oasisTrackingEnabled: Boolean
        get() = prefs.getBoolean(KEY_OASIS_TRACKING_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_OASIS_TRACKING_ENABLED, value).apply()

    var switchbackRenderingEnabled: Boolean
        get() = prefs.getBoolean(KEY_SWITCHBACK_RENDERING_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SWITCHBACK_RENDERING_ENABLED, value).apply()

    var energyManagementEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENERGY_MANAGEMENT_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENERGY_MANAGEMENT_ENABLED, value).apply()

    // --- ELITE FEATURES (PAYWALL) ---
    var licenseKey: String
        get() = prefs.getString(KEY_LICENSE_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LICENSE_KEY, value).apply()

    val isEliteUnlocked: Boolean
        get() = licenseKey == "ALTGRAPH-ELITE-2026"
        
    var weatherOverlayEnabled: Boolean
        get() = prefs.getBoolean(KEY_WEATHER_OVERLAY_ENABLED, true) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_WEATHER_OVERLAY_ENABLED, value).apply()

    var stravaSegmentsEnabled: Boolean
        get() = prefs.getBoolean(KEY_STRAVA_SEGMENTS_ENABLED, false) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_STRAVA_SEGMENTS_ENABLED, value).apply()

    var eliteRadarEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_RADAR_ENABLED, true) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_RADAR_ENABLED, value).apply()

    // --- ELITE RADAR FEATURES ---
    var eliteGhostEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_GHOST_ENABLED, true) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_GHOST_ENABLED, value).apply()

    var eliteGhostStyle: String
        get() = prefs.getString(KEY_ELITE_GHOST_STYLE, "classic") ?: "classic"
        set(value) = prefs.edit().putString(KEY_ELITE_GHOST_STYLE, value).apply()

    var eliteEnergyBarEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_ENERGY_BAR_ENABLED, false) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_ENERGY_BAR_ENABLED, value).apply()

    var elitePoiRulerEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_POI_RULER_ENABLED, true) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_POI_RULER_ENABLED, value).apply()

    var eliteHistogramEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_HISTOGRAM_ENABLED, false) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_HISTOGRAM_ENABLED, value).apply()

    var eliteRadar3dEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_RADAR_3D_ENABLED, false) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_RADAR_3D_ENABLED, value).apply()

    var eliteRadarTheme: String
        get() = prefs.getString(KEY_ELITE_RADAR_THEME, "Estándar") ?: "Estándar"
        set(value) = prefs.edit().putString(KEY_ELITE_RADAR_THEME, value).apply()

    // Posición del radar en la página: "" = esquinas redondeadas arriba y abajo; "top" = redondea solo las de arriba; "bottom" = solo las de abajo
    var eliteRadarCorners: String
        get() = prefs.getString(KEY_ELITE_RADAR_CORNERS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_ELITE_RADAR_CORNERS, value).apply()

    var elitePowerBarEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_POWER_BAR_ENABLED, false) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_POWER_BAR_ENABLED, value).apply()

    var eliteRadarAlertsEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_RADAR_ALERTS_ENABLED, true) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_RADAR_ALERTS_ENABLED, value).apply()

    var elitePowerGuideEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_POWER_GUIDE_ENABLED, true) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_POWER_GUIDE_ENABLED, value).apply()

    var eliteSmoothGradientsEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_SMOOTH_GRADIENTS_ENABLED, false) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_SMOOTH_GRADIENTS_ENABLED, value).apply()

    var eliteProfileTv2dRotate: Boolean
        get() = prefs.getBoolean(KEY_ELITE_PROFILE_TV_2D_ROTATE, true) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_PROFILE_TV_2D_ROTATE, value).apply()

    var eliteProfileTvColor: String
        get() = if (isEliteUnlocked) prefs.getString(KEY_ELITE_PROFILE_TV_COLOR, "green") ?: "green" else "green"
        set(value) = prefs.edit().putString(KEY_ELITE_PROFILE_TV_COLOR, value).apply()

    var eliteHighlightClimbs: Boolean
        get() = prefs.getBoolean(KEY_ELITE_HIGHLIGHT_CLIMBS, true) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_HIGHLIGHT_CLIMBS, value).apply()

    var eliteProfileTvShowClimbNames: Boolean
        get() = prefs.getBoolean(KEY_ELITE_PROFILE_TV_SHOW_CLIMB_NAMES, true)
        set(value) = prefs.edit().putBoolean(KEY_ELITE_PROFILE_TV_SHOW_CLIMB_NAMES, value).apply()
        
    var eliteMapOverlayMode: String
        get() = if (isEliteUnlocked) prefs.getString(KEY_ELITE_MAP_OVERLAY_MODE, "climbs") ?: "climbs" else "off"
        set(value) = prefs.edit().putString(KEY_ELITE_MAP_OVERLAY_MODE, value).apply()

    var eliteSmoothMapOverlayEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_SMOOTH_MAP_OVERLAY, false) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_ELITE_SMOOTH_MAP_OVERLAY, value).apply()

    var eliteCustomClimbsEnabled: Boolean
        get() = prefs.getBoolean(KEY_ELITE_CUSTOM_CLIMBS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ELITE_CUSTOM_CLIMBS_ENABLED, value).apply()

    var userFtp: Int
        get() = prefs.getInt(KEY_USER_FTP, 250)
        set(value) = prefs.edit().putInt(KEY_USER_FTP, value).apply()

    // Marcha según esfuerzo (FTP, peso y FC máxima); apagado vuelve a la tabla por pendiente
    var gearEffortEnabled: Boolean
        get() = prefs.getBoolean(KEY_GEAR_EFFORT, true)
        set(value) = prefs.edit().putBoolean(KEY_GEAR_EFFORT, value).apply()

    var riderWeightKg: Int
        get() = prefs.getInt(KEY_RIDER_WEIGHT, 75)
        set(value) = prefs.edit().putInt(KEY_RIDER_WEIGHT, value.coerceIn(30, 200)).apply()

    var maxHeartRate: Int
        get() = prefs.getInt(KEY_MAX_HR, 185)
        set(value) = prefs.edit().putInt(KEY_MAX_HR, value.coerceIn(100, 230)).apply()

    var userWPrime: Int
        get() = prefs.getInt(KEY_USER_WPRIME, 20000)
        set(value) = prefs.edit().putInt(KEY_USER_WPRIME, value).apply()

    var wbalOverlayEnabled: Boolean
        get() = prefs.getBoolean(KEY_WBAL_OVERLAY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_WBAL_OVERLAY_ENABLED, value).apply()

    var gearWallEnabled: Boolean
        get() = prefs.getBoolean(KEY_GEAR_WALL_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_GEAR_WALL_ENABLED, value).apply()

    // --- ELITE VOICE COPILOT ALERTS ---
    var voiceDirectorEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_DIRECTOR_ENABLED, false) && isEliteUnlocked
        set(value) = prefs.edit().putBoolean(KEY_VOICE_DIRECTOR_ENABLED, value).apply()

    var voiceClimbSummaryEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_CLIMB_SUMMARY, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_CLIMB_SUMMARY, value).apply()

    var voiceClimbsEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_CLIMBS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_CLIMBS_ENABLED, value).apply()

    var voiceSteepEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_STEEP_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_STEEP_ENABLED, value).apply()

    var voiceSteepThreshold: Double
        get() = prefs.getFloat(KEY_VOICE_STEEP_THRESHOLD, 8.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_VOICE_STEEP_THRESHOLD, value.toFloat()).apply()

    var voiceGearWallEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_GEAR_WALL_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_GEAR_WALL_ENABLED, value).apply()

    var voiceHairpinsEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_HAIRPINS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_HAIRPINS_ENABLED, value).apply()

    var voiceKGhostEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_KGHOST_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_KGHOST_ENABLED, value).apply()

    var voiceKGhostIntervalMeters: Double
        get() = prefs.getFloat(KEY_VOICE_KGHOST_INTERVAL, 1000.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_VOICE_KGHOST_INTERVAL, value.toFloat()).apply()

    var voicePoisEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_POIS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_POIS_ENABLED, value).apply()

    var voiceSurfacesEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_SURFACES_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_SURFACES_ENABLED, value).apply()

    var voiceElevationMilestonesEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ELEVATION_MILESTONES, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_ELEVATION_MILESTONES, value).apply()

    var voicePeriodicReportEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_PERIODIC_REPORT, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_PERIODIC_REPORT, value).apply()

    var voicePeriodicIntervalKm: Double
        get() = prefs.getFloat(KEY_VOICE_PERIODIC_INTERVAL_KM, 5.0f).toDouble()
        set(value) = prefs.edit().putFloat(KEY_VOICE_PERIODIC_INTERVAL_KM, value.toFloat()).apply()

    var voiceCadenceAlertEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_CADENCE_ALERT, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_CADENCE_ALERT, value).apply()

    var voicePreChimeEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_PRE_CHIME, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_PRE_CHIME, value).apply()

    var voiceSpeechRate: Float
        get() = prefs.getFloat(KEY_VOICE_SPEECH_RATE, 0.95f)
        set(value) = prefs.edit().putFloat(KEY_VOICE_SPEECH_RATE, value).apply()

    var eliteRadarResolution: Int
        get() = prefs.getInt(KEY_ELITE_RADAR_RESOLUTION, 0)
        set(value) = prefs.edit().putInt(KEY_ELITE_RADAR_RESOLUTION, value).apply()

    var climbRotate90Clockwise: Boolean
        get() = prefs.getBoolean(KEY_CLIMB_ROTATE_90_CW, false)
        set(value) = prefs.edit().putBoolean(KEY_CLIMB_ROTATE_90_CW, value).apply()

    var showClimbNameInViewer: Boolean
        get() = prefs.getBoolean(KEY_SHOW_CLIMB_NAME_IN_VIEWER, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_CLIMB_NAME_IN_VIEWER, value).apply()

    var climbViewerZoomAtTop: Boolean
        get() = prefs.getBoolean(KEY_CLIMB_VIEWER_ZOOM_AT_TOP, true)
        set(value) = prefs.edit().putBoolean(KEY_CLIMB_VIEWER_ZOOM_AT_TOP, value).apply()
        
    var routeMapHeadingUp: Boolean
        get() = prefs.getBoolean(KEY_ROUTE_MAP_HEADING_UP, false)
        set(value) = prefs.edit().putBoolean(KEY_ROUTE_MAP_HEADING_UP, value).apply()

    var showSurfaceTextures: Boolean
        get() = prefs.getBoolean(KEY_SHOW_SURFACE_TEXTURES, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_SURFACE_TEXTURES, value).apply()

    // "anchor": baliza fija al 20% y la gráfica se desplaza. "paged": la baliza se mueve y la gráfica salta de página.
    var beaconMode3d: String
        get() = prefs.getString(KEY_BEACON_MODE_3D, BEACON_MODE_ANCHOR) ?: BEACON_MODE_ANCHOR
        set(value) = prefs.edit().putString(KEY_BEACON_MODE_3D, value).apply()

    var showRouteDistances3d: Boolean
        get() = prefs.getBoolean(KEY_SHOW_ROUTE_DISTANCES_3D, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_ROUTE_DISTANCES_3D, value).apply()

    // "auto": fusiona solo cuando los bloques son estrechos; "always"; "off". El ajuste booleano anterior (true) equivale a "always".
    var mergeBlocksMode3d: String
        get() = prefs.getString(KEY_MERGE_MODE_3D, null)
            ?: if (prefs.getBoolean(KEY_MERGE_SIMILAR_BLOCKS_3D, false)) MERGE_ALWAYS else MERGE_AUTO
        set(value) = prefs.edit().putString(KEY_MERGE_MODE_3D, value).apply()

    var hideGradeRangeEnabled3d: Boolean
        get() = prefs.getBoolean(KEY_HIDE_GRADE_RANGE_ENABLED_3D, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_GRADE_RANGE_ENABLED_3D, value).apply()

    var hideGradeMin3d: Float
        get() = prefs.getFloat(KEY_HIDE_GRADE_MIN_3D, -2f)
        set(value) = prefs.edit().putFloat(KEY_HIDE_GRADE_MIN_3D, value).apply()

    var hideGradeMax3d: Float
        get() = prefs.getFloat(KEY_HIDE_GRADE_MAX_3D, 2f)
        set(value) = prefs.edit().putFloat(KEY_HIDE_GRADE_MAX_3D, value).apply()

    // "pill": recuadro negro (actual); "clean": número alargado sin recuadro con el % pequeño como un símbolo de grados
    var pctLabelStyle3d: String
        get() = prefs.getString(KEY_PCT_LABEL_STYLE_3D, PCT_STYLE_PILL) ?: PCT_STYLE_PILL
        set(value) = prefs.edit().putString(KEY_PCT_LABEL_STYLE_3D, value).apply()

    var mergeMarginPct3d: Float
        get() = prefs.getFloat(KEY_MERGE_MARGIN_3D, 0f)
        set(value) = prefs.edit().putFloat(KEY_MERGE_MARGIN_3D, value.coerceIn(0f, 10f)).apply()

    // Un % por bloque mayor (media de sus sub-bloques) en lugar de uno por sub-bloque; desactivado por defecto
    var showBlockAvgPct3d: Boolean
        get() = prefs.getBoolean(KEY_BLOCK_AVG_PCT_3D, false)
        set(value) = prefs.edit().putBoolean(KEY_BLOCK_AVG_PCT_3D, value).apply()

    var roundBlockGrades3d: Boolean
        get() = prefs.getBoolean(KEY_ROUND_BLOCK_GRADES_3D, false)
        set(value) = prefs.edit().putBoolean(KEY_ROUND_BLOCK_GRADES_3D, value).apply()

    var routeInfoSide3d: String
        get() = prefs.getString(KEY_ROUTE_INFO_SIDE_3D, ROUTE_INFO_RIGHT) ?: ROUTE_INFO_RIGHT
        set(value) = prefs.edit().putString(KEY_ROUTE_INFO_SIDE_3D, value).apply()

    var showRouteElevation3d: Boolean
        get() = prefs.getBoolean(KEY_SHOW_ROUTE_ELEVATION_3D, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_ROUTE_ELEVATION_3D, value).apply()

    // Aviso en el ride al acercarte a un puerto (InRideAlert de Karoo)
    var climbAlertEnabled: Boolean
        get() = prefs.getBoolean(KEY_CLIMB_ALERT, true)
        set(value) = prefs.edit().putBoolean(KEY_CLIMB_ALERT, value).apply()

    // ---- Plantillas de ajustes visuales ----
    // Solo tocan la apariencia del perfil 3D. Nunca FTP, peso, licencia, avisos de voz, transmisión ni puntos de interés.
    // Estado efectivo de todos los ajustes visuales que tocan las plantillas, como texto comparable
    private fun visualState(): String = listOf(
        altimetriaStyle.key, showBlockPercentages, show3dCotas, show3dRamps, show3dScaleBar, showClimbScaleBar,
        adaptGradeTextColors, show3dBlockLegend, show3dRouteName, show3dHeaderStats, headerStat1, headerStat2, headerStat3, headerStat4, headerStat5, showHairpins, show3dZoomControls, showHorizonZoomControls, showClimbZoomControls, chartFitAxis, showExaggerationTag,
        chartLightBackground, chartLightStyle, showSurfaceTextures, showRouteDistances3d, mergeBlocksMode3d, pctLabelStyle3d,
        mergeMarginPct3d, showBlockAvgPct3d, hideGradeRangeEnabled3d, hideGradeMin3d, hideGradeMax3d, showGearBadge, showRouteCompass, showRouteElevation3d,
        panButtonsPosition, fitAxisPreset
    ).joinToString("|") +
        (if (profileColorScheme == ProfileColorScheme.ALTGRAPH) "" else "|${profileColorScheme.key}") +
        (if (fitAxisMode == FitAxisMode.MANUAL) "" else "|automatic_fit") +
        (if (roundBlockGrades3d) "|round_block_grades" else "")

    // Plantilla activa: la última aplicada, mientras los ajustes visuales sigan exactamente como los dejó; si se retoca
    // cualquier opción pasa a ser una configuración personalizada y no hay ninguna marcada
    val activeVisualPreset: String
        get() {
            val stored = prefs.getString(KEY_VISUAL_PRESET, "") ?: ""
            if (stored.isEmpty()) return ""
            return if (prefs.getString(KEY_VISUAL_PRESET_STATE, null) == visualState()) stored else ""
        }

    fun resetVisualDefaults() {
        prefs.edit().remove(KEY_VISUAL_PRESET).remove(KEY_VISUAL_PRESET_STATE).apply()
        prefs.edit()
            .remove(KEY_ALTIMETRIA_STYLE).remove(KEY_PROFILE_COLOR_SCHEME).remove(KEY_SHOW_BLOCK_PERCENTAGES).remove(KEY_SHOW_3D_COTAS).remove(KEY_SHOW_3D_RAMPS)
            .remove(KEY_SHOW_3D_SCALE_BAR).remove(KEY_SHOW_3D_BLOCK_LEGEND).remove(KEY_SHOW_CLIMB_SCALE_BAR).remove(KEY_ADAPT_GRADE_TEXT).remove(KEY_SHOW_3D_ROUTE_NAME)
            .remove(KEY_SHOW_3D_HEADER_STATS).remove(KEY_HEADER_STAT_1).remove(KEY_HEADER_STAT_2).remove(KEY_HEADER_STAT_3).remove(KEY_HEADER_STAT_4).remove(KEY_HEADER_STAT_5).remove("header_noroute_1").remove("header_noroute_2").remove("header_noroute_3").remove("header_noroute_4").remove("header_noroute_5").remove(KEY_SHOW_HAIRPINS).remove(KEY_SHOW_3D_ZOOM).remove(KEY_SHOW_HORIZON_ZOOM).remove(KEY_SHOW_CLIMB_ZOOM)            .remove(KEY_CHART_FIT_AXIS).remove(KEY_SHOW_EXAGGERATION_TAG).remove("chart_exaggeration")
            .remove("test_fit_axis_preset").remove("test_fit_axis_automatic").remove(KEY_CHART_LIGHT_BG).remove(KEY_CHART_LIGHT_STYLE).remove(KEY_SHOW_SURFACE_TEXTURES).remove(KEY_SHOW_ROUTE_DISTANCES_3D)
            .remove(KEY_MERGE_MODE_3D).remove(KEY_MERGE_SIMILAR_BLOCKS_3D).remove(KEY_PCT_LABEL_STYLE_3D).remove(KEY_MERGE_MARGIN_3D).remove(KEY_BLOCK_AVG_PCT_3D).remove(KEY_ROUND_BLOCK_GRADES_3D)
            .remove(KEY_HIDE_GRADE_RANGE_ENABLED_3D).remove(KEY_HIDE_GRADE_MIN_3D).remove(KEY_HIDE_GRADE_MAX_3D)
            .remove(KEY_SHOW_GEAR_BADGE).remove(KEY_SHOW_ROUTE_COMPASS).remove(KEY_SHOW_ROUTE_ELEVATION_3D)
            .apply()
    }

    fun applyVisualPreset(preset: String) {
        resetVisualDefaults() // cada plantilla parte siempre de los valores por defecto
        when (preset) {
            PRESET_MOUNTAIN -> {
                panButtonsPosition = "bottom"
                chartFitAxis = true
                pctLabelStyle3d = PCT_STYLE_CLEAN
            }
            PRESET_FLAT_GRAVEL -> {
                chartFitAxis = true
                showSurfaceTextures = true
                show3dRamps = false
                showHairpins = false
                show3dCotas = false
                pctLabelStyle3d = PCT_STYLE_CLEAN
                mergeBlocksMode3d = MERGE_ALWAYS
                hideGradeRangeEnabled3d = true
                hideGradeMin3d = -2f
                hideGradeMax3d = 2f
            }
            PRESET_RACE -> {
                show3dRouteName = false
                show3dCotas = false
                show3dZoomControls = false
                showHorizonZoomControls = false
                showRouteCompass = false
                pctLabelStyle3d = PCT_STYLE_CLEAN
            }
            PRESET_CLEAN -> {
                show3dHeaderStats = false
                show3dRouteName = false
                show3dCotas = false
                show3dRamps = false
                showHairpins = false
                showGearBadge = false
                show3dScaleBar = false
                show3dBlockLegend = false
                showClimbScaleBar = false
                showRouteCompass = false
                pctLabelStyle3d = PCT_STYLE_CLEAN
                mergeBlocksMode3d = MERGE_ALWAYS
            }
        }
        prefs.edit().putString(KEY_VISUAL_PRESET, preset).putString(KEY_VISUAL_PRESET_STATE, visualState()).apply()
    }
    // Tema del panel de ajustes: "dark" (por defecto), "light" o "auto" (sigue al sistema)
    var panelTheme: String
        get() = prefs.getString(KEY_PANEL_THEME, PanelTheme.DARK) ?: PanelTheme.DARK
        set(value) = prefs.edit().putString(KEY_PANEL_THEME, value).apply()

    companion object {
        private const val KEY_PANEL_THEME = "panel_theme"
        const val PRESET_MOUNTAIN = "mountain"
        const val PRESET_FLAT_GRAVEL = "flat_gravel"
        const val PRESET_RACE = "race"
        const val PRESET_CLEAN = "clean"
        private const val KEY_CLIMB_ALERT = "climb_alert_enabled"
        private const val KEY_SHOW_ROUTE_ELEVATION_3D = "show_route_elevation_3d"
        const val ROUTE_INFO_RIGHT = "right"
        const val ROUTE_INFO_LEFT = "left"
        private const val KEY_ROUTE_INFO_SIDE_3D = "route_info_side_3d"
        private const val KEY_MERGE_MARGIN_3D = "merge_margin_pct_3d"
        const val PCT_STYLE_PILL = "pill"
        const val PCT_STYLE_CLEAN = "clean"
        private const val KEY_PCT_LABEL_STYLE_3D = "pct_label_style_3d"
        const val BEACON_MODE_ANCHOR = "anchor"
        const val BEACON_MODE_PAGED = "paged"
        private const val KEY_BEACON_MODE_3D = "beacon_mode_3d"
        private const val KEY_SHOW_ROUTE_DISTANCES_3D = "show_route_distances_3d"
        private const val KEY_MERGE_SIMILAR_BLOCKS_3D = "merge_similar_blocks_3d"
        private const val KEY_MERGE_MODE_3D = "merge_blocks_mode_3d"
        const val MERGE_OFF = "off"
        const val MERGE_AUTO = "auto"
        const val MERGE_ALWAYS = "always"
        private const val KEY_HIDE_GRADE_RANGE_ENABLED_3D = "hide_grade_range_enabled_3d"
        private const val KEY_HIDE_GRADE_MIN_3D = "hide_grade_min_3d"
        private const val KEY_HIDE_GRADE_MAX_3D = "hide_grade_max_3d"
        private const val KEY_GEAR_EFFORT = "gear_effort_enabled"
        private const val KEY_RIDER_WEIGHT = "rider_weight_kg"
        private const val KEY_MAX_HR = "max_heart_rate"
        private const val PREFS_NAME = "altgraph_settings"
        private const val KEY_FONT_FAMILY = "font_family_key"
        private const val KEY_BLOCK_SIZE = "block_size_meters"
        private const val KEY_THRESHOLD_ATTACK = "threshold_attack_pct"
        private const val KEY_TARGET_VAM = "target_vam"
        private const val KEY_ATTACK_ALERT_ENABLED = "attack_alert_enabled"
        private const val KEY_ASPHALT_FACTOR = "asphalt_factor"
        private const val KEY_FONT_SIZE_3D_SCALE = "font_size_3d_scale"
        private const val KEY_SHOW_BLOCK_PERCENTAGES = "show_block_percentages"
        private const val KEY_LOOKAHEAD_METERS_3D = "lookahead_meters_3d"
        private const val KEY_SHOW_GEAR_BADGE = "show_gear_badge"
        private const val KEY_SHOW_3D_COTAS = "show_3d_cotas"
        private const val KEY_SHOW_3D_RAMPS = "show_3d_ramps"
        private const val KEY_SHOW_MAX_GRADIENT = "show_max_gradient"
        private const val KEY_SHOW_3D_HEADER_STATS = "show_3d_header_stats"
        private const val KEY_HEADER_STAT_1 = "header_stat_1"
        private const val KEY_BLOCK_AVG_PCT_3D = "block_avg_pct_3d"
        private const val KEY_ROUND_BLOCK_GRADES_3D = "round_block_grades_3d"
        private const val KEY_HEADER_STAT_2 = "header_stat_2"
        private const val KEY_HEADER_STAT_3 = "header_stat_3"
        private const val KEY_HEADER_STAT_4 = "header_stat_4"
        private const val KEY_HEADER_STAT_5 = "header_stat_5"
        const val HEADER_STAT_NONE = "none"
        const val HEADER_STAT_CURRENT = "current"
        const val HEADER_STAT_AVG = "avg"
        const val HEADER_STAT_MAX = "max"
        const val HEADER_STAT_ROUTE = "route"
        const val HEADER_STAT_LEFT = "left"
        const val HEADER_STAT_DIST = "dist"
        const val HEADER_STAT_ASC_TOTAL = "asc_total"
        const val HEADER_STAT_ASC_LEFT = "asc_left"
        const val HEADER_STAT_ELEV = "elev"
        const val HEADER_STAT_TOP_DIST = "top_dist"
        const val HEADER_STAT_TOP_ELEV = "top_elev"
        const val HEADER_STAT_NEXT_DIST = "next_dist"
        const val HEADER_STAT_NEXT_LEN = "next_len"
        const val HEADER_STAT_NEXT_GAIN = "next_gain"
        const val HEADER_STAT_NEXT_GRADE = "next_grade"
        const val HEADER_STAT_RESUPPLY = "resupply"
        const val HEADER_STAT_ETA = "eta"
        const val HEADER_STAT_PACE = "pace"
        const val HEADER_STAT_RIDE_ASC = "ride_asc"
        const val HEADER_STAT_RIDE_DIST = "ride_dist"
        const val HEADER_STAT_SPEED = "speed"
        const val HEADER_STAT_AVG_SPEED = "avg_speed"
        const val HEADER_STAT_POWER = "power"
        const val HEADER_STAT_HEART_RATE = "heart_rate"
        const val HEADER_STAT_CADENCE = "cadence"
        const val HEADER_STAT_KAROO_ASCENT = "karoo_ascent"
        const val HEADER_STAT_KAROO_GRADE = "karoo_grade"
        const val HEADER_STAT_NORMALIZED_POWER = "normalized_power"
        const val HEADER_STAT_KAROO_ELEVATION = "karoo_elevation"
        const val HEADER_STAT_KAROO_SPEED = "karoo_speed"
        const val HEADER_STAT_KAROO_DISTANCE = "karoo_distance"
        const val HEADER_STAT_POWER_TO_WEIGHT = "power_to_weight"
        const val HEADER_STAT_AVERAGE_POWER = "average_power"
        val KAROO_HEADER_STAT_KEYS = listOf(
            HEADER_STAT_KAROO_ASCENT, HEADER_STAT_KAROO_GRADE, HEADER_STAT_NORMALIZED_POWER, HEADER_STAT_KAROO_ELEVATION,
            HEADER_STAT_KAROO_SPEED, HEADER_STAT_KAROO_DISTANCE, HEADER_STAT_POWER_TO_WEIGHT, HEADER_STAT_AVERAGE_POWER
        )
        val SENSOR_HEADER_STAT_KEYS = KAROO_HEADER_STAT_KEYS + listOf(HEADER_STAT_POWER, HEADER_STAT_HEART_RATE, HEADER_STAT_CADENCE)
        // Metricas que tienen sentido sin ruta, en el orden del selector
        val NOROUTE_STAT_KEYS = listOf(
            HEADER_STAT_NONE, HEADER_STAT_CURRENT, HEADER_STAT_AVG, HEADER_STAT_MAX,
            HEADER_STAT_ELEV, HEADER_STAT_RIDE_ASC, HEADER_STAT_RIDE_DIST,
            HEADER_STAT_SPEED, HEADER_STAT_AVG_SPEED,
            HEADER_STAT_POWER, HEADER_STAT_HEART_RATE, HEADER_STAT_CADENCE
        ) + KAROO_HEADER_STAT_KEYS
        val NOROUTE_DEFAULTS = listOf(HEADER_STAT_RIDE_ASC, HEADER_STAT_ELEV, HEADER_STAT_RIDE_DIST, HEADER_STAT_CURRENT, HEADER_STAT_MAX)
        val HEADER_STAT_KEYS = listOf(
            HEADER_STAT_NONE, HEADER_STAT_CURRENT, HEADER_STAT_AVG, HEADER_STAT_MAX, HEADER_STAT_ROUTE, HEADER_STAT_LEFT, HEADER_STAT_DIST,
            HEADER_STAT_ASC_TOTAL, HEADER_STAT_ASC_LEFT, HEADER_STAT_ELEV, HEADER_STAT_TOP_DIST, HEADER_STAT_TOP_ELEV,
            HEADER_STAT_NEXT_DIST, HEADER_STAT_NEXT_LEN, HEADER_STAT_NEXT_GAIN, HEADER_STAT_NEXT_GRADE,
            HEADER_STAT_RESUPPLY, HEADER_STAT_ETA, HEADER_STAT_PACE
        ) + KAROO_HEADER_STAT_KEYS
        private const val KEY_SHOW_3D_ROUTE_NAME = "show_3d_route_name"
        private const val KEY_SHOW_3D_SCALE_BAR = "show_3d_scale_bar"
        private const val KEY_SHOW_3D_BLOCK_LEGEND = "show_3d_block_legend"
        private const val KEY_USE_IMPERIAL_UNITS = "use_imperial_units"
        private const val KEY_VISUAL_PRESET = "visual_preset"
        private const val KEY_VISUAL_PRESET_STATE = "visual_preset_state"
        private const val KEY_SHOW_ASCENT_PACE = "show_ascent_pace"
        private const val KEY_SHOW_ETA = "show_eta"
        private const val KEY_SHOW_CLIMB_DIFFICULTY = "show_climb_difficulty"
        private const val KEY_SHOW_NEXT_RESUPPLY = "show_next_resupply"
        private const val KEY_ADAPT_GRADE_TEXT = "adapt_grade_text_colors"
        private const val KEY_SHOW_CLIMB_SCALE_BAR = "show_climb_scale_bar"
        private const val KEY_SHOW_ROUTE_COMPASS = "show_route_compass"
        private const val KEY_ROTATE_90_CW = "rotate_90_clockwise"
        private const val KEY_CLIMB_ROTATE_90_CW = "climb_rotate_90_clockwise"
        private const val KEY_SHOW_CLIMB_NAME_IN_VIEWER = "show_climb_name_in_viewer"
        private const val KEY_CLIMB_VIEWER_ZOOM_AT_TOP = "climb_viewer_zoom_at_top"
        private const val KEY_ROUTE_MAP_HEADING_UP = "route_map_heading_up"
        private const val KEY_VISIBLE_BLOCKS_COUNT = "visible_blocks_count"
        private const val KEY_RAMP_MIN_SLOPE = "ramp_min_slope_pct"
        private const val KEY_RAMP_MAX_SLOPE = "ramp_max_slope_pct"
        private const val KEY_USE_TOPOGRAPHIC_CALCULATION = "use_topographic_calculation"
        private const val KEY_SHOW_HAIRPINS = "show_hairpins"
        private const val KEY_SHOW_POIS = "show_pois"
        private const val KEY_POI_TYPES_ENABLED = "poi_types_enabled"
        private const val KEY_SHOW_3D_ZOOM = "show_3d_zoom_controls"
        private const val KEY_SHOW_HORIZON_ZOOM = "show_horizon_zoom_controls"
        private const val KEY_SHOW_CLIMB_ZOOM = "show_climb_zoom_controls"
        private const val KEY_MATCH_3D_TO_RADAR_ZOOM = "match_3d_to_radar_zoom"
        private const val KEY_GEAR_CHAINRINGS = "gear_chainrings"
        private const val KEY_GEAR_CASSETTE = "gear_cassette"
        private const val KEY_BEACON_COLOR = "beacon_color"
        private const val KEY_BEACON_SIZE = "beacon_size"
        private const val KEY_BEACON_SHAPE = "beacon_shape"
        private const val KEY_SHOW_RIDER_BEACON = "show_rider_beacon"
        private const val KEY_PAN_BUTTONS_POSITION = "pan_buttons_position"
        private const val KEY_SHOW_SURFACE_TEXTURES = "show_surface_textures"
        private const val KEY_CUSTOM_MAP_PROVIDER = "custom_map_provider_key"
        private const val KEY_ALTIMETRIA_STYLE = "altimetria_style_key"
        private const val KEY_PROFILE_COLOR_SCHEME = "profile_color_scheme"
        private const val KEY_CLIMB_ALTIMETRIA_STYLE = "climb_altimetria_style_key"

        private const val KEY_CHART_FIT_AXIS = "chart_fit_axis"
        private const val KEY_SHOW_EXAGGERATION_TAG = "show_exaggeration_tag"
        private const val KEY_CHART_LIGHT_BG = "chart_light_bg"
        private const val KEY_CHART_LIGHT_STYLE = "chart_light_style"
        private const val KEY_ROAD_HORIZON_ENABLED = "road_horizon_enabled"
        private const val KEY_SMART_ZOOM_ENABLED = "smart_zoom_enabled"
        private const val KEY_OASIS_TRACKING_ENABLED = "oasis_tracking_enabled"
        private const val KEY_SWITCHBACK_RENDERING_ENABLED = "switchback_rendering_enabled"
        private const val KEY_ENERGY_MANAGEMENT_ENABLED = "energy_management_enabled"

        private const val KEY_LICENSE_KEY = "license_key"
        private const val KEY_WEATHER_OVERLAY_ENABLED = "weather_overlay_enabled"
        private const val KEY_STRAVA_SEGMENTS_ENABLED = "strava_segments_enabled"
        private const val KEY_ELITE_RADAR_ENABLED = "elite_radar_enabled"
        private const val KEY_ELITE_GHOST_ENABLED = "elite_ghost_enabled"
        private const val KEY_ELITE_GHOST_STYLE = "elite_ghost_style"
        private const val KEY_ELITE_ENERGY_BAR_ENABLED = "elite_energy_bar_enabled"
        private const val KEY_ELITE_POI_RULER_ENABLED = "elite_poi_ruler_enabled"
        private const val KEY_ELITE_HISTOGRAM_ENABLED = "elite_histogram_enabled"
        private const val KEY_ELITE_RADAR_3D_ENABLED = "elite_radar_3d_enabled"
        private const val KEY_ELITE_RADAR_THEME = "elite_radar_theme"
        private const val KEY_ELITE_RADAR_CORNERS = "elite_radar_corners"
        private const val KEY_ELITE_POWER_BAR_ENABLED = "elite_power_bar_enabled"
        private const val KEY_ELITE_RADAR_ALERTS_ENABLED = "elite_radar_alerts_enabled"
        private const val KEY_ELITE_POWER_GUIDE_ENABLED = "elite_power_guide_enabled"
        private const val KEY_ELITE_SMOOTH_GRADIENTS_ENABLED = "elite_smooth_gradients_enabled"
        private const val KEY_ELITE_PROFILE_TV_2D_ROTATE = "elite_profile_tv_2d_rotate"
        private const val KEY_ELITE_PROFILE_TV_COLOR = "elite_profile_tv_color"
        private const val KEY_ELITE_HIGHLIGHT_CLIMBS = "elite_highlight_climbs"
        private const val KEY_ELITE_PROFILE_TV_SHOW_CLIMB_NAMES = "elite_profile_tv_show_climb_names"
        private const val KEY_ELITE_MAP_OVERLAY_MODE = "elite_map_overlay_mode"
        private const val KEY_ELITE_SMOOTH_MAP_OVERLAY = "elite_smooth_map_overlay"
        private const val KEY_ELITE_CUSTOM_CLIMBS_ENABLED = "elite_custom_climbs_enabled"
        private const val KEY_USER_FTP = "user_ftp"
        private const val KEY_USER_WPRIME = "user_wprime"
        private const val KEY_WBAL_OVERLAY_ENABLED = "wbal_overlay_enabled"
        private const val KEY_GEAR_WALL_ENABLED = "gear_wall_enabled"
        private const val KEY_VOICE_DIRECTOR_ENABLED = "voice_director_enabled"
        private const val KEY_VOICE_CLIMBS_ENABLED = "voice_climbs_enabled"
        private const val KEY_VOICE_CLIMB_SUMMARY = "voice_climb_summary"
        private const val KEY_VOICE_STEEP_ENABLED = "voice_steep_enabled"
        private const val KEY_VOICE_STEEP_THRESHOLD = "voice_steep_threshold"
        private const val KEY_VOICE_GEAR_WALL_ENABLED = "voice_gear_wall_enabled"
        private const val KEY_VOICE_HAIRPINS_ENABLED = "voice_hairpins_enabled"
        private const val KEY_VOICE_KGHOST_ENABLED = "voice_kghost_enabled"
        private const val KEY_VOICE_KGHOST_INTERVAL = "voice_kghost_interval"
        private const val KEY_VOICE_POIS_ENABLED = "voice_pois_enabled"
        private const val KEY_VOICE_SURFACES_ENABLED = "voice_surfaces_enabled"
        private const val KEY_VOICE_ELEVATION_MILESTONES = "voice_elevation_milestones"
        private const val KEY_VOICE_PERIODIC_REPORT = "voice_periodic_report"
        private const val KEY_VOICE_PERIODIC_INTERVAL_KM = "voice_periodic_interval_km"
        private const val KEY_VOICE_CADENCE_ALERT = "voice_cadence_alert"
        private const val KEY_VOICE_PRE_CHIME = "voice_pre_chime"
        private const val KEY_VOICE_SPEECH_RATE = "voice_speech_rate"
        private const val KEY_ELITE_RADAR_RESOLUTION = "elite_radar_resolution"

        @Volatile
        private var INSTANCE: AppPreferences? = null

        fun getInstance(context: Context): AppPreferences {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppPreferences(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}

enum class AltimetriaStyle(val key: String, val icon: String, val titleRes: Int, val descRes: Int) {
    CLASSIC(
        key = "classic",
        icon = "",
        titleRes = R.string.style_classic_title,
        descRes = R.string.style_classic_desc
    ),
    HORIZON_ISOMETRIC(
        key = "horizon_iso",
        icon = "",
        titleRes = R.string.style_horizon_title,
        descRes = R.string.style_horizon_desc
    ),
    TACTICAL_OASES(
        key = "tactical_oases",
        icon = "",
        titleRes = R.string.style_oasis_title,
        descRes = R.string.style_oasis_desc
    ),
    DYNAMIC_FORCE_FIELD(
        key = "force_field",
        icon = "",
        titleRes = R.string.style_force_title,
        descRes = R.string.style_force_desc
    ),
    MONOLITHIC_OBSIDIAN(
        key = "monolithic",
        icon = "",
        titleRes = R.string.style_monolith_title,
        descRes = R.string.style_monolith_desc
    ),
    GLOBAL_ISOMETRIC(
        key = "global_iso",
        icon = "",
        titleRes = R.string.style_global_title,
        descRes = R.string.style_global_desc
    ),
    HILLSHADE_APEX(
        key = "hillshade_apex",
        icon = "",
        titleRes = R.string.style_hillshade_title,
        descRes = R.string.style_hillshade_desc
    );

    companion object {
        fun fromKey(key: String): AltimetriaStyle {
            return entries.find { it.key == key } ?: CLASSIC
        }
    }
}

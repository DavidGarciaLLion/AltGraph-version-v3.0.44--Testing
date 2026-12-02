package com.example.altgraph

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.Emitter
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.DataPoint
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

class Altimetria3DGraphDataType(extension: String) : DataTypeImpl(extension, "altimetria_3d") {

    // Un solo receiver por campo aunque haya varias vistas abiertas: con uno por vista
    // cada toque hacía zoom/pan varias veces
    private val zoomReceiverRef = RefCounted<Pair<Context, BroadcastReceiver>> { (ctx, r) ->
        try { ctx.unregisterReceiver(r) } catch (e: Exception) {}
    }

    // Despierta el bucle de dibujo al pulsar zoom o paso de página
    private val refreshChannel = Channel<Unit>(Channel.CONFLATED)

    // Zoom por toque: los toques sueltos repiten el sentido actual (acercar al principio); un doble toque rápido lo invierte
    private var lastTapAt = 0L
    private var tapPrevLookahead: Int? = null
    private var tapZoomOut = false

    private fun tapStep(curr: Int, routeMaxMeters: Int?): Int =
        if (tapZoomOut) zoomOutStep(curr, routeMaxMeters) else zoomInStep(curr)

    private fun zoomInStep(curr: Int): Int = ZoomLadder.zoomIn(curr)

    private fun zoomOutStep(curr: Int, routeMaxMeters: Int?): Int = ZoomLadder.zoomOut(curr, routeMaxMeters)

    companion object {
        const val ACTION_CYCLE_3D_ZOOM = "com.example.altgraph.ACTION_CYCLE_3D_ZOOM"
        const val ACTION_ZOOM_IN = "com.example.altgraph.ACTION_ZOOM_IN"
        const val ACTION_ZOOM_OUT = "com.example.altgraph.ACTION_ZOOM_OUT"
        const val ACTION_TAP_ZOOM = "com.example.altgraph.ACTION_TAP_ZOOM"
        private const val DOUBLE_TAP_MS = 350L
        private const val MIN_LOOKAHEAD_M = 50
        private const val DEFAULT_LOOKAHEAD_M = 350
        const val ACTION_TOGGLE_COMPASS = "com.example.altgraph.ACTION_TOGGLE_COMPASS"
        const val ACTION_PAN_LEFT = "com.example.altgraph.ACTION_PAN_LEFT"
        const val ACTION_PAN_RIGHT = "com.example.altgraph.ACTION_PAN_RIGHT"
    }

    override fun startStream(emitter: Emitter<StreamState>) {
        val latch = CancelLatch()
        emitter.setCancellable { latch.cancel() }
        AltgraphRepository.hold(emitter)
        val job = CoroutineScope(Dispatchers.Default).launch {
            while (isActive) {
                val snap = AltgraphRepository.snapshot.value
                if (snap != null) {
                    val strategy = snap.strategy
                    safeUpdate(onDead = { cancel(); AltgraphRepository.release(emitter) }) {
                        emitter.onNext(
                            StreamState.Streaming(
                                DataPoint(
                                    dataTypeId = dataTypeId,
                                    values = mapOf(
                                        DataType.Field.SINGLE to strategy.avgGrade,
                                        "remaining_distance" to strategy.remainingDistance,
                                        "time_to_summit" to strategy.timeToSummit.toDouble(),
                                        "total_fatigue_grade" to strategy.totalFatigueGrade.toDouble()
                                    )
                                )
                            )
                        )
                    }
                }
                delay(1000)
            }
        }
        latch.attach(job) {
            AltgraphRepository.release(emitter)
        }
    }


    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        val latch = CancelLatch()
        emitter.setCancellable { latch.cancel() }
        emitter.onNext(UpdateGraphicConfig(showHeader = false))

        AltgraphRepository.hold(emitter)

        zoomReceiverRef.acquire(emitter) {
            val zoomReceiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    // Redibujar en cuanto cambia el ajuste (después de guardarlo), sin esperar al siguiente ciclo de 1 s
                    try {
                    // Sin ruta, el zoom máximo es la distancia predictiva del horizonte
                    val routeMaxMeters = AltgraphRepository.snapshot.value?.let { s ->
                        s.routeTotalLength.takeIf { it > 500.0 }?.toInt()
                            ?: if (s.strategy.isHorizon && ctx != null) AppPreferences.getInstance(ctx).horizonDistanceM else null
                    }
                    val hzSnap = AltgraphRepository.snapshot.value
                    val inHorizon = hzSnap != null && hzSnap.strategy.isHorizon && hzSnap.routeTotalLength <= 0.0
                    val isZoomAction = intent?.action == ACTION_TAP_ZOOM || intent?.action == ACTION_ZOOM_IN || intent?.action == ACTION_ZOOM_OUT
                    if (ctx != null && inHorizon && isZoomAction) {
                        // Horizonte Táctico: la vista parte de la distancia predictiva; el toque baja de nivel y vuelve a ella
                        val prefs = AppPreferences.getInstance(ctx)
                        val pred = prefs.horizonDistanceM
                        val view = prefs.horizonViewM
                        prefs.horizonViewM = when (intent?.action) {
                            ACTION_ZOOM_IN -> ZoomLadder.horizonIn(view, pred)
                            ACTION_ZOOM_OUT -> ZoomLadder.horizonOut(view, pred)
                            else -> ZoomLadder.horizonCycle(view, pred)
                        }
                    } else if (intent?.action == ACTION_TAP_ZOOM && ctx != null) {
                        val prefs = AppPreferences.getInstance(ctx)
                        val now = SystemClock.elapsedRealtime()
                        val curr = routeMaxMeters?.let { minOf(prefs.lookaheadMeters3d, it) } ?: prefs.lookaheadMeters3d
                        if (tapPrevLookahead != null && now - lastTapAt <= DOUBLE_TAP_MS) {
                            // Doble toque rápido: deshace el paso del primer toque, invierte el sentido (acercar <-> alejar) y da un paso en el nuevo
                            tapZoomOut = !tapZoomOut
                            prefs.lookaheadMeters3d = tapStep(tapPrevLookahead!!, routeMaxMeters)
                            tapPrevLookahead = null
                        } else {
                            // Toque suelto: un paso en el sentido actual; si ya no se puede seguir, el sentido se invierte solo
                            var next = tapStep(curr, routeMaxMeters)
                            if (next == curr) {
                                tapZoomOut = !tapZoomOut
                                next = tapStep(curr, routeMaxMeters)
                            }
                            tapPrevLookahead = curr
                            lastTapAt = now
                            prefs.lookaheadMeters3d = next
                        }
                        prefs.smartZoomEnabled = false
                        if (AltgraphRepository.snapshot.value?.hasRoute == true) prefs.speedZoomEnabled = false
                    } else if (intent?.action == ACTION_ZOOM_IN && ctx != null) {
                        val prefs = AppPreferences.getInstance(ctx)
                        val curr = routeMaxMeters?.let { minOf(prefs.lookaheadMeters3d, it) } ?: prefs.lookaheadMeters3d
                        val nextVal = zoomInStep(curr)
                        prefs.lookaheadMeters3d = nextVal
                        prefs.smartZoomEnabled = false
                        if (AltgraphRepository.snapshot.value?.hasRoute == true) prefs.speedZoomEnabled = false
                    } else if (intent?.action == ACTION_ZOOM_OUT && ctx != null) {
                        val prefs = AppPreferences.getInstance(ctx)
                        val curr = routeMaxMeters?.let { minOf(prefs.lookaheadMeters3d, it) } ?: prefs.lookaheadMeters3d
                        val maxAllowed = routeMaxMeters ?: 200000
                        if (curr >= maxAllowed) {
                            // Ya estamos al zoom máximo permitido (ruta completa o 200km)
                            return
                        }
                        prefs.lookaheadMeters3d = zoomOutStep(curr, routeMaxMeters)
                        prefs.smartZoomEnabled = false
                        if (AltgraphRepository.snapshot.value?.hasRoute == true) prefs.speedZoomEnabled = false
                    } else if (intent?.action == ACTION_TOGGLE_COMPASS && ctx != null) {
                        val prefs = AppPreferences.getInstance(ctx)
                        prefs.routeMapHeadingUp = !prefs.routeMapHeadingUp
                    } else if (intent?.action == ACTION_PAN_LEFT && ctx != null) {
                        val prefs = AppPreferences.getInstance(ctx)
                        val step = prefs.lookaheadMeters3d / 3.0
                        AltgraphRepository.pan3d(-step)
                    } else if (intent?.action == ACTION_PAN_RIGHT && ctx != null) {
                        val prefs = AppPreferences.getInstance(ctx)
                        val step = prefs.lookaheadMeters3d / 3.0
                        AltgraphRepository.pan3d(step)
                    }
                    } finally {
                        refreshChannel.trySend(Unit)
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(ACTION_ZOOM_IN)
                addAction(ACTION_ZOOM_OUT)
                addAction(ACTION_TAP_ZOOM)
                addAction(ACTION_TOGGLE_COMPASS)
                addAction(ACTION_PAN_LEFT)
                addAction(ACTION_PAN_RIGHT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.applicationContext.registerReceiver(zoomReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.applicationContext.registerReceiver(zoomReceiver, filter)
            }
            context.applicationContext to zoomReceiver
        }

        val altimetria3DView = Altimetria3DView(context)
        val w = if (config.viewSize.first > 0) config.viewSize.first else 480
        val h = if (config.viewSize.second > 0) config.viewSize.second else 240

        altimetria3DView.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        altimetria3DView.layout(0, 0, w, h)

        var cachedBitmap: Bitmap? = null
        var cachedCanvas: Canvas? = null
        var lastFrame: List<Any?>? = null

        val viewJob = CoroutineScope(Dispatchers.Default).launch {
            while (isActive) {
                val snap = AltgraphRepository.snapshot.value
                if (snap != null) {
                    safeUpdate(onDead = { cancel(); AltgraphRepository.release(emitter) }) {
                        // Suspend (con paneo calcula en el hilo del calculador); dentro de safeUpdate para que un fallo no mate el bucle
                        val strategy = AltgraphRepository.strategyFor3D(snap)
                        val prefs = AppPreferences.getInstance(context)
                        // Sin ruta el gráfico es el Horizonte Táctico; con ruta, la Ruta Global: cada uno tiene su propio ajuste de botones de zoom
                        val zoomControls = if (strategy.routeTotalLength <= 0.0) prefs.showHorizonZoomControls && !prefs.horizonMatchRadarZoom
                            else prefs.show3dZoomControls && !prefs.match3dToRadarZoom // con el zoom ligado al radar no hay botones
                        val startElev = if (strategy.windowStartElevation > 0.0) strategy.windowStartElevation else snap.currentElevation

                        // Nada ha cambiado (parado, sin ruta...): no redibujar ni reenviar el bitmap.
                        // Es el campo más caro: render 3D por software y bitmap grande por Binder.
                        val headerKeys = if (snap.hasRoute) listOf(prefs.headerStat1, prefs.headerStat2, prefs.headerStat3,
                            prefs.headerStat4, prefs.headerStat5) else (1..5).map { prefs.headerStatNoRoute(it) }
                        val sensorFieldsSelected = usesHeaderSensorData(headerKeys)
                        val frame = listOf(strategy, startElev, snap.instantBarometricGrade, snap.currentHeading,
                            prefs.snapshot, if (sensorFieldsSelected) snap.headerSensors else null)
                        // El eje ajustado se anima entre redibujados: mientras se mueve hay que seguir pintando aunque no cambie nada más
                        if (frame == lastFrame && !altimetria3DView.axisAnimating) return@safeUpdate
                        altimetria3DView.oasisDistanceToNextCrucible = strategy.oasisDistanceToNextCrucible
                        altimetria3DView.flatProfile = prefs.flatProfile3d
                        altimetria3DView.showBlockLines = prefs.showBlockLines3d
                        altimetria3DView.showCotaLines = prefs.showCotaLines3d
                        altimetria3DView.energyBatteryLevel = strategy.energyBatteryLevel
                
                        // ELITE & W'bal
                        altimetria3DView.stravaSegmentDistance = strategy.stravaSegmentDistance
                        altimetria3DView.stravaPrGhostDistance = strategy.stravaPrGhostDistance
                        altimetria3DView.windEffectIntensity = strategy.windEffectIntensity
                        altimetria3DView.wbal = snap.wbal
                        altimetria3DView.wbalFailureMeters = snap.wbalFailureMeters
                        altimetria3DView.wPrime = prefs.userWPrime
                        altimetria3DView.currentCadence = strategy.currentCadence
                        altimetria3DView.gearEffortEnabled = prefs.gearEffortEnabled
                        altimetria3DView.gearFtp = prefs.userFtp
                        altimetria3DView.gearWeightKg = prefs.riderWeightKg.toDouble()
                        altimetria3DView.gearMaxHr = prefs.maxHeartRate
                        altimetria3DView.gearHeartRate = strategy.currentHeartRate
                        altimetria3DView.currentSpeedMs = snap.currentSpeed
                        altimetria3DView.showGearBadge = prefs.showGearBadge
                        altimetria3DView.pctLabelStyle = prefs.pctLabelStyle3d
                        altimetria3DView.liveGearGrade = strategy.gearGrade
                        altimetria3DView.routeTotalAscent = strategy.routeTotalAscent
                        altimetria3DView.routeRemainingAscent = strategy.routeRemainingAscent
                        altimetria3DView.nextResupplyMeters = strategy.nextResupplyMeters
                        altimetria3DView.etaFinishMinutes = strategy.etaFinishMinutes
                        altimetria3DView.ascentPaceMetersPerHour = strategy.ascentPaceMetersPerHour
                        altimetria3DView.beaconElevation = strategy.beaconElevation
                        altimetria3DView.distToClimbTop = strategy.distToClimbTop
                        altimetria3DView.elevToClimbTop = strategy.elevToClimbTop
                        altimetria3DView.distToNextClimb = strategy.distToNextClimb
                        altimetria3DView.nextClimbLength = strategy.nextClimbLength
                        altimetria3DView.nextClimbGain = strategy.nextClimbGain
                        altimetria3DView.nextClimbGrade = strategy.nextClimbGrade
                        altimetria3DView.mergeBlocksMode = prefs.mergeBlocksMode3d
                        altimetria3DView.mergeMarginPct = prefs.mergeMarginPct3d
                        altimetria3DView.hideGradeRangeEnabled = prefs.hideGradeRangeEnabled3d
                        altimetria3DView.roundBlockGrades = prefs.roundBlockGrades3d
                        altimetria3DView.hideGradeMin = prefs.hideGradeMin3d
                        altimetria3DView.hideGradeMax = prefs.hideGradeMax3d
                        altimetria3DView.showRouteDistances = prefs.showRouteDistances3d
                        altimetria3DView.routeInfoOnLeft = prefs.routeInfoSide3d == AppPreferences.ROUTE_INFO_LEFT
                        altimetria3DView.routeShowElevation = prefs.showRouteElevation3d
                        altimetria3DView.gearWallEnabled = prefs.gearWallEnabled
                        altimetria3DView.gearChainrings = prefs.gearChainrings
                        altimetria3DView.gearCassette = prefs.gearCassette
                        val isHeadingUp = prefs.routeMapHeadingUp
                        val mapRotAngle = if (isHeadingUp) {
                            // Si el heading es 90, la cámara apunta al este, así que rotamos -90 para que apunte arriba
                            -snap.currentHeading 
                        } else {
                            0.0 
                        }
                
                        altimetria3DView.hasLoadedRoute = snap.hasRoute
                        altimetria3DView.headerSensors = snap.headerSensors
                        altimetria3DView.horizonUpdateMessage = strategy.horizonUpdateMessage
                        altimetria3DView.horizonRoadMarkers = strategy.horizonRoadMarkers
                        altimetria3DView.horizonProfileRange = strategy.horizonProfileRange
                        altimetria3DView.isHorizonProfile = strategy.isHorizon
                        altimetria3DView.horizonGuessWindowMeters = strategy.horizonGuessWindowMeters
                        altimetria3DView.rideAscentM = snap.rideAscentM
                        altimetria3DView.rideDistanceM = snap.rideDistanceM
                        altimetria3DView.rideAverageSpeedMs = snap.rideAverageSpeed
                        altimetria3DView.update3DData(
                            blocks = strategy.nextBlocks,
                            elevation = startElev,
                            maxElev = 727.0,
                            grade = snap.instantBarometricGrade,
                            remainingDist = strategy.remainingDistance,
                            blockSizeMeters = strategy.blockSizeMeters,
                            fontScale = prefs.fontSize3dScale,
                            lookaheadMeters = strategy.windowLengthMeters.toInt(),
                            showCotas = prefs.show3dCotas,
                            showRamps = prefs.show3dRamps,
                            showMaxGrade = true,
                            fontFamilyKey = prefs.fontFamilyKey,
                            rotate90 = prefs.rotate90Clockwise,
                            rampMinSlope = prefs.rampMinSlopePct,
                            rampMaxSlope = prefs.rampMaxSlopePct,
                            showHairpins = prefs.showHairpins,
                            showPois = prefs.showPois && prefs.poiTypesEnabled.isNotEmpty(),
                            hairpins = strategy.hairpins,
                            pois = strategy.pois,
                            showZoomControls = zoomControls,
                            curvatureOffsets = strategy.curvatureOffsets,
                            riderProgress = strategy.riderProgress,
                            windowStartMeters = strategy.windowStartMeters,
                            subBlocks = strategy.subBlocks,
                            subBlockSizeMeters = strategy.subBlockSizeMeters,
                            majorBlockSizeMeters = strategy.majorBlockSizeMeters,
                            profileElevations = strategy.profileElevations,
                            showBlockPercentages = prefs.showBlockPercentages,
                            altimetriaStyle = prefs.altimetriaStyle,
                            targetVam = prefs.targetVam,
                            activeClimbs = snap.routeClimbs,
                            visibleAvgGrade = strategy.visibleAvgGrade,
                            visibleMaxGrade = strategy.visibleMaxGrade,
                            routeName = strategy.routeName,
                            showHeaderStats = prefs.show3dHeaderStats || prefs.show3dRouteName,
                            showRouteName = prefs.show3dRouteName,
                            showGradeStats = prefs.show3dHeaderStats,
                            routeCoords = strategy.routeCoords,
                            mapRotationAngle = mapRotAngle,
                            isHeadingUp = isHeadingUp,
                            showSurfaceTextures = prefs.showSurfaceTextures,
                            routeTotalLength = snap.routeTotalLength,
                            panButtonsPosition = prefs.panButtonsPosition,
                            beaconColor = prefs.beaconColor,
                            beaconSize = prefs.beaconSize,
                            beaconShape = prefs.beaconShape,
                            showRiderBeacon = prefs.showRiderBeacon,
                            gridOffsetMeters = strategy.gridOffsetMeters
                        )

                        if (cachedBitmap == null || cachedBitmap?.width != w || cachedBitmap?.height != h) {
                            // cachedBitmap?.recycle()
                            val newBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            cachedBitmap = newBmp
                            cachedCanvas = Canvas(newBmp)
                        }

                        val currentBmp = cachedBitmap!!
                        val currentCanvas = cachedCanvas!!
                        altimetria3DView.draw(currentCanvas)

                          // --- DRAW COMPASS ---
                          if (prefs.showRouteCompass && strategy.routeCoords.isNotEmpty() && prefs.altimetriaStyle == AltimetriaStyle.GLOBAL_ISOMETRIC) {
                              val rotate90 = prefs.rotate90Clockwise
                              val vw = if (rotate90) h.toFloat() else w.toFloat()
                              val vh = if (rotate90) w.toFloat() else h.toFloat()

                              val pillW = (vw * 0.24f).coerceIn(86f, 135f)
                              val pillH = (vh * 0.15f).coerceIn(26f, 40f)
                              val marginT = 4f
                              val marginR = 16f
                              val bottom = marginT + pillH
                      
                              val vCompassX = vw - marginR - (pillW / 2f)
                              val vCompassY = bottom + 35f
                      
                              currentCanvas.save()
                              if (rotate90) {
                                  currentCanvas.translate(w.toFloat(), 0f)
                                  currentCanvas.rotate(90f)
                              }
                      
                              val cx = vCompassX
                              val cy = vCompassY
                    
                              val compassInk = if (prefs.chartLightBackground) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                              val compassPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                  color = compassInk
                                  style = android.graphics.Paint.Style.STROKE
                                  strokeWidth = 3f
                              }
                              currentCanvas.drawCircle(cx, cy, 20f, compassPaint)
                      
                              val arrowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                  color = android.graphics.Color.RED
                                  style = android.graphics.Paint.Style.FILL
                              }
                              val bgArrowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                  color = android.graphics.Color.GRAY
                                  style = android.graphics.Paint.Style.FILL
                              }
                      
                              val angleOffset = if (isHeadingUp) -snap.currentHeading else 0.0
                      
                              currentCanvas.save()
                              currentCanvas.rotate(angleOffset.toFloat(), cx, cy)
                      
                              // Draw north arrow (red)
                              val pathNorth = android.graphics.Path()
                              pathNorth.moveTo(cx, cy - 20f)
                              pathNorth.lineTo(cx + 8f, cy)
                              pathNorth.lineTo(cx - 8f, cy)
                              pathNorth.close()
                              currentCanvas.drawPath(pathNorth, arrowPaint)
                      
                              // Draw south arrow (gray)
                              val pathSouth = android.graphics.Path()
                              pathSouth.moveTo(cx, cy + 20f)
                              pathSouth.lineTo(cx + 8f, cy)
                              pathSouth.lineTo(cx - 8f, cy)
                              pathSouth.close()
                              currentCanvas.drawPath(pathSouth, bgArrowPaint)
                      
                              currentCanvas.restore()
                      
                              // Draw text N
                              val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                  color = compassInk
                                  textSize = 14f
                                  textAlign = android.graphics.Paint.Align.CENTER
                                  typeface = android.graphics.Typeface.DEFAULT_BOLD
                              }
                      
                              if (!isHeadingUp) {
                                  currentCanvas.drawText("N", cx, cy - 25f, textPaint)
                              } else {
                                  // Letra "R" de Rumbo o "H" de Heading
                                  currentCanvas.drawText("H", cx, cy - 25f, textPaint)
                              }
                      
                              currentCanvas.restore()
                          }

                        val layoutId = if (prefs.rotate90Clockwise) R.layout.view_remote_3d_land else R.layout.view_remote_3d
                        val remoteViews = RemoteViews(context.packageName, layoutId)
                        remoteViews.setImageViewBitmap(R.id.img_graphic, currentBmp)

                        if (zoomControls) {
                            val intentZoomIn = Intent(ACTION_ZOOM_IN).apply { setPackage(context.packageName) }
                            val pendingZoomIn = PendingIntent.getBroadcast(context, 4, intentZoomIn, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

                            val intentZoomOut = Intent(ACTION_ZOOM_OUT).apply { setPackage(context.packageName) }
                            val pendingZoomOut = PendingIntent.getBroadcast(context, 5, intentZoomOut, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

                            remoteViews.setOnClickPendingIntent(R.id.btn_zoom_in, pendingZoomIn)
                            remoteViews.setOnClickPendingIntent(R.id.btn_zoom_out, pendingZoomOut)
                            remoteViews.setOnClickPendingIntent(R.id.btn_zoom_in_top, pendingZoomIn)
                            remoteViews.setOnClickPendingIntent(R.id.btn_zoom_out_top, pendingZoomOut)
                            if (prefs.chartLightBackground) {
                                for (id in intArrayOf(R.id.btn_zoom_in, R.id.btn_zoom_in_top, R.id.btn_zoom_out, R.id.btn_zoom_out_top)) {
                                    remoteViews.setInt(id, "setBackgroundResource", R.drawable.zoom_btn_bg_light)
                                    remoteViews.setTextColor(id, android.graphics.Color.parseColor("#0F172A"))
                                }
                            }

                            // Si el usuario deselecciona "Mostrar Pendiente Máxima" Y "Mostrar Datos en Encabezado",
                            // el espacio superior queda completamente despejado. En ese caso colocamos los botones centrados arriba
                            // para no estorbar a la gráfica lateralmente. Si cualquiera está activa, los botones van al lateral.
                            // La pendiente máxima solo se dibuja dentro del encabezado: sin encabezado el espacio superior está libre
                            val isHeaderClean = !prefs.show3dHeaderStats
                            if (isHeaderClean) {
                                remoteViews.setViewVisibility(R.id.zoom_controls_top, android.view.View.VISIBLE)
                                remoteViews.setViewVisibility(R.id.zoom_controls_side, android.view.View.GONE)
                                if (prefs.show3dRouteName) {
                                    // Con el nombre de la ruta, los botones bajan 6dp (~1 mm) para no taparlo
                                    val shift = (6f * context.resources.displayMetrics.density).toInt()
                                    if (prefs.rotate90Clockwise) remoteViews.setViewPadding(R.id.zoom_controls_top, 0, 0, shift, 0)
                                    else remoteViews.setViewPadding(R.id.zoom_controls_top, 0, shift, 0, 0)
                                }
                            } else {
                                remoteViews.setViewVisibility(R.id.zoom_controls_top, android.view.View.GONE)
                                remoteViews.setViewVisibility(R.id.zoom_controls_side, android.view.View.VISIBLE)
                            }
                        } else {
                            remoteViews.setViewVisibility(R.id.zoom_controls_top, android.view.View.GONE)
                            remoteViews.setViewVisibility(R.id.zoom_controls_side, android.view.View.GONE)
                            // Sin botones: cualquier toque en la gráfica hace zoom (ver ACTION_TAP_ZOOM).
                            // En el Horizonte el toque baja de nivel y vuelve a la distancia predictiva; no actúa si el zoom va ligado al radar
                            val tapOk = if (strategy.isHorizon) !prefs.horizonMatchRadarZoom else !prefs.match3dToRadarZoom
                            if (tapOk) {
                                val tapZoom = PendingIntent.getBroadcast(context, 6, Intent(ACTION_TAP_ZOOM).apply { setPackage(context.packageName) }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                                remoteViews.setViewVisibility(R.id.tap_zoom_area, android.view.View.VISIBLE)
                                remoteViews.setOnClickPendingIntent(R.id.tap_zoom_area, tapZoom)
                                remoteViews.setOnClickPendingIntent(R.id.tap_zoom_in_area, tapZoom)
                                remoteViews.setOnClickPendingIntent(R.id.tap_zoom_out_area, tapZoom)
                            }
                        }
                                        if (prefs.showRouteCompass && strategy.routeCoords.isNotEmpty() && prefs.altimetriaStyle == AltimetriaStyle.GLOBAL_ISOMETRIC) {
                              val intentCompass = Intent(ACTION_TOGGLE_COMPASS).apply {
                                  setPackage(context.packageName)
                              }
                              val pendingIntentCompass = PendingIntent.getBroadcast(
                                  context,
                                  1,
                                  intentCompass,
                                  PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                              )
                              remoteViews.setViewVisibility(R.id.btn_toggle_compass, android.view.View.VISIBLE)
                              remoteViews.setViewVisibility(R.id.btn_toggle_compass_land, android.view.View.VISIBLE)
                              remoteViews.setOnClickPendingIntent(R.id.btn_toggle_compass, pendingIntentCompass)
                              remoteViews.setOnClickPendingIntent(R.id.btn_toggle_compass_land, pendingIntentCompass)
                          } else {
                              remoteViews.setViewVisibility(R.id.btn_toggle_compass, android.view.View.GONE)
                              remoteViews.setViewVisibility(R.id.btn_toggle_compass_land, android.view.View.GONE)
                          }

                          val intentPanLeft = Intent(ACTION_PAN_LEFT).apply { setPackage(context.packageName) }
                          val pendingPanLeft = PendingIntent.getBroadcast(context, 2, intentPanLeft, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

                          val intentPanRight = Intent(ACTION_PAN_RIGHT).apply { setPackage(context.packageName) }
                          val pendingPanRight = PendingIntent.getBroadcast(context, 3, intentPanRight, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

                          val panPos = prefs.panButtonsPosition
                          val nameLow = prefs.show3dRouteName
                          val topLeftId = if (nameLow) R.id.btn_pan_left_top_low else R.id.btn_pan_left_top
                          val topRightId = if (nameLow) R.id.btn_pan_right_top_low else R.id.btn_pan_right_top
                          val unusedLeftId = if (nameLow) R.id.btn_pan_left_top else R.id.btn_pan_left_top_low
                          val unusedRightId = if (nameLow) R.id.btn_pan_right_top else R.id.btn_pan_right_top_low
                          remoteViews.setViewVisibility(unusedLeftId, android.view.View.GONE)
                          remoteViews.setViewVisibility(unusedRightId, android.view.View.GONE)
                          if (panPos == "top") {
                              remoteViews.setViewVisibility(R.id.btn_pan_left, android.view.View.GONE)
                              remoteViews.setViewVisibility(R.id.btn_pan_right, android.view.View.GONE)
                              remoteViews.setViewVisibility(topLeftId, android.view.View.VISIBLE)
                              remoteViews.setViewVisibility(topRightId, android.view.View.VISIBLE)
                              remoteViews.setOnClickPendingIntent(topLeftId, pendingPanLeft)
                              remoteViews.setOnClickPendingIntent(topRightId, pendingPanRight)
                          } else if (panPos == "none") {
                              remoteViews.setViewVisibility(R.id.btn_pan_left, android.view.View.GONE)
                              remoteViews.setViewVisibility(R.id.btn_pan_right, android.view.View.GONE)
                              remoteViews.setViewVisibility(topLeftId, android.view.View.GONE)
                              remoteViews.setViewVisibility(topRightId, android.view.View.GONE)
                          } else {
                              remoteViews.setViewVisibility(R.id.btn_pan_left, android.view.View.VISIBLE)
                              remoteViews.setViewVisibility(R.id.btn_pan_right, android.view.View.VISIBLE)
                              remoteViews.setViewVisibility(topLeftId, android.view.View.GONE)
                              remoteViews.setViewVisibility(topRightId, android.view.View.GONE)
                              remoteViews.setOnClickPendingIntent(R.id.btn_pan_left, pendingPanLeft)
                              remoteViews.setOnClickPendingIntent(R.id.btn_pan_right, pendingPanRight)
                          }

                        emitter.updateView(remoteViews)

                        // Solo tras enviar con éxito: si el frame falla, el siguiente tick lo reintenta
                        lastFrame = frame
                    }
                }
                // Espera 1 s o hasta que llegue una pulsación de zoom/paso
                withTimeoutOrNull(1000) { refreshChannel.receive() }
            }
        }
        // Siempre libera el token al terminar el bucle (excepción, parada del repositorio...); es idempotente
        viewJob.invokeOnCompletion {
            AltgraphRepository.release(emitter)
        }

        latch.attach(viewJob) {
            AltgraphRepository.release(emitter)
            // cachedBitmap?.recycle()
            cachedBitmap = null
            cachedCanvas = null
            zoomReceiverRef.release(emitter)
        }
    }
}
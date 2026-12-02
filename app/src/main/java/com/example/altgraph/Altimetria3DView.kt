package com.example.altgraph

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

// Separación de los botones de paso < > respecto al borde en dp; su tamaño está en R.dimen.pan_btn_size
private const val PAN_BTN_EDGE_DP = 2f

private const val FIT_AXIS_PLACEMENT = 0.4f
private const val FIT_AXIS_CAP = 0.65f
private const val FIT_AXIS_REFIT_PEAK = 0.95f // se reajusta el eje en cuanto la cima supera esta fracción de la altura
private const val FIT_AXIS_MIN_SPAN_M = 30f
private const val FIT_AXIS_MAX_SPAN_M = 100f
private const val FIT_AXIS_HYSTERESIS = 0.20f

// Anchura de sub-bloque (px) por debajo de la cual el modo "auto" fusiona bloques vecinos del mismo color
private const val MERGE_AUTO_MAX_BLOCK_PX = 56f

// Cada bloque del perfil se solapa un poco con el siguiente: sin ello, el suavizado de bordes deja costuras finas donde se ve el fondo
private const val SLICE_OVERLAP_PX = 0.7f

class Altimetria3DView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var reusableWallPaint: Paint? = null
    private var reusableTopPaint: Paint? = null
    private var reusableKmTextPaint: Paint? = null
    private var reusablePolyPath: Path? = null
    private var reusableArrowPath: Path? = null
    private var reusableLegendPaint: Paint? = null
    private var reusableLegendTextPaint: Paint? = null
    private var reusableLegendTitlePaint: Paint? = null
    private var reusablePinPaint: Paint? = null
    private var reusablePeakTextPaint: Paint? = null
    private var reusableTriPath: Path? = null

    private val bgPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B")
        strokeWidth = 1.2f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(5f, 5f), 0f)
    }

    private val cotaLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        strokeWidth = 1.6f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
    }

    private val cotaTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }

    // --- PAINTS DE LA CINTA 3D ESTILO LA FLAMME ROUGE ---
    private val ribbonSurfacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val ribbonFrontLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 2.8f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val ribbonBackLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        strokeWidth = 1.4f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val sliceSeparatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#15FFFFFF")
        strokeWidth = 1.0f
        style = Paint.Style.STROKE
    }

    private val majorSliceSeparatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#25FFFFFF")
        strokeWidth = 1.5f
        style = Paint.Style.STROKE
    }

    private val pctBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E6000000") // Very dark translucent
        style = Paint.Style.FILL
    }

    private val routeInfoLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        textAlign = Paint.Align.RIGHT
        setShadowLayer(3f, 0f, 1f, Color.BLACK)
    }

    private val routeInfoValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.DEFAULT_BOLD
        setShadowLayer(3f, 0f, 1f, Color.BLACK)
    }

    private val pctBadgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.TRANSPARENT
        strokeWidth = 0f
        style = Paint.Style.STROKE
    }

    // --- PAINTS Y RUTAS PARA LOS 5 MODELOS DE ALTIMETRÍA REVOLUCIONARIOS ---
    // 1. Horizonte Isométrico (Cockpit 3D)
    private val headlightPath = Path()
    private val headlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val isoRidgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E0F2FE")
        strokeWidth = 3.0f
        style = Paint.Style.STROKE
    }

    // 2. Oasis y Crisoles Tácticos
    private val oasisGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val oasisBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E00284C7")
        style = Paint.Style.FILL
    }
    private val oasisBadgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E0F2FE")
        strokeWidth = 1.2f
        style = Paint.Style.STROKE
    }
    private val crucibleBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E0991B1B")
        style = Paint.Style.FILL
    }
    private val crucibleBadgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FECACA")
        strokeWidth = 1.2f
        style = Paint.Style.STROKE
    }
    private val shelfRidgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        strokeWidth = 3.5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val crucibleRidgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EF4444")
        strokeWidth = 3.5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val hypoxiaHazePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    // 3. Campo de Fuerza y Fatiga
    private var currentMicroSubDivisions = 1

    private val inertiaWavePath = Path()
    private val inertiaWavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2.2f
        style = Paint.Style.STROKE
    }
    private val tensionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#35FFFFFF")
        strokeWidth = 1.0f
        style = Paint.Style.STROKE
    }
    private val pacingLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EAB308")
        strokeWidth = 1.8f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
    }

    // 4. Monolito Obsidiana y Plasma
    private val obsidianFacetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0CFFFFFF")
        strokeWidth = 1.0f
        style = Paint.Style.STROKE
    }
    private val plasmaCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val neonGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8038BDF8")
        strokeWidth = 8.0f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        maskFilter = android.graphics.BlurMaskFilter(16f, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    private val neonCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 2.2f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val holoBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D0090D16")
        style = Paint.Style.FILL
    }
    private val holoBadgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8038BDF8")
        strokeWidth = 1.2f
        style = Paint.Style.STROKE
    }

    private val gravelLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#99000000") // 60% opacity black
        strokeWidth = 6f
        style = Paint.Style.STROKE
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f, 12f), 0f) // Dotted effect
    }

    private val trailLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B33E2723") // 70% opacity dark brown
        strokeWidth = 5f
        style = Paint.Style.STROKE
    }

    private val subBlockPctTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        setShadowLayer(6f, 0f, 3f, Color.BLACK)
    }

    // Pared frontal y lateral 3D
    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val leftEndcapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        style = Paint.Style.FILL
    }

    private val leftEndcapBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        strokeWidth = 1.5f
        style = Paint.Style.STROKE
    }

    // Curvas de herradura (líneas transversales sobre el asfalto 3D)
    private val hairpinLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        strokeWidth = 5f
        style = Paint.Style.STROKE
    }
    private val hairpinLineBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 1.5f
        style = Paint.Style.STROKE
    }
    private val hairpinMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        strokeWidth = 3f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val hairpinMarkBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    // Barra de distancia inferior 3D
    private val baseBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#050811")
        style = Paint.Style.FILL
    }

    private val baseBarBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1F2937")
        strokeWidth = 1.5f
        style = Paint.Style.STROKE
    }

    private val baseDistTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    private val subDistTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textAlign = Paint.Align.CENTER
    }

    // Encabezados y telemetría
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }

    private val subTitleLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }
    private val oasisHoloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        setShadowLayer(6f, 0f, 0f, Color.parseColor("#800284C7"))
    }


    private val liveGradePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        typeface = Typeface.DEFAULT_BOLD
    }

    private val maxGradePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        typeface = Typeface.DEFAULT_BOLD
    }

    private val axisTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.LEFT
    }

    private val percentTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }

    // Estilo "limpio" de la etiqueta de pendiente: sin recuadro, mismo tipo de letra que percentTextPaint
    private val cleanPctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
    }
    var pctLabelStyle: String = AppPreferences.PCT_STYLE_PILL
    // Pendiente de la etiqueta que se está dibujando: en los bloques amarillos y naranjas el número va en negro, como en Karoo
    private var labelGrade = 0f
    private fun labelOnLightBlock(): Boolean = adaptTextActive && !posterActive && labelGrade >= 3f && labelGrade < 8f

    // Número alargado en altura, blanco, con borde fino interior y sombra paralela; el % pequeño arriba a la derecha como un símbolo de grados
    private fun drawCleanGradeLabel(canvas: Canvas, pctStr: String, cx: Float, centerY: Float, fontSize: Float) {
        val number = pctStr.removeSuffix("%")
        cleanPctPaint.typeface = percentTextPaint.typeface
        cleanPctPaint.textScaleX = percentTextPaint.textScaleX

        val numSize = fontSize * 1.1f
        val pctSize = numSize * 0.45f
        val stretch = 1.4f
        cleanPctPaint.textSize = numSize
        val numW = cleanPctPaint.measureText(number)
        cleanPctPaint.textSize = pctSize
        val pctW = cleanPctPaint.measureText("%")
        val gap = numSize * 0.04f
        val left = cx - (numW + gap + pctW) / 2f
        val baseline = centerY + numSize * 0.35f
        val numTop = baseline - numSize * 0.72f
        val shadowOff = (numSize * 0.07f).coerceIn(1.5f, 3.5f)
        val strokeW = (numSize * 0.045f).coerceIn(1f, 2f)

        canvas.save()
        canvas.scale(1f, stretch, cx, centerY)
        for (pass in 0..2) {
            for (part in 0..1) {
                val isNumber = part == 0
                cleanPctPaint.textSize = if (isNumber) numSize else pctSize
                val x = if (isNumber) left else left + numW + gap
                val y = if (isNumber) baseline else numTop + pctSize * 0.8f
                val text = if (isNumber) number else "%"
                when (pass) {
                    0 -> {
                        if (posterActive || labelOnLightBlock()) continue
                        cleanPctPaint.style = Paint.Style.FILL
                        // Fondo claro clásico: el filtro invierte, así que la sombra se dibuja clara para que salga oscura
                        cleanPctPaint.color = if (lightBgActive) Color.argb(170, 255, 255, 255) else Color.argb(170, 0, 0, 0)
                        canvas.drawText(text, x + shadowOff, y + shadowOff / stretch, cleanPctPaint)
                    }
                    1 -> {
                        if (posterActive || labelOnLightBlock()) continue
                        // Borde exterior: el trazo va bajo el relleno y solo asoma su mitad externa
                        cleanPctPaint.style = Paint.Style.STROKE
                        cleanPctPaint.strokeJoin = Paint.Join.ROUND
                        cleanPctPaint.strokeWidth = if (lightBgActive) (strokeW * 1.2f).coerceAtLeast(1.2f) else strokeW * 2f
                        // Fondo claro clásico: borde negro tras el filtro
                        cleanPctPaint.color = if (lightBgActive) Color.WHITE else Color.parseColor("#1E293B")
                        canvas.drawText(text, x, y, cleanPctPaint)
                    }
                    else -> {
                        cleanPctPaint.style = Paint.Style.FILL
                        // Fondo claro (clásico y cartel): se dibuja negro para que el filtro lo deje blanco.
                        // Sobre amarillo/naranja el número va negro (con el filtro del fondo claro se dibuja blanco)
                        cleanPctPaint.color = when {
                            labelOnLightBlock() -> if (lightBgActive) Color.WHITE else Color.BLACK
                            lightBgActive -> Color.BLACK
                            else -> Color.WHITE
                        }
                        canvas.drawText(text, x, y, cleanPctPaint)
                    }
                }
            }
        }
        canvas.restore()
        cleanPctPaint.style = Paint.Style.FILL
    }

    private class LabelFit(val fontSize: Float, val centerY: Float)

    // Ajusta la etiqueta de pendiente para que quepa entera dentro del bloque: reduce el tamaño según el ancho del
    // bloque y la altura libre bajo el punto más bajo del perfil en el ancho de la etiqueta. Null si no cabe (queda encima).
    private fun fitLabelInside(
        xFront: FloatArray, yFront: FloatArray, a: Int, b: Int, cx: Float, baseY: Float,
        pctStr: String, startSize: Float, maxWidth: Float, preferredCy: Float
    ): LabelFit? {
        fun surfaceAt(x: Float): Float {
            if (x <= xFront[a]) return yFront[a]
            for (i in a until b) {
                if (x <= xFront[i + 1]) {
                    val span = xFront[i + 1] - xFront[i]
                    val t = if (abs(span) < 0.01f) 0f else (x - xFront[i]) / span
                    return yFront[i] + t * (yFront[i + 1] - yFront[i])
                }
            }
            return yFront[b]
        }
        var size = startSize
        repeat(8) {
            percentTextPaint.textSize = size
            val w = percentTextPaint.measureText(pctStr) * 1.1f + size * 0.6f
            val labelH = size * 1.4f
            var lowest = -Float.MAX_VALUE
            for (s in 0..8) lowest = maxOf(lowest, surfaceAt(cx - w / 2f + w * s / 8f))
            val room = baseY - lowest - 6f
            if (w <= maxWidth && room >= labelH) {
                return LabelFit(size, preferredCy.coerceIn(lowest + 3f + labelH / 2f, baseY - 3f - labelH / 2f))
            }
            val k = minOf(if (w > maxWidth) maxWidth / w else 1f, if (room < labelH) room / labelH else 1f) * 0.97f
            size *= k.coerceIn(0.5f, 0.97f)
            if (size < 9f) return null
        }
        return null
    }

    private fun drawGradeLabel(
        canvas: Canvas, pctStr: String, cx: Float, centerY: Float, fontSize: Float,
        padX: Float, padY: Float, badgeBg: Paint, badgeBorder: Paint, dimmed: Boolean = false
    ) {
        // Etiquetas de tramos ya recorridos: se atenúan igual que el perfil
        if (dimmed) {
            val reach = fontSize * 3.2f
            canvas.saveLayerAlpha(cx - reach, centerY - fontSize * 2f, cx + reach, centerY + fontSize * 2f, 110)
        }
        drawGradeLabelBody(canvas, pctStr, cx, centerY, fontSize, padX, padY, badgeBg, badgeBorder)
        if (dimmed) canvas.restore()
    }

    private fun drawGradeLabelBody(
        canvas: Canvas, pctStr: String, cx: Float, centerY: Float, fontSize: Float,
        padX: Float, padY: Float, badgeBg: Paint, badgeBorder: Paint
    ) {
        if (pctLabelStyle == AppPreferences.PCT_STYLE_CLEAN) {
            drawCleanGradeLabel(canvas, pctStr, cx, centerY, fontSize)
            return
        }
        percentTextPaint.textSize = fontSize
        val textW = percentTextPaint.measureText(pctStr)
        if (posterActive) {
            // Cartel: solo el número, blanco tras el filtro, sin píldora ni borde
            val prev = percentTextPaint.color
            percentTextPaint.color = Color.BLACK
            canvas.drawText(pctStr, cx, centerY + (fontSize * 0.35f), percentTextPaint)
            percentTextPaint.color = prev
            return
        }
        val pillRect = RectF(
            cx - (textW / 2f) - padX,
            centerY - (fontSize * 0.50f) - padY,
            cx + (textW / 2f) + padX,
            centerY + (fontSize * 0.50f) + padY
        )
        canvas.drawRoundRect(pillRect, 6f, 6f, badgeBg)
        canvas.drawRoundRect(pillRect, 6f, 6f, badgeBorder)
        canvas.drawText(pctStr, cx, centerY + (fontSize * 0.35f), percentTextPaint)
    }

    // Baliza del ciclista
    private val beaconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.FILL
    }

    private val beaconHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4538BDF8")
        style = Paint.Style.FILL
    }

    private val beaconCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private var beaconScale = 1f
    private var beaconShape = "circle"
    private var showRiderBeacon = true
    private val riderDotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun drawRiderDot(canvas: Canvas, x: Float, y: Float) {
        if (lightBgActive) {
            riderDotPaint.color = Color.WHITE
            canvas.drawCircle(x, y, 6.5f, riderDotPaint)
        }
        riderDotPaint.color = if (lightBgActive) Color.BLACK else Color.WHITE
        canvas.drawCircle(x, y, 5f, riderDotPaint)
    }

    private fun applyBeaconStyle(color: Int, size: String, shape: String) {
        beaconPaint.color = color
        beaconHaloPaint.color = Color.argb(0x45, Color.red(color), Color.green(color), Color.blue(color))
        beaconScale = when (size) { "small" -> 0.7f; "large" -> 1.5f; else -> 1f }
        beaconShape = shape
    }

    private fun drawBeaconShape(canvas: Canvas, cx: Float, cy: Float, haloR: Float, mainR: Float, coreR: Float) {
        val s = beaconScale
        when (beaconShape) {
            "diamond" -> {
                drawBeaconPoly(canvas, cx, cy, haloR * s, beaconHaloPaint, diamond = true)
                drawBeaconPoly(canvas, cx, cy, mainR * s, beaconPaint, diamond = true)
                drawBeaconPoly(canvas, cx, cy, coreR * s, beaconCorePaint, diamond = true)
            }
            "arrow" -> {
                drawBeaconPoly(canvas, cx, cy, haloR * s, beaconHaloPaint, diamond = false)
                drawBeaconPoly(canvas, cx, cy, mainR * s, beaconPaint, diamond = false)
                drawBeaconPoly(canvas, cx, cy, coreR * s * 0.6f, beaconCorePaint, diamond = false)
            }
            else -> {
                canvas.drawCircle(cx, cy, haloR * s, beaconHaloPaint)
                canvas.drawCircle(cx, cy, mainR * s, beaconPaint)
                canvas.drawCircle(cx, cy, coreR * s, beaconCorePaint)
            }
        }
    }

    // Rombo, o triángulo apuntando hacia abajo (marca el punto exacto)
    private fun drawBeaconPoly(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint, diamond: Boolean) {
        val p = Path()
        if (diamond) {
            p.moveTo(cx, cy - r); p.lineTo(cx + r, cy); p.lineTo(cx, cy + r); p.lineTo(cx - r, cy)
        } else {
            p.moveTo(cx - r, cy - r); p.lineTo(cx + r, cy - r); p.lineTo(cx, cy + r)
        }
        p.close()
        canvas.drawPath(p, paint)
    }

    // POIs estilo insignias circulares La Flamme Rouge
    private val poiLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        strokeWidth = 1.8f
        style = Paint.Style.STROKE
    }

    // Círculo negro con texto y borde blancos; en fondo claro el filtro de la capa lo invierte (círculo blanco, texto y borde negros)
    private val poiBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    private val poiBadgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }

    private val poiBadgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    private val poiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    // Rampas duras
    private val rampArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EF4444")
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
    }

    private val rampArrowHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EF4444")
        style = Paint.Style.FILL
    }

    private val rampTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    // Zoom Overlay
    private val zoomBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E018181B")
        style = Paint.Style.FILL
    }

    private val zoomBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }

    private val zoomBtnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    private var nextBlocks: List<Float> = emptyList()
    private var currentElevation: Double = 350.0
    private var maxElevation: Double = 727.0
    private var currentGrade: Double = 7.2
    private var remainingDistance: Double = 8500.0
    private var blockSizeMeters: Double = 100.0
    private var lookaheadMeters: Int = 350
    private var fontScale: Float = 1.0f
    private var showCotas: Boolean = true
    private var showRamps: Boolean = true
    private var showMaxGrade: Boolean = true
    private var rotate90: Boolean = false
    private var rampMinSlope: Double = 10.0
    private var rampMaxSlope: Double = 15.0
    private var showHairpins: Boolean = true
    private var showPois: Boolean = true
    private var hairpins: List<Double> = emptyList()
    private var pois: List<Poi> = emptyList()
    private var showZoomControls: Boolean = true
    // Aspecto 2D del perfil (sin profundidad isométrica)
    var flatProfile: Boolean = false
    // Líneas verticales que separan los bloques dentro del gráfico
    var showBlockLines: Boolean = true
    // Líneas verticales de las cotas de altitud (el texto de la cota no depende de esto)
    var showCotaLines: Boolean = true
    private var zoomButtonsBottomY: Float = 0f
    private var showBlockPercentages: Boolean = true
    var roundBlockGrades: Boolean = false
    private var curvatureOffsets: List<Float> = emptyList()
    private var mapRotationAngle: Double = 0.0
    private var isHeadingUp: Boolean = false
    private var riderProgress: Float = 0.0f
    private val riddenDimPath = Path()
    private val riddenDimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(120, 0, 0, 0)
    }
    private var windowStartMeters: Double = 0.0
    private var subBlocks: List<Float> = emptyList()
    private var subBlockSizeMeters: Double = 50.0
    private var majorBlockSizeMeters: Double = 100.0
    private var profileElevations: List<Float> = emptyList()
    private var activeClimbs: List<RouteClimb> = emptyList()
    private var altimetriaStyle: AltimetriaStyle = AltimetriaStyle.CLASSIC
    private var targetVam: Int = 900
    private var visibleAvgGrade: Double = 0.0
    private var visibleMaxGrade: Double = 0.0
    private var panButtonsPosition: String = "bottom"

    // Interactive Zoom & Pan
    private var zoomScale: Float = 1.0f
    private var panOffsetX: Float = 0.0f
    private var isDragging: Boolean = false
    private var lastTouchX: Float = 0.0f
    private var routeName: String? = null
    private var routeCoords: List<Pair<Double, Double>> = emptyList()
    var routeTotalLength: Double = 0.0
    // Sin ruta cargada (Road Horizon) el encabezado usa los campos de sesion
    var hasLoadedRoute: Boolean = true
    var headerSensors = HeaderSensors()
    var horizonUpdateMessage: String? = null
    internal var horizonRoadMarkers: HorizonRoadMarkers? = null
    internal var horizonProfileRange: HorizonProfileRange? = null
    internal var isHorizonProfile = false
    internal var horizonGuessWindowMeters: Double? = null
    var rideAscentM: Double = 0.0
    var rideDistanceM: Double = 0.0
    var rideAverageSpeedMs: Double = 0.0
    var oasisDistanceToNextCrucible: Double? = null
    var energyBatteryLevel: Double = 100.0
    
    // ELITE Feature States
    var stravaSegmentDistance: Double? = null
    var stravaPrGhostDistance: Double? = null
    var windEffectIntensity: Double? = null // -1 to 1
    // W'bal Feature
    var wbal: Double? = null
    var wbalFailureMeters: Double? = null
    var wPrime: Int = 20000  // anaerobic capacity in joules
    // Target Cadence & Gear Wall Feature
    var currentCadence: Double = 0.0
    var currentSpeedMs: Double = 0.0
    var gearWallEnabled: Boolean = true
    var showGearBadge: Boolean = true
    var mergeBlocksMode: String = AppPreferences.MERGE_AUTO
    // Margen (en puntos de pendiente) para fusionar vecinos aunque cambien de color; 0 = desactivado
    var mergeMarginPct: Float = 0f
    var hideGradeRangeEnabled: Boolean = false
    var hideGradeMin: Float = -2f
    var hideGradeMax: Float = 2f
    var showRouteDistances: Boolean = false
    // Metros entre el inicio de la ventana y el primer bloque (rejilla anclada a la ruta)
    private var gridOffsetMeters: Double = 0.0
    // Uniones entre columnas fusionadas (índice de muestra): no se dibuja su separador
    private var mergedJoint: BooleanArray = BooleanArray(0)
    // Pendiente media del puerto: si no es null, se recomienda una marcha fija para toda la subida
    var climbGearGrade: Double? = null
    // Pendiente real delante del ciclista (la marcha no depende de la resolución de los bloques mostrados)
    var liveGearGrade: Double? = null
    // Marcha según esfuerzo: FTP, peso, FC máxima y FC en directo
    var gearEffortEnabled: Boolean = true
    var gearFtp: Int = 250
    var gearWeightKg: Double = 75.0
    var gearMaxHr: Int = 185
    var gearHeartRate: Double = 0.0
    // Desnivel positivo de la ruta y el que queda (m); null = sin dato
    var routeTotalAscent: Double? = null
    // Lado de los datos Ruta/Quedan: true = izquierda, false = derecha
    var routeInfoOnLeft: Boolean = false
    // Mostrar también el desnivel junto a Ruta/Quedan (opcional)
    var routeShowElevation: Boolean = false
    var routeRemainingAscent: Double? = null
    var nextResupplyMeters: Double? = null
    var etaFinishMinutes: Long? = null
    var ascentPaceMetersPerHour: Int? = null
    var distToClimbTop: Double? = null
    var beaconElevation: Double? = null
    var elevToClimbTop: Double? = null
    var distToNextClimb: Double? = null
    var nextClimbLength: Double? = null
    var nextClimbGain: Double? = null
    var nextClimbGrade: Double? = null
    var gearChainrings: String = GearAdvisor.DEFAULT_CHAINRINGS
    var gearCassette: String = GearAdvisor.DEFAULT_CASSETTE

    private val stravaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FC4C02") // Strava Orange
        style = Paint.Style.FILL
        setShadowLayer(8f, 0f, 0f, Color.parseColor("#FC4C02"))
    }
    
    private val windPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    var isClimbMode: Boolean = false

    private val ribbonQuadPath = Path()
    private val wallPath = Path()
    private val leftEndcapPath = Path()
    private val arrowPath = Path()
    private val baseBarRect = RectF()
    private val leftBaseEndcapPath = Path()
    private val oasisShelfPath = Path()
    private val cruciblePath = Path()
    private val pacingPath = Path()
    private val plasmaCorePath = Path()
    private var showHeaderStats: Boolean = true
    private var showRouteName: Boolean = true
    private var showGradeStats: Boolean = true
    // Cabecera grande (con pendientes): condiciona el hueco superior; solo el nombre ocupa una línea y deja el sitio como sin cabecera
    private val gradeHeaderShown: Boolean get() = showHeaderStats && showGradeStats
    // Y de la línea de altitud más alta del perfil (-1 si el estilo no la calcula); el texto de distancias se coloca bajo ella
    private var profileTopLineY: Float = -1f
    private var profileGridStepY: Float = 0f
    private var currentFontKey: String = "sans-serif-condensed"

    // Eje vertical ajustado: se conserva entre fotogramas y solo se recalcula cuando el perfil deja de caber
    private var fitAxisMin = 0f
    // Eje mostrado: sigue suavemente al eje objetivo (fitAxisMin/fitAxisSpan) para que el reajuste no dé un salto
    // Verdadero mientras el eje vertical ajustado todavía se está moviendo hacia su valor final
    val axisAnimating: Boolean get() = animAxisSpan > 0f && (abs(fitAxisMin - animAxisMin) >= 0.05f || abs(fitAxisSpan - animAxisSpan) >= 0.05f)
    private var animAxisMin = 0f
    private var animAxisSpan = 0f
    private var animAxisLastNanos = 0L
    private var fitAxisSpan = 0f
    private var lastFitAxisPreset: FitAxisPreset? = null
    private var lastFitAxisExaggeration = 0
    private var lastAutomaticFit = false

    // Los límites máximos de letra crecen con la escala (a 60%) para que el ajuste se note también en vistas grandes
    private fun fsHi(hi: Float): Float = hi * (1f + (fontScale - 1f) * 0.6f)

    // Versión más contenida para textos con poco hueco (cifras grandes del encabezado y leyendas inferiores)
    private fun fsHiSmall(hi: Float): Float = hi * (1f + (fontScale - 1f) * 0.3f)
    private var showSurfaceTextures: Boolean = false

    fun update3DData(
        blocks: List<Float>,
        elevation: Double,
        maxElev: Double,
        grade: Double,
        remainingDist: Double,
        blockSizeMeters: Double = 100.0,
        fontScale: Float = 1.0f,
        lookaheadMeters: Int = 350,
        showCotas: Boolean = true,
        showRamps: Boolean = true,
        showMaxGrade: Boolean = true,
        fontFamilyKey: String = "sans-serif-condensed",
        rotate90: Boolean = false,
        rotateMinus90: Boolean = false,
        rampMinSlope: Double = 10.0,
        rampMaxSlope: Double = 15.0,
        showHairpins: Boolean = true,
        showPois: Boolean = true,
        hairpins: List<Double> = emptyList(),
        pois: List<Poi> = emptyList(),
        showZoomControls: Boolean = true,
        curvatureOffsets: List<Float> = emptyList(),
        riderProgress: Float = 0.0f,
        windowStartMeters: Double = 0.0,
        subBlocks: List<Float> = emptyList(),
        subBlockSizeMeters: Double = 50.0,
        majorBlockSizeMeters: Double = 100.0,
        profileElevations: List<Float> = emptyList(),
        showBlockPercentages: Boolean = true,
        altimetriaStyle: AltimetriaStyle = AltimetriaStyle.CLASSIC,
        targetVam: Int = 900,
        activeClimbs: List<RouteClimb> = emptyList(),
        visibleAvgGrade: Double = 0.0,
        visibleMaxGrade: Double = 0.0,
        routeName: String? = null,
        customTitle: String? = null,
        showHeaderStats: Boolean = true,
        showRouteName: Boolean = true,
        showGradeStats: Boolean = true,
        routeCoords: List<Pair<Double, Double>> = emptyList(),
        mapRotationAngle: Double = 0.0,
        isHeadingUp: Boolean = false,
        showSurfaceTextures: Boolean = false,
        routeTotalLength: Double = 0.0,
        panButtonsPosition: String = "bottom",
        beaconColor: Int = 0xFF38BDF8.toInt(),
        beaconSize: String = "medium",
        beaconShape: String = "circle",
        showRiderBeacon: Boolean = true,
        gridOffsetMeters: Double = 0.0
    ) {
        this.gridOffsetMeters = gridOffsetMeters
        this.panButtonsPosition = panButtonsPosition
        applyBeaconStyle(beaconColor, beaconSize, beaconShape)
        this.showRiderBeacon = showRiderBeacon
        if (routeTotalLength > 0.0) {
            this.routeTotalLength = routeTotalLength
        }
        if (blocks.isNotEmpty()) {
            this.nextBlocks = blocks
        }
        this.routeCoords = routeCoords
        if (elevation > 0) {
            this.currentElevation = elevation
        }
        this.maxElevation = if (maxElev > 0) maxElev else 727.0
        this.currentGrade = grade
        this.remainingDistance = remainingDist
        this.blockSizeMeters = blockSizeMeters
        this.fontScale = fontScale
        this.lookaheadMeters = lookaheadMeters
        this.showCotas = showCotas
        this.showRamps = showRamps
        this.showMaxGrade = showMaxGrade
        this.rotate90 = rotate90
        this.rampMinSlope = rampMinSlope
        this.rampMaxSlope = rampMaxSlope
        this.showHairpins = showHairpins
        this.showPois = showPois
        this.hairpins = hairpins
        this.pois = pois
        this.showZoomControls = showZoomControls
        this.showBlockPercentages = showBlockPercentages
        this.curvatureOffsets = curvatureOffsets
        this.riderProgress = riderProgress
        this.windowStartMeters = windowStartMeters
        this.altimetriaStyle = altimetriaStyle
        this.targetVam = targetVam
        this.activeClimbs = activeClimbs
        this.visibleAvgGrade = visibleAvgGrade
        this.visibleMaxGrade = visibleMaxGrade
        this.routeName = routeName
        this.showHeaderStats = showHeaderStats
        this.showRouteName = showRouteName
        this.showGradeStats = showGradeStats
        this.mapRotationAngle = mapRotationAngle
        this.isHeadingUp = isHeadingUp
        this.showSurfaceTextures = showSurfaceTextures
        if (subBlocks.isNotEmpty()) {
            this.subBlocks = subBlocks
        }
        this.subBlockSizeMeters = subBlockSizeMeters
        this.majorBlockSizeMeters = majorBlockSizeMeters
        if (profileElevations.isNotEmpty()) {
            this.profileElevations = profileElevations
        }
        this.routeName = routeName

        FontHelper.applyFontToPaint(titlePaint, fontFamilyKey)
        FontHelper.applyFontToPaint(subTitleLabelPaint, fontFamilyKey)
        FontHelper.applyFontToPaint(liveGradePaint, fontFamilyKey)
        FontHelper.applyFontToPaint(maxGradePaint, fontFamilyKey)
        FontHelper.applyFontToPaint(percentTextPaint, fontFamilyKey)
        FontHelper.applyFontToPaint(subBlockPctTextPaint, fontFamilyKey)
        FontHelper.applyFontToPaint(rampTextPaint, fontFamilyKey)
        FontHelper.applyFontToPaint(cotaTextPaint, fontFamilyKey)
        FontHelper.applyFontToPaint(axisTextPaint, fontFamilyKey)
        FontHelper.applyFontToPaint(poiLabelPaint, fontFamilyKey)
        FontHelper.applyFontToPaint(baseDistTextPaint, fontFamilyKey)
        FontHelper.applyFontToPaint(poiBadgeTextPaint, fontFamilyKey)
        FontHelper.applyFontToPaint(zoomBtnPaint, fontFamilyKey)
        FontHelper.applyFontToPaint(routeInfoValuePaint, fontFamilyKey)
        FontHelper.applyFontToPaint(routeInfoLabelPaint, fontFamilyKey, Typeface.NORMAL)
        currentFontKey = fontFamilyKey

        postInvalidate()
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // Sin botones de zoom: los toques sueltos repiten el sentido actual (acercar al principio) y un doble toque lo invierte
    private var tapZoomOut = false
    private var tapPrevLookahead: Int? = null
    private fun tapStep() { if (tapZoomOut) zoomOut() else zoomIn() }

    private val tapZoomDetector by lazy { android.view.GestureDetector(context, object : android.view.GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            performClick()
            val before = lookaheadMeters
            tapStep()
            if (lookaheadMeters == before) { tapZoomOut = !tapZoomOut; tapStep() }
            tapPrevLookahead = before
            return true
        }
        override fun onDoubleTap(e: MotionEvent): Boolean {
            // Deshace el paso del primer toque, invierte el sentido y da un paso en el nuevo
            tapPrevLookahead?.let {
                lookaheadMeters = it
                AppPreferences.getInstance(context).lookaheadMeters3d = it
            }
            tapPrevLookahead = null
            tapZoomOut = !tapZoomOut
            tapStep()
            return true
        }
    }) }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!showZoomControls) return tapZoomDetector.onTouchEvent(event) || super.onTouchEvent(event)

        val touchX = event.x
        val touchY = event.y
        val w = width.toFloat()
        val h = height.toFloat()

        val pillW = (w * 0.22f).coerceIn(80f, 130f)
        val pillH = (h * 0.15f).coerceIn(28f, 44f)
        val right = w - 16f
        val left = right - pillW
        val top = 16f
        val bottom = top + pillH
        val centerX = left + (pillW / 2f)

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (touchY in top..bottom) {
                    if (touchX >= left && touchX < centerX) {
                        performClick()
                        zoomOut()
                        return true
                    }
                    if (touchX >= centerX && touchX <= right) {
                        performClick()
                        zoomIn()
                        return true
                    }
                }
                isDragging = true
                lastTouchX = touchX
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (isDragging) {
                    val dx = touchX - lastTouchX
                    lastTouchX = touchX

                    val totalWidth = w * zoomScale
                    val maxPanX = (totalWidth - w).coerceAtLeast(0f)

                    panOffsetX = (panOffsetX - dx).coerceIn(0f, maxPanX)
                    postInvalidate()
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun zoomIn() {
        val nextVal = ZoomLadder.zoomIn(lookaheadMeters)
        lookaheadMeters = nextVal
        AppPreferences.getInstance(context).lookaheadMeters3d = nextVal
        postInvalidate()
    }

    private fun zoomOut() {
        val finalVal = ZoomLadder.zoomOut(lookaheadMeters, if (routeTotalLength > 500.0) routeTotalLength.toInt() else null)
        if (finalVal == lookaheadMeters) return
        lookaheadMeters = finalVal
        AppPreferences.getInstance(context).lookaheadMeters3d = finalVal
        postInvalidate()
    }

    // Fondo blanco: se dibuja todo igual y se filtra la capa. Invierte la luminosidad conservando el matiz
    // (blanco/gris claro -> negro/gris muy oscuro para cotas y km; naranjas y rojos siguen siendo naranjas y rojos)
    // y refuerza la saturación para que los colores se vean intensos sobre blanco.
    private var lightBgActive = false
    private var posterActive = false
    private var adaptTextActive = false
    private var profileColorScheme = ProfileColorScheme.ALTGRAPH
    private val lightBgPaint: Paint get() = LightBgFilter.paint

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()

        if (w <= 0 || h <= 0) return

        lightBgActive = AppPreferences.getInstance(context).chartLightBackground
        posterActive = lightBgActive && AppPreferences.getInstance(context).chartLightStyle == "poster"
        adaptTextActive = AppPreferences.getInstance(context).adaptGradeTextColors
        profileColorScheme = AppPreferences.getInstance(context).profileColorScheme
        isoRidgePaint.strokeWidth = if (profileColorScheme == ProfileColorScheme.WAHOO) 4f else 3f
        neonCorePaint.strokeWidth = if (profileColorScheme == ProfileColorScheme.WAHOO) 3f else 2.2f
        val layer = if (lightBgActive) canvas.saveLayer(0f, 0f, w, h, lightBgPaint) else -1

        if (rotate90) {
            canvas.save()
            canvas.translate(w, 0f)
            canvas.rotate(90f)
            drawRenderContent(canvas, h, w)
            canvas.restore()
        } else {
            drawRenderContent(canvas, w, h)
        }

        if (layer >= 0) canvas.restoreToCount(layer)
    }

    private fun fitTextToWidth(p: Paint, text: String, maxW: Float, minSize: Float) {
        val wNow = p.measureText(text)
        if (wNow > maxW && wNow > 0f) p.textSize = (p.textSize * maxW / wNow).coerceAtLeast(minSize)
    }

    private fun drawRenderContent(canvas: Canvas, w: Float, h: Float) {
        // Líneas de cota de fondo: en modo blanco el filtro invierte su tono, así que se parte de un gris medio
        // (sale gris oscuro, bien visible) y se engrosan un poco
        if (lightBgActive) {
            gridPaint.color = Color.parseColor("#626262")
            gridPaint.strokeWidth = 1.5f
            cotaLinePaint.color = Color.parseColor("#5A5A5A")
            cotaLinePaint.strokeWidth = 1.8f
        } else {
            gridPaint.color = Color.parseColor("#1E293B")
            gridPaint.strokeWidth = 1.2f
            cotaLinePaint.color = Color.parseColor("#334155")
            cotaLinePaint.strokeWidth = 1.6f
        }
        // La separación de bloques (línea vertical con cota) es siempre continua; en cartel además es dorada
        cotaLinePaint.pathEffect = null
        if (posterActive) {
            cotaLinePaint.color = lightComp(Color.parseColor("#B8893C"))
            cotaLinePaint.strokeWidth = 1.8f
        }
        // 1. Fondo Oscuro
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // 2. Encabezado: nombre de la ruta (sin prefijo) y, por separado, pendientes actual / media / máxima
        if (showHeaderStats) {
        if (showRouteName && !routeName.isNullOrEmpty()) {
            titlePaint.textSize = ((h * 0.080f) * fontScale).coerceIn(16f, fsHi(28f))
            fitTextToWidth(titlePaint, routeName!!, (w - 36f).coerceAtLeast(40f), 10f)
            canvas.drawText(routeName!!, 18f, h * 0.07f, titlePaint)
        }
        if (showGradeStats) {

        subTitleLabelPaint.textSize = ((h * 0.050f) * fontScale).coerceIn(10f, fsHi(15f))
        val headerPrefs = AppPreferences.getInstance(context)
        // Vertical: hasta 3 métricas (campos 1-3); apaisado: hasta 5. Los campos en "ninguno" se omiten y el resto se reparte el ancho
        val slotKeys = (if (hasLoadedRoute) listOf(headerPrefs.headerStat1, headerPrefs.headerStat2, headerPrefs.headerStat3, headerPrefs.headerStat4, headerPrefs.headerStat5)
            else (1..5).map { headerPrefs.headerStatNoRoute(it) })
            .take(if (rotate90) 5 else 3)
            .filter { it != AppPreferences.HEADER_STAT_NONE }
        val numCols = slotKeys.size.coerceAtLeast(1)
        val colW = (w - 32f) / numCols
        val tramoAvgGrade = if (visibleAvgGrade > 0.0) visibleAvgGrade else (if (subBlocks.isNotEmpty()) subBlocks.average() else (if (nextBlocks.isNotEmpty()) nextBlocks.average() else currentGrade))
        val tramoMaxGrade = if (visibleMaxGrade > 0.0) visibleMaxGrade else (if (subBlocks.isNotEmpty()) subBlocks.maxOrNull()?.toDouble() ?: 12.8 else (if (nextBlocks.isNotEmpty()) nextBlocks.maxOrNull()?.toDouble() ?: 12.8 else 12.8))
        val routeLeft = if (remainingDistance > 0.0) remainingDistance.coerceAtMost(routeTotalLength.coerceAtLeast(remainingDistance)) else 0.0
        // Cada columna: etiqueta, texto y color del valor
        val slots = slotKeys.map { key ->
            when (key) {
                AppPreferences.HEADER_STAT_AVG -> Triple(context.getString(R.string.label_avg_gradient_tramo), "%.1f%%".format(tramoAvgGrade), lightComp(GradeColorScale.getTelemetryColor(tramoAvgGrade, profileColorScheme)))
                AppPreferences.HEADER_STAT_MAX -> Triple(context.getString(R.string.label_max_gradient_tramo), "%.1f%%".format(tramoMaxGrade), lightComp(Color.parseColor(GradeColorScale.getCurrentMaxHeaderColorHex(tramoMaxGrade))))
                AppPreferences.HEADER_STAT_ROUTE -> Triple(context.getString(R.string.label_route_total).uppercase(), if (routeTotalLength > 0.0) formatRouteKm(routeTotalLength) else "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_LEFT -> Triple(context.getString(R.string.label_route_left).uppercase(), if (routeTotalLength > 0.0) formatRouteKm(routeLeft) else "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_DIST -> Triple(context.getString(R.string.label_header_dist), if (routeTotalLength > 0.0) formatRouteKm((routeTotalLength - routeLeft).coerceAtLeast(0.0)) else "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_ASC_TOTAL -> Triple(context.getString(R.string.hdr_asc_total), routeTotalAscent?.let { Units.elev(context, it, true) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_ASC_LEFT -> Triple(context.getString(R.string.hdr_asc_left), routeRemainingAscent?.let { Units.elev(context, it, true) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_ELEV -> Triple(context.getString(R.string.hdr_elev), Units.elev(context, beaconProfileElevation() ?: beaconElevation ?: currentElevation, true), lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_TOP_DIST -> Triple(context.getString(R.string.hdr_top_dist), distToClimbTop?.let { formatRouteKm(it) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_TOP_ELEV -> Triple(context.getString(R.string.hdr_top_elev), elevToClimbTop?.let { Units.elev(context, it, true) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_NEXT_DIST -> Triple(context.getString(R.string.hdr_next_dist), distToNextClimb?.let { formatRouteKm(it) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_NEXT_LEN -> Triple(context.getString(R.string.hdr_next_len), nextClimbLength?.let { formatRouteKm(it) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_NEXT_GAIN -> Triple(context.getString(R.string.hdr_next_gain), nextClimbGain?.let { Units.elev(context, it, true) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_NEXT_GRADE -> Triple(context.getString(R.string.hdr_next_grade), nextClimbGrade?.let { "%.1f%%".format(it) } ?: "--", lightComp(nextClimbGrade?.let { GradeColorScale.getTelemetryColor(it, profileColorScheme) } ?: Color.WHITE))
                AppPreferences.HEADER_STAT_RESUPPLY -> Triple(context.getString(R.string.hdr_resupply), nextResupplyMeters?.let { formatRouteKm(it) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_ETA -> Triple(context.getString(R.string.hdr_eta), etaFinishMinutes?.let { android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(it * 60000L)) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_PACE -> Triple(context.getString(R.string.hdr_pace), ascentPaceMetersPerHour?.let { Units.climbRate(context, it) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_RIDE_ASC -> Triple(context.getString(R.string.hdr_ride_asc), Units.elev(context, rideAscentM, true), lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_RIDE_DIST -> Triple(context.getString(R.string.hdr_ride_dist), formatRouteKm(rideDistanceM), lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_SPEED -> Triple(context.getString(R.string.hdr_speed), Units.speed(context, currentSpeedMs * 3.6), lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_AVG_SPEED -> Triple(context.getString(R.string.hdr_avg_speed), Units.speed(context, rideAverageSpeedMs * 3.6), lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_POWER -> Triple(context.getString(R.string.hdr_power), formatHeaderSensor(headerSensors.power, "W"), lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_HEART_RATE -> Triple(context.getString(R.string.hdr_heart_rate), formatHeaderSensor(headerSensors.heartRate, "bpm"), lightComp(heartRateZoneColor(headerSensors.heartRate, headerSensors.heartRateZone) ?: Color.WHITE))
                AppPreferences.HEADER_STAT_CADENCE -> Triple(context.getString(R.string.hdr_cadence), formatHeaderSensor(headerSensors.cadence, "rpm"), lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_KAROO_ASCENT -> Triple(context.getString(R.string.hdr_karoo_ascent), headerSensors.karooAscent?.let { Units.elev(context, it, true) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_KAROO_GRADE -> Triple(context.getString(R.string.hdr_karoo_grade), headerSensors.karooGrade?.let { "%.1f%%".format(it) } ?: "--", lightComp(headerSensors.karooGrade?.let { GradeColorScale.getTelemetryColor(it, profileColorScheme) } ?: Color.WHITE))
                AppPreferences.HEADER_STAT_NORMALIZED_POWER -> Triple(context.getString(R.string.hdr_normalized_power_short), formatHeaderSensor(headerSensors.normalizedPower, "W"), lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_KAROO_ELEVATION -> Triple(context.getString(R.string.hdr_karoo_elevation), headerSensors.karooElevation?.let { Units.elev(context, it, true) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_KAROO_SPEED -> Triple(context.getString(R.string.hdr_karoo_speed), headerSensors.karooSpeed?.let { Units.speed(context, it * 3.6) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_KAROO_DISTANCE -> Triple(context.getString(R.string.hdr_karoo_distance), headerSensors.karooDistance?.let { formatRouteKm(it) } ?: "--", lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_POWER_TO_WEIGHT -> Triple(context.getString(R.string.hdr_karoo_power_weight_short), formatPowerToWeight(headerSensors.powerToWeight), lightComp(Color.WHITE))
                AppPreferences.HEADER_STAT_AVERAGE_POWER -> Triple(context.getString(R.string.hdr_karoo_avg_power), formatHeaderSensor(headerSensors.averagePower, "W"), lightComp(Color.WHITE))
                else -> Triple(context.getString(R.string.label_current_gradient), "%.1f%%".format(currentGrade), lightComp(Color.parseColor(GradeColorScale.getCurrentMaxHeaderColorHex(currentGrade))))
            }
        }
        // Las etiquetas comparten tamaño y caben cada una en su columna (cualquier fuente o escala)
        for (s in slots) fitTextToWidth(subTitleLabelPaint, s.first, colW - 8f, 8f)

        // Etiqueta y valor centrados en su columna; las columnas reparten el ancho disponible (vertical o apaisado)
        val prevLabelAlign = subTitleLabelPaint.textAlign
        val prevValueAlign = liveGradePaint.textAlign
        val prevValueFakeBold = liveGradePaint.isFakeBoldText
        subTitleLabelPaint.textAlign = Paint.Align.CENTER
        liveGradePaint.textAlign = Paint.Align.LEFT
        val unitPaint = Paint(liveGradePaint)
        // Separador mínimo entre columnas ("|"): con 3 datos, uno a cada lado del central
        val sepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {         color = Color.argb(255, 85, 85, 85); strokeWidth = 0f }
        for (i in 1 until slots.size) {
            val sx = 16f + colW * i
                    // Centrado en vertical sobre el bloque título + número, y más corto que antes
                    canvas.drawLine(sx, h * 0.115f, sx, h * 0.255f, sepPaint)
        }
        val numRegex = Regex("^([-+]?\\d+(?:[.,]\\d+)?)([^\\d:].*)?$")
        for ((idx, s) in slots.withIndex()) {
            val colCx = 16f + colW * idx + colW / 2f
            canvas.drawText(s.first, colCx, h * 0.14f, subTitleLabelPaint)
            val key = slotKeys[idx]
            val isKarooField = key in AppPreferences.SENSOR_HEADER_STAT_KEYS
            liveGradePaint.isFakeBoldText = prevValueFakeBold || isKarooField
            val big = key == AppPreferences.HEADER_STAT_CURRENT
            val isDist = key != AppPreferences.HEADER_STAT_CURRENT && key != AppPreferences.HEADER_STAT_AVG && key != AppPreferences.HEADER_STAT_MAX
            // Route/Left algo más pequeños que la pendiente actual
            liveGradePaint.textSize = if (isDist) ((h * 0.17f) * fontScale).coerceIn(24f, fsHiSmall(46f))
                else if (big) ((h * 0.26f) * fontScale).coerceIn(40f, fsHiSmall(70f)) else ((h * 0.21f) * fontScale).coerceIn(32f, fsHiSmall(56f))
            if (isKarooField) liveGradePaint.textSize *= 1.1f
            liveGradePaint.color = s.third
            // La unidad (%, km) va pequeña y elevada, como un exponente, para dejar el número más grande
            val m = numRegex.find(s.second)
            val num = m?.groupValues?.get(1) ?: s.second
            val unit = m?.groupValues?.get(2) ?: ""
            val unitRatio = 0.5f
            val gap = if (unit.isEmpty()) 0f else 2f
            val maxW = colW - 8f
            fun totalW(): Float = liveGradePaint.measureText(num) + (if (unit.isEmpty()) 0f else gap + liveGradePaint.measureText(unit) * unitRatio)
            val wNow = totalW()
            if (wNow > maxW && wNow > 0f) liveGradePaint.textSize = (liveGradePaint.textSize * maxW / wNow).coerceAtLeast(12f)
            val baseY = if (big) h * 0.27f else h * 0.26f
            // El número no puede crecer hasta pisar el título (con letra XL/XXL): su parte alta queda por debajo de él
            val maxNumByHeight = ((baseY - (h * 0.14f + subTitleLabelPaint.descent() + 4f)) / 0.75f).coerceAtLeast(12f)
            if (liveGradePaint.textSize > maxNumByHeight) liveGradePaint.textSize = maxNumByHeight
            val numSize = liveGradePaint.textSize
            val startXc = colCx - totalW() / 2f
            val outlinedGrade = profileColorScheme == ProfileColorScheme.WAHOO && s.second != "--" && key in listOf(
                AppPreferences.HEADER_STAT_AVG, AppPreferences.HEADER_STAT_NEXT_GRADE, AppPreferences.HEADER_STAT_KAROO_GRADE
            )
            val outlinedHeartRate = key == AppPreferences.HEADER_STAT_HEART_RATE &&
                heartRateZoneColor(headerSensors.heartRate, headerSensors.heartRateZone) != null
            fun outline(paint: Paint): Paint = Paint(paint).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = (paint.textSize * 0.075f).coerceIn(1.5f, 3f)
                strokeJoin = Paint.Join.ROUND
            }
            if (outlinedGrade || outlinedHeartRate) canvas.drawText(num, startXc, baseY, outline(liveGradePaint))
            canvas.drawText(num, startXc, baseY, liveGradePaint)
            if (unit.isNotEmpty()) {
                unitPaint.typeface = liveGradePaint.typeface
                unitPaint.textScaleX = liveGradePaint.textScaleX
                unitPaint.isFakeBoldText = liveGradePaint.isFakeBoldText
                unitPaint.color = liveGradePaint.color
                unitPaint.setShadowLayer(0f, 0f, 0f, 0)
                unitPaint.textSize = numSize * unitRatio
                // El exponente no puede subir hasta pisar el título de la columna
                val unitY = maxOf(baseY - numSize * 0.5f, h * 0.14f + subTitleLabelPaint.descent() + unitPaint.textSize * 0.72f + 3f).coerceAtMost(baseY)
                if (outlinedGrade || outlinedHeartRate) canvas.drawText(unit, startXc + liveGradePaint.measureText(num) + gap, unitY, outline(unitPaint))
                canvas.drawText(unit, startXc + liveGradePaint.measureText(num) + gap, unitY, unitPaint)
            }
        }
        subTitleLabelPaint.textAlign = prevLabelAlign
        liveGradePaint.textAlign = prevValueAlign
        liveGradePaint.isFakeBoldText = prevValueFakeBold
        } // Fin de if (showGradeStats)
        } // Fin de if (showHeaderStats)

        // 3. Botones Minimalistas de Zoom [ - | + ]
        // Desactivado en canvas porque ahora se usan botones XML

        // 4. Perfil Altimétrico
        profileTopLineY = -1f
        val visibleProfile = horizonProfileRange
        if (visibleProfile == null || visibleProfile.end > visibleProfile.start) {
            if (altimetriaStyle == AltimetriaStyle.GLOBAL_ISOMETRIC) {
                drawGlobalIsometricRibbon(canvas, w, h)
            } else {
                draw3DStraightRibbon(canvas, w, h)
            }
        }

        if (showRouteDistances || routeShowElevation) drawRouteDistances(canvas, w, h)
        horizonUpdateMessage?.takeIf { visibleProfile == null || visibleProfile.end > visibleProfile.start }?.let { message ->
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (h * 0.035f).coerceIn(11f, 16f)
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val centreX = w / 2f
            val top = if (profileTopLineY >= 0f) profileTopLineY + 4f else h * 0.32f
            val textWidth = text.measureText(message).coerceAtMost(w - 20f)
            val box = RectF(centreX - textWidth / 2f - 6f, top, centreX + textWidth / 2f + 6f, top + text.textSize + 8f)
            canvas.drawRoundRect(box, 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK })
            canvas.drawText(message, centreX, top + text.textSize + 2f, text)
        }
    }

    // Distancia total de la ruta y distancia que queda, arriba a la derecha de la gráfica
    private fun drawRouteDistances(canvas: Canvas, w: Float, h: Float) {
        if (routeTotalLength <= 0.0) return
        val left = if (remainingDistance > 0.0) remainingDistance.coerceAtMost(routeTotalLength) else 0.0
        val textSize0 = ((h * 0.034f) * fontScale).coerceIn(15f, fsHi(24f))
        val total = routeTotalAscent
        val remaining = routeRemainingAscent
        val infoPrefs = AppPreferences.getInstance(context)
        val resupply = if (infoPrefs.showNextResupply) nextResupplyMeters else null
        val etaText = if (infoPrefs.showEta) etaFinishMinutes?.let { android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(it * 60000L)) } else null
        val paceValue = if (infoPrefs.showAscentPace) ascentPaceMetersPerHour else null
        // Con las distancias desactivadas, el desnivel (total y restante) se muestra solo
        val lines = if (!showRouteDistances) listOfNotNull(
            total?.let { context.getString(R.string.label_route_total) to Units.elev(context, it, true) },
            remaining?.let { context.getString(R.string.label_route_left) to Units.elev(context, it, true) }
        ) else listOfNotNull(
            context.getString(R.string.label_route_total) to
                (formatRouteKm(routeTotalLength) + if (routeShowElevation && total != null) " / ${Units.elev(context, total, true)}" else ""),
            context.getString(R.string.label_route_left) to
                (formatRouteKm(left) + if (routeShowElevation && remaining != null) " / ${Units.elev(context, remaining, true)}" else ""),
            if (resupply != null) context.getString(R.string.label_route_next_resupply) to formatRouteKm(resupply) else null,
            if (etaText != null) context.getString(R.string.label_route_eta) to etaText else null,
            paceValue?.let { context.getString(R.string.label_route_ascent_pace) to Units.climbRate(context, it) }
        )
        if (lines.isEmpty()) return
        // Sin cabecera y con las flechas de paso abajo, los datos suben a la fila de los botones de zoom (entre las esquinas y el zoom)
        val inZoomRow = !gradeHeaderShown && !rotate90 && !isClimbMode && panButtonsPosition != "top" && !routeShowElevation
        val dp = resources.displayMetrics.density
        val zoomHalfW = 54f * dp
        var textSize = textSize0
        if (inZoomRow) {
            val room = w / 2f - zoomHalfW - 12f
            while (textSize > 11f) {
                routeInfoLabelPaint.textSize = textSize
                routeInfoValuePaint.textSize = textSize * 1.15f
                val rowW = lines.maxOf { routeInfoLabelPaint.measureText(it.first) + 8f + routeInfoValuePaint.measureText(it.second) }
                if (rowW <= room) break
                textSize -= 1f
            }
        }
        routeInfoLabelPaint.textSize = textSize
        routeInfoValuePaint.textSize = textSize * 1.15f
        val lineH = textSize * 1.4f
        // Debajo de la línea de altitud más alta del perfil, que sirve de referencia
        val baseBaseline = if (inZoomRow) {
            val rowCenter = 16f * dp + 24f * dp
            rowCenter - (lineH + textSize) / 2f + textSize
        } else if (profileTopLineY > 0f) {
            // Centrado entre la línea de puntos superior y la siguiente; si el bloque no cabe, pegado a la superior
            val capH = textSize * 1.15f * 0.72f
            val centered = profileTopLineY + profileGridStepY / 2f - ((lines.size - 1) * lineH - capH) / 2f
            if (profileGridStepY > 0f && centered - capH >= profileTopLineY + 3f &&
                centered + (lines.size - 1) * lineH <= profileTopLineY + profileGridStepY - 3f) centered
            else profileTopLineY + textSize * 1.15f + 6f
        }
            else if (gradeHeaderShown) h * 0.33f else (h * 0.15f).coerceIn(28f, 44f) + 22f
        // Con los botones de paso arriba, los datos bajan un poco para quedar justo debajo de ellos y no pisarlos
        val firstBaseline = if (panButtonsPosition == "top" && !isClimbMode) {
            val panR = resources.getDimension(R.dimen.pan_btn_size) / 2f
            val nameShift = if (showRouteName && showHeaderStats) 6f * dp else 0f
            val buttonsBottom = (if (rotate90) 38f else 42f) * dp + nameShift + panR
            maxOf(baseBaseline, buttonsBottom + 4f * dp + textSize)
        } else baseBaseline
        if (routeInfoOnLeft) {
            // A la izquierda, tras el eje de altitudes: etiquetas alineadas y valores en columna
            val leftX = if (inZoomRow) 8f else w * 0.10f + 8f
            val labelW = lines.maxOf { routeInfoLabelPaint.measureText(it.first) }
            routeInfoLabelPaint.textAlign = Paint.Align.LEFT
            routeInfoValuePaint.textAlign = Paint.Align.LEFT
            for ((idx, line) in lines.withIndex()) {
                val y = firstBaseline + idx * lineH
                canvas.drawText(line.first, leftX, y, routeInfoLabelPaint)
                canvas.drawText(line.second, leftX + labelW + 8f, y, routeInfoValuePaint)
            }
            routeInfoLabelPaint.textAlign = Paint.Align.RIGHT
            routeInfoValuePaint.textAlign = Paint.Align.RIGHT
            return
        }
        val right = if (inZoomRow) w - 8f else w - 16f
        for ((idx, line) in lines.withIndex()) {
            val y = firstBaseline + idx * lineH
            canvas.drawText(line.second, right, y, routeInfoValuePaint)
            val valueW = routeInfoValuePaint.measureText(line.second)
            canvas.drawText(line.first, right - valueW - 6f, y, routeInfoLabelPaint)
        }
    }

    // Distancia en la regla: añade decimales solo cuando hacen falta (9.9km, 9.95km, 10km)
    private fun formatRulerDist(m: Long): String = if (Units.imperial(context)) Units.distImperial(m.toDouble(), 2) else when {
        m < 1000 -> "${m}m"
        m % 1000L == 0L -> "${m / 1000}km"
        m % 100L == 0L -> "${m / 1000}.${(m % 1000L) / 100}km"
        m % 10L == 0L -> "${m / 1000}.${String.format("%02d", (m % 1000L) / 10)}km"
        else -> "${m / 1000}.${String.format("%03d", m % 1000L)}km"
    }

    private fun formatRouteKm(meters: Double): String = if (Units.imperial(context)) Units.distImperial(meters) else when {
        meters < 1000.0 -> "${meters.toInt()}m"
        meters < 100000.0 -> String.format("%.1fkm", meters / 1000.0)
        else -> String.format("%.0fkm", meters / 1000.0)
    }

    private fun drawZoomOverlay(canvas: Canvas, w: Float, h: Float) {
        val pillW = (w * 0.24f).coerceIn(86f, 135f)
        val pillH = (h * 0.15f).coerceIn(26f, 40f)

        val marginR = 16f
        val marginT = 4f // Subido un poco más hacia arriba (antes 16f)

        val right = w - marginR
        val left = right - pillW
        val top = marginT
        val bottom = top + pillH

        val rect = RectF(left, top, right, bottom)
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, zoomBgPaint)
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, zoomBorderPaint)

        val textSize = (pillH * 0.58f).coerceIn(11f, 16f)
        zoomBtnPaint.textSize = textSize

        val centerY = top + (pillH / 2f) + (textSize * 0.35f)
        val centerX = left + (pillW / 2f)

        val zoomLabel = if (Units.imperial(context)) Units.distImperial(lookaheadMeters.toDouble(), 2) else when {
            lookaheadMeters < 1000 -> "${lookaheadMeters}m"
            lookaheadMeters % 1000 == 0 -> "${lookaheadMeters / 1000}km"
            else -> "${lookaheadMeters / 1000}.${(lookaheadMeters % 1000) / 100}km"
        }
        canvas.drawText(zoomLabel, centerX, centerY, zoomBtnPaint)
    }

    private fun selectTopographicPeaks(totalMicroSamples: Int, microElevations: FloatArray): List<Pair<Int, Float>> {
        if (totalMicroSamples < 3 || microElevations.isEmpty()) return emptyList()

        val peaks = mutableListOf<Pair<Int, Float>>()
        for (i in 1 until totalMicroSamples - 1) {
            val curr = microElevations[i]
            val prev = microElevations[i - 1]
            val next = microElevations[i + 1]
            if (curr > prev && curr > next) {
                peaks.add(Pair(i, curr))
            }
        }
        
        if (microElevations.size > 1) {
            if (microElevations[0] > microElevations[1]) peaks.add(Pair(0, microElevations[0]))
            if (microElevations[totalMicroSamples - 1] > microElevations[totalMicroSamples - 2]) {
                peaks.add(Pair(totalMicroSamples - 1, microElevations[totalMicroSamples - 1]))
            }
        }

        peaks.sortByDescending { it.second }

        val minDistanceSeparationIdx = (totalMicroSamples * 0.05).toInt().coerceAtLeast(3)
        val selectedPeaks = mutableListOf<Pair<Int, Float>>()

        for (peak in peaks) {
            if (selectedPeaks.size >= 3) break
            val tooClose = selectedPeaks.any { Math.abs(it.first - peak.first) < minDistanceSeparationIdx }
            if (!tooClose) {
                selectedPeaks.add(peak)
            }
        }
        return selectedPeaks
    }

    // Altitud del perfil dibujado justo donde se coloca la baliza (misma muestra y misma interpolación que el dibujo)
    private fun beaconProfileElevation(): Double? {
        if (profileElevations.size < 2 || subBlocks.isEmpty() || subBlockSizeMeters <= 0.0 || riderProgress < 0f || riderProgress > 1f) return null
        val idxF = (((riderProgress * lookaheadMeters) + gridOffsetMeters) / subBlockSizeMeters).coerceIn(0.0, (profileElevations.size - 1).toDouble())
        val i = idxF.toInt().coerceAtMost(profileElevations.size - 2)
        val rem = idxF - i
        return profileElevations[i] + rem * (profileElevations[i + 1] - profileElevations[i])
    }

    private fun summitClimb(absDist: Double): RouteClimb? =
        activeClimbs.filter { abs(it.endDistance - absDist) <= 400.0 }.minByOrNull { abs(it.endDistance - absDist) }

    // Categoría del puerto cuya cima coincide con una cima de la ruta (1ª-4ª o HC); sin categoría, un triángulo
    private fun summitBadgeText(absDist: Double): String {
        val cat = summitClimb(absDist)?.category?.uppercase().orEmpty()
        return when {
            cat.isBlank() -> "▲"
            cat.contains("ESP") || cat.contains("HC") || cat.contains("H.C") -> "HC"
            cat.contains("1") -> "1ª"
            cat.contains("2") -> "2ª"
            cat.contains("3") -> "3ª"
            cat.contains("4") -> "4ª"
            else -> "▲"
        }
    }

    private fun drawTopographicPeaks(canvas: Canvas, xFront: FloatArray, yFront: FloatArray, yBase: FloatArray, totalMicroSamples: Int, microElevations: FloatArray) {
        val selectedPeaks = selectTopographicPeaks(totalMicroSamples, microElevations)
        if (selectedPeaks.isEmpty()) return

        if (reusablePinPaint == null) reusablePinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            setShadowLayer(4f, 0f, 2f, Color.parseColor("#80000000"))
        }
        
        if (reusablePeakTextPaint == null) reusablePeakTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14f // Reduced size
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL) // Light instead of bold
            textAlign = Paint.Align.CENTER
            setShadowLayer(3f, 0f, 1f, Color.parseColor("#99000000"))
        }
        val pinPaint = reusablePinPaint!!
        val textPaint = reusablePeakTextPaint!!

        for (peak in selectedPeaks) {
            val idx = peak.first
            val px = xFront[idx]
            val pyTop = yFront[idx]
            val elev = peak.second

            val triSize = 12f
            val triPath = reusableTriPath ?: Path().also { reusableTriPath = it }
            triPath.reset()
            triPath.moveTo(px, pyTop - 6f)
            triPath.lineTo(px - triSize / 2f, pyTop - 6f - triSize)
            triPath.lineTo(px + triSize / 2f, pyTop - 6f - triSize)
            triPath.close()
            
            canvas.drawPath(triPath, pinPaint)
            
            val peakText = Units.elev(context, elev.toDouble())
            val labelTop = pyTop - 10f - triSize + textPaint.fontMetrics.ascent
            if (showZoomControls && labelTop < zoomButtonsBottomY) {
                // La etiqueta llegaría a los botones de zoom: va al lado del marcador (a la izquierda si no cabe a la derecha)
                val tw = textPaint.measureText(peakText)
                val onRight = px + triSize / 2f + 4f + tw <= width
                textPaint.textAlign = if (onRight) Paint.Align.LEFT else Paint.Align.RIGHT
                val tx = if (onRight) px + triSize / 2f + 4f else px - triSize / 2f - 4f
                canvas.drawText(peakText, tx, pyTop - 6f - triSize / 2f + textPaint.textSize * 0.35f, textPaint)
                textPaint.textAlign = Paint.Align.CENTER
            } else {
                canvas.drawText(peakText, px, pyTop - 10f - triSize, textPaint)
            }
        }
    }

    private fun draw3DStraightRibbon(canvas: Canvas, w: Float, h: Float) {
        val totalMetersAhead = lookaheadMeters.toDouble().coerceIn(100.0, 200000.0)

        val totalMicroSamples: Int
        val microElevations: FloatArray
        val microGrades: FloatArray
        val microSubDivisions: Int
        val majorBlocksCount: Int

        if (profileElevations.size >= 2 && subBlocks.isNotEmpty()) {
            totalMicroSamples = profileElevations.size
            microElevations = profileElevations.toFloatArray()
            microGrades = subBlocks.toFloatArray()
            val ratio = (majorBlockSizeMeters / subBlockSizeMeters.coerceAtLeast(1.0)).roundToInt().coerceAtLeast(1)
            microSubDivisions = ratio
            currentMicroSubDivisions = microSubDivisions
            majorBlocksCount = ((totalMicroSamples - 1) / microSubDivisions).coerceAtLeast(1)
        } else {
            majorBlocksCount = if (totalMetersAhead > 1000.0) {
                (totalMetersAhead / 1000.0).toInt().coerceIn(2, 10)
            } else {
                (totalMetersAhead / blockSizeMeters.coerceAtLeast(10.0)).toInt().coerceIn(2, 10)
            }
            microSubDivisions = if (totalMetersAhead >= 1000.0) 20 else 5
            currentMicroSubDivisions = microSubDivisions
            totalMicroSamples = (majorBlocksCount * microSubDivisions) + 1

            val microDistMeters = totalMetersAhead / (totalMicroSamples - 1)
            microElevations = FloatArray(totalMicroSamples)
            microGrades = FloatArray(totalMicroSamples - 1)
            var accumulatedElev = currentElevation
            microElevations[0] = accumulatedElev.toFloat()

            for (i in 0 until totalMicroSamples - 1) {
                val majorBlockIdx = (i / microSubDivisions).coerceAtMost(nextBlocks.size - 1)
                val baseGrade = if (majorBlockIdx < nextBlocks.size) nextBlocks[majorBlockIdx].toDouble() else 4.0
                val microGrade = baseGrade.coerceIn(-15.0, 30.0).toFloat()
                microGrades[i] = microGrade
                accumulatedElev += (microDistMeters * (microGrade / 100.0))
                microElevations[i + 1] = accumulatedElev.toFloat()
            }
        }

        val majorSamples = majorBlocksCount + 1

        val profileMode = profileElevations.size >= 2 && subBlocks.isNotEmpty() && subBlockSizeMeters > 0.0
        val gearBadgeShown = gearWallEnabled && showGearBadge
        // Sin cabecera (ni título ni datos de pendiente) el engranaje sube justo debajo de los botones de zoom
        val gearOnTop = gearBadgeShown && !gradeHeaderShown && !isClimbMode
        val zoomBottomY = 64f * resources.displayMetrics.density + 6f + (if (showRouteName && showHeaderStats) 6f * resources.displayMetrics.density else 0f)
        zoomButtonsBottomY = zoomBottomY
        val gearTopTextSize = ((h * 0.085f) * fontScale).coerceIn(22f, 32f)
        val gearTopBadgeH = gearTopTextSize * 0.85f + 20f
        // Leyenda "Cada bloque = X / Cada sub-bloque = Y" bajo la gráfica (opcional: sin ella el perfil gana ese espacio)
        val legendShown = AppPreferences.getInstance(context).show3dBlockLegend

        // En el perfil de puerto se deja el espacio para los números de cota; en la ruta global el perfil arranca pegado a la barra
        val startX = if (isClimbMode) w * 0.10f
            else 2.5f * resources.displayMetrics.density + (w * 0.012f).coerceIn(4f, 8f) + 1f
        val baseEndX = (w * 0.98f)
        val defaultGroundY = when {
            gradeHeaderShown -> h * 0.82f
            isClimbMode && !rotate90 -> h * 0.81f
            else -> h * 0.77f
        }
        val defaultPeakHeight = when {
            gradeHeaderShown -> h * 0.48f
            isClimbMode && !rotate90 -> h * 0.48f
            else -> h * 0.60f
        }
        // Si el engranaje no ocupa el hueco inferior (oculto o movido arriba), la gráfica baja hasta la leyenda de bloques
        val freedBottom = if (!legendShown) {
            // Sin leyenda el perfil baja hasta el borde de la pantalla, respetando el engranaje (que pasa a la fila de abajo) y
            // los botones de paso de página si van abajo (ocupan las esquinas)
            val dpPx = resources.displayMetrics.density
            val panR = resources.getDimension(R.dimen.pan_btn_size) / 2f
            val gearSizeEst = ((h * 0.075f) * fontScale).coerceIn(18f, 28f).let { if (rotate90) it * 0.62f + 1f else it }
            val gearReserve = if (gearBadgeShown && !gearOnTop) gearSizeEst * 0.75f + 20f + 8f else 4f
            val buttonsReserve = if (panButtonsPosition == "bottom") 2f * panR - 3f * dpPx + 1f else 0f
            val barH0 = (h * 0.09f).coerceIn(20f, 32f)
            val gap = if (rotate90) 0f else 4f
            (h - maxOf(gearReserve, buttonsReserve) - gap - barH0 - defaultGroundY).coerceAtLeast(0f)
        } else if (gearOnTop || (!gearBadgeShown && !rotate90)) {
            val legendSize = ((h * 0.075f) * fontScale).coerceIn(16f, 23f)
            val legendTop = h - 23f - legendSize * 0.8f
            val barH0 = (h * 0.09f).coerceIn(20f, 32f)
            // En apaisado hay poca altura: el hueco entre la barra y la leyenda se reduce al mínimo
            val gap = if (rotate90) 0f else 4f
            (legendTop - gap - barH0 - defaultGroundY).coerceAtLeast(0f)
        } else 0f
        // El perfil sube 1 mm respecto al borde inferior (3 mm menos los 2 mm que se bajaron) para no tapar los botones de paso si van abajo
        val liftPx = if (freedBottom > 0f && legendShown) android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_MM, 1f, resources.displayMetrics
        ) else 0f
        val baseGroundY = defaultGroundY + freedBottom - liftPx
        val maxPeakHeight = if (gearOnTop) {
            (baseGroundY - (zoomBottomY + gearTopBadgeH + (if (rotate90) 6f else 12f))).coerceAtLeast(h * 0.3f)
        } else defaultPeakHeight + freedBottom
        profileTopLineY = baseGroundY - maxPeakHeight
        profileGridStepY = maxPeakHeight / 4f

        // Desplazamiento oblicuo 3D sutil y elegante (profundidad reducida a petición del usuario)
        // Perfil 2D opcional: sin profundidad isométrica el relieve queda plano, con todo lo demás igual
        val depth3dX = if (flatProfile) 0f else (w * 0.012f).coerceIn(4f, 8f)
        val depth3dY = if (flatProfile) 0f else (h * 0.015f).coerceIn(5f, 9f)

        val totalSpanX = (baseEndX - startX) * zoomScale
        // La ventana real mide lookaheadMeters; los bloques extra de margen quedan fuera de pantalla a la derecha.
        // Así la baliza (riderProgress=1) y el último bloque coinciden con el borde derecho.
        val windowSamples = if (profileMode) {
            val requestedSamples = (lookaheadMeters / subBlockSizeMeters).toFloat().coerceAtLeast(1f)
            if (horizonProfileRange != null && requestedSamples > totalMicroSamples - 1) requestedSamples
            else requestedSamples.coerceAtMost((totalMicroSamples - 1).toFloat())
        } else {
            (totalMicroSamples - 1).coerceAtLeast(1).toFloat()
        }
        val microStepX = totalSpanX / windowSamples
        // La rejilla de bloques queda anclada a la ruta: la muestra 0 está gridOffsetMeters antes del inicio de la ventana
        val gridShiftSamples = if (profileMode) (gridOffsetMeters / subBlockSizeMeters).toFloat() else 0f
        val gridShiftPx = gridShiftSamples * microStepX

        val xFront = FloatArray(totalMicroSamples)
        val yFront = FloatArray(totalMicroSamples)
        val xBack = FloatArray(totalMicroSamples)
        val yBack = FloatArray(totalMicroSamples)
        val yBase = FloatArray(totalMicroSamples)

        // Escala vertical solo con las muestras de la ventana (más un margen a la derecha): los bloques de la rejilla
        // que quedan a la izquierda no deben alterar la escala
        val scaleFrom = if (gridShiftSamples > 0f) gridShiftSamples.toInt().coerceIn(0, totalMicroSamples - 1) else 0
        val scaleTo = if (gridShiftSamples > 0f) (Math.ceil((gridShiftSamples + windowSamples).toDouble()).toInt() + 2).coerceIn(scaleFrom, totalMicroSamples - 1) else totalMicroSamples - 1
        var rawMinElev = Float.MAX_VALUE
        var rawMaxElev = -Float.MAX_VALUE
        for (si in scaleFrom..scaleTo) {
            if (microElevations[si] < rawMinElev) rawMinElev = microElevations[si]
            if (microElevations[si] > rawMaxElev) rawMaxElev = microElevations[si]
        }
        if (rawMinElev == Float.MAX_VALUE) {
            rawMinElev = currentElevation.toFloat()
            rawMaxElev = rawMinElev + 50f
        }
        val actualRange = (rawMaxElev - rawMinElev).coerceAtLeast(0f)

        val displayMinElev: Float
        val finalElevRange: Float
        if (AppPreferences.getInstance(context).chartFitAxis) {
            // Mín y máx tras un filtro de mediana de 3 puntos: un pico aislado no estira el eje (el marcador de cima sigue usando el valor real)
            val visibleStart = (if (isClimbMode) scaleFrom.toFloat() else gridShiftSamples)
                .coerceIn(0f, (totalMicroSamples - 1).toFloat())
            val visibleEnd = (if (isClimbMode) scaleTo.toFloat() else visibleStart + windowSamples)
                .coerceAtMost((totalMicroSamples - 1).toFloat())
            fun elevationAt(sample: Float): Float {
                val i = sample.toInt()
                val next = minOf(i + 1, totalMicroSamples - 1)
                return microElevations[i] + (microElevations[next] - microElevations[i]) * (sample - i)
            }
            val visible = mutableListOf(elevationAt(visibleStart))
            for (i in (visibleStart.toInt() + 1) until Math.ceil(visibleEnd.toDouble()).toInt()) {
                visible.add(microElevations[i])
            }
            if (visibleEnd > visibleStart) visible.add(elevationAt(visibleEnd))
            var medMin = Float.MAX_VALUE
            var medMax = -Float.MAX_VALUE
            for (si in visible.indices) {
                val a0 = visible[maxOf(si - 1, 0)]
                val b0 = visible[si]
                val c0 = visible[minOf(si + 1, visible.lastIndex)]
                val med = maxOf(minOf(a0, b0), minOf(maxOf(a0, b0), c0))
                if (med < medMin) medMin = med
                if (med > medMax) medMax = med
            }
            val prefs = AppPreferences.getInstance(context)
            val preset = prefs.fitAxisPreset
            val exaggeration = prefs.chartExaggeration
            val automaticFit = !isClimbMode && prefs.fitAxisMode == FitAxisMode.AUTOMATIC
            val visibleMin = visible.minOrNull() ?: medMin
            val visibleMax = visible.maxOrNull() ?: medMax
            val target = if (automaticFit) {
                automaticFitAxisTarget(visibleMin, visibleMax, totalMetersAhead.toFloat())
            } else if (isClimbMode) {
                val minimumSpan = (maxPeakHeight * totalMetersAhead.toFloat() / (w * exaggeration.toFloat()))
                    .coerceIn(FIT_AXIS_MIN_SPAN_M, FIT_AXIS_MAX_SPAN_M)
                val span = (Math.ceil((maxOf((medMax - medMin).coerceAtLeast(0f) / FIT_AXIS_CAP, minimumSpan) / 5f).toDouble()) * 5.0).toFloat()
                var axisMin = (Math.ceil(((medMax - FIT_AXIS_PLACEMENT * span) / 5f).toDouble()) * 5.0).toFloat()
                while (medMin < axisMin) axisMin -= 5f
                if (rawMinElev >= 0f) axisMin = maxOf(axisMin, 0f)
                while (axisMin + span < medMax) axisMin += 5f
                FitAxisTarget(axisMin, span)
            } else fitAxisTarget(medMin, medMax, totalMetersAhead.toFloat(), preset, exaggeration)
            val span = target.span
            val stillFits = !automaticFit && !lastAutomaticFit &&
                (isClimbMode || (preset == lastFitAxisPreset && exaggeration == lastFitAxisExaggeration)) && fitAxisSpan > 0f &&
                medMin >= fitAxisMin && medMax <= fitAxisMin + fitAxisSpan &&
                (medMax - fitAxisMin) <= fitAxisSpan * FIT_AXIS_REFIT_PEAK &&
                abs(span - fitAxisSpan) <= fitAxisSpan * FIT_AXIS_HYSTERESIS
            if (!stillFits) {
                fitAxisMin = target.min
                fitAxisSpan = span
                lastFitAxisPreset = preset
                lastFitAxisExaggeration = exaggeration
            }
            lastAutomaticFit = automaticFit
            // Transición suave hacia el eje objetivo.
            val nowN = System.nanoTime()
            if (animAxisSpan <= 0f || animAxisLastNanos == 0L) {
                animAxisMin = fitAxisMin; animAxisSpan = fitAxisSpan
            } else {
                val dt = ((nowN - animAxisLastNanos) / 1e9f).coerceIn(0f, 1.5f)
                if (automaticFit) {
                    val next = advanceAutomaticFitAxis(
                        FitAxisTarget(animAxisMin, animAxisSpan), target, visibleMin, visibleMax, dt
                    )
                    animAxisMin = next.min
                    animAxisSpan = next.span
                } else {
                    val timeConstant = if (isClimbMode) 3.5f else 1f
                    val k = 1f - Math.exp((-dt / timeConstant).toDouble()).toFloat()
                    animAxisMin += (fitAxisMin - animAxisMin) * k
                    animAxisSpan += (fitAxisSpan - animAxisSpan) * k
                }
                if (abs(fitAxisMin - animAxisMin) < 0.05f && abs(fitAxisSpan - animAxisSpan) < 0.05f) {
                    animAxisMin = fitAxisMin; animAxisSpan = fitAxisSpan
                } else postInvalidateOnAnimation()
            }
            animAxisLastNanos = nowN
            displayMinElev = animAxisMin
            finalElevRange = animAxisSpan
        } else {
            fitAxisSpan = 0f
            animAxisSpan = 0f
            // Escala visual proporcional: un 15% de pendiente debe ocupar todo el alto.
            // Limitamos este rango mínimo a 250m para que rutas largas no queden planas.
            val minProportionalRange = (totalMetersAhead * 0.15f).toFloat().coerceAtMost(250f)
            val effectiveRange = actualRange.coerceAtLeast(minProportionalRange).coerceAtLeast(15f)
            displayMinElev = rawMinElev - (effectiveRange - actualRange) / 2f
            finalElevRange = effectiveRange
        }

        // GRÁFICA RECTA: xFront avanza de forma estrictamente lineal, sin zigzagueo de carretera
        for (i in 0 until totalMicroSamples) {
            val px = startX + (i * microStepX) - panOffsetX - gridShiftPx
            val normalizedHeight = ((microElevations[i] - displayMinElev) / finalElevRange).coerceIn(0f, 1f)
            val pYFront = baseGroundY - (normalizedHeight * maxPeakHeight)

            var curveOffset = 0f
            if (showHairpins && hairpins.isNotEmpty()) {
                val dist = windowStartMeters + (i.toDouble() / windowSamples) * lookaheadMeters
                for (hp in hairpins) {
                    val diff = dist - hp
                    if (Math.abs(diff) < 25.0) {
                        val phase = (diff + 25.0) / 50.0
                        curveOffset = (Math.sin(phase * Math.PI * 2.0) * 20.0).toFloat()
                        break
                    }
                }
            }

            xFront[i] = px + curveOffset
            yFront[i] = pYFront

            // Cara trasera extruida en 3D sutil hacia arriba y atrás
            xBack[i] = (px + curveOffset) - depth3dX
            yBack[i] = pYFront - depth3dY

            yBase[i] = baseGroundY
        }

        val majorX = FloatArray(majorSamples)
        val majorYBase = FloatArray(majorSamples)
        val majorElevations = FloatArray(majorSamples)

        for (k in 0 until majorSamples) {
            val microIdx = (k * microSubDivisions).coerceAtMost(totalMicroSamples - 1)
            majorX[k] = xFront[microIdx]
            majorYBase[k] = yBase[microIdx]
            majorElevations[k] = microElevations[microIdx]
        }

        // 1. Isolíneas de altitud de fondo
        val steps = 4
        axisTextPaint.textSize = (h * 0.038f).coerceIn(9f, 13f) * (1f + (fontScale - 1f) * 0.6f)
        axisTextPaint.textAlign = Paint.Align.LEFT
        // Barra de escala lateral: tramos alternos marrones y blancos con un borde fino (negro en fondo claro, blanco en oscuro)
        // Barra de escala lateral: una opción para la ruta global 3D y otra para el perfil de puertos
        val prefsScale = AppPreferences.getInstance(context)
        if (if (isClimbMode) prefsScale.showClimbScaleBar else prefsScale.show3dScaleBar) {
            val dp = resources.displayMetrics.density
            val barW = 2.5f * dp
            val brownPaint = Paint().apply {
                color = if (lightBgActive) lightComp(Color.parseColor("#4A2C17")) else Color.parseColor("#7A4A2A")
                style = Paint.Style.FILL
            }
            // El filtro del fondo blanco invierte: se dibuja negro para que salga blanco y blanco para que el borde salga negro
            val whiteFillPaint = Paint().apply { color = if (lightBgActive) Color.BLACK else Color.WHITE; style = Paint.Style.FILL }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            for (k in 0 until steps) {
                val yLow = baseGroundY - (k.toFloat() / steps * maxPeakHeight)
                val yHigh = baseGroundY - ((k + 1).toFloat() / steps * maxPeakHeight)
                if (k % 2 == 0) {
                    canvas.drawRect(0f, yHigh, barW, yLow, brownPaint)
                } else {
                    canvas.drawRect(0f, yHigh, barW, yLow, whiteFillPaint)
                    canvas.drawRect(0.5f, yHigh, barW - 0.5f, yLow, borderPaint)
                }
            }
        }
        // Con el eje ajustado solo se rotulan tres alturas (mín, medio, máx) redondeadas al metro
        for (k in 0..steps) {
            val ratio = k.toFloat() / steps
            val elevMark = (displayMinElev + (ratio * finalElevRange)).toInt()
            val yIso = baseGroundY - (ratio * maxPeakHeight)

            canvas.drawLine(startX - depth3dX, yIso, baseEndX, yIso, gridPaint)
            if (fitAxisSpan > 0f && k % 2 != 0) continue
            val labelElev = if (fitAxisSpan > 0f) Math.round(displayMinElev + ratio * finalElevRange).toDouble() else elevMark.toDouble()
            canvas.drawText(Units.elev(context, labelElev), 5f * resources.displayMetrics.density, yIso + 4f, axisTextPaint)
        }

        // Exageración vertical (alto del gráfico * ventana / (tramo * ancho)) con el eje ajustado; arriba a la derecha
        // para no chocar con los botones inferiores del Karoo ni con los bloques de pendiente
        if (fitAxisSpan > 0f && finalElevRange > 0f && AppPreferences.getInstance(context).showExaggerationTag) {
            val exaggeration = maxPeakHeight * totalMetersAhead.toFloat() / (finalElevRange * w)
            val tagPaint = Paint(axisTextPaint).apply { textAlign = Paint.Align.RIGHT }
            val value = if (exaggeration >= 10f) "%.0fx".format(exaggeration) else "%.1fx".format(exaggeration)
            val tagY = baseGroundY - maxPeakHeight - 6f
            // Con los datos de ruta a la derecha, la etiqueta pasa a la izquierda (sobre la cota más alta) para no solaparse
            if ((showRouteDistances || routeShowElevation) && !routeInfoOnLeft) {
                tagPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(value, 5f * resources.displayMetrics.density, tagY - axisTextPaint.textSize, tagPaint)
            } else {
                // Con los botones de paso arriba, la etiqueta se coloca a la izquierda del botón derecho para no quedar bajo él
                val tagRight = if (panButtonsPosition == "top") {
                    w - (PAN_BTN_EDGE_DP * resources.displayMetrics.density + resources.getDimension(R.dimen.pan_btn_size)) - 6f
                } else baseEndX - 6f
                canvas.drawText(value, tagRight, tagY, tagPaint)
            }
        }

        // Fusión opcional de bloques vecinos del mismo color: una sola columna con la pendiente media del tramo
        val knownRange = horizonProfileRange
        fun segmentHasKnownData(index: Int): Boolean = knownRange == null ||
            (index + 1) * subBlockSizeMeters - gridOffsetMeters > knownRange.start &&
            index * subBlockSizeMeters - gridOffsetMeters < knownRange.end
        val displayGrades: FloatArray
        val mergedRuns = ArrayList<IntRange>()
        // Con bloques estrechos (poco zoom) los vecinos del mismo color se unen para etiquetas más grandes y limpias
        val mergeByColor = profileMode && when (mergeBlocksMode) {
            AppPreferences.MERGE_ALWAYS -> true
            AppPreferences.MERGE_AUTO -> microStepX < MERGE_AUTO_MAX_BLOCK_PX
            else -> false
        }
        // Con un margen > 0 (activado por el usuario) se unen vecinos cuya pendiente difiere menos del margen de la media del tramo
        val useMargin = profileMode && mergeMarginPct > 0f
        val mergeNow = mergeByColor || useMargin
        if (mergeNow && microGrades.size > 1) {
            displayGrades = microGrades.copyOf()
            mergedJoint = BooleanArray(totalMicroSamples)
            var s = 0
            while (s < microGrades.size) {
                var e = s + 1
                if (useMargin) {
                    var sum = microGrades[s].toDouble()
                    while (e < microGrades.size && segmentHasKnownData(e) == segmentHasKnownData(s) &&
                        abs(microGrades[e] - (sum / (e - s)).toFloat()) <= mergeMarginPct) {
                        sum += microGrades[e]
                        e++
                    }
                } else {
                    val key = getGradeColor(microGrades[s].toDouble())
                    while (e < microGrades.size && segmentHasKnownData(e) == segmentHasKnownData(s) &&
                        getGradeColor(microGrades[e].toDouble()) == key) e++
                }
                if (e - s > 1) {
                    var sum = 0.0
                    for (k in s until e) sum += microGrades[k]
                    val avg = (sum / (e - s)).toFloat()
                    for (k in s until e) displayGrades[k] = avg
                    for (j in s + 1 until e) mergedJoint[j] = true
                }
                mergedRuns.add(s until e)
                s = e
            }
        } else {
            displayGrades = microGrades
            mergedJoint = BooleanArray(0)
        }

        // Los bloques de la rejilla situados a la izquierda de la ventana no deben invadir el eje de altitudes
        val clipLeftBlocks = gridShiftPx > 0f
        if (clipLeftBlocks) {
            canvas.save()
            canvas.clipRect(startX - depth3dX - 1f, 0f, w, h)
        }
        if (knownRange != null) {
            val left = startX + (knownRange.start / totalMetersAhead).toFloat() * totalSpanX - panOffsetX
            val right = startX + (knownRange.end / totalMetersAhead).toFloat() * totalSpanX - panOffsetX
            canvas.save()
            canvas.clipRect(left - depth3dX, 0f, right, h)
        }

        val roadAheadShading = isHorizonProfile && !hasLoadedRoute && !isClimbMode &&
            altimetriaStyle == AltimetriaStyle.CLASSIC &&
            AppPreferences.getInstance(context).roadAheadStyleShading && riderProgress in 0f..1f
        val riderSample = if (roadAheadShading) {
            distToSampleIdx(riderProgress * totalMetersAhead, totalMetersAhead, totalMicroSamples)
        } else 0f
        val guessSample = if (roadAheadShading) horizonGuessWindowMeters?.takeIf { it <= totalMetersAhead }?.let {
            maxOf(riderSample, distToSampleIdx(it, totalMetersAhead, totalMicroSamples))
        } else null

        // 2. RENDERIZADO DEL PERFIL SEGÚN EL MODELO SELECCIONADO
        if (roadAheadShading) {
            drawRoadAheadClassicRibbon(canvas, w, h, totalMicroSamples, displayGrades,
                xFront, yFront, xBack, yBack, yBase, depth3dY, riderSample, guessSample)
        } else when (if (posterActive) null else altimetriaStyle) {
            null -> {
                drawPosterRibbon(canvas, totalMicroSamples, displayGrades, xFront, yFront, xBack, yBack, yBase)
            }
            AltimetriaStyle.CLASSIC -> {
                drawClassicRibbon(canvas, totalMicroSamples, displayGrades, xFront, yFront, xBack, yBack, yBase, depth3dY)
            }
            AltimetriaStyle.HORIZON_ISOMETRIC -> {
                drawHorizonIsometricRibbon(canvas, w, h, totalMicroSamples, displayGrades, xFront, yFront, xBack, yBack, yBase)
            }
            AltimetriaStyle.TACTICAL_OASES -> {
                drawTacticalOasesRibbon(canvas, w, h, totalMicroSamples, displayGrades, xFront, yFront, xBack, yBack, yBase, depth3dY)
            }
            AltimetriaStyle.DYNAMIC_FORCE_FIELD -> {
                drawDynamicForceFieldRibbon(canvas, w, h, totalMicroSamples, displayGrades, xFront, yFront, xBack, yBack, yBase, depth3dY, startX, baseEndX, baseGroundY)
            }
            AltimetriaStyle.MONOLITHIC_OBSIDIAN -> {
                drawMonolithicObsidianRibbon(canvas, w, h, totalMicroSamples, displayGrades, xFront, yFront, xBack, yBack, yBase, startX, baseEndX, baseGroundY, maxPeakHeight)
            }
            AltimetriaStyle.HILLSHADE_APEX -> {
                drawHillshadeApexRibbon(canvas, w, h, totalMicroSamples, displayGrades, xFront, yFront, xBack, yBack, yBase, depth3dY)
            }
            else -> {}
        }

        // Atenúa suavemente el tramo ya recorrido (a la izquierda de la baliza). Se dibuja antes de cotas y
        // porcentajes para que las etiquetas, incluida la del bloque actual, queden por encima del sombreado.
        var riddenIdx = -1
        if (riderProgress >= 0f && riderProgress <= 1f) {
            val dimIdxF = if (profileElevations.size >= 2 && subBlocks.isNotEmpty() && subBlockSizeMeters > 0.0) {
                (((riderProgress * lookaheadMeters) + gridOffsetMeters) / subBlockSizeMeters).toFloat().coerceIn(0f, (totalMicroSamples - 1).toFloat())
            } else {
                riderProgress * (totalMicroSamples - 1)
            }
            val dIdx = dimIdxF.toInt().coerceIn(0, totalMicroSamples - 2)
            riddenIdx = dIdx
            val dRem = dimIdxF - dIdx
            if (dIdx > 0 && !roadAheadShading) {
                val dx = xFront[dIdx] + dRem * (xFront[dIdx + 1] - xFront[dIdx])
                val dy = yFront[dIdx] + dRem * (yFront[dIdx + 1] - yFront[dIdx])
                val dBase = yBase[dIdx] + dRem * (yBase[dIdx + 1] - yBase[dIdx])
                riddenDimPath.reset()
                riddenDimPath.moveTo(xFront[0], yFront[0])
                for (i in 1..dIdx) riddenDimPath.lineTo(xFront[i], yFront[i])
                riddenDimPath.lineTo(dx, dy)
                riddenDimPath.lineTo(dx, dBase)
                for (i in dIdx downTo 0) riddenDimPath.lineTo(xFront[i], yBase[i])
                riddenDimPath.close()
                // Fondo blanco: el filtro invierte. Clásico oscurece el tramo recorrido (blanco previo -> negro final);
                // cartel lo aclara (negro previo -> blanco final sobre el cuerpo negro)
                riddenDimPaint.color = if (lightBgActive && !posterActive) Color.argb(120, 255, 255, 255) else Color.argb(120, 0, 0, 0)
                canvas.drawPath(riddenDimPath, riddenDimPaint)
            }
        }

        // 5. DIVISORES DE BLOQUE MAYOR VERTICALES CON COTAS DE ALTITUD
        cotaTextPaint.textSize = ((h * 0.055f) * fontScale).coerceIn(12f, fsHi(18f))
        cotaTextPaint.color = Color.parseColor("#E2E8F0") // Más claro y visible
        
        val maxMajorIdx = if (majorElevations.isNotEmpty()) majorElevations.indices.maxByOrNull { majorElevations[it] } ?: -1 else -1
        val minMajorIdx = if (majorElevations.isNotEmpty()) majorElevations.indices.minByOrNull { majorElevations[it] } ?: -1 else -1
        // Si una cota cae en un punto cima, se deja solo el marcador de cima
        val peakXs = selectTopographicPeaks(totalMicroSamples, microElevations).map { xFront[it.first] }

        for (k in 0 until majorSamples) {
            val microIdx = (k * microSubDivisions).coerceAtMost(totalMicroSamples - 1)
            val px = xFront[microIdx]
            val pyTop = yFront[microIdx]
            val pyBase = yBase[microIdx]

            // A partir de 50km, mostrar solo los picos más altos y bajos
            val isLargeScale = lookaheadMeters >= 50000
            val shouldDrawCota = showCotas && (!isLargeScale || k == maxMajorIdx || k == minMajorIdx)

            if (shouldDrawCota) {
                // Línea vertical que sube un poco por encima del perfil (opcional; el texto de la cota se mantiene)
                if (showCotaLines) canvas.drawLine(px, pyTop - 12f, px, pyBase, cotaLinePaint)
                if (peakXs.any { abs(it - px) < 14f }) continue
                
                val cotaText = Units.group(majorElevations[k].toLong())
                canvas.save()
                val textOffsetX = px + 6f
                val textOffsetY = pyTop - 18f // Encima de la superficie del perfil
                canvas.translate(textOffsetX, textOffsetY)
                canvas.rotate(-90f)
                canvas.drawText(cotaText, 0f, 0f, cotaTextPaint)
                canvas.restore()
            }
        }

        // 6. PORCENTAJES DE PENDIENTE DENTRO DE LOS BLOQUES (GRANDES, HORIZONTALES Y DE ALTO CONTRASTE)
        // Ocultar los porcentajes en escalas muy amplias (>= 100km) para que el perfil de ruta sea claro
        if (showBlockPercentages && totalMicroSamples > 1 && lookaheadMeters < 100000) {
            val isObsidian = altimetriaStyle == AltimetriaStyle.MONOLITHIC_OBSIDIAN
            val badgeBg = if (isObsidian) holoBadgeBgPaint else pctBadgeBgPaint
            val badgeBorder = if (isObsidian) holoBadgeBorderPaint else pctBadgeBorderPaint

            val blockW = abs(xFront[1] - xFront[0])
            // Opción: un solo % por bloque mayor (media de sus sub-bloques), más grande, aunque los sub-bloques sigan pintados por color
            val avgPerBlock = profileMode && microSubDivisions > 1 && AppPreferences.getInstance(context).showBlockAvgPct3d
            val useRuns = mergedRuns.isNotEmpty() || avgPerBlock
            val canDrawSubBlocks = blockW >= 28f || useRuns

            if (canDrawSubBlocks) {
                // Dibujar porcentaje grande y horizontal dentro de cada columna (o de cada tramo fusionado)
                val groups: List<IntRange> = if (avgPerBlock) {
                    (0 until majorBlocksCount + 1).mapNotNull { k ->
                        val s = k * microSubDivisions
                        val e = minOf((k + 1) * microSubDivisions, totalMicroSamples - 1)
                        if (s < e) s until e else null
                    }
                } else if (useRuns) mergedRuns else (0 until totalMicroSamples - 1).map { it..it }
                for (grp in groups) {
                    val a = grp.first
                    val b = (grp.last + 1).coerceAtMost(totalMicroSamples - 1)
                    if (knownRange != null && !knownRange.containsSegment(
                            a * subBlockSizeMeters - gridOffsetMeters, b * subBlockSizeMeters - gridOffsetMeters
                        )) continue
                    val g = if (avgPerBlock) {
                        var sumG = 0.0
                        var cnt = 0
                        for (si in a until b) if (si < microGrades.size) { sumG += microGrades[si]; cnt++ }
                        if (cnt > 0) (sumG / cnt).toFloat() else 0f
                    } else if (a < displayGrades.size) displayGrades[a] else 4.0f
                    if (isGradeLabelHidden(g)) continue

                    // Un tramo fusionado centra su etiqueta en la parte visible
                    val leftX = if (useRuns) maxOf(xFront[a], startX) else xFront[a]
                    val rightX = if (useRuns) minOf(xFront[b], baseEndX) else xFront[b]
                    val groupW = abs(rightX - leftX)
                    if (useRuns && groupW < 28f) continue
                    val colMidX = (leftX + rightX) / 2f
                    var sumY = 0f
                    for (k in a..b) sumY += yFront[k]
                    val colTopY = sumY / (b - a + 1)
                    val colH = baseGroundY - colTopY

                    val pctStr = formatBlockGrade(g, roundBlockGrades, groupW >= 52f)

                    // Con zoom el bloque se ensancha: el recuadro crece con él (sin pasar de ~30% del ancho del bloque)
                    val maxFont = if (avgPerBlock) maxOf(28f, minOf(groupW * 0.45f, ((h * 0.14f) * fontScale).coerceIn(28f, 72f)))
                        else maxOf(24f, minOf(groupW * 0.30f, ((h * 0.09f) * fontScale).coerceIn(24f, 48f)))
                    val calcFontSize = (groupW * (if (avgPerBlock) 0.50f else 0.40f) * fontScale).coerceIn(14f, maxFont)
                    percentTextPaint.textSize = calcFontSize

                    val isInsideBlock = colH >= (calcFontSize * 2.2f)
                    var labelSize = calcFontSize
                    var centerY = if (isInsideBlock) {
                        colTopY + (colH * 0.50f)
                    } else {
                        colTopY - (calcFontSize * 0.85f)
                    }
                    // Que la etiqueta no se salga del perfil: se reduce o se recoloca para que quepa
                    fitLabelInside(xFront, yFront, a, b, colMidX, baseGroundY, pctStr, calcFontSize, groupW - 4f, centerY)?.let {
                        labelSize = it.fontSize
                        centerY = it.centerY
                    }

                    val textW = percentTextPaint.measureText(pctStr)
                    val padX = (labelSize * 0.26f).coerceIn(4f, 14f)
                    val padY = (labelSize * 0.18f).coerceIn(3f, 10f)
                    labelGrade = g
                    drawRoadAheadGradeLabel(canvas, pctStr, colMidX, centerY, labelSize, padX, padY,
                        badgeBg, badgeBorder, riddenIdx >= 0 && b <= riddenIdx, roadAheadShading,
                        xFront, riderSample, guessSample)
                }
            } else {
                // Si la escala es muy amplia (>5km con muchas micro-columnas), dibujar porcentaje en cada bloque mayor
                val fontBaseSize = ((h * 0.085f) * fontScale).coerceIn(16f, 26f)
                for (k in 0 until majorBlocksCount) {
                    val microIdx1 = k * microSubDivisions
                    val microIdx2 = ((k + 1) * microSubDivisions).coerceAtMost(totalMicroSamples - 1)
                    if (knownRange != null && !knownRange.containsSegment(
                            microIdx1 * subBlockSizeMeters - gridOffsetMeters, microIdx2 * subBlockSizeMeters - gridOffsetMeters
                        )) continue

                    var sumG = 0.0
                    var countG = 0
                    for (si in microIdx1 until microIdx2) {
                        if (si < microGrades.size) {
                            sumG += microGrades[si]
                            countG++
                        }
                    }
                    val avgGrade = if (countG > 0) (sumG / countG).toFloat() else (if (k < nextBlocks.size) nextBlocks[k] else 4.0f)
                    if (isGradeLabelHidden(avgGrade)) continue
                    val pctStr = formatBlockGrade(avgGrade, roundBlockGrades, true)

                    val midX = (xFront[microIdx1] + xFront[microIdx2]) / 2f
                    val midTopY = (yFront[microIdx1] + yFront[microIdx2]) / 2f
                    val bW = abs(xFront[microIdx2] - xFront[microIdx1])
                    val blockH = baseGroundY - midTopY

                    val calcFontSize = (bW * 0.32f * fontScale).coerceIn(16f, fontBaseSize)
                    percentTextPaint.textSize = calcFontSize

                    val isInsideBlock = blockH >= (calcFontSize * 2.2f)
                    var labelSize = calcFontSize
                    var centerY = if (isInsideBlock) {
                        midTopY + (blockH * 0.50f)
                    } else {
                        midTopY - (calcFontSize * 0.85f)
                    }
                    fitLabelInside(xFront, yFront, microIdx1, microIdx2, midX, baseGroundY, pctStr, calcFontSize, bW - 4f, centerY)?.let {
                        labelSize = it.fontSize
                        centerY = it.centerY
                    }

                    val padX = (labelSize * 0.28f).coerceIn(5f, 9f)
                    val padY = (labelSize * 0.18f).coerceIn(3f, 6f)
                    labelGrade = avgGrade
                    drawRoadAheadGradeLabel(canvas, pctStr, midX, centerY, labelSize, padX, padY,
                        badgeBg, badgeBorder, riddenIdx >= 0 && microIdx2 <= riddenIdx, roadAheadShading,
                        xFront, riderSample, guessSample)
                }
            }
        }

        // 6.b. MOUNTAIN GATES & SUMMIT BEACONS (Puertos Oficiales SDK)
        drawTopographicPeaks(canvas, xFront, yFront, yBase, totalMicroSamples, microElevations)

        // 7. Flechas con porcentaje para rampas duras (>= 10%)
        if (showRamps) {
            for (k in 0 until majorBlocksCount) {
                val startIdx = k * microSubDivisions
                val endIdx = ((k + 1) * microSubDivisions).coerceAtMost(totalMicroSamples - 1)

                var maxIdx = -1
                var maxG = 0f
                for (i in startIdx until endIdx) {
                    if (i < microGrades.size) {
                        val g = microGrades[i]
                        if (g >= rampMinSlope.toFloat() && g > maxG) {
                            maxG = g
                            maxIdx = i
                        }
                    }
                }

                if (maxIdx >= 0 && !isGradeLabelHidden(maxG)) {
                    val mx = xFront[maxIdx]
                    val my = yBack[maxIdx]

                    val arrowTopY = my - (h * 0.11f)
                    val arrowBottomY = my - 4f

                    canvas.drawLine(mx, arrowTopY, mx, arrowBottomY, rampArrowPaint)

                    arrowPath.reset()
                    arrowPath.moveTo(mx, arrowBottomY)
                    arrowPath.lineTo(mx - 4.5f, arrowBottomY - 7f)
                    arrowPath.lineTo(mx + 4.5f, arrowBottomY - 7f)
                    arrowPath.close()
                    canvas.drawPath(arrowPath, rampArrowHeadPaint)

                    rampTextPaint.textSize = ((h * 0.052f) * fontScale).coerceIn(10f, fsHi(17f))
                    val rampLabel = "%.0f%%".format(maxG)
                    canvas.drawText(rampLabel, mx, arrowTopY - 4f, rampTextPaint)
                }
            }
        }

        // 7.b. Curvas de herradura (Líneas transversales negras con borde blanco sobre la calzada 3D)
        if (showHairpins && hairpins.isNotEmpty()) {
            for (hp in hairpins) {
                if (hp !in 0.0..totalMetersAhead) continue

                val exactIndexF = distToSampleIdx(hp, totalMetersAhead, totalMicroSamples)
                val idx = exactIndexF.toInt().coerceIn(0, totalMicroSamples - 2)
                val rem = exactIndexF - idx

                val xF = xFront[idx] + rem * (xFront[idx + 1] - xFront[idx])
                val yF = yFront[idx] + rem * (yFront[idx + 1] - yFront[idx])
                val xB = xBack[idx] + rem * (xBack[idx + 1] - xBack[idx])
                val yB = yBack[idx] + rem * (yBack[idx + 1] - yBack[idx])

                // Dibujar línea transversal sobre la calzada (asfalto 3D).
                // Con fondo blanco el filtro invierte: se dibuja al revés para que salga negra con borde blanco
                val hpInk = if (lightBgActive) Color.WHITE else Color.BLACK
                val hpEdge = if (lightBgActive) Color.BLACK else Color.WHITE
                hairpinLineBorderPaint.color = hpEdge
                hairpinLinePaint.color = hpInk
                hairpinMarkBorderPaint.color = hpEdge
                hairpinMarkPaint.color = hpInk
                canvas.drawLine(xF, yF, xB, yB, hairpinLineBorderPaint)
                canvas.drawLine(xF, yF, xB, yB, hairpinLinePaint)

                // Marca vertical corta sobre la gráfica: baja por la pared del bloque desde el borde del perfil
                val markH = (h * 0.07f).coerceIn(12f, 22f)
                val markBottom = minOf(yF + markH, yBase[idx])
                canvas.drawLine(xF, yF, xF, markBottom, hairpinMarkBorderPaint)
                canvas.drawLine(xF, yF, xF, markBottom, hairpinMarkPaint)
            }
        }

        if (knownRange != null) canvas.restore()
        if (roadAheadShading && guessSample != null && horizonGuessWindowMeters != null &&
            horizonGuessWindowMeters!! >= riderProgress * totalMetersAhead &&
            (knownRange == null || knownRange.contains(horizonGuessWindowMeters!!))) {
            val i = guessSample.toInt().coerceIn(0, totalMicroSamples - 2)
            val t = guessSample - i
            val x = xFront[i] + t * (xFront[i + 1] - xFront[i])
            val y = yFront[i] + t * (yFront[i + 1] - yFront[i])
            val tick = (maxPeakHeight * 0.12f).coerceAtLeast(8f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (lightBgActive) Color.WHITE else Color.BLACK
                strokeWidth = if (lightBgActive) 5f else 4f
                strokeCap = Paint.Cap.ROUND
            }
            if (lightBgActive) canvas.drawLine(x, y - tick / 2f, x, y + tick / 2f, paint)
            paint.color = if (lightBgActive) Color.BLACK else Color.WHITE
            paint.strokeWidth = 2f
            canvas.drawLine(x, y - tick / 2f, x, y + tick / 2f, paint)
        }
        if (knownRange != null && knownRange.end > knownRange.start && knownRange.end < totalMetersAhead) {
            val f = distToSampleIdx(knownRange.end, totalMetersAhead, totalMicroSamples)
            val i = f.toInt().coerceIn(0, totalMicroSamples - 2)
            val t = f - i
            val x = xFront[i] + t * (xFront[i + 1] - xFront[i])
            val y = yFront[i] + t * (yFront[i + 1] - yFront[i])
            drawUnknownProfileLine(canvas, x, y, baseEndX)
        }
        horizonRoadMarkers?.let { markers ->
            fun pointAt(distance: Double): Pair<Float, Float> {
                val f = distToSampleIdx(distance, totalMetersAhead, totalMicroSamples)
                val i = f.toInt().coerceIn(0, totalMicroSamples - 2)
                val t = f - i
                return Pair(xFront[i] + t * (xFront[i + 1] - xFront[i]),
                    yFront[i] + t * (yFront[i + 1] - yFront[i]))
            }
            markers.guessWindowMeters?.let { distance ->
                val (x, y) = pointAt(distance)
                drawHorizonMarker(canvas, x, y, w, h, false, markers.guessRiderMeters)
            }
            if (markers.endWindowMeters != null) {
                val (x, y) = pointAt(markers.endWindowMeters)
                drawHorizonMarker(canvas, x, y, w, h, true, markers.endRiderMeters, markers.endIsUncertain)
            }
        }

        // 8. Puntos de Interés (Insignias circulares)
        if (showPois) {
            for (poi in pois) {
                val relDist = poi.relativeDistance
                if (relDist !in 0.0..totalMetersAhead) continue

                val exactIndexF = distToSampleIdx(relDist, totalMetersAhead, totalMicroSamples)
                val idx = exactIndexF.toInt().coerceIn(0, totalMicroSamples - 2)
                val rem = exactIndexF - idx

                val px = xFront[idx] + rem * (xFront[idx + 1] - xFront[idx])
                val pyTop = yBack[idx] + rem * (yBack[idx + 1] - yBack[idx])

                val badgeTextBase = ((h * 0.038f) * fontScale).coerceIn(16f, 24f)
                // El círculo es algo más pequeño que antes, pero el tamaño de la letra se mantiene
                val badgeRadius = badgeTextBase * 0.88f
                // Flecha corta: la insignia queda cerca de la cima
                val badgeCenterY = pyTop - (h * 0.085f) - badgeRadius * 0.5f

                canvas.drawLine(px, pyTop, px, badgeCenterY + badgeRadius, poiLinePaint)
                canvas.drawCircle(px, badgeCenterY, badgeRadius, poiBadgePaint)
                canvas.drawCircle(px, badgeCenterY, badgeRadius, poiBadgeBorderPaint)

                val badgeText = when (poi.type) {
                    PoiType.SUMMIT -> summitBadgeText(windowStartMeters + relDist)
                    PoiType.VIEWPOINT -> "2"
                    else -> poi.icon
                }
                // El número llena el círculo; "HC" y textos largos se ajustan
                poiBadgeTextPaint.textSize = badgeTextBase * (if (badgeText.length > 2) 0.85f else 1.05f)
                canvas.drawText(badgeText, px, badgeCenterY + poiBadgeTextPaint.textSize * 0.35f, poiBadgeTextPaint)

                poiLabelPaint.textSize = ((h * 0.048f) * fontScale).coerceIn(11f, fsHi(17f))
                // En las cimas solo el nombre: se quita la cota que el SDK añade al final (p. ej. "CIMA: Pto. Cruz Chiquita 205m")
                val labelText = if (poi.type == PoiType.SUMMIT) poi.name.replace(Regex("\\s+\\d+([.,]\\d+)?\\s?(m|ft)\\s*$", RegexOption.IGNORE_CASE), "") else poi.name
                canvas.drawText(labelText, px, badgeCenterY - badgeRadius - 5f, poiLabelPaint)
            }
        }

        if (clipLeftBlocks) canvas.restore()

        // 9. Barra inferior de distancia
        val barH = (h * 0.09f).coerceIn(20f, 32f)
        baseBarRect.set(startX, baseGroundY, baseEndX, baseGroundY + barH)
        canvas.drawRect(baseBarRect, baseBarPaint)
        canvas.drawRect(baseBarRect, baseBarBorderPaint)

        // Corte 3D izquierdo de la barra base
        leftBaseEndcapPath.reset()
        leftBaseEndcapPath.moveTo(startX, baseGroundY)
        leftBaseEndcapPath.lineTo(startX - depth3dX, baseGroundY - depth3dY)
        leftBaseEndcapPath.lineTo(startX - depth3dX, baseGroundY + barH - depth3dY)
        leftBaseEndcapPath.lineTo(startX, baseGroundY + barH)
        leftBaseEndcapPath.close()
        canvas.drawPath(leftBaseEndcapPath, baseBarPaint)
        canvas.drawPath(leftBaseEndcapPath, baseBarBorderPaint)

        // Rótulos de distancia en la barra inferior (Ventana rodante de 50 metros)
        baseDistTextPaint.textSize = (barH * 0.68f).coerceIn(12f, 18f) * (1f + (fontScale - 1f) * 0.6f)
        val majorDistMeters = if (profileElevations.isNotEmpty()) majorBlockSizeMeters else (totalMetersAhead / majorBlocksCount)
        val rulerBaseM = windowStartMeters - gridOffsetMeters

        // Si las etiquetas no caben (puertos largos), se rotula solo una de cada n para que no se superpongan
        val labelStride = if (majorSamples >= 2) {
            val spacing = Math.abs(majorX[1] - majorX[0]).coerceAtLeast(1f)
            val sampleW = baseDistTextPaint.measureText(formatRulerDist(Math.round(rulerBaseM + majorDistMeters * (majorSamples - 1))))
            Math.ceil((sampleW * 1.25f / spacing).toDouble()).toInt().coerceAtLeast(1)
        } else 1

        for (k in 0 until majorSamples) {
            if (k % labelStride != 0) continue
            val m = Math.round(rulerBaseM + (k * majorDistMeters))
            if (m < 0L) continue // antes de la salida no hay distancia
            val distLabel = formatRulerDist(m)
            val px = majorX[k]
            if (px < startX - depth3dX) continue
            canvas.drawText(distLabel, px, baseGroundY + (barH * 0.75f), baseDistTextPaint)
        }

        // Con mucho zoom los sub-bloques son anchos: también se rotulan sus distancias en la regla
        if (profileMode && microSubDivisions > 1 && microStepX >= 60f) {
            subDistTextPaint.textSize = baseDistTextPaint.textSize
            subDistTextPaint.typeface = baseDistTextPaint.typeface
            subDistTextPaint.isFakeBoldText = baseDistTextPaint.isFakeBoldText
            subDistTextPaint.letterSpacing = baseDistTextPaint.letterSpacing
            subDistTextPaint.textScaleX = baseDistTextPaint.textScaleX
            subDistTextPaint.textSkewX = baseDistTextPaint.textSkewX
            for (i in 1 until totalMicroSamples) {
                if (i % microSubDivisions == 0) continue
                val px = xFront[i]
                if (px < startX + 12f || px > baseEndX - 12f) continue
                val m = Math.round(rulerBaseM + i * subBlockSizeMeters)
                if (m < 0L) continue
                val subLabel = formatRulerDist(m)
                canvas.drawText(subLabel, px, baseGroundY + (barH * 0.75f), subDistTextPaint)
            }
        }

        // Leyenda de escala debajo de la gráfica
        val scaleLegendText = if (Units.imperial(context)) {
            context.getString(R.string.scale_legend_major_block_value, Units.distImperial(majorDistMeters, 2))
        } else if (majorDistMeters < 1000.0) {
            context.getString(R.string.scale_legend_major_block_m, majorDistMeters.toInt())
        } else {
            val km = majorDistMeters / 1000.0
            val kmStr = if (km % 1.0 == 0.0) km.toInt().toString() else String.format("%.1f", km)
            context.getString(R.string.scale_legend_major_block_km, kmStr)
        }
        // Leyenda de escala debajo de la gráfica (más legible y adaptada a la escala de fuente)
        val scaleLegendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1") // Gris muy claro para máximo contraste
            textSize = ((h * 0.075f) * fontScale).coerceIn(16f, fsHiSmall(23f))
            textAlign = Paint.Align.CENTER
            FontHelper.applyFontToPaint(this, currentFontKey, Typeface.BOLD)
        }
        
        val subBlockMeters = subBlockSizeMeters.toInt()
        val subScaleLegendText = if (Units.imperial(context)) {
            context.getString(R.string.scale_legend_sub_block_value, Units.distImperial(subBlockMeters.toDouble(), 2))
        } else {
            context.getString(R.string.scale_legend_sub_block, subBlockMeters)
        }
        val subScaleLegendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8") // Gris intermedio nítido
            textSize = ((h * 0.065f) * fontScale).coerceIn(13f, fsHiSmall(19f))
            textAlign = Paint.Align.CENTER
            FontHelper.applyFontToPaint(this, currentFontKey, Typeface.NORMAL)
        }

        if (legendShown) {
            canvas.drawText(scaleLegendText, w / 2f, h - 23f, scaleLegendPaint)
            canvas.drawText(subScaleLegendText, w / 2f, h - 4f, subScaleLegendPaint)
        }
        
        // Dibujar círculos redondeados para pan left/right
        val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#44FFFFFF")
            style = Paint.Style.FILL
        }
        val btnStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#88FFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f * fontScale
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        
        if (panButtonsPosition != "none") {
            // Mismas medidas que los botones del layout XML (44 dp, pegados a la esquina): lo que se ve es lo que se pulsa
            val dp = resources.displayMetrics.density
            val radius = resources.getDimension(R.dimen.pan_btn_size) / 2f
            // Arriba: centrados con los botones de zoom (16dp de margen + 22dp de medio botón); abajo: 3dp más bajos
            val nameShift = if (showRouteName && showHeaderStats) 6f * dp else 0f
            val cy = if (panButtonsPosition == "top") (if (rotate90) 38f else 42f) * dp + nameShift else (h - radius + 3f * dp)
            val cxLeft = PAN_BTN_EDGE_DP * dp + radius
            val cxRight = w - cxLeft
            
            canvas.drawCircle(cxLeft, cy, radius, btnPaint)
            canvas.drawCircle(cxLeft, cy, radius, btnStrokePaint)
            canvas.drawText("<", cxLeft, cy + (arrowPaint.textSize * 0.36f), arrowPaint)
            
            canvas.drawCircle(cxRight, cy, radius, btnPaint)
            canvas.drawCircle(cxRight, cy, radius, btnStrokePaint)
            canvas.drawText(">", cxRight, cy + (arrowPaint.textSize * 0.36f), arrowPaint)
        }

        // 10. Baliza del ciclista en 3D: avanza limpiamente por la cresta frontal de la pendiente
        if (riderProgress >= 0f && riderProgress <= 1f &&
            (knownRange == null || knownRange.contains(riderProgress * totalMetersAhead))) {
            val progressClamped = riderProgress
            // Con perfil real, la muestra i está a i*subBlockSize metros del inicio de la ventana (incluye bloques extra de margen):
            // se posiciona por distancia, no por fracción de la ventana, para no adelantar la baliza.
            val exactIndexF = if (profileElevations.size >= 2 && subBlocks.isNotEmpty() && subBlockSizeMeters > 0.0) {
                (((progressClamped * lookaheadMeters) + gridOffsetMeters) / subBlockSizeMeters).toFloat().coerceIn(0f, (totalMicroSamples - 1).toFloat())
            } else {
                progressClamped * (totalMicroSamples - 1)
            }
            val idx = exactIndexF.toInt().coerceIn(0, totalMicroSamples - 2)
            val rem = exactIndexF - idx
            val rx = xFront[idx] + rem * (xFront[idx + 1] - xFront[idx])
            val ry = yFront[idx] + rem * (yFront[idx + 1] - yFront[idx])
            
            // Haz de luz frontal en Horizonte Isométrico (orientado según la pendiente que sube el ciclista)
        if (altimetriaStyle == AltimetriaStyle.HORIZON_ISOMETRIC) {
            val coneLen = (w * 0.26f)
            val slopeDy = if (idx + 1 < totalMicroSamples) yFront[idx + 1] - yFront[idx] else 0f
            val slopeDx = if (idx + 1 < totalMicroSamples) (xFront[idx + 1] - xFront[idx]).coerceAtLeast(1f) else 1f
            val slopeRatio = (slopeDy / slopeDx).coerceIn(-0.8f, 0.8f)
            val targetMidY = ry + (coneLen * slopeRatio)

            val coneEndTopY = targetMidY - (h * 0.08f)
            val coneEndBottomY = targetMidY + (h * 0.08f)
            headlightPath.reset()
            headlightPath.moveTo(rx, ry)
            headlightPath.lineTo(rx + coneLen, coneEndTopY)
            headlightPath.lineTo(rx + coneLen, coneEndBottomY)
            headlightPath.close()

            val headlightShader = LinearGradient(
                rx, ry, rx + coneLen, targetMidY,
                Color.parseColor("#6038BDF8"),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            headlightPaint.shader = headlightShader
            canvas.drawPath(headlightPath, headlightPaint)
        }

        if (showRiderBeacon) {
            val pinY = ry - 26f
            beaconPaint.strokeWidth = 2.5f
            beaconPaint.style = Paint.Style.STROKE
            canvas.drawLine(rx, ry, rx, pinY, beaconPaint)
            beaconPaint.style = Paint.Style.FILL
            drawBeaconShape(canvas, rx, pinY, 16f, 11f, 6.5f)
        } else {
            drawRiderDot(canvas, rx, ry)
        }
        }

        // ELITE FEATURE: Wind Vectors
        windEffectIntensity?.let { wind ->
            val wColor = if (wind < 0) Color.RED else Color.GREEN
            windPaint.color = wColor
            windPaint.alpha = (Math.abs(wind) * 255).toInt().coerceIn(50, 255)
            // Draw wind arrows on the ribbon
            val stepSize = Math.max(1, totalMicroSamples / 10)
            for (i in 0 until totalMicroSamples step stepSize) {
                if (knownRange != null && !knownRange.contains(i * subBlockSizeMeters - gridOffsetMeters)) continue
                val px = xFront[i]
                val py = yFront[i] - 42f
                val dx = if (wind < 0) -20f else 20f
                canvas.drawLine(px, py, px + dx, py, windPaint)
                canvas.drawLine(px + dx, py, px + dx - Math.signum(dx)*5f, py - 5f, windPaint)
                canvas.drawLine(px + dx, py, px + dx - Math.signum(dx)*5f, py + 5f, windPaint)
            }
        }

        // ELITE FEATURE: Strava Live Segment & PR Ghost
        if (stravaSegmentDistance != null) {
            val dist = stravaSegmentDistance!!
            // Highlight road
            val segmentStartIdx = ((dist - windowStartMeters) / lookaheadMeters * totalMicroSamples).toInt().coerceIn(0, totalMicroSamples - 1)
            val segmentEndIdx = totalMicroSamples - 1
            if (segmentStartIdx < totalMicroSamples) {
                for (i in segmentStartIdx until segmentEndIdx) {
                    if (knownRange != null && !knownRange.contains(i * subBlockSizeMeters - gridOffsetMeters)) continue
                    canvas.drawCircle(xFront[i], yFront[i], 3f, stravaPaint)
                }
            }
            
            // Draw PR Ghost
            stravaPrGhostDistance?.let { relDist ->
                if (Math.abs(relDist) < lookaheadMeters && (knownRange == null || knownRange.contains(relDist))) {
                    val gX = startX + ((relDist + windowStartMeters - windowStartMeters) / lookaheadMeters * totalMicroSamples * (totalMicroSamples/w)).toFloat() - panOffsetX
                    val gIdx = ((relDist + windowStartMeters - windowStartMeters) / lookaheadMeters * totalMicroSamples).toInt().coerceIn(0, totalMicroSamples - 1)
                    val gY = yFront[gIdx] - 15f
                    val prTextPaint = Paint(stravaPaint).apply { textSize = 12f; textAlign = Paint.Align.CENTER; color = Color.WHITE }
                    canvas.drawText("KOM", gX, gY - 45f, prTextPaint)
                }
            }
        }

        // W'BAL BURN RATE OVERLAY: línea de fuego y punto de quiebre
        val wbalNow = wbal
        val failMeters = wbalFailureMeters
        if (wbalNow != null && wPrime > 0) {
            val wbalFrac = (wbalNow / wPrime).toFloat().coerceIn(0f, 1f)
            // Color de la línea: verde (lleno) -> naranja -> rojo (agotado)
            val fireColor = when {
                wbalFrac > 0.6f -> Color.parseColor("#22C55E")  // verde
                wbalFrac > 0.3f -> Color.parseColor("#F59E0B")  // ámbar
                else            -> Color.parseColor("#EF4444")  // rojo
            }
            // Barra horizontal bajo el perfil que representa el W'bal restante
            val barY = h - 6f
            val barStartX = startX
            val barEndX = baseEndX
            val barW = barEndX - barStartX
            val wbalBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#33FFFFFF")
                style = Paint.Style.FILL
            }
            canvas.drawRect(barStartX, barY - 4f, barEndX, barY, wbalBarPaint)
            val wbalFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fireColor
                style = Paint.Style.FILL
                alpha = 220
            }
            canvas.drawRect(barStartX, barY - 4f, barStartX + barW * wbalFrac, barY, wbalFillPaint)

            // Etiqueta W'bal
            val wbalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fireColor
                textSize = (h * 0.07f).coerceIn(9f, 14f) * (1f + (fontScale - 1f) * 0.6f)
                textAlign = Paint.Align.LEFT
                FontHelper.applyFontToPaint(this, currentFontKey, Typeface.BOLD)
                setShadowLayer(3f, 0f, 1f, Color.BLACK)
            }
            val wbalPct = (wbalFrac * 100).toInt()
            canvas.drawText("W' ${wbalPct}%", barStartX + 4f, barY - 6f, wbalLabelPaint)

            // Marcador de punto de quiebre si hay déficit activo
            if (failMeters != null && failMeters < lookaheadMeters && (knownRange == null || knownRange.contains(failMeters))) {
                val failFrac = (failMeters / lookaheadMeters).toFloat().coerceIn(0f, 1f)
                val failIdx = (failFrac * (totalMicroSamples - 1)).toInt().coerceIn(0, totalMicroSamples - 1)
                val failX = xFront[failIdx]
                val failY = yFront[failIdx]

                val failLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#EF4444")
                    strokeWidth = 2f
                    style = Paint.Style.STROKE
                    pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f, 4f), 0f)
                }
                canvas.drawLine(failX, failY - 30f, failX, yBase[failIdx], failLinePaint)

                val failTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#EF4444")
                    textSize = (h * 0.075f).coerceIn(9f, 13f) * (1f + (fontScale - 1f) * 0.6f)
                    textAlign = Paint.Align.CENTER
                    FontHelper.applyFontToPaint(this, currentFontKey, Typeface.BOLD)
                    setShadowLayer(4f, 0f, 2f, Color.BLACK)
                }
                val failKm = String.format("%.1f", failMeters / 1000.0)
                canvas.drawText("⚡ " + (if (Units.imperial(context)) Units.distImperial(failMeters) else "${failKm}km"), failX, failY - 34f, failTextPaint)
            }
        }

        // --- TARGET CADENCE & VIRTUAL GEAR WALL ---
        if (gearWallEnabled && totalMicroSamples > 1) {
            // 1. Detección y renderizado del "Muro de Desarrollo" (Gear Wall)
            // Se considera "muro" donde la pendiente supere el 16% o donde para la velocidad actual
            // la cadencia caiga por debajo de 60 rpm con desarrollo mínimo de escalador (34x34 = ratio 1.0).
            val gearWallHatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFFF3B30")
                strokeWidth = 2.5f
                style = Paint.Style.STROKE
            }
            val gearWallBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#44FF3B30")
                style = Paint.Style.FILL
            }

            var inWall = false
            var wallStartIdx = 0

            for (i in 0 until microGrades.size) {
                val grade = microGrades[i]
                val isWall = grade >= 16.0f

                if (isWall && !inWall) {
                    inWall = true
                    wallStartIdx = i
                } else if (!isWall && inWall) {
                    inWall = false
                    val wStart = wallStartIdx
                    val wEnd = i - 1
                    if (wEnd > wStart) {
                        val wallPoly = Path()
                        wallPoly.moveTo(xFront[wStart], yFront[wStart])
                        for (k in wStart..wEnd) wallPoly.lineTo(xFront[k], yFront[k])
                        for (k in wEnd downTo wStart) wallPoly.lineTo(xFront[k], yBase[k])
                        wallPoly.close()
                        canvas.drawPath(wallPoly, gearWallBgPaint)

                        val stepPx = 10f
                        var hx = xFront[wStart]
                        val limitX = xFront[wEnd]
                        while (hx <= limitX) {
                            val sIdx = ((hx - startX + panOffsetX + gridShiftPx) / microStepX).toInt().coerceIn(0, totalMicroSamples - 1)
                            val topY = yFront[sIdx]
                            val botY = yBase[sIdx]
                            canvas.drawLine(hx, topY, hx + 12f, botY, gearWallHatchPaint)
                            hx += stepPx
                        }

                        val midIdx = (wStart + wEnd) / 2
                        val midX = xFront[midIdx]
                        val midY = yFront[midIdx]
                        val wallTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.parseColor("#FFFEE2E2")
                            textSize = (h * 0.075f).coerceIn(8f, 12f) * (1f + (fontScale - 1f) * 0.6f)
                            textAlign = Paint.Align.CENTER
                            FontHelper.applyFontToPaint(this, currentFontKey, Typeface.BOLD)
                            setShadowLayer(5f, 0f, 1f, Color.parseColor("#99000000"))
                        }
                        val wallBadge = try { context.getString(R.string.gear_wall_badge) } catch (_: Exception) { "GEAR WALL" }
                        canvas.drawText("⚠️ $wallBadge", midX, (midY - 12f).coerceAtLeast(18f), wallTextPaint)
                    }
                }
            }
            if (inWall && totalMicroSamples - 1 > wallStartIdx) {
                val wStart = wallStartIdx
                val wEnd = totalMicroSamples - 1
                val wallPoly = Path()
                wallPoly.moveTo(xFront[wStart], yFront[wStart])
                for (k in wStart..wEnd) wallPoly.lineTo(xFront[k], yFront[k])
                for (k in wEnd downTo wStart) wallPoly.lineTo(xFront[k], yBase[k])
                wallPoly.close()
                canvas.drawPath(wallPoly, gearWallBgPaint)

                var hx = xFront[wStart]
                val limitX = xFront[wEnd]
                while (hx <= limitX) {
                    val sIdx = ((hx - startX + panOffsetX + gridShiftPx) / microStepX).toInt().coerceIn(0, totalMicroSamples - 1)
                    val topY = yFront[sIdx]
                    val botY = yBase[sIdx]
                    canvas.drawLine(hx, topY, hx + 12f, botY, gearWallHatchPaint)
                    hx += 10f
                }
            }

            // 2. Telemetría de Marcha Recomendada y Proyección de Desarrollo en el eje inferior
            val targetCadence = if (currentCadence > 40.0) currentCadence else 75.0
            val speedKmh = (currentSpeedMs * 3.6).coerceAtLeast(3.0)
            val gearIdxF = if (riderProgress in 0f..1f) {
                if (profileElevations.size >= 2 && subBlocks.isNotEmpty() && subBlockSizeMeters > 0.0)
                    (((riderProgress * lookaheadMeters) + gridOffsetMeters) / subBlockSizeMeters).toFloat()
                else riderProgress * (totalMicroSamples - 1)
            } else 0f
            val gearIdx = gearIdxF.toInt().coerceIn(0, (microGrades.size - 1).coerceAtLeast(0))
            val gearSpan = if (subBlockSizeMeters > 0.0) (50.0 / subBlockSizeMeters).toInt().coerceAtLeast(1) else 1
            val gearEnd = (gearIdx + gearSpan).coerceAtMost(microGrades.size)
            val avgNextGrade = if (microGrades.isEmpty()) 0f else (gearIdx until gearEnd).map { microGrades[it] }.average().toFloat()
            if (showGearBadge) {
            val climbGrade = climbGearGrade
            val gearGradeNow = climbGrade ?: liveGearGrade ?: avgNextGrade.toDouble()
            val recSprocket = if (gearEffortEnabled && gearFtp > 0) {
                val hrFrac = if (gearHeartRate > 30.0 && gearMaxHr > 0) gearHeartRate / gearMaxHr else null
                GearAdvisor.recommendForEffort(gearGradeNow, gearFtp, gearWeightKg, hrFrac, gearChainrings, gearCassette)
            } else {
                GearAdvisor.recommend(gearGradeNow, gearChainrings, gearCassette)
            }

            val gearBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CC111827")
                style = Paint.Style.FILL
            }
            val gearBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#4438BDF8")
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }
            val gearTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38BDF8")
                textSize = if (gearOnTop) gearTopTextSize else ((h * 0.075f) * fontScale).coerceIn(18f, 28f)
                textAlign = Paint.Align.CENTER
                FontHelper.applyFontToPaint(this, currentFontKey)
                setShadowLayer(3f, 0f, 1f, Color.BLACK)
            }

            // Hueco entre la leyenda de bloques (centro) y la flecha de avance (derecha)
            val legendHalf = if (legendShown) maxOf(scaleLegendPaint.measureText(scaleLegendText), subScaleLegendPaint.measureText(subScaleLegendText)) / 2f else 0f
            val gapL = w / 2f + legendHalf + 8f
            val arrowsBottom = panButtonsPosition == "bottom"
            val gapR = if (arrowsBottom) w - 50f - 28f - 8f else w - 8f
            val gearLabel = if (climbGrade != null) "Rec. ⚙ $recSprocket" else "⚙ $recSprocket"
            val gearMaxW = if (rotate90 && !gearOnTop && legendShown) (gapR - gapL) else (w - 40f)
            while (gearTextPaint.measureText(gearLabel) + 28f > gearMaxW && gearTextPaint.textSize > 20f) {
                gearTextPaint.textSize -= 1f
            }
            if (rotate90 && !gearOnTop) gearTextPaint.textSize = gearTextPaint.textSize * 0.62f + 1f
            // El icono ⚙ conserva la fuente por defecto; solo el texto usa la fuente elegida
            val gearIconPaint = Paint(gearTextPaint).apply {
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textScaleX = 1f
                textAlign = Paint.Align.LEFT
            }
            gearTextPaint.textAlign = Paint.Align.LEFT
            val gearPrefix = if (climbGrade != null) "Rec. " else ""
            val gearRest = " $recSprocket"
            val prefixW = if (gearPrefix.isEmpty()) 0f else gearTextPaint.measureText(gearPrefix)
            val iconW = gearIconPaint.measureText("⚙")
            val restW = gearTextPaint.measureText(gearRest)
            val tb = android.graphics.Rect()
            gearTextPaint.getTextBounds(gearRest, 0, gearRest.length, tb)
            val textW = prefixW + iconW + restW
            val padX = 14f
            val padY = 10f
            val badgeW = textW + padX * 2f
            val badgeH = tb.height() + padY * 2f
            // Vertical (no apaisado): el engranaje va encima de la leyenda de bloques
            val badgeCx = if (rotate90 && !gearOnTop && legendShown) (gapL + gapR) / 2f else w / 2f
            val badgeCy = if (gearOnTop) zoomBottomY + badgeH / 2f
                else if (!legendShown) h - 6f - badgeH / 2f
                else if (!rotate90) h - 23f - scaleLegendPaint.textSize - badgeH / 2f - 2f
                else if (arrowsBottom) h - 24f else h - 12f
            val badgeL = badgeCx - badgeW / 2f
            val badgeT = badgeCy - badgeH / 2f
            // El texto se centra por sus límites reales para que el rectángulo lo envuelva con margen uniforme
            val baseline = badgeCy - (tb.top + tb.bottom) / 2f
            gearBorderPaint.strokeWidth = 2f
            canvas.drawRoundRect(badgeL, badgeT, badgeL + badgeW, badgeT + badgeH, 10f, 10f, gearBadgePaint)
            canvas.drawRoundRect(badgeL, badgeT, badgeL + badgeW, badgeT + badgeH, 10f, 10f, gearBorderPaint)
            var gx = badgeCx - textW / 2f
            if (gearPrefix.isNotEmpty()) { canvas.drawText(gearPrefix, gx, baseline, gearTextPaint); gx += prefixW }
            canvas.drawText("⚙", gx, baseline, gearIconPaint); gx += iconW
            canvas.drawText(gearRest, gx, baseline, gearTextPaint)
            }
        }

        // Meta / Final de ruta: Bandera de cuadros / Línea de meta en el último bloque
        if (routeTotalLength > 0.0) {
            val finishDistInWindow = routeTotalLength - windowStartMeters
            if (finishDistInWindow in 0.0..(totalMetersAhead + 1.0)) {
                val exactIndexF = distToSampleIdx(finishDistInWindow, totalMetersAhead, totalMicroSamples)
                val fIdx = exactIndexF.toInt().coerceIn(0, totalMicroSamples - 2)
                val rem = exactIndexF - fIdx
                val fxFront = xFront[fIdx] + rem * (xFront[fIdx + 1] - xFront[fIdx])
                val fyFront = yFront[fIdx] + rem * (yFront[fIdx + 1] - yFront[fIdx])
                val fxBack = xBack[fIdx] + rem * (xBack[fIdx + 1] - xBack[fIdx])
                val fyBack = yBack[fIdx] + rem * (yBack[fIdx + 1] - yBack[fIdx])
                val fyBase = yBase[fIdx] + rem * (yBase[fIdx + 1] - yBase[fIdx])

                // Línea vertical brillante en la pared
                val finishWallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = 3f
                    style = Paint.Style.STROKE
                }
                canvas.drawLine(fxFront, fyFront, fxFront, fyBase, finishWallPaint)

                // Cinta de meta ajedrezada (checkered pattern) sobre el asfalto 3D
                val steps = 6
                for (s in 0 until steps) {
                    val t1 = s / steps.toFloat()
                    val t2 = (s + 1) / steps.toFloat()
                    val p1x = fxFront + t1 * (fxBack - fxFront)
                    val p1y = fyFront + t1 * (fyBack - fyFront)
                    val p2x = fxFront + t2 * (fxBack - fxFront)
                    val p2y = fyFront + t2 * (fyBack - fyFront)

                    val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (s % 2 == 0) Color.WHITE else Color.BLACK
                        strokeWidth = 4f
                        style = Paint.Style.STROKE
                    }
                    canvas.drawLine(p1x, p1y, p2x, p2y, checkPaint)
                }

                // Pequeño banderín / icono de meta o texto FIN sobre la cinta
                val flagPolePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = 2f
                }
                val flagPoleTopY = fyBack - 46f
                canvas.drawLine(fxBack, fyBack, fxBack, flagPoleTopY, flagPolePaint)

                // Bandera de cuadros 4x3
                val cell = 7f
                val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
                for (r in 0 until 3) {
                    for (c in 0 until 4) {
                        cellPaint.color = if ((r + c) % 2 == 0) Color.WHITE else Color.BLACK
                        val cl = fxBack + 1f + c * cell
                        val ct = flagPoleTopY + r * cell
                        canvas.drawRect(cl, ct, cl + cell, ct + cell, cellPaint)
                    }
                }
                val flagBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = 1f
                    style = Paint.Style.STROKE
                }
                canvas.drawRect(fxBack + 1f, flagPoleTopY, fxBack + 1f + 4 * cell, flagPoleTopY + 3 * cell, flagBorderPaint)
            }
        }
    }

    // --- MÉTODOS DE RENDERIZADO PARA LOS 5 MODELOS DE ALTIMETRÍA REVOLUCIONARIOS ---

    private fun roadAheadDimPaint(): Paint {
        val offset = if (lightBgActive) 19.7f else 0f
        return Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                0.5f, 0f, 0f, 0f, offset,
                0f, 0.5f, 0f, 0f, offset,
                0f, 0f, 0.5f, 0f, offset,
                0f, 0f, 0f, 1f, 0f
            )))
        }
    }

    private fun roadAheadPoint(values: FloatArray, sample: Float): Float {
        val i = sample.toInt().coerceIn(0, values.size - 2)
        return values[i] + (values[i + 1] - values[i]) * (sample - i)
    }

    private fun clipRoadAheadSide(
        canvas: Canvas, w: Float, h: Float, xFront: FloatArray, yFront: FloatArray,
        xBack: FloatArray, yBack: FloatArray, sample: Float, after: Boolean
    ) {
        val frontX = roadAheadPoint(xFront, sample)
        val frontY = roadAheadPoint(yFront, sample)
        val backX = roadAheadPoint(xBack, sample)
        val backY = roadAheadPoint(yBack, sample)
        val bound = (w + h) * 4f + 100f
        val edge = if (after) bound else -bound
        val path = Path().apply {
            moveTo(edge, -bound)
            lineTo(backX, -bound)
            lineTo(backX, backY)
            lineTo(frontX, frontY)
            lineTo(frontX, bound)
            lineTo(edge, bound)
            close()
        }
        canvas.clipPath(path)
    }

    private fun drawRoadAheadClassicRibbon(
        canvas: Canvas, w: Float, h: Float, count: Int, grades: FloatArray,
        xFront: FloatArray, yFront: FloatArray, xBack: FloatArray, yBack: FloatArray,
        yBase: FloatArray, depthY: Float, rider: Float, guess: Float?
    ) {
        fun drawExisting() {
            if (posterActive) drawPosterRibbon(canvas, count, grades, xFront, yFront, xBack, yBack, yBase)
            else drawClassicRibbon(canvas, count, grades, xFront, yFront, xBack, yBack, yBase, depthY)
        }
        canvas.save()
        if (rider > 0f) clipRoadAheadSide(canvas, w, h, xFront, yFront, xBack, yBack, rider, true)
        if (guess != null) clipRoadAheadSide(canvas, w, h, xFront, yFront, xBack, yBack, guess, false)
        drawExisting()
        canvas.restore()

        if (guess != null) {
            canvas.save()
            clipRoadAheadSide(canvas, w, h, xFront, yFront, xBack, yBack, guess, true)
            if (posterActive) {
                drawPosterRibbon(canvas, count, grades, xFront, yFront, xBack, yBack, yBase, dimmed = true)
            } else {
                canvas.saveLayer(0f, 0f, w, h, roadAheadDimPaint())
                drawExisting()
                canvas.restore()
            }
            val ridge = if (posterActive) Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = lightComp(Color.parseColor("#B8893C"))
                strokeWidth = 2.2f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            } else ribbonFrontLinePaint
            val originalWidth = ridge.strokeWidth
            if (!posterActive) ridge.strokeWidth = if (profileColorScheme == ProfileColorScheme.WAHOO) 3f else originalWidth * 0.5f
            val start = guess.toInt().coerceIn(0, count - 2)
            canvas.drawLine(roadAheadPoint(xFront, guess), roadAheadPoint(yFront, guess),
                xFront[start + 1], yFront[start + 1], ridge)
            for (i in start + 1 until count - 1) {
                canvas.drawLine(xFront[i], yFront[i], xFront[i + 1], yFront[i + 1], ridge)
            }
            ridge.strokeWidth = originalWidth
            canvas.restore()
        }

        if (rider > 0f) {
            val last = rider.toInt().coerceIn(0, count - 2)
            val fx = roadAheadPoint(xFront, rider)
            val fy = roadAheadPoint(yFront, rider)
            val bx = roadAheadPoint(xBack, rider)
            val by = roadAheadPoint(yBack, rider)
            val base = roadAheadPoint(yBase, rider)
            val face = Path().apply {
                moveTo(xFront[0], yFront[0])
                for (i in 1..last) lineTo(xFront[i], yFront[i])
                lineTo(fx, fy)
                lineTo(fx, base)
                for (i in last downTo 0) lineTo(xFront[i], yBase[i])
                close()
            }
            val top = Path().apply {
                moveTo(xFront[0], yFront[0])
                for (i in 1..last) lineTo(xFront[i], yFront[i])
                lineTo(fx, fy)
                lineTo(bx, by)
                for (i in last downTo 0) lineTo(xBack[i], yBack[i])
                close()
            }
            val side = Path().apply {
                moveTo(xBack[0], yBack[0])
                lineTo(xFront[0], yFront[0])
                lineTo(xFront[0], yBase[0])
                lineTo(xBack[0], yBase[0] - depthY)
                close()
            }
            val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            fill.color = Color.parseColor(if (lightBgActive) "#4A4A4A" else "#262B30")
            canvas.drawPath(face, fill)
            fill.color = Color.parseColor(if (lightBgActive) "#555555" else "#1C2024")
            canvas.drawPath(side, fill)
            fill.color = Color.parseColor(if (lightBgActive) "#3F3F3F" else "#353C42")
            canvas.drawPath(top, fill)
            val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (lightBgActive) "#777777" else "#9AA5A0")
                strokeWidth = 2f
                style = Paint.Style.STROKE
            }
            for (i in 0 until last) canvas.drawLine(xFront[i], yFront[i], xFront[i + 1], yFront[i + 1], edge)
            canvas.drawLine(xFront[last], yFront[last], fx, fy, edge)
        }
    }

    private fun drawRoadAheadGradeLabel(
        canvas: Canvas, text: String, x: Float, y: Float, size: Float, padX: Float, padY: Float,
        background: Paint, border: Paint, ridden: Boolean, enabled: Boolean, xFront: FloatArray,
        rider: Float, guess: Float?
    ) {
        if (!enabled) {
            drawGradeLabel(canvas, text, x, y, size, padX, padY, background, border, ridden)
            return
        }
        percentTextPaint.textSize = size
        val halfWidth = percentTextPaint.measureText(text) / 2f + padX + size * 0.3f
        if (x - halfWidth < roadAheadPoint(xFront, rider)) return
        val guessX = guess?.let { roadAheadPoint(xFront, it) }
        if (guessX == null || x + halfWidth <= guessX) {
            drawGradeLabel(canvas, text, x, y, size, padX, padY, background, border)
            return
        }
        if (x - halfWidth < guessX) {
            canvas.save()
            canvas.clipRect(-100000f, -100000f, guessX, 100000f)
            drawGradeLabel(canvas, text, x, y, size, padX, padY, background, border)
            canvas.restore()
        }
        canvas.save()
        canvas.clipRect(guessX, -100000f, 100000f, 100000f)
        canvas.saveLayer(null, roadAheadDimPaint())
        drawGradeLabel(canvas, text, x, y, size, padX, padY, background, border)
        canvas.restore()
        canvas.restore()
    }

    private fun drawClassicRibbon(
        canvas: Canvas,
        totalMicroSamples: Int,
        microGrades: FloatArray,
        xFront: FloatArray,
        yFront: FloatArray,
        xBack: FloatArray,
        yBack: FloatArray,
        yBase: FloatArray,
        depth3dY: Float
    ) {
        for (i in 0 until totalMicroSamples - 1) {
            val grade = if (i < microGrades.size) microGrades[i] else 4.0f
            val baseColor = Color.parseColor(getGradeColor(grade.toDouble()))
            val darkColor = getGradeColorDarkShaded(grade.toDouble())

            wallPath.reset()
            wallPath.moveTo(xFront[i], yFront[i])
            wallPath.lineTo(xFront[i + 1] + SLICE_OVERLAP_PX, yFront[i + 1])
            wallPath.lineTo(xFront[i + 1] + SLICE_OVERLAP_PX, yBase[i + 1])
            wallPath.lineTo(xFront[i], yBase[i])
            wallPath.close()

            val wallShader = LinearGradient(
                xFront[i], yFront[i],
                xFront[i], yBase[i],
                baseColor, darkColor,
                Shader.TileMode.CLAMP
            )
            wallPaint.shader = wallShader
            canvas.drawPath(wallPath, wallPaint)
            val paint = if (i % currentMicroSubDivisions == 0) majorSliceSeparatorPaint else sliceSeparatorPaint
            if (showBlockLines && !isMergedJoint(i)) canvas.drawLine(xFront[i], yFront[i], xFront[i], yBase[i], paint)
        }
        val lastIdx = totalMicroSamples - 1
        val lastPaint = if (lastIdx % currentMicroSubDivisions == 0) majorSliceSeparatorPaint else sliceSeparatorPaint
        canvas.drawLine(xFront[lastIdx], yFront[lastIdx], xFront[lastIdx], yBase[lastIdx], lastPaint)

        val startGrade = if (microGrades.isNotEmpty()) microGrades[0].toDouble() else 4.0
        leftEndcapPath.reset()
        leftEndcapPath.moveTo(xBack[0], yBack[0])
        leftEndcapPath.lineTo(xFront[0], yFront[0])
        leftEndcapPath.lineTo(xFront[0], yBase[0])
        leftEndcapPath.lineTo(xBack[0], yBase[0] - depth3dY)
        leftEndcapPath.close()
        leftEndcapPaint.color = getGradeColorDarkShaded(startGrade)
        canvas.drawPath(leftEndcapPath, leftEndcapPaint)
        canvas.drawPath(leftEndcapPath, leftEndcapBorderPaint)

        for (i in 0 until totalMicroSamples - 1) {
            val grade = if (i < microGrades.size) microGrades[i] else 4.0f
            val topColor = getGradeColorTopFacet(grade.toDouble())

            ribbonQuadPath.reset()
            ribbonQuadPath.moveTo(xFront[i], yFront[i])
            ribbonQuadPath.lineTo(xBack[i], yBack[i])
            ribbonQuadPath.lineTo(xBack[i + 1], yBack[i + 1])
            ribbonQuadPath.lineTo(xFront[i + 1], yFront[i + 1])
            ribbonQuadPath.close()

            ribbonSurfacePaint.color = topColor
            canvas.drawPath(ribbonQuadPath, ribbonSurfacePaint)
            if (showSurfaceTextures) {
                val surfaceType = (i / 10) % 3
                if (surfaceType == 1) {
                    canvas.drawLine(xFront[i], yFront[i], xBack[i], yBack[i], gravelLinePaint)
                } else if (surfaceType == 2) {
                    canvas.drawLine(xFront[i], yFront[i], xBack[i + 1], yBack[i + 1], trailLinePaint)
                    canvas.drawLine(xFront[i + 1], yFront[i + 1], xBack[i], yBack[i], trailLinePaint)
                }
            }
            canvas.drawLine(xBack[i], yBack[i], xBack[i + 1], yBack[i + 1], ribbonBackLinePaint)
            val frontW = ribbonFrontLinePaint.strokeWidth
            ribbonFrontLinePaint.strokeWidth = if (profileColorScheme == ProfileColorScheme.WAHOO) 3f else frontW * 0.5f
            canvas.drawLine(xFront[i], yFront[i], xFront[i + 1], yFront[i + 1], ribbonFrontLinePaint)
            ribbonFrontLinePaint.strokeWidth = frontW
        }
    }

    private fun drawHorizonIsometricRibbon(
        canvas: Canvas,
        w: Float,
        h: Float,
        totalMicroSamples: Int,
        microGrades: FloatArray,
        xFront: FloatArray,
        yFront: FloatArray,
        xBack: FloatArray,
        yBack: FloatArray,
        yBase: FloatArray
    ) {
        // Pared frontal con perspectiva isométrica que converge al horizonte
        for (i in 0 until totalMicroSamples - 1) {
            val grade = if (i < microGrades.size) microGrades[i] else 4.0f
            val baseColor = Color.parseColor(getGradeColor(grade.toDouble()))
            val darkColor = getGradeColorDarkShaded(grade.toDouble())

            wallPath.reset()
            wallPath.moveTo(xFront[i], yFront[i])
            wallPath.lineTo(xFront[i + 1] + SLICE_OVERLAP_PX, yFront[i + 1])
            wallPath.lineTo(xFront[i + 1] + SLICE_OVERLAP_PX, yBase[i + 1])
            wallPath.lineTo(xFront[i], yBase[i])
            wallPath.close()

            val wallShader = LinearGradient(
                xFront[i], yFront[i],
                xFront[i], yBase[i],
                baseColor, darkColor,
                Shader.TileMode.CLAMP
            )
            wallPaint.shader = wallShader
            canvas.drawPath(wallPath, wallPaint)
            val paint = if (i % currentMicroSubDivisions == 0) majorSliceSeparatorPaint else sliceSeparatorPaint
            if (showBlockLines && !isMergedJoint(i)) canvas.drawLine(xFront[i], yFront[i], xFront[i], yBase[i], paint)
        }
        val lastIdx = totalMicroSamples - 1
        val lastPaint = if (lastIdx % currentMicroSubDivisions == 0) majorSliceSeparatorPaint else sliceSeparatorPaint
        canvas.drawLine(xFront[lastIdx], yFront[lastIdx], xFront[lastIdx], yBase[lastIdx], lastPaint)

        // Corte 3D izquierdo isométrico
        val pFactor0 = 1.0f
        val isoX0 = xFront[0] - (w * 0.035f * pFactor0)
        val isoY0 = yFront[0] - (h * 0.030f * pFactor0)
        val startGrade = if (microGrades.isNotEmpty()) microGrades[0].toDouble() else 4.0

        leftEndcapPath.reset()
        leftEndcapPath.moveTo(isoX0, isoY0)
        leftEndcapPath.lineTo(xFront[0], yFront[0])
        leftEndcapPath.lineTo(xFront[0], yBase[0])
        leftEndcapPath.lineTo(isoX0, yBase[0] - (h * 0.030f * pFactor0))
        leftEndcapPath.close()
        leftEndcapPaint.color = getGradeColorDarkShaded(startGrade)
        canvas.drawPath(leftEndcapPath, leftEndcapPaint)
        canvas.drawPath(leftEndcapPath, leftEndcapBorderPaint)

        // Calzada superior isométrica estilizada tipo pista de despegue hacia el cielo
        for (i in 0 until totalMicroSamples - 1) {
            val grade = if (i < microGrades.size) microGrades[i] else 4.0f
            val topColor = getGradeColorTopFacet(grade.toDouble())

            val pFactor = 1.0f - ((i.toFloat() / (totalMicroSamples - 1).coerceAtLeast(1)) * 0.45f)
            val nextPFactor = 1.0f - (((i + 1).toFloat() / (totalMicroSamples - 1).coerceAtLeast(1)) * 0.45f)
            val isoX1 = xFront[i] - (w * 0.035f * pFactor)
            val isoY1 = yFront[i] - (h * 0.030f * pFactor)
            val isoX2 = xFront[i + 1] - (w * 0.035f * nextPFactor)
            val isoY2 = yFront[i + 1] - (h * 0.030f * nextPFactor)

            ribbonQuadPath.reset()
            ribbonQuadPath.moveTo(xFront[i], yFront[i])
            ribbonQuadPath.lineTo(isoX1, isoY1)
            ribbonQuadPath.lineTo(isoX2, isoY2)
            ribbonQuadPath.lineTo(xFront[i + 1], yFront[i + 1])
            ribbonQuadPath.close()

            ribbonSurfacePaint.color = topColor
            canvas.drawPath(ribbonQuadPath, ribbonSurfacePaint)
            if (showSurfaceTextures) {
                val surfaceType = (i / 10) % 3
                if (surfaceType == 1) {
                    canvas.drawLine(xFront[i], yFront[i], xBack[i], yBack[i], gravelLinePaint)
                } else if (surfaceType == 2) {
                    canvas.drawLine(xFront[i], yFront[i], xBack[i + 1], yBack[i + 1], trailLinePaint)
                    canvas.drawLine(xFront[i + 1], yFront[i + 1], xBack[i], yBack[i], trailLinePaint)
                }
            }
            canvas.drawLine(isoX1, isoY1, isoX2, isoY2, ribbonBackLinePaint)

            // Cresta de horizonte azul hielo nítida
            canvas.drawLine(xFront[i], yFront[i], xFront[i + 1], yFront[i + 1], isoRidgePaint)

            // Línea de carril central tipo pista
            val midFrontX = (xFront[i] + xFront[i + 1]) / 2f
            val midFrontY = (yFront[i] + yFront[i + 1]) / 2f
            val midIsoX = (isoX1 + isoX2) / 2f
            val midIsoY = (isoY1 + isoY2) / 2f
            val laneMidX = (midFrontX + midIsoX) / 2f
            val laneMidY = (midFrontY + midIsoY) / 2f
            if (i % 2 == 0) {
                canvas.drawCircle(laneMidX, laneMidY, 2.0f, beaconCorePaint)
            }
        }
    }

    private fun drawTacticalOasesRibbon(
        canvas: Canvas,
        w: Float,
        h: Float,
        totalMicroSamples: Int,
        microGrades: FloatArray,
        xFront: FloatArray,
        yFront: FloatArray,
        xBack: FloatArray,
        yBack: FloatArray,
        yBase: FloatArray,
        depth3dY: Float
    ) {
        // Dibuja el perfil base clásico
        drawClassicRibbon(canvas, totalMicroSamples, microGrades, xFront, yFront, xBack, yBack, yBase, depth3dY)

        // 1. Resaltado de Oasis de Oxígeno (tramos <= 3% para recuperación)
        var oasisStart = -1
        for (i in 0 until totalMicroSamples - 1) {
            val g = if (i < microGrades.size) microGrades[i] else 4.0f
            if (g <= 3.0f) {
                if (oasisStart == -1) oasisStart = i
            } else {
                if (oasisStart != -1) {
                    drawOasisShelf(canvas, oasisStart, i, xFront, yFront, yBase, subBlockSizeMeters)
                    oasisStart = -1
                }
            }
        }
        if (oasisStart != -1) {
            drawOasisShelf(canvas, oasisStart, totalMicroSamples - 1, xFront, yFront, yBase, subBlockSizeMeters)
        }

        // 2. Resaltado de Crisoles de Fuego agrupados (rampas duras >= 12%)
        var crucibleStart = -1
        for (i in 0 until totalMicroSamples - 1) {
            val g = if (i < microGrades.size) microGrades[i] else 4.0f
            if (g >= 12.0f) {
                if (crucibleStart == -1) crucibleStart = i
            } else {
                if (crucibleStart != -1) {
                    drawCrucibleFire(canvas, crucibleStart, i, microGrades, xFront, yFront, yBase, subBlockSizeMeters)
                    crucibleStart = -1
                }
            }
        }
        if (crucibleStart != -1) {
            drawCrucibleFire(canvas, crucibleStart, totalMicroSamples - 1, microGrades, xFront, yFront, yBase, subBlockSizeMeters)
        }

        // 3. Bruma de hipoxia si altitud >= 1400m
        if (currentElevation >= 1400.0) {
            val hazeShader = LinearGradient(
                0f, 0f, 0f, h * 0.30f,
                Color.parseColor("#4594A3B8"),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            hypoxiaHazePaint.shader = hazeShader
            canvas.drawRect(0f, 0f, w, h * 0.30f, hypoxiaHazePaint)
        }
    }

    private fun drawOasisShelf(
        canvas: Canvas,
        startIdx: Int,
        endIdx: Int,
        xFront: FloatArray,
        yFront: FloatArray,
        yBase: FloatArray,
        subBlockSize: Double
    ) {
        val x1 = xFront[startIdx]
        val x2 = xFront[endIdx]
        val midX = (x1 + x2) / 2f
        val topY = (yFront[startIdx] + yFront[endIdx]) / 2f

        oasisShelfPath.reset()
        oasisShelfPath.moveTo(xFront[startIdx], yFront[startIdx])
        for (k in startIdx + 1..endIdx) {
            oasisShelfPath.lineTo(xFront[k], yFront[k])
        }
        oasisShelfPath.lineTo(xFront[endIdx], yBase[endIdx])
        oasisShelfPath.lineTo(xFront[startIdx], yBase[startIdx])
        oasisShelfPath.close()

        val glowShader = LinearGradient(
            midX, topY,
            midX, yBase[startIdx],
            Color.parseColor("#750284C7"),
            Color.parseColor("#100284C7"),
            Shader.TileMode.CLAMP
        )
        oasisGlowPaint.shader = glowShader
        canvas.drawPath(oasisShelfPath, oasisGlowPaint)

        // Cresta iluminada en cian hielo siguiendo todos los vértices reales
        for (k in startIdx until endIdx) {
            canvas.drawLine(xFront[k], yFront[k], xFront[k + 1], yFront[k + 1], shelfRidgePaint)
        }

        // El rótulo "OASIS" se ha eliminado: el descansillo solo se distingue por su sombreado y su cresta
    }

    private fun drawCrucibleFire(
        canvas: Canvas,
        startIdx: Int,
        endIdx: Int,
        microGrades: FloatArray,
        xFront: FloatArray,
        yFront: FloatArray,
        yBase: FloatArray,
        subBlockSize: Double
    ) {
        val x1 = xFront[startIdx]
        val x2 = xFront[endIdx]
        val midX = (x1 + x2) / 2f
        val topY = (yFront[startIdx] + yFront[endIdx]) / 2f

        cruciblePath.reset()
        cruciblePath.moveTo(xFront[startIdx], yFront[startIdx])
        for (k in startIdx + 1..endIdx) {
            cruciblePath.lineTo(xFront[k], yFront[k])
        }
        cruciblePath.lineTo(xFront[endIdx], yBase[endIdx])
        cruciblePath.lineTo(xFront[startIdx], yBase[startIdx])
        cruciblePath.close()

        val fireShader = LinearGradient(
            midX, topY,
            midX, yBase[startIdx],
            Color.parseColor("#90DC2626"),
            Color.parseColor("#15DC2626"),
            Shader.TileMode.CLAMP
        )
        oasisGlowPaint.shader = fireShader
        canvas.drawPath(cruciblePath, oasisGlowPaint)

        // Cresta de fuego carmesí siguiendo el contorno exacto
        for (k in startIdx until endIdx) {
            canvas.drawLine(xFront[k], yFront[k], xFront[k + 1], yFront[k + 1], crucibleRidgePaint)
        }

        // Insignia táctica de Muro
        val crucibleW = abs(x2 - x1)
        if (crucibleW >= 36f) {
            val distMeters = ((endIdx - startIdx) * subBlockSize).toInt()
            var maxG = 0f
            for (k in startIdx until endIdx) {
                if (k < microGrades.size && microGrades[k] > maxG) maxG = microGrades[k]
            }
            val label = if (crucibleW >= 60f) "MURO ${Units.elev(context, distMeters.toDouble())}" else "${maxG.roundToInt()}%"
            percentTextPaint.textSize = (crucibleW * 0.22f * fontScale).coerceIn(11f, 15f)
            val textW = percentTextPaint.measureText(label)
            val badgeRect = RectF(
                midX - (textW / 2f) - 6f,
                topY - 20f,
                midX + (textW / 2f) + 6f,
                topY - 2f
            )
            canvas.drawRoundRect(badgeRect, 6f, 6f, crucibleBadgeBgPaint)
            canvas.drawRoundRect(badgeRect, 6f, 6f, crucibleBadgeBorderPaint)
            canvas.drawText(label, midX, topY - 7f, percentTextPaint)
        }
    }

    private fun drawDynamicForceFieldRibbon(
        canvas: Canvas,
        w: Float,
        h: Float,
        totalMicroSamples: Int,
        microGrades: FloatArray,
        xFront: FloatArray,
        yFront: FloatArray,
        xBack: FloatArray,
        yBack: FloatArray,
        yBase: FloatArray,
        depth3dY: Float,
        startX: Float,
        baseEndX: Float,
        baseGroundY: Float
    ) {
        // Dibuja el perfil base clásico
        drawClassicRibbon(canvas, totalMicroSamples, microGrades, xFront, yFront, xBack, yBack, yBase, depth3dY)

        // Líneas de tensión gravitatoria ancladas exactamente a la superficie inclinada
        for (i in 0 until totalMicroSamples - 1) {
            val g = if (i < microGrades.size) microGrades[i] else 4.0f
            if (g >= 8.0f) {
                val stepCount = 3
                val colW = xFront[i + 1] - xFront[i]
                for (s in 1..stepCount) {
                    val ratio = s.toFloat() / (stepCount + 1)
                    val tx = xFront[i] + (ratio * colW)
                    val ty = yFront[i] + (ratio * (yFront[i + 1] - yFront[i])) + 2f
                    canvas.drawLine(tx, ty, tx, yBase[i] - 2f, tensionPaint)
                }
            }
        }

        // Onda cinética de inercia a lo largo de la base (baseGroundY)
        inertiaWavePath.reset()
        val waveAmp = (h * 0.022f)
        val isHighResistance = currentGrade >= 9.0
        inertiaWavePaint.color = if (isHighResistance) Color.parseColor("#EF4444") else Color.parseColor("#38BDF8")

        val waveFrequency = if (isHighResistance) 22f else 14f
        for (step in 0..50) {
            val ratio = step / 50f
            val px = startX + (ratio * (baseEndX - startX))
            val py = baseGroundY + (sin((ratio * waveFrequency) + (riderProgress * 14f)) * waveAmp)
            if (step == 0) inertiaWavePath.moveTo(px, py) else inertiaWavePath.lineTo(px, py)
        }
        canvas.drawPath(inertiaWavePath, inertiaWavePaint)

        // Línea guía de ritmo ascensional (VAM) flotando suavemente sobre el perfil
        pacingPath.reset()
        for (i in 0 until totalMicroSamples) {
            val px = xFront[i]
            val py = yFront[i] - 12f
            if (i == 0) pacingPath.moveTo(px, py) else pacingPath.lineTo(px, py)
        }
        canvas.drawPath(pacingPath, pacingLinePaint)
    }

    private fun drawMonolithicObsidianRibbon(
        canvas: Canvas,
        w: Float,
        h: Float,
        totalMicroSamples: Int,
        microGrades: FloatArray,
        xFront: FloatArray,
        yFront: FloatArray,
        xBack: FloatArray,
        yBack: FloatArray,
        yBase: FloatArray,
        startX: Float,
        baseEndX: Float,
        baseGroundY: Float,
        maxPeakHeight: Float
    ) {
        // 1. Cuerpo de montaña en cristal de obsidiana ahumada profunda
        val obsidianShader = LinearGradient(
            startX, baseGroundY - maxPeakHeight,
            startX, baseGroundY,
            Color.parseColor("#151D2C"),
            Color.parseColor("#04070D"),
            Shader.TileMode.CLAMP
        )
        wallPaint.shader = obsidianShader

        for (i in 0 until totalMicroSamples - 1) {
            wallPath.reset()
            wallPath.moveTo(xFront[i], yFront[i])
            wallPath.lineTo(xFront[i + 1] + SLICE_OVERLAP_PX, yFront[i + 1])
            wallPath.lineTo(xFront[i + 1] + SLICE_OVERLAP_PX, yBase[i + 1])
            wallPath.lineTo(xFront[i], yBase[i])
            wallPath.close()
            canvas.drawPath(wallPath, wallPaint)

            // Facetas de corte de diamante obsidian
            if (i % 2 == 0) {
                canvas.drawLine(xFront[i], yFront[i], xFront[i] + (w * 0.04f), yBase[i], obsidianFacetPaint)
            }
            val paint = if (i % currentMicroSubDivisions == 0) majorSliceSeparatorPaint else sliceSeparatorPaint
            if (showBlockLines && !isMergedJoint(i)) canvas.drawLine(xFront[i], yFront[i], xFront[i], yBase[i], paint)
        }
        val lastIdx = totalMicroSamples - 1
        val lastPaint = if (lastIdx % currentMicroSubDivisions == 0) majorSliceSeparatorPaint else sliceSeparatorPaint
        canvas.drawLine(xFront[lastIdx], yFront[lastIdx], xFront[lastIdx], yBase[lastIdx], lastPaint)

        // 2. Faceta superior 3D en cristal pulido oscuro con resplandor
        for (i in 0 until totalMicroSamples - 1) {
            ribbonQuadPath.reset()
            ribbonQuadPath.moveTo(xFront[i], yFront[i])
            ribbonQuadPath.lineTo(xBack[i], yBack[i])
            ribbonQuadPath.lineTo(xBack[i + 1], yBack[i + 1])
            ribbonQuadPath.lineTo(xFront[i + 1], yFront[i + 1])
            ribbonQuadPath.close()

            ribbonSurfacePaint.color = Color.parseColor("#0A1120")
            canvas.drawPath(ribbonQuadPath, ribbonSurfacePaint)
            if (showSurfaceTextures) {
                val surfaceType = (i / 10) % 3
                if (surfaceType == 1) {
                    canvas.drawLine(xFront[i], yFront[i], xBack[i], yBack[i], gravelLinePaint)
                } else if (surfaceType == 2) {
                    canvas.drawLine(xFront[i], yFront[i], xBack[i + 1], yBack[i + 1], trailLinePaint)
                    canvas.drawLine(xFront[i + 1], yFront[i + 1], xBack[i], yBack[i], trailLinePaint)
                }
            }
            canvas.drawLine(xBack[i], yBack[i], xBack[i + 1], yBack[i + 1], obsidianFacetPaint)
        }

        // 3. Núcleo interior de plasma radiante con el degradado de color oficial (estrictamente acotado)
        for (i in 0 until totalMicroSamples - 1) {
            val g = if (i < microGrades.size) microGrades[i] else 4.0f
            val baseColor = Color.parseColor(getGradeColor(g.toDouble()))
            val plasmaColor = Color.argb(165, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))

            val coreTopY1 = (yFront[i] + 8f).coerceAtMost(yBase[i] - 4f)
            val coreBottomY1 = (yFront[i] + 24f).coerceAtMost(yBase[i] - 1f)
            val coreTopY2 = (yFront[i + 1] + 8f).coerceAtMost(yBase[i + 1] - 4f)
            val coreBottomY2 = (yFront[i + 1] + 24f).coerceAtMost(yBase[i + 1] - 1f)

            if (coreBottomY1 > coreTopY1 && coreBottomY2 > coreTopY2) {
                plasmaCorePath.reset()
                plasmaCorePath.moveTo(xFront[i], coreTopY1)
                plasmaCorePath.lineTo(xFront[i + 1], coreTopY2)
                plasmaCorePath.lineTo(xFront[i + 1], coreBottomY2)
                plasmaCorePath.lineTo(xFront[i], coreBottomY1)
                plasmaCorePath.close()

                plasmaCorePaint.color = plasmaColor
                canvas.drawPath(plasmaCorePath, plasmaCorePaint)
            }
        }

        // 4. Cresta superior en haz láser blanco nítido con resplandor neón
        for (i in 0 until totalMicroSamples - 1) {
            canvas.drawLine(xFront[i], yFront[i], xFront[i + 1], yFront[i + 1], neonGlowPaint)
            canvas.drawLine(xFront[i], yFront[i], xFront[i + 1], yFront[i + 1], neonCorePaint)
        }
    }

    // Estilo "cartel" (fondo blanco): cuerpo negro, cresta con el color de la pendiente y bloques dorados.
    // Se dibuja antes del filtro del fondo blanco, que invierte la luminosidad: el blanco puro sale negro
    // y el dorado se precompensa para conservar su tono.
    private fun drawPosterRibbon(
        canvas: Canvas,
        totalMicroSamples: Int,
        microGrades: FloatArray,
        xFront: FloatArray,
        yFront: FloatArray,
        xBack: FloatArray,
        yBack: FloatArray,
        yBase: FloatArray,
        dimmed: Boolean = false
    ) {
        fun shade(color: Int) = if (dimmed) LightBgFilter.dimTowardWhite(color) else color
        val gold = shade(lightComp(Color.parseColor("#B8893C")))
        val goldSoft = Color.argb(150, Color.red(gold), Color.green(gold), Color.blue(gold))
        val bodyInk = shade(Color.WHITE)

        wallPaint.shader = null
        wallPaint.color = bodyInk
        for (i in 0 until totalMicroSamples - 1) {
            wallPath.reset()
            wallPath.moveTo(xFront[i], yFront[i])
            wallPath.lineTo(xFront[i + 1] + SLICE_OVERLAP_PX, yFront[i + 1])
            wallPath.lineTo(xFront[i + 1] + SLICE_OVERLAP_PX, yBase[i + 1])
            wallPath.lineTo(xFront[i], yBase[i])
            wallPath.close()
            canvas.drawPath(wallPath, wallPaint)
        }

        val sepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        for (i in 0..totalMicroSamples - 1) {
            if (!showBlockLines || isMergedJoint(i)) continue
            val major = i % currentMicroSubDivisions == 0
            sepPaint.color = if (major) gold else goldSoft
            sepPaint.strokeWidth = if (major) 1.8f else 1.0f
            canvas.drawLine(xFront[i], yFront[i], xFront[i], yBase[i], sepPaint)
        }

        val topPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val hatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = shade(Color.WHITE)
            strokeWidth = 1.2f
            style = Paint.Style.STROKE
        }
        for (i in 0 until totalMicroSamples - 1) {
            val grade = if (i < microGrades.size) microGrades[i] else 4.0f
            ribbonQuadPath.reset()
            ribbonQuadPath.moveTo(xFront[i], yFront[i])
            ribbonQuadPath.lineTo(xBack[i], yBack[i])
            ribbonQuadPath.lineTo(xBack[i + 1], yBack[i + 1])
            ribbonQuadPath.lineTo(xFront[i + 1], yFront[i + 1])
            ribbonQuadPath.close()
            topPaint.color = shade(if (grade > 20.0f && profileColorScheme == ProfileColorScheme.ALTGRAPH) Color.WHITE else Color.parseColor(getGradeColor(grade.toDouble())))
            canvas.drawPath(ribbonQuadPath, topPaint)
            if (i % 2 == 0) canvas.drawLine(xFront[i], yFront[i], xBack[i], yBack[i], hatchPaint)
        }

        val crestPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            strokeWidth = 2.2f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until totalMicroSamples - 1) {
            canvas.drawLine(xFront[i], yFront[i], xFront[i + 1], yFront[i + 1], crestPaint)
            canvas.drawLine(xBack[i], yBack[i], xBack[i + 1], yBack[i + 1], crestPaint)
        }

        leftEndcapPath.reset()
        leftEndcapPath.moveTo(xBack[0], yBack[0])
        leftEndcapPath.lineTo(xFront[0], yFront[0])
        leftEndcapPath.lineTo(xFront[0], yBase[0])
        leftEndcapPath.lineTo(xBack[0], yBack[0] + (yBase[0] - yFront[0]))
        leftEndcapPath.close()
        topPaint.color = bodyInk
        canvas.drawPath(leftEndcapPath, topPaint)
        crestPaint.strokeWidth = 1.4f
        canvas.drawPath(leftEndcapPath, crestPaint)
    }

    private fun isMergedJoint(i: Int): Boolean = i < mergedJoint.size && mergedJoint[i]

    // Rango de pendientes sin etiqueta de porcentaje (opción del usuario); los colores no cambian
    private fun isGradeLabelHidden(grade: Float): Boolean =
        hideGradeRangeEnabled && grade >= minOf(hideGradeMin, hideGradeMax) && grade <= maxOf(hideGradeMin, hideGradeMax)

    // Índice (fraccionario) de muestra del perfil para una distancia relativa al inicio de la ventana
    private fun distToSampleIdx(relDist: Double, totalMetersAhead: Double, totalMicroSamples: Int): Float {
        val maxIdx = (totalMicroSamples - 1).toFloat()
        return if (profileElevations.size >= 2 && subBlocks.isNotEmpty() && subBlockSizeMeters > 0.0) {
            ((relDist + gridOffsetMeters) / subBlockSizeMeters).toFloat().coerceIn(0f, maxIdx)
        } else {
            ((relDist / totalMetersAhead).toFloat() * maxIdx).coerceIn(0f, maxIdx)
        }
    }

    private fun drawUnknownProfileLine(canvas: Canvas, x: Float, y: Float, right: Float) {
        if (right <= x) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lightComp(Color.parseColor("#9CA3AF"))
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        canvas.drawLine(x, y, right, y, paint)
    }

    private fun drawHorizonMarker(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, end: Boolean, distance: Double?, uncertain: Boolean = false) {
        if (x !in 0f..w || y !in 0f..h || w < 40f || h < 40f) return
        val radius = (h * 0.06f).coerceIn(11f, 18f).coerceAtMost(minOf(w, h) / 4f)
        val compactLabel = isHorizonProfile && !hasLoadedRoute && !isClimbMode &&
            altimetriaStyle == AltimetriaStyle.CLASSIC && AppPreferences.getInstance(context).roadAheadStyleShading
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (lightBgActive) Color.BLACK else Color.WHITE
            textSize = (h * 0.08f * fontScale).coerceIn(18f, fsHi(28f)) * if (compactLabel) 0.85f else 1f
            typeface = Typeface.DEFAULT_BOLD
        }
        val distanceText = distance?.let {
            if (Units.imperial(context)) Units.distImperial(it, 2)
            else if (it >= 1000.0) String.format(java.util.Locale.getDefault(), "%.1f km", it / 1000.0)
            else "${it.toInt()} m"
        }
        val unit = distanceText?.let {
            when {
                it.endsWith("ft") -> "ft"
                it.endsWith("mi") -> "mi"
                it.endsWith("km") -> "km"
                else -> "m"
            }
        }
        val number = if (distanceText != null && unit != null) distanceText.removeSuffix(unit).trim() else null
        val unitPaint = Paint(text).apply { textSize = text.textSize * 0.55f }
        val labelWidth = if (compactLabel && number != null && unit != null) {
            2f * (text.measureText(number) / 2f + 2f + unitPaint.measureText(unit) + 5f)
        } else distanceText?.let { text.measureText(it) + 10f } ?: 0f
        val labelHeight = text.descent() - text.ascent() + 6f
        val canShowLabel = distanceText != null && labelWidth <= w - 4f && radius * 2f + labelHeight + 8f <= h
        val horizontalMargin = if (compactLabel && canShowLabel) maxOf(radius, labelWidth / 2f) + 2f else radius + 2f
        val cx = x.coerceIn(horizontalMargin, w - horizontalMargin)
        val aboveCy = y - radius - 6f
        val belowCy = y + radius + 6f
        val minLabelCy = radius + labelHeight + 6f
        val maxCy = h - radius - 2f
        val cy = (if (canShowLabel && aboveCy >= minLabelCy) aboveCy
            else if (canShowLabel && belowCy in minLabelCy..maxCy) belowCy
            else if (canShowLabel) minLabelCy
            else if (y >= radius * 2f + 6f) aboveCy else belowCy).coerceIn(radius + 2f, maxCy)
        val ink = if (uncertain) lightComp(Color.parseColor("#9CA3AF"))
            else if (end) lightComp(Color.parseColor("#E53935")) else if (lightBgActive) Color.BLACK else Color.WHITE
        val background = if (lightBgActive) Color.WHITE else Color.BLACK
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            style = Paint.Style.STROKE
            strokeWidth = (radius * 0.13f).coerceAtLeast(1.5f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawLine(x, y, cx, if (y >= cy) cy + radius else cy - radius, stroke)
        canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background })
        canvas.drawCircle(cx, cy, radius, stroke)
        if (uncertain) {
            val question = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                typeface = Typeface.DEFAULT_BOLD
                textSize = radius * 1.5f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("?", cx, cy - (question.ascent() + question.descent()) / 2f, question)
        } else if (end) {
            val triangle = Path().apply {
                moveTo(cx, cy - radius * 0.63f)
                lineTo(cx - radius * 0.55f, cy + radius * 0.47f)
                lineTo(cx + radius * 0.55f, cy + radius * 0.47f)
                close()
            }
            canvas.drawPath(triangle, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (lightBgActive) Color.BLACK else Color.WHITE
                style = Paint.Style.FILL
            })
            canvas.drawPath(triangle, stroke)
            canvas.drawLine(cx, cy - radius * 0.25f, cx, cy + radius * 0.12f, stroke)
            canvas.drawPoint(cx, cy + radius * 0.32f, stroke)
        } else {
            val fork = Path().apply {
                moveTo(cx - radius * 0.27f, cy + radius * 0.47f)
                lineTo(cx - radius * 0.27f, cy - radius * 0.06f)
                lineTo(cx - radius * 0.52f, cy - radius * 0.40f)
                moveTo(cx - radius * 0.27f, cy - radius * 0.06f)
                lineTo(cx + radius * 0.02f, cy - radius * 0.40f)
            }
            canvas.drawPath(fork, stroke)
            val question = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                typeface = Typeface.DEFAULT_BOLD
                textSize = radius * 1.05f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("?", cx + radius * 0.40f, cy + radius * 0.38f, question)
        }
        if (canShowLabel && distanceText != null) {
            val left = (cx - labelWidth / 2f).coerceIn(2f, w - labelWidth - 2f)
            val bottom = cy - radius - 4f
            val top = bottom - labelHeight
            val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background; alpha = 230 }
            canvas.drawRoundRect(left, top, left + labelWidth, bottom, 4f, 4f, panel)
            if (compactLabel && number != null && unit != null) {
                val numberWidth = text.measureText(number)
                canvas.drawText(number, cx - numberWidth / 2f, top + 3f - text.ascent(), text)
                canvas.drawText(unit, cx + numberWidth / 2f + 2f, top + 3f - unitPaint.ascent(), unitPaint)
            } else {
                canvas.drawText(distanceText, left + 5f, top + 3f - text.ascent(), text)
            }
        }
    }

    // Con fondo blanco los colores de pendiente se precompensan (ver LightBgFilter) y salen intensos tras el filtro
    private fun getGradeColor(grade: Double): String {
        val hex = GradeColorScale.getColorHex(grade, profileColorScheme)
        if (!lightBgActive) return hex
        return String.format("#%06X", 0xFFFFFF and LightBgFilter.precompensate(Color.parseColor(hex)))
    }

    private fun lightComp(color: Int): Int = if (lightBgActive) LightBgFilter.precompensate(color) else color

    private fun getGradeColorDarkShaded(grade: Double): Int {
        // Fondo blanco clásico: el filtro invierte la luminosidad y un tono más oscuro saldría más claro (neblina blanca)
        if (lightBgActive && !posterActive) return Color.parseColor(getGradeColor(grade))
        if (grade > 20.0 && profileColorScheme == ProfileColorScheme.ALTGRAPH) return Color.parseColor("#05070D")
        val baseColor = Color.parseColor(getGradeColor(grade))
        if (grade >= 20.0 && profileColorScheme == ProfileColorScheme.WAHOO) return baseColor
        val r = (Color.red(baseColor) * 0.65f).toInt()
        val g = (Color.green(baseColor) * 0.65f).toInt()
        val b = (Color.blue(baseColor) * 0.65f).toInt()
        return Color.rgb(r, g, b)
    }

    private fun getGradeColorTopFacet(grade: Double): Int {
        if (grade > 20.0 && profileColorScheme == ProfileColorScheme.ALTGRAPH) return Color.parseColor("#1E293B")
        val baseColor = Color.parseColor(getGradeColor(grade))
        if (grade >= 20.0 && profileColorScheme == ProfileColorScheme.WAHOO) return baseColor
        val r = (Color.red(baseColor) * 0.82f).toInt()
        val g = (Color.green(baseColor) * 0.82f).toInt()
        val b = (Color.blue(baseColor) * 0.82f).toInt()
        return Color.rgb(r, g, b)
    }

    private data class IsoSegment(
        val idx: Int,
        val x1: Float, val y1: Float, val z1: Float,
        val x2: Float, val y2: Float, val z2: Float,
        val grade: Float,
        val km: Float
    )

    private fun projectIso(x: Float, y: Float, z: Float): Pair<Float, Float> {
        val isoX = (x - y) * 0.866025f // cos(30)
        val isoY = (x + y) * 0.5f - z // sin(30)
        return Pair(isoX, isoY)
    }

    private fun drawGlobalIsometricRibbon(canvas: Canvas, w: Float, h: Float) {
        val n = subBlocks.size
        if (n < 2) return

        // Cuando el mapa NO está anclado al norte (heading-up), el ciclista mira siempre
        // "hacia arriba" en pantalla, así que bajamos la ruta hacia el centro inferior
        // para dejar el máximo espacio libre arriba y que la vista sea más clara.
        val gridW = w * 0.6f
        val gridH = gridW
        val centerX = w / 2f
        val centerY = when {
            isHeadingUp && rotate90 -> h * 0.38f
            isHeadingUp -> h * 0.68f
            rotate90 -> h * 0.3f
            !gradeHeaderShown -> h * 0.50f
            else -> h * 0.55f // Move down significantly in portrait to avoid ClimbViewer header
        }

        // Draw Base Grid
        val gridPaint = Paint().apply {
            // En modo blanco el filtro invierte: un gris medio opaco sale gris oscuro visible
            color = if (lightBgActive) Color.parseColor("#6E6E6E") else Color.parseColor("#33FFFFFF")
            strokeWidth = if (lightBgActive) 1.3f else 1f
            style = Paint.Style.STROKE
        }
        val gridLines = 10
        for (i in 0..gridLines) {
            val t = i.toFloat() / gridLines
            // Line along X
            val (p1x, p1y) = projectIso(0f, t * gridH, 0f)
            val (p2x, p2y) = projectIso(gridW, t * gridH, 0f)
            canvas.drawLine(p1x + centerX, p1y + centerY, p2x + centerX, p2y + centerY, gridPaint)
            // Line along Y
            val (p3x, p3y) = projectIso(t * gridW, 0f, 0f)
            val (p4x, p4y) = projectIso(t * gridW, gridH, 0f)
            canvas.drawLine(p3x + centerX, p3y + centerY, p4x + centerX, p4y + centerY, gridPaint)
        }

        // Calculate Elevations
        val elevations = FloatArray(n)
        var currentElev = 0f
        for (i in 0 until n) {
            elevations[i] = currentElev
            currentElev += (subBlocks[i] / 100f) * subBlockSizeMeters.toFloat()
        }
        val maxElev = elevations.maxOrNull() ?: 1f
        val minElev = elevations.minOrNull() ?: 0f
        val zScale = (h * 0.25f) / (maxElev - minElev).coerceAtLeast(1f)
        for (i in 0 until n) {
            elevations[i] = (elevations[i] - minElev) * zScale
        }

        // Generate GPS Path
        val path = Array(n) { Pair(0f, 0f) }
        
        if (routeCoords.isNotEmpty()) {
            val minLat = routeCoords.minOf { it.first }
            val maxLat = routeCoords.maxOf { it.first }
            val minLng = routeCoords.minOf { it.second }
            val maxLng = routeCoords.maxOf { it.second }
            
            val avgLatRad = Math.toRadians((minLat + maxLat) / 2.0)
            
            // Convert to relative metric-proportional grid
            val rawPointsMetric = routeCoords.map { 
                val mx = (it.second - minLng) * Math.cos(avgLatRad)
                val my = (maxLat - it.first) // Invert so North is Top
                Pair(mx, my)
            }
            
            val maxMx = rawPointsMetric.maxOf { it.first }
            val maxMy = rawPointsMetric.maxOf { it.second }
            val cx = maxMx / 2.0
            val cy = maxMy / 2.0
            
            val rad = Math.toRadians(mapRotationAngle)
            val cosA = Math.cos(rad)
            val sinA = Math.sin(rad)
            
            val pointsMetric = rawPointsMetric.map {
                val dx = it.first - cx
                val dy = it.second - cy
                val rx = dx * cosA - dy * sinA
                val ry = dx * sinA + dy * cosA
                Pair(rx, ry)
            }
            
            val minRotX = pointsMetric.minOf { it.first }
            val minRotY = pointsMetric.minOf { it.second }
            
            val shiftedPoints = pointsMetric.map {
                Pair(it.first - minRotX, it.second - minRotY)
            }
            
            val maxSpan = shiftedPoints.maxOf { it.first }.coerceAtLeast(shiftedPoints.maxOf { it.second })
            
            // Normalize to [0, gridW]
            val normalizedPoints = shiftedPoints.map {
                val nx = if (maxSpan > 0) (it.first / maxSpan) * gridW else 0.0
                val ny = if (maxSpan > 0) (it.second / maxSpan) * gridH else 0.0
                Pair(nx.toFloat(), ny.toFloat())
            }
            
            if (horizonProfileRange != null && normalizedPoints.size >= n) {
                for (i in 0 until n) path[i] = normalizedPoints[i]
            } else {
                val dists = FloatArray(normalizedPoints.size)
                for (i in 1 until normalizedPoints.size) {
                    val dx = normalizedPoints[i].first - normalizedPoints[i-1].first
                    val dy = normalizedPoints[i].second - normalizedPoints[i-1].second
                    dists[i] = dists[i-1] + Math.sqrt((dx*dx + dy*dy).toDouble()).toFloat()
                }
                val totalPathDist = dists.lastOrNull() ?: 1f
                for (i in 0 until n) {
                    val targetD = i.toFloat() / (n - 1).coerceAtLeast(1) * totalPathDist
                    var segIdx = dists.binarySearch(targetD)
                    if (segIdx < 0) segIdx = -segIdx - 2
                    segIdx = segIdx.coerceIn(0, dists.size - 2)
                    val d0 = dists[segIdx]
                    val d1 = dists[segIdx + 1]
                    val p0 = normalizedPoints[segIdx]
                    val p1 = normalizedPoints[segIdx + 1]
                    val ratio = if (d1 > d0) (targetD - d0) / (d1 - d0) else 0f
                    path[i] = Pair(p0.first + ratio * (p1.first - p0.first), p0.second + ratio * (p1.second - p0.second))
                }
            }
        } else {
            // Fallback to straight line if no GPS
            for (i in 0 until n) {
                val t = i.toFloat() / (n - 1).coerceAtLeast(1)
                path[i] = Pair(t * gridW, gridH / 2f)
            }
        }

        // Create segments and sort by depth (y in screen space)
        val segments = mutableListOf<IsoSegment>()
        fun interpolate(a: Float, b: Float, t: Float) = a + (b - a) * t
        for (i in 0 until n - 1) {
            val range = horizonProfileRange
            val segmentStart = i * subBlockSizeMeters - gridOffsetMeters
            val segmentEnd = (i + 1) * subBlockSizeMeters - gridOffsetMeters
            val from = if (range == null) 0f else ((range.start - segmentStart) / subBlockSizeMeters).coerceIn(0.0, 1.0).toFloat()
            val to = if (range == null) 1f else ((range.end - segmentStart) / subBlockSizeMeters).coerceIn(0.0, 1.0).toFloat()
            if (segmentEnd <= segmentStart || to <= from) continue
            segments.add(IsoSegment(
                idx = i,
                x1 = interpolate(path[i].first, path[i+1].first, from), y1 = interpolate(path[i].second, path[i+1].second, from), z1 = interpolate(elevations[i], elevations[i+1], from),
                x2 = interpolate(path[i].first, path[i+1].first, to), y2 = interpolate(path[i].second, path[i+1].second, to), z2 = interpolate(elevations[i], elevations[i+1], to),
                grade = subBlocks[i],
                km = (i * subBlockSizeMeters / 1000.0).toFloat()
            ))
        }
        segments.sortBy { (it.x1 + it.y1 + it.x2 + it.y2) }

        // Posición del ciclista sobre la ruta global: mismo índice fraccional (riderProgress)
        // que el resto de estilos, proyectado sobre la polilínea GPS real de este renderizador.
        var riderIdxGlobal = -1
        var riderRemGlobal = 0f
        var beaconX = 0f
        var beaconY = 0f
        if (riderProgress in 0f..1f && (horizonProfileRange == null ||
                horizonProfileRange!!.contains(riderProgress * lookaheadMeters.toDouble()))) {
            val riderIndexF = if (subBlockSizeMeters > 0.0) {
                ((riderProgress * lookaheadMeters) / subBlockSizeMeters).toFloat().coerceIn(0f, (n - 1).toFloat())
            } else {
                riderProgress * (n - 1)
            }
            riderIdxGlobal = riderIndexF.toInt().coerceIn(0, n - 2)
            riderRemGlobal = riderIndexF - riderIdxGlobal
            val rxRaw = path[riderIdxGlobal].first + riderRemGlobal * (path[riderIdxGlobal + 1].first - path[riderIdxGlobal].first)
            val ryRaw = path[riderIdxGlobal].second + riderRemGlobal * (path[riderIdxGlobal + 1].second - path[riderIdxGlobal].second)
            val rzRaw = elevations[riderIdxGlobal] + riderRemGlobal * (elevations[riderIdxGlobal + 1] - elevations[riderIdxGlobal])
            val (bx, by) = projectIso(rxRaw, ryRaw, rzRaw)
            beaconX = bx + centerX
            beaconY = by + centerY
        }

        // Reused Paint objects to avoid GC thrashing
        if (reusableWallPaint == null) reusableWallPaint = Paint().apply { style = Paint.Style.FILL }
        if (reusableTopPaint == null) reusableTopPaint = Paint().apply {
            color = Color.WHITE
            strokeWidth = 3f
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        if (reusableKmTextPaint == null) reusableKmTextPaint = Paint().apply {
            color = Color.LTGRAY
            isAntiAlias = true
        }
        reusableKmTextPaint?.textSize = 14f * fontScale
        reusableKmTextPaint?.let { FontHelper.applyFontToPaint(it, currentFontKey, Typeface.BOLD) }
        val wallPaint = reusableWallPaint!!
        val topPaint = reusableTopPaint!!
        topPaint.strokeWidth = if (profileColorScheme == ProfileColorScheme.WAHOO) 4f else 3f
        val kmTextPaint = reusableKmTextPaint!!
        
        if (reusablePolyPath == null) reusablePolyPath = Path()
        if (reusableArrowPath == null) reusableArrowPath = Path()

        val ramps = mutableListOf<String>()

        for (seg in segments) {
            val (p1x, p1y) = projectIso(seg.x1, seg.y1, seg.z1)
            val (p2x, p2y) = projectIso(seg.x2, seg.y2, seg.z2)
            val (b1x, b1y) = projectIso(seg.x1, seg.y1, 0f)
            val (b2x, b2y) = projectIso(seg.x2, seg.y2, 0f)
            
            val baseColor = android.graphics.Color.parseColor(getGradeColor(seg.grade.toDouble()))
            val isTraveled = riderIdxGlobal >= 0 && seg.idx < riderIdxGlobal
            wallPaint.color = if (isTraveled) darkenColor(baseColor, 0.32f) else baseColor
            topPaint.color = if (isTraveled) Color.parseColor("#4B5563") else Color.WHITE
            
            val poly = reusablePolyPath!!
            poly.reset()
            poly.moveTo(p1x + centerX, p1y + centerY)
            poly.lineTo(p2x + centerX, p2y + centerY)
            poly.lineTo(b2x + centerX, b2y + centerY)
            poly.lineTo(b1x + centerX, b1y + centerY)
            poly.close()
            canvas.drawPath(poly, wallPaint)
            
            canvas.drawLine(p1x + centerX, p1y + centerY, p2x + centerX, p2y + centerY, topPaint)
            
            // Draw km marker every 50 blocks (e.g. 50 * 50m = 2.5km)
            if (seg.idx % 50 == 0 && seg.idx > 0) {
                canvas.drawText(if (Units.imperial(context)) Units.distImperial(seg.km * 1000.0) else "${"%.1f".format(seg.km)}km", b1x + centerX + 5f, b1y + centerY + 15f, kmTextPaint)
            }

            // Iso Ramps: Draw vertical pills for local maxima
            if (showRamps && seg.grade >= rampMinSlope) {
                val startIdx = maxOf(0, seg.idx - 3)
                val endIdx = minOf(subBlocks.size - 1, seg.idx + 3)
                var isMax = true
                for (k in startIdx..endIdx) {
                    val g = subBlocks[k].toFloat()
                    if (g > seg.grade) {
                        isMax = false
                        break
                    }
                }
                
                // Only draw if we haven't drawn a ramp too close recently to prevent overlap
                val isFarEnough = ramps.isEmpty() || abs(seg.km - ramps.last().toFloat()) > 0.3f
                
                if (isMax && isFarEnough) {
                    ramps.add(seg.km.toString())
                    
                    val mx = p1x + centerX
                    val my = p1y + centerY
                    val arrowTopY = my - 45f
                    val arrowBottomY = my - 15f
                    
                    canvas.drawLine(mx, arrowTopY, mx, arrowBottomY, rampArrowPaint)
                    
                    val arrowPath = reusableArrowPath!!
                    arrowPath.reset()
                    arrowPath.moveTo(mx, arrowBottomY)
                    arrowPath.lineTo(mx - 6f, arrowBottomY - 10f)
                    arrowPath.lineTo(mx + 6f, arrowBottomY - 10f)
                    arrowPath.close()
                    canvas.drawPath(arrowPath, rampArrowHeadPaint)
                    
                    rampTextPaint.textSize = ((h * 0.052f) * fontScale).coerceIn(11f, fsHi(17f))
                    val rampLabel = "%.0f%%".format(seg.grade)
                    canvas.drawText(rampLabel, mx, arrowTopY - 4f, rampTextPaint)
                }
            }
        }

        fun pointAt(distance: Double): Pair<Float, Float> {
                val f = distToSampleIdx(distance, lookaheadMeters.toDouble(), n)
                val i = f.toInt().coerceIn(0, n - 2)
                val t = f - i
                val x = path[i].first + t * (path[i + 1].first - path[i].first)
                val y = path[i].second + t * (path[i + 1].second - path[i].second)
                val z = elevations[i] + t * (elevations[i + 1] - elevations[i])
                val projected = projectIso(x, y, z)
                return Pair(projected.first + centerX, projected.second + centerY)
        }
        horizonProfileRange?.let { range ->
            if (range.end > range.start && range.end < lookaheadMeters) {
                val (x, y) = pointAt(range.end)
                drawUnknownProfileLine(canvas, x, y, w)
            }
        }
        horizonRoadMarkers?.let { markers ->
            markers.guessWindowMeters?.let {
                val (x, y) = pointAt(it)
                drawHorizonMarker(canvas, x, y, w, h, false, markers.guessRiderMeters)
            }
            if (markers.endWindowMeters != null) {
                val (x, y) = pointAt(markers.endWindowMeters)
                drawHorizonMarker(canvas, x, y, w, h, true, markers.endRiderMeters, markers.endIsUncertain)
            }
        }

        // Baliza del ciclista avanzando por la ruta global (oculta si -1f, fuera de tramo)
        if (riderIdxGlobal >= 0) {
            if (showRiderBeacon) drawBeaconShape(canvas, beaconX, beaconY - 10f, 9f, 7f, 4f)
            else drawRiderDot(canvas, beaconX, beaconY)
        }
        
        // Draw Legend at bottom right
        drawIsoLegend(canvas, w, h)
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] *= factor.coerceIn(0f, 1f)
        return Color.HSVToColor(Color.alpha(color), hsv)
    }

    private fun drawIsoLegend(canvas: Canvas, w: Float, h: Float) {
        if (reusableLegendPaint == null) reusableLegendPaint = Paint().apply { style = Paint.Style.FILL }
        if (reusableLegendTextPaint == null) reusableLegendTextPaint = Paint().apply { color = Color.WHITE; isAntiAlias = true }
        if (reusableLegendTitlePaint == null) reusableLegendTitlePaint = Paint().apply { color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        
        val paint = reusableLegendPaint!!
        val textPaint = reusableLegendTextPaint!!
        textPaint.textSize = 11f * fontScale
        FontHelper.applyFontToPaint(textPaint, currentFontKey, Typeface.NORMAL)
        val titlePaint = reusableLegendTitlePaint!!
        titlePaint.textSize = 13f * fontScale
        FontHelper.applyFontToPaint(titlePaint, currentFontKey, Typeface.BOLD)
        
        val legendX = w * 0.05f
        val legendY = h * 0.82f
        val grades = if (profileColorScheme == ProfileColorScheme.WAHOO)
            listOf(-5.0, -1.0, 1.0, 2.0, 4.0, 8.0, 12.0, 20.0)
        else listOf(-1.0, 1.0, 4.0, 6.0, 9.0, 11.0, 14.0, 18.0)
        val labels = if (profileColorScheme == ProfileColorScheme.WAHOO)
            listOf("≤-5%", ">-5-<0%", "0-<2%", "2-<4%", "4-<8%", "8-<12%", "12-<20%", "20%+")
        else listOf("<0%", "0-3%", "3-5%", "5-8%", "8-10%", "10-13%", "13-17%", "17%+")
        
        canvas.drawText(context.getString(R.string.label_avg_slope), legendX, legendY - 10f, titlePaint)
        
        var currentX = legendX
        grades.forEachIndexed { idx, grade ->
            paint.color = android.graphics.Color.parseColor(getGradeColor(grade.toDouble()))
            val boxWidth = 24f
            val labelW = textPaint.measureText(labels[idx])
            val spacing = maxOf(labelW, boxWidth) + 10f
            
            canvas.drawRect(currentX, legendY, currentX + boxWidth, legendY + 10f, paint)
            // Center text under box
            val textX = currentX + (boxWidth / 2f) - (labelW / 2f)
            canvas.drawText(labels[idx], textX, legendY + 24f, textPaint)
            currentX += spacing
        }
    }

    private fun hsBlend(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt().coerceIn(0, 255),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt().coerceIn(0, 255),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt().coerceIn(0, 255)
        )
    }

    /**
     * HILLSHADE & APEX — Estilo de visualizaci\u00f3n con sombreado de relieve y marcadores de apex.
     *
     * Fuente de luz virtual oblicua desde arriba-izquierda: luz = (-0.7, -1.0) normalizado.
     * Cada segmento del perfil tiene un vector normal (perpendicular a la pendiente).
     * El dot-product con la luz produce un factor de brillo que modula el color base del gradiente.
     * Resultado: rampas duras (normales casi horizontales) quedan en sombra; llanos reciben luz directa.
     */
    private fun drawHillshadeApexRibbon(
        canvas: Canvas,
        w: Float,
        h: Float,
        totalMicroSamples: Int,
        microGrades: FloatArray,
        xFront: FloatArray,
        yFront: FloatArray,
        xBack: FloatArray,
        yBack: FloatArray,
        yBase: FloatArray,
        depth3dY: Float
    ) {
        // Luz desde arriba-izquierda en el plano del perfil (x a la derecha, y hacia arriba), normalizada
        val hsLx = 0.55f
        val hsLy = 0.835f

        // Pendiente visual de cada tramo en pantalla (sube > 0), suavizada con 5 muestras para evitar bandas.
        // Al depender de la pantalla, el relieve se acentúa o se suaviza con el zoom, como en un mapa.
        val segCount = (totalMicroSamples - 1).coerceAtLeast(0)
        val rawSlope = FloatArray(segCount) { i ->
            val dx = xFront[i + 1] - xFront[i]
            if (dx > 0.01f) (yFront[i] - yFront[i + 1]) / dx else 0f
        }
        val visualSlope = FloatArray(segCount) { i ->
            var sum = 0f
            var n = 0
            for (k in -2..2) {
                val j = i + k
                if (j in 0 until segCount) { sum += rawSlope[j]; n++ }
            }
            if (n > 0) sum / n else 0f
        }

        val hillshadePath = Path()

        for (i in 0 until totalMicroSamples - 1) {
            val grade = if (i < microGrades.size) microGrades[i] else 0f
            val prevGrade = if (i > 0 && i - 1 < microGrades.size) microGrades[i - 1] else grade

            // Cambio relativo de pendiente (escalón de relieve): si la rampa se empina respecto al anterior
            val gradeStep = (grade - prevGrade)

            // Hillshade direccional (Lambert): las caras orientadas a la luz (subidas) se iluminan y
            // las opuestas (bajadas) quedan en sombra. El color sigue indicando la pendiente.
            val s = visualSlope[i]
            val lambert = ((hsLx * s + hsLy) / kotlin.math.sqrt(1f + s * s)).coerceIn(0f, 1f)
            val tDir = ((lambert - 0.15f) / 0.80f).coerceIn(0f, 1f)

            val colorTop: Int
            val colorBot: Int
            if (lightBgActive) {
                // Fondo blanco: se define el aspecto final (cara iluminada = color vivo; cara en sombra = más oscura y
                // rica; la base se aclara hacia el blanco) y se precompensa para que el filtro lo deje como se ve aquí.
                val base = Color.parseColor(GradeColorScale.getColorHex(grade.toDouble(), profileColorScheme))
                val shadeT = hsBlend(base, 0xFF101828.toInt(), 0.38f)
                val topT = hsBlend(shadeT, base, tDir)
                val botT = hsBlend(topT, Color.WHITE, 0.22f)
                colorTop = LightBgFilter.precompensate(topT)
                colorBot = LightBgFilter.precompensate(botT)
            } else {
                val baseColor = Color.parseColor(getGradeColor(grade.toDouble()))
                // Zona iluminada: luz cálida ligera. Zona en sombra: tinte frío azulado (estilo Imhof), nunca negro puro
                val litColor = hsBlend(baseColor, Color.WHITE, 0.14f)
                val shadeColor = hsBlend(hsBlend(baseColor, 0xFF1B2440.toInt(), 0.45f), Color.BLACK, 0.25f)
                colorTop = hsBlend(shadeColor, litColor, tDir)
                // Oclusión ambiental suave hacia la base del muro
                colorBot = hsBlend(colorTop, 0xFF0B1022.toInt(), 0.55f)
            }

            // Pared frontal esculpida con degradado vertical de volumen
            hillshadePath.reset()
            hillshadePath.moveTo(xFront[i], yFront[i])
            hillshadePath.lineTo(xFront[i + 1], yFront[i + 1])
            hillshadePath.lineTo(xFront[i + 1], yBase[i + 1])
            hillshadePath.lineTo(xFront[i], yBase[i])
            hillshadePath.close()

            val hillShader = LinearGradient(
                xFront[i], yFront[i],
                xFront[i], yBase[i],
                colorTop, colorBot,
                Shader.TileMode.CLAMP
            )
            val hillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = hillShader
                style = Paint.Style.FILL
            }
            canvas.drawPath(hillshadePath, hillPaint)

            // Relieve biselado en aristas de cambio de pendiente (Línea de sombra/luz esculpida)
            if (kotlin.math.abs(gradeStep) > 1.2f) {
                val ridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (gradeStep > 0) Color.parseColor("#55FFFFFF") else Color.parseColor("#66000000")
                    strokeWidth = 1.8f
                    style = Paint.Style.STROKE
                }
                canvas.drawLine(xFront[i], yFront[i], xFront[i], yBase[i], ridgePaint)
            }

            // Separador de bloque fino
            val sepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (i % currentMicroSubDivisions == 0) "#66FFFFFF" else "#22FFFFFF")
                strokeWidth = if (i % currentMicroSubDivisions == 0) 1.2f else 0.6f
                style = Paint.Style.STROKE
            }
            if (showBlockLines && !isMergedJoint(i)) canvas.drawLine(xFront[i], yFront[i], xFront[i], yBase[i], sepPaint)
        }

        // Cap izquierdo
        if (totalMicroSamples > 1) {
            val startGrade = if (microGrades.isNotEmpty()) microGrades[0].toDouble() else 4.0
            leftEndcapPath.reset()
            leftEndcapPath.moveTo(xBack[0], yBack[0])
            leftEndcapPath.lineTo(xFront[0], yFront[0])
            leftEndcapPath.lineTo(xFront[0], yBase[0])
            leftEndcapPath.lineTo(xBack[0], yBase[0] - depth3dY)
            leftEndcapPath.close()
            leftEndcapPaint.color = getGradeColorDarkShaded(startGrade)
            canvas.drawPath(leftEndcapPath, leftEndcapPaint)
        }

        // Cresta superior (ribbon top) con efecto de luz de cresta
        for (i in 0 until totalMicroSamples - 1) {
            val grade = if (i < microGrades.size) microGrades[i] else 0f
            val topColor = getGradeColorTopFacet(grade.toDouble())

            ribbonQuadPath.reset()
            ribbonQuadPath.moveTo(xFront[i], yFront[i])
            ribbonQuadPath.lineTo(xBack[i], yBack[i])
            ribbonQuadPath.lineTo(xBack[i + 1], yBack[i + 1])
            ribbonQuadPath.lineTo(xFront[i + 1], yFront[i + 1])
            ribbonQuadPath.close()

            ribbonSurfacePaint.color = topColor
            canvas.drawPath(ribbonQuadPath, ribbonSurfacePaint)
            canvas.drawLine(xBack[i], yBack[i], xBack[i + 1], yBack[i + 1], ribbonBackLinePaint)
            val frontW = ribbonFrontLinePaint.strokeWidth
            ribbonFrontLinePaint.strokeWidth = if (profileColorScheme == ProfileColorScheme.WAHOO) 3f else frontW * 0.5f
            canvas.drawLine(xFront[i], yFront[i], xFront[i + 1], yFront[i + 1], ribbonFrontLinePaint)
            ribbonFrontLinePaint.strokeWidth = frontW
        }

        // APEX: marcadores en herraduras (hairpins) como chinchetas flotantes 3D
        if (showHairpins && hairpins.isNotEmpty()) {
            for (hp in hairpins) {
                val relDist = hp - windowStartMeters
                if (relDist < 0 || relDist > lookaheadMeters) continue
                val frac = (relDist / lookaheadMeters).toFloat().coerceIn(0f, 1f)
                val microIdx = (frac * (totalMicroSamples - 1)).toInt().coerceIn(0, totalMicroSamples - 1)
                val apexX = xFront[microIdx]
                val apexY = yFront[microIdx]

                // Pendiente local en el apex
                val localGrade = if (microIdx < microGrades.size) microGrades[microIdx] else 0f

                // Palo de la chincheta
                val pinLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FF6B6B")
                    strokeWidth = 2f
                    style = Paint.Style.STROKE
                }
                canvas.drawLine(apexX, apexY - 6f, apexX, apexY - 32f, pinLinePaint)

                // Diamante flotante (apex marker)
                val diamondPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FF6B6B")
                    style = Paint.Style.FILL
                }
                val diamondBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = 1.5f
                    style = Paint.Style.STROKE
                }
                val apexPath = Path().apply {
                    val cx = apexX
                    val cy = apexY - 40f
                    val r = 8f
                    moveTo(cx, cy - r)
                    lineTo(cx + r, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - r, cy)
                    close()
                }
                canvas.drawPath(apexPath, diamondPaint)
                canvas.drawPath(apexPath, diamondBorderPaint)

                // Etiqueta de pendiente local encima del diamante
                val apexTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = (h * 0.07f).coerceIn(8f, 12f) * (1f + (fontScale - 1f) * 0.6f)
                    textAlign = Paint.Align.CENTER
                    FontHelper.applyFontToPaint(this, currentFontKey, Typeface.BOLD)
                    setShadowLayer(3f, 0f, 1f, Color.BLACK)
                }
                canvas.drawText("${localGrade.toInt()}%", apexX, apexY - 52f, apexTextPaint)
            }
        }
    }

}
package com.example.altgraph

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.CheckBox
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import java.util.Locale
import kotlin.math.abs

class MainActivity : Activity() {

    private lateinit var prefs: AppPreferences

    private fun requestMapStorageAccess() {
        try {
            val perms = arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            val missing = perms.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
            if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 77)
            else if (android.os.Build.VERSION.SDK_INT >= 30 && !android.os.Environment.isExternalStorageManager()) {
                startActivity(android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    android.net.Uri.parse("package:$packageName")))
            }
        } catch (_: Exception) {}
    }

    private var horizonStatusView: TextView? = null
    private var horizonCoverageSummary: String? = null
    private var refreshProSummaries: (() -> Unit)? = null

    private fun refreshHorizonStatus() {
        val tv = horizonStatusView ?: return
        val perm = if (hasMapAccess()) getString(R.string.horizon_perm_ok) else getString(R.string.horizon_perm_missing)
        val maps = java.io.File("/sdcard/offline/maps").listFiles { f -> f.name.endsWith(".map") }?.size ?: 0
        val em = ElevationManager.getInstance(this)
        val (files, bytes) = em.heldSummary()
        val lat = prefs.horizonLastLat.toDouble(); val lng = prefs.horizonLastLng.toDouble()
        val cover = if (lat == 0.0 && lng == 0.0) getString(R.string.horizon_cover_unknown)
            else if (em.hasCoverageFor(lat, lng)) getString(R.string.horizon_cover_yes) else getString(R.string.horizon_cover_no)
        horizonCoverageSummary = cover
        val dl = if (em.isDownloading()) "\n" + getString(R.string.horizon_downloading) else ""
        val roadNow = RoadHorizonPredictor.getInstance(this).lastRoadName
        val confLabel = when (RoadHorizonPredictor.getInstance(this).confidence) {
            3 -> getString(R.string.horizon_conf_high)
            2 -> getString(R.string.horizon_conf_mid)
            1 -> getString(R.string.horizon_conf_low)
            else -> getString(R.string.horizon_conf_unknown)
        }
        val (dem5Files, dem5Bytes) = em.dem5Summary()
        tv.text = getString(R.string.horizon_status_fmt, perm, maps, files, bytes / 1_048_576, cover) + dl +
            "\n" + getString(R.string.horizon_status_dem5, dem5Files, dem5Bytes / 1_048_576) +
            "\n" + getString(R.string.horizon_status_road, roadNow ?: getString(R.string.horizon_status_none)) +
            "\n" + getString(R.string.horizon_status_conf, confLabel)

        // Botón de descarga: verde y "ya descargado" cuando no falta ninguna cuadrícula
        val btn = horizonDownloadBtn ?: return
        val known = lat != 0.0 || lng != 0.0
        if (known && !em.isDownloading() && em.isUpToDate(lat, lng)) {
            btn.text = getString(R.string.horizon_btn_downloaded)
            btn.setBackgroundColor(Color.parseColor("#2E7D32"))
            btn.setTextColor(Color.WHITE)
        } else if (known && !em.isDownloading() && files > 0) {
            btn.text = getString(R.string.horizon_btn_update_radius)
            btn.setBackgroundColor(Color.parseColor("#616161"))
            btn.setTextColor(Color.WHITE)
        } else {
            btn.setBackgroundResource(android.R.drawable.btn_default)
            btn.setTextColor(Color.BLACK)
        }
        refreshProSummaries?.invoke()
    }

    private var horizonDownloadBtn: Button? = null

    // En imperial las velocidades "8 km/h" del texto pasan a mph (Units.localize no convierte km/h)
    private fun localizeSpeeds(text: String): String {
        if (!Units.imperial(this)) return text
        return Regex("(\\d+(?:[.,]\\d+)?)\\s?km/h").replace(text) { m ->
            val v = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@replace m.value
            Units.speed(this, v).replace(".0 mph", " mph")
        }
    }

    private var storagePrompted = false

    override fun onResume() {
        super.onResume()
        refreshHorizonStatus()
        if (!storagePrompted && !hasMapAccess()) {
            storagePrompted = true
            android.widget.Toast.makeText(this, getString(R.string.map_access_needed), android.widget.Toast.LENGTH_LONG).show()
            requestMapStorageAccess()
        }
    }

    private fun hasMapAccess(): Boolean =
        checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED &&
        checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 77) recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = AppPreferences.getInstance(this)
        PanelTheme.init(this, prefs.panelTheme)
        setTheme(if (PanelTheme.isLight) R.style.Theme_ALTGRAPH_Panel_Light else R.style.Theme_ALTGRAPH_Panel_Dark)
        super.onCreate(savedInstanceState)
        // Ganchos de prueba por adb: solo en builds de depuración (en release se ignoran)
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            intent?.getStringExtra("terrain_index_url")?.let { prefs.terrainIndexUrl = it }
            intent?.getStringExtra("terrain_install")?.let { id ->
                Thread {
                    val tp = TerrainPacks(this)
                    val p = try { tp.fetchIndex().firstOrNull { it.id == id } } catch (e: Exception) { null }
                    if (p == null) { android.util.Log.i("TerrainTest", "provincia $id no encontrada en el índice"); return@Thread }
                    val t0 = System.currentTimeMillis()
                    val ok = tp.install(p) { }
                    val (n, b) = ElevationManager.getInstance(this).dem5Summary()
                    android.util.Log.i("TerrainTest", "install=$ok tiles=$n MB=${b / 1048576} ms=${System.currentTimeMillis() - t0} installed=${tp.installedIds()}")
                }.start()
            }
            intent?.getStringExtra("terrain_probe")?.let { first ->
                val all = listOfNotNull(first, intent?.getStringExtra("terrain_probe2"), intent?.getStringExtra("terrain_probe3"))
                Thread {
                    val em = ElevationManager.getInstance(this)
                    all.forEach { pair ->
                        val c = pair.split(',').mapNotNull { it.trim().toDoubleOrNull() }
                        if (c.size == 2) {
                            val v = em.getElevation(c[0], c[1])
                            android.util.Log.i("TerrainTest", "probe ${c[0]},${c[1]} = ${v?.let { "%.1f".format(it) }} src=${em.lastSource}")
                        }
                    }
                }.start()
            }
            intent?.getIntExtra("terrain_clean_days", -1)?.takeIf { it > 0 }?.let { d ->
                Thread {
                    val em = ElevationManager.getInstance(this)
                    val before = em.heldSummary().first
                    val freed = em.cleanUnused(d)
                    android.util.Log.i("TerrainTest", "clean days=$d freedMB=${freed / 1048576} hgtBefore=$before hgtAfter=${em.heldSummary().first}")
                }.start()
            }
            intent?.getStringExtra("terrain_delete")?.let { id ->
                Thread {
                    val tp = TerrainPacks(this)
                    tp.delete(id)
                    val (n, b) = ElevationManager.getInstance(this).dem5Summary()
                    android.util.Log.i("TerrainTest", "delete $id tiles=$n MB=${b / 1048576} installed=${tp.installedIds()}")
                }.start()
            }
        }
        if (intent?.getBooleanExtra("horizon_replay", false) == true) {
            intent?.getIntExtra("junction_mode", -1)?.takeIf { it >= 0 }?.let { prefs.horizonJunctionMode = it }
            val liveFrom = intent?.getIntExtra("live_from", -1) ?: -1
            if (liveFrom >= 0) {
                val liveTo = intent?.getIntExtra("live_to", liveFrom + 900) ?: (liveFrom + 900)
                Thread { try { RoadHorizonReplay.runLive(this, liveFrom, liveTo) } catch (e: Exception) { android.util.Log.e("ReplayLive", "error", e) } }.start()
            }
            val tag = "mode=${prefs.horizonJunctionMode}"
            Thread { try { android.util.Log.i("RoadHorizonReplay", tag + "\n" + (RoadHorizonReplay.run(this) ?: "no gpx")) } catch (e: Exception) { android.util.Log.e("RoadHorizonReplay", "error", e) } }.start()
        }

        FontHelper.init(this)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(PanelTheme.colors.bg)
            isFillViewport = true
        }

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(20, 20, 20, 28)
        }

        // 1. Header Card (Logo, Título y Versión)
        val headerDensity = resources.displayMetrics.density
        fun headerDp(value: Int) = (value * headerDensity + 0.5f).toInt()
        val headerCard = createCardContainer()
        headerCard.setPaddingRelative(headerDp(6), headerDp(6), headerDp(50), headerDp(6))
        val logo = ShadowImageView(this).apply {
            setImageResource(R.drawable.altgraph_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(headerDp(64), headerDp(64)).apply {
                marginEnd = headerDp(2)
            }
        }

        val title = TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setSingleLine(true)
            setAutoSizeTextTypeUniformWithConfiguration(12, 24, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val version = TextView(this).apply {
            val versionName = packageManager.getPackageInfo(packageName, 0).versionName
            text = "v$versionName"
            textSize = 12f
            setTextColor(Color.parseColor(if (PanelTheme.isLight) "#805600" else "#E9B949"))
            tag = PanelTheme.KEEP
            gravity = Gravity.CENTER
            setSingleLine(true)
            setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val subtitle = TextView(this).apply {
            text = getString(R.string.title_settings)
            textSize = 12f
            setTextColor(Color.parseColor("#A1A1AA"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        headerCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            addView(logo)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(title)
                addView(version)
                addView(subtitle)
            })
        })

        // 2. Bar de Pestañas Categorizadas (4 Pestañas)
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
        }
        val pinnedTabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        // Contenedores de las 4 Pestañas
        val tabEstiloContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val tab3dContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val tab2dContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val tabVamContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val tabProContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val tabEliteContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val tabContainers = listOf(
            tabEstiloContainer,
            tab3dContainer,
            tab2dContainer,
            tabVamContainer,
            tabProContainer,
            tabEliteContainer
        )

        val tabTitles = listOf(getString(R.string.tab_style), getString(R.string.tab_3d), getString(R.string.tab_2d), getString(R.string.tab_vam), getString(R.string.tab_pro), getString(R.string.tab_elite))
        val tabButtons = mutableListOf<Pair<Int, Button>>()
        val refreshStyleGroupSummaries = mutableListOf<() -> Unit>()
        val refresh3dGroupSummaries = mutableListOf<() -> Unit>()
        val refresh2dGroupSummaries = mutableListOf<() -> Unit>()
        val refreshVamGroupSummaries = mutableListOf<() -> Unit>()
        val refreshProGroupSummaries = mutableListOf<() -> Unit>()
        val refreshEliteGroupSummaries = mutableListOf<() -> Unit>()

        fun selectTab(activeIdx: Int) {
            if (activeIdx == 0) refreshStyleGroupSummaries.forEach { it() }
            if (activeIdx == 1) refresh3dGroupSummaries.forEach { it() }
            if (activeIdx == 2) refresh2dGroupSummaries.forEach { it() }
            if (activeIdx == 3) refreshVamGroupSummaries.forEach { it() }
            if (activeIdx == 4) refreshProGroupSummaries.forEach { it() }
            if (activeIdx == 5) refreshEliteGroupSummaries.forEach { it() }
            tabContainers.forEachIndexed { idx, container ->
                container.visibility = if (idx == activeIdx) View.VISIBLE else View.GONE
            }
            tabButtons.forEach { (idx, btn) ->
                val pc = PanelTheme.colors
                if (idx == activeIdx) {
                    btn.setTextColor(pc.onAccent)
                    btn.background = GradientDrawable().apply {
                        setColor(pc.accent)
                        cornerRadius = 18f
                    }
                } else {
                    btn.setTextColor(pc.onChip)
                    btn.background = GradientDrawable().apply {
                        setColor(pc.chip)
                        cornerRadius = 18f
                    }
                }
            }
        }

        listOf(tabBar, pinnedTabBar).forEach { bar ->
            tabTitles.forEachIndexed { idx, titleStr ->
                val btn = FitButton(this, maxSp = 11f, minSp = 8f, maxLines = 1, stackWhenTight = false).apply {
                    text = titleStr
                    textSize = 10f
                    typeface = Typeface.DEFAULT_BOLD
                    // Mismo tamaño en todas las pestañas, en una sola línea y sin ancho mínimo que recorte la palabra
                    tag = PanelTheme.KEEP
                    maxLines = 1
                    minWidth = 0
                    minimumWidth = 0
                    setPadding(4, 12, 4, 12)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f).apply {
                        leftMargin = 3
                        rightMargin = 3
                    }
                    setOnClickListener { selectTab(idx) }
                }
                tabButtons.add(idx to btn)
                if (idx == tabTitles.lastIndex) {
                    // Pestaña premium: corona dorada en la esquina superior derecha
                    val density = resources.displayMetrics.density
                    val crownSize = (14 * density).toInt()
                    val crownInset = (3 * density).toInt()
                    val frame = FrameLayout(this).apply { layoutParams = btn.layoutParams }
                    btn.layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    )
                    frame.addView(btn)
                    frame.addView(ImageView(this).apply {
                        setImageResource(R.drawable.ic_crown)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        // El botón tiene elevación propia; sin esto la corona queda dibujada por debajo
                        elevation = 12 * density
                        layoutParams = FrameLayout.LayoutParams(crownSize, crownSize, Gravity.TOP or Gravity.END).apply {
                            topMargin = crownInset
                            rightMargin = crownInset
                        }
                    })
                    bar.addView(frame)
                } else {
                    bar.addView(btn)
                }
            }
        }

        // ==========================================
        // PESTAÑA 1: ESTILO Y APARIENCIA
        // ==========================================

        // Opción: Modelo de Altimetría (Selector de las 5 Vistas Revolucionarias)
        val styleCard = createCardContainer()
        val styleLabel = createSectionLabel(getString(R.string.label_vista_global))
        val initialStyle = prefs.altimetriaStyle
        val styleValueText = createValueText(getString(initialStyle.titleRes))
        val styleDescText = TextView(this).apply {
            text = getString(initialStyle.descRes)
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(8, 0, 8, 12)
        }

        val styleOptions = AltimetriaStyle.entries

        val styleSpinner = Spinner(this).apply {
            val adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, styleOptions.map { getString(it.titleRes) })
            this.adapter = adapter
            setSelection(styleOptions.indexOf(initialStyle))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val selected = styleOptions[position]
                    val changed = selected != prefs.altimetriaStyle
                    prefs.altimetriaStyle = selected
                    styleValueText.text = getString(selected.titleRes)
                    styleDescText.text = getString(selected.descRes)
                    if (changed) Toast.makeText(this@MainActivity, getString(R.string.toast_vista, getString(selected.titleRes)), Toast.LENGTH_SHORT).show()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 8
                bottomMargin = 8
            }
        }

        styleCard.addView(styleLabel)
        styleCard.addView(styleValueText)
        styleCard.addView(styleDescText)
        styleCard.addView(styleSpinner)

        val roadAheadShadingCard = createCardContainer()
        roadAheadShadingCard.addView(Switch(this).apply {
            text = getString(R.string.test_road_ahead_style_shading)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.roadAheadStyleShading
            setOnCheckedChangeListener { _, isChecked -> prefs.roadAheadStyleShading = isChecked }
        })
        roadAheadShadingCard.addView(TextView(this).apply {
            text = getString(R.string.test_road_ahead_style_shading_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })

        val colorSchemeCard = createCardContainer()
        colorSchemeCard.addView(createSectionLabel(getString(R.string.test_profile_color_scheme)))
        val colorSchemes = ProfileColorScheme.entries
        val colorSchemeNames = listOf("Altgraph", "WAHOO")
        colorSchemeCard.addView(Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, colorSchemeNames)
            setSelection(colorSchemes.indexOf(prefs.profileColorScheme))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    prefs.profileColorScheme = colorSchemes[position]
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        })

        // Opción: Modelo de Altimetría (Visor de Puertos)
        val climbStyleCard = createCardContainer()
        val climbStyleLabel = createSectionLabel(getString(R.string.label_vista_puertos))
        val climbInitialStyle = prefs.climbAltimetriaStyle
        val climbStyleValueText = createValueText(getString(climbInitialStyle.titleRes))
        val climbStyleDescText = TextView(this).apply {
            text = getString(climbInitialStyle.descRes)
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(8, 0, 8, 12)
        }

        val climbStyleSpinner = Spinner(this).apply {
            val adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, styleOptions.map { getString(it.titleRes) })
            this.adapter = adapter
            setSelection(styleOptions.indexOf(climbInitialStyle))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val selected = styleOptions[position]
                    val changed = selected != prefs.climbAltimetriaStyle
                    prefs.climbAltimetriaStyle = selected
                    climbStyleValueText.text = getString(selected.titleRes)
                    climbStyleDescText.text = getString(selected.descRes)
                    if (changed) Toast.makeText(this@MainActivity, getString(R.string.toast_visor_puertos, getString(selected.titleRes)), Toast.LENGTH_SHORT).show()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 8
                bottomMargin = 8
            }
        }

        climbStyleCard.addView(climbStyleLabel)
        climbStyleCard.addView(climbStyleValueText)
        climbStyleCard.addView(climbStyleDescText)
        climbStyleCard.addView(climbStyleSpinner)

        // Opción: Tipografía (Dropdown Spinner)
        val fontCard = createCardContainer()
        val fontLabel = createSectionLabel(getString(R.string.setting_font_family))
        val currentFontOpt = FontHelper.options.find { it.key == prefs.fontFamilyKey } ?: FontHelper.options[0]
        val fontValueText = createValueText(currentFontOpt.getLocalizedLabel())

        val fontSpinner = Spinner(this).apply {
            val adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                FontHelper.options.map { it.getLocalizedLabel() }
            )
            setAdapter(adapter)

            val selectedIndex = FontHelper.options.indexOfFirst { it.key == prefs.fontFamilyKey }
            if (selectedIndex >= 0) setSelection(selectedIndex)

            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val opt = FontHelper.options[position]
                    prefs.fontFamilyKey = opt.key
                    fontValueText.text = opt.getLocalizedLabel()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 4
                bottomMargin = 4
            }
        }

        fontCard.addView(fontLabel)
        fontCard.addView(fontValueText)
        fontCard.addView(fontSpinner)

        // Opción: Girar 90° Modo Apaisado
        val rotate90Card = createCardContainer()
        val switchRotate90 = Switch(this).apply {
            text = getString(R.string.setting_rotate_90_cw) + getString(R.string.suffix_global)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.rotate90Clockwise
            setOnCheckedChangeListener { _, isChecked ->
                prefs.rotate90Clockwise = isChecked
            }
        }
        rotate90Card.addView(switchRotate90)

        // Opción: fondo blanco en las gráficas 3D (colores intensificados por filtro en la vista)
        val lightBgCard = createCardContainer()
        lightBgCard.addView(Switch(this).apply {
            text = getString(R.string.setting_chart_light_bg)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.chartLightBackground
            setOnCheckedChangeListener { _, isChecked -> prefs.chartLightBackground = isChecked }
        })
        lightBgCard.addView(TextView(this).apply {
            text = getString(R.string.setting_chart_light_bg_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })
        val lightStyleKeys = listOf("classic", "poster")
        lightBgCard.addView(TextView(this).apply {
            text = getString(R.string.setting_chart_light_style)
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, 8, 0, 0)
        })
        lightBgCard.addView(Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(getString(R.string.setting_chart_light_style_classic), getString(R.string.setting_chart_light_style_poster))
            )
            setSelection(lightStyleKeys.indexOf(prefs.chartLightStyle).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    prefs.chartLightStyle = lightStyleKeys[position]
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        })

        val density = resources.displayMetrics.density
        fun fittingDp(value: Int) = (value * density + 0.5f).toInt()
        val fitAxisCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(fittingDp(4), 0, fittingDp(4), fittingDp(8))
        }
        fun fittingDivider() = View(this).apply {
            setBackgroundColor(Color.parseColor(if (PanelTheme.isLight) "#B9D7C6" else "#3B6253"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, fittingDp(1).coerceAtLeast(1)).apply {
                topMargin = fittingDp(10)
                bottomMargin = fittingDp(4)
            }
        }
        val fittingOptions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (prefs.chartFitAxis) View.VISIBLE else View.GONE
        }
        val manualFitOptions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (prefs.fitAxisMode == FitAxisMode.MANUAL) View.VISIBLE else View.GONE
        }
        val automaticFitDescription = TextView(this).apply {
            text = getString(R.string.test_fitting_automatic_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
            visibility = if (prefs.fitAxisMode == FitAxisMode.AUTOMATIC) View.VISIBLE else View.GONE
        }
        fitAxisCard.addView(Switch(this).apply {
            text = getString(R.string.test_vertical_fitting)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.chartFitAxis
            setOnCheckedChangeListener { _, isChecked ->
                prefs.chartFitAxis = isChecked
                fittingOptions.visibility = if (isChecked) View.VISIBLE else View.GONE
            }
        })
        fitAxisCard.addView(TextView(this).apply {
            text = getString(R.string.test_fit_axis_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })
        fittingOptions.addView(TextView(this).apply {
            text = getString(R.string.test_fitting_mode)
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 0)
        })
        fittingOptions.addView(Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf(getString(R.string.test_fitting_manual), getString(R.string.test_fitting_automatic)))
            setSelection(prefs.fitAxisMode.ordinal)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val mode = FitAxisMode.entries[position]
                    if (mode != prefs.fitAxisMode) prefs.fitAxisMode = mode
                    manualFitOptions.visibility = if (mode == FitAxisMode.MANUAL) View.VISIBLE else View.GONE
                    automaticFitDescription.visibility = if (mode == FitAxisMode.AUTOMATIC) View.VISIBLE else View.GONE
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        })
        fittingOptions.addView(automaticFitDescription)
        manualFitOptions.addView(TextView(this).apply {
            text = getString(R.string.test_axis_preset)
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 0)
        })
        manualFitOptions.addView(TextView(this).apply {
            text = getString(R.string.test_axis_preset_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })
        val axisPresets = FitAxisPreset.values()
        val axisLabels = listOf(
            R.string.test_axis_preset_detail_most,
            R.string.test_axis_preset_detail_more,
            R.string.test_axis_preset_road_ahead,
            R.string.test_axis_preset_gentler,
            R.string.test_axis_preset_flatter
        ).map { getString(it) }
        manualFitOptions.addView(Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, axisLabels)
            setSelection(prefs.fitAxisPreset.ordinal)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (axisPresets[position] != prefs.fitAxisPreset) prefs.fitAxisPreset = axisPresets[position]
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        })
        fittingOptions.addView(Switch(this).apply {
            text = getString(R.string.setting_show_exaggeration_tag)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showExaggerationTag
            setOnCheckedChangeListener { _, isChecked -> prefs.showExaggerationTag = isChecked }
        })
        val exValues = listOf(5, 8, 10, 15, 20, 25, 30, 40)
        val exLabels = listOf(
            R.string.test_relief_least,
            R.string.test_relief_much_less,
            R.string.test_relief_less,
            R.string.test_relief_normal,
            R.string.test_relief_more,
            R.string.test_relief_much_more,
            R.string.test_relief_even_more,
            R.string.test_relief_most
        ).map { getString(it) }
        manualFitOptions.addView(TextView(this).apply {
            text = getString(R.string.test_climb_exaggeration)
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 0)
        })
        manualFitOptions.addView(Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, exLabels)
            setSelection(exValues.indexOf(exValues.minByOrNull { Math.abs(it - prefs.chartExaggeration) } ?: 15).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    (v as? TextView)?.setTextColor(Color.parseColor("#4CAF50"))
                    if (exValues[pos] != prefs.chartExaggeration) prefs.chartExaggeration = exValues[pos]
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        })
        manualFitOptions.addView(TextView(this).apply {
            text = getString(R.string.test_exaggeration_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })
        fittingOptions.addView(manualFitOptions)
        fitAxisCard.addView(fittingOptions)
        fitAxisCard.addView(fittingDivider())
        fitAxisCard.addView(Switch(this).apply {
            text = getString(R.string.test_faster_turn_detection)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.fasterTurnDetection
            setPadding(0, 12, 0, 0)
            setOnCheckedChangeListener { _, isChecked -> prefs.fasterTurnDetection = isChecked }
        })
        fitAxisCard.addView(TextView(this).apply {
            text = getString(R.string.test_faster_turn_detection_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })
        fitAxisCard.addView(fittingDivider())
        fitAxisCard.addView(Switch(this).apply {
            text = getString(R.string.test_horizon_road_markers)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.horizonRoadMarkers
            setPadding(0, 12, 0, 0)
            setOnCheckedChangeListener { _, isChecked -> prefs.horizonRoadMarkers = isChecked }
        })
        fitAxisCard.addView(TextView(this).apply {
            text = getString(R.string.test_horizon_road_markers_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })
        val climbRotate90Card = createCardContainer()
        val climbSwitchRotate90 = Switch(this).apply {
            text = getString(R.string.setting_rotate_90_cw) + getString(R.string.suffix_puertos)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.climbRotate90Clockwise
            setOnCheckedChangeListener { _, isChecked ->
                prefs.climbRotate90Clockwise = isChecked
            }
        }
        climbRotate90Card.addView(climbSwitchRotate90)

        // Opción: Mostrar Nombre del Puerto en el Visor
        val climbNameCard = createCardContainer()
        val climbSwitchName = Switch(this).apply {
            text = getString(R.string.setting_show_climb_name_title)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showClimbNameInViewer
            setOnCheckedChangeListener { _, isChecked ->
                prefs.showClimbNameInViewer = isChecked
            }
        }
        val climbNameDesc = TextView(this).apply {
            text = getString(R.string.setting_show_climb_name_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 0)
        }
        climbNameCard.addView(climbSwitchName)
        climbNameCard.addView(climbNameDesc)

        // Opción: Controles de zoom arriba en el Visor de Puertos
        val climbZoomTopCard = createCardContainer()
        val climbSwitchZoomTop = Switch(this).apply {
            text = getString(R.string.setting_climb_zoom_top_title)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.climbViewerZoomAtTop
            setOnCheckedChangeListener { _, isChecked ->
                prefs.climbViewerZoomAtTop = isChecked
            }
        }
        val climbZoomTopDesc = TextView(this).apply {
            text = getString(R.string.setting_climb_zoom_top_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 0)
        }
        climbZoomTopCard.addView(climbSwitchZoomTop)
        climbZoomTopCard.addView(climbZoomTopDesc)

        // Opción: Tamaño de Letra 3D
        val font3dCard = createCardContainer()
        val font3dLabel = createSectionLabel(getString(R.string.setting_font_size_3d))
        val fontScales = listOf(1.0f to getString(R.string.font_normal), 1.25f to getString(R.string.font_large), 1.5f to getString(R.string.font_xl), 2.0f to getString(R.string.font_xxl))
        val currentFontLabel = fontScales.find { it.first == prefs.fontSize3dScale }?.second ?: getString(R.string.font_normal)
        val font3dValueText = createValueText(currentFontLabel)
        val font3dRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val fontButtons = mutableListOf<Button>()
        fontScales.forEach { (scale, labelStr) ->
            val btn = createSegmentButton(labelStr, prefs.fontSize3dScale == scale) {
                prefs.fontSize3dScale = scale
                font3dValueText.text = labelStr
                updateSegmentActiveStates(fontButtons, fontScales.indexOfFirst { it.first == scale })
            }
            fontButtons.add(btn)
            font3dRow.addView(btn)
        }

        font3dCard.addView(font3dLabel)
        font3dCard.addView(font3dValueText)
        font3dCard.addView(font3dRow)

        // Opción: Controles de Zoom Táctil
        val showZoomCard = createCardContainer()
        val switchShowZoom = Switch(this).apply {
            text = getString(R.string.setting_show_3d_zoom)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.show3dZoomControls
            setOnCheckedChangeListener { _, isChecked ->
                prefs.show3dZoomControls = isChecked
            }
        }
        showZoomCard.addView(switchShowZoom)

        // Perfil plano 2D: quita la profundidad isométrica ("aspecto caja") del gráfico
        val flatProfileCard = createCardContainer()
        flatProfileCard.addView(Switch(this).apply {
            text = getString(R.string.setting_flat_profile)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.flatProfile3d
            setOnCheckedChangeListener { _, isChecked -> prefs.flatProfile3d = isChecked }
        })
        flatProfileCard.addView(TextView(this).apply {
            text = getString(R.string.setting_flat_profile_desc); textSize = 12f; setTextColor(Color.LTGRAY); setPadding(0, 4, 0, 4)
        })
        flatProfileCard.addView(Switch(this).apply {
            text = getString(R.string.setting_block_lines)
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 0)
            isChecked = prefs.showBlockLines3d
            setOnCheckedChangeListener { _, isChecked -> prefs.showBlockLines3d = isChecked }
        })
        flatProfileCard.addView(TextView(this).apply {
            text = getString(R.string.setting_block_lines_desc); textSize = 12f; setTextColor(Color.LTGRAY); setPadding(0, 4, 0, 4)
        })
        flatProfileCard.addView(Switch(this).apply {
            text = getString(R.string.setting_cota_lines)
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 0)
            isChecked = prefs.showCotaLines3d
            setOnCheckedChangeListener { _, isChecked -> prefs.showCotaLines3d = isChecked }
        })
        flatProfileCard.addView(TextView(this).apply {
            text = getString(R.string.setting_cota_lines_desc); textSize = 12f; setTextColor(Color.LTGRAY); setPadding(0, 4, 0, 4)
        })

        // Zoom según la velocidad: solo Ruta Global (con ruta precargada); el Horizonte Táctico usa su distancia fija
        val speedZoomCard = createCardContainer()
        speedZoomCard.addView(Switch(this).apply {
            text = getString(R.string.horizon_speed_zoom)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.speedZoomEnabled
            setOnCheckedChangeListener { _, isChecked -> prefs.speedZoomEnabled = isChecked }
        })
        speedZoomCard.addView(TextView(this).apply {
            text = localizeSpeeds(Units.localize(this@MainActivity, getString(R.string.horizon_speed_zoom_desc))); textSize = 12f; setTextColor(Color.LTGRAY); setPadding(0, 4, 0, 4)
        })

        // Botones de zoom del Visor de Puertos
        val showClimbZoomCard = createCardContainer()
        showClimbZoomCard.addView(Switch(this).apply {
            text = getString(R.string.setting_show_climb_zoom)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showClimbZoomControls
            setOnCheckedChangeListener { _, isChecked -> prefs.showClimbZoomControls = isChecked }
        })

        // Plantillas de ajustes visuales: aplican un conjunto de opciones de una vez (no tocan FTP, peso, licencia ni voz)
        val presetsCard = createCardContainer()
        presetsCard.addView(createSectionLabel(getString(R.string.setting_presets_title)))
        presetsCard.addView(TextView(this).apply {
            text = getString(R.string.setting_presets_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, 8)
        })
        fun applyPreset(key: String, label: String) {
            prefs.applyVisualPreset(key)
            android.widget.Toast.makeText(this, getString(R.string.preset_applied, label), android.widget.Toast.LENGTH_SHORT).show()
            recreate()
        }
        // La plantilla aplicada queda marcada mientras no se retoque ningún ajuste visual
        val activePreset = prefs.activeVisualPreset
        fun presetRow(vararg items: Pair<String, Int>) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            for ((key, labelRes) in items) {
                val label = getString(labelRes)
                addView(createSegmentButton(label, key == activePreset) { applyPreset(key, label) })
            }
        }
        presetsCard.addView(presetRow(AppPreferences.PRESET_MOUNTAIN to R.string.preset_mountain, AppPreferences.PRESET_FLAT_GRAVEL to R.string.preset_flat_gravel))
        presetsCard.addView(presetRow(AppPreferences.PRESET_RACE to R.string.preset_race, AppPreferences.PRESET_CLEAN to R.string.preset_clean))
        presetsCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            addView(createActionButton(getString(R.string.preset_reset)) {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setMessage(getString(R.string.preset_reset_confirm))
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        prefs.resetVisualDefaults()
                        android.widget.Toast.makeText(this@MainActivity, getString(R.string.preset_reset_done), android.widget.Toast.LENGTH_SHORT).show()
                        recreate()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            })
        })
        // Unidades de las gráficas: métricas o imperiales
        val unitsCard = createCardContainer()
        unitsCard.addView(createSectionLabel(getString(R.string.setting_units_title)))
        val unitBtns = mutableListOf<Button>()
        val unitsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        listOf(false to R.string.units_metric, true to R.string.units_imperial).forEachIndexed { idx, (imperial, labelRes) ->
            val btn = createSegmentButton(getString(labelRes), prefs.useImperialUnits == imperial) {
                prefs.useImperialUnits = imperial
                updateSegmentActiveStates(unitBtns, idx)
                recreate() // el panel reconstruye todos sus textos de distancia en la unidad elegida
            }
            unitBtns.add(btn)
            unitsRow.addView(btn)
        }
        unitsCard.addView(unitsRow)
        unitsCard.addView(TextView(this).apply {
            text = getString(R.string.setting_units_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })
        val climbDifficultyCard = createCardContainer()
        climbDifficultyCard.addView(Switch(this).apply {
            text = getString(R.string.setting_climb_difficulty)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showClimbDifficulty
            setOnCheckedChangeListener { _, isChecked -> prefs.showClimbDifficulty = isChecked }
        })
        climbDifficultyCard.addView(TextView(this).apply {
            text = getString(R.string.setting_climb_difficulty_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })

        // ==========================================
        // PESTAÑA 2: ALTIMETRÍA 3D
        // ==========================================

        fun formatLookaheadText(meters: Int): String {
            return if (Units.imperial(this)) {
                Units.distImperial(meters.toDouble(), 2)
            } else if (meters < 1000) {
                "$meters m"
            } else {
                "${meters / 1000} km"
            }
        }

        // Opción: Anticipación 3D
        val lookaheadCard = createCardContainer()
        val lookaheadLabel = createSectionLabel(getString(R.string.setting_lookahead_meters_3d))
        val lookaheadValueText = createValueText(formatLookaheadText(prefs.lookaheadMeters3d))
        val lookaheadRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val lookaheadMinusBtn = createActionButton(getString(R.string.btn_reduce)) {
            val curr = prefs.lookaheadMeters3d
            val nextVal = when {
                curr > 150000 -> 150000
                curr > 100000 -> 100000
                curr > 50000 -> 50000
                curr > 20000 -> 20000
                curr > 10000 -> 10000
                curr > 5000 -> 5000
                curr > 2000 -> 2000
                curr > 1000 -> 1000
                curr == 1000 -> 500
                curr > 200 -> curr - 50
                else -> 200
            }
            prefs.lookaheadMeters3d = nextVal
            lookaheadValueText.text = formatLookaheadText(nextVal)
        }

        val lookaheadPlusBtn = createActionButton(getString(R.string.btn_increase)) {
            val curr = prefs.lookaheadMeters3d
            val nextVal = when {
                curr < 500 -> curr + 50
                curr == 500 -> 1000
                curr < 2000 -> 2000
                curr < 5000 -> 5000
                curr < 10000 -> 10000
                curr < 20000 -> 20000
                curr < 50000 -> 50000
                curr < 100000 -> 100000
                curr < 150000 -> 150000
                curr < 200000 -> 200000
                else -> 200000
            }
            prefs.lookaheadMeters3d = nextVal
            lookaheadValueText.text = formatLookaheadText(nextVal)
        }

        lookaheadRow.addView(lookaheadMinusBtn)
        lookaheadRow.addView(lookaheadPlusBtn)

        lookaheadCard.addView(lookaheadLabel)
        lookaheadCard.addView(lookaheadValueText)
        lookaheadCard.addView(lookaheadRow)

        // Opción: Control de Zoom 3D vinculado al Radar / Mapa
        val hwZoomCard = createCardContainer()
        val switchMirrorMap = Switch(this).apply {
            text = getString(R.string.setting_3d_match_radar_zoom)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.match3dToRadarZoom
            setOnCheckedChangeListener { _, isChecked ->
                prefs.match3dToRadarZoom = isChecked
                // Con el zoom ligado al radar los botones no sirven: se ocultan y su ajuste desaparece del panel
                showZoomCard.visibility = if (isChecked) View.GONE else View.VISIBLE
            }
        }
        showZoomCard.visibility = if (prefs.match3dToRadarZoom) View.GONE else View.VISIBLE
        val mirrorMapDesc = TextView(this).apply {
            text = getString(R.string.setting_3d_match_radar_zoom_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        }
        hwZoomCard.addView(switchMirrorMap)
        hwZoomCard.addView(mirrorMapDesc)

        // Opción: Mostrar Cotas en 3D
        val showCotasCard = createCardContainer()
        val switchShowCotas = Switch(this).apply {
            text = getString(R.string.setting_show_3d_cotas)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.show3dCotas
            setOnCheckedChangeListener { _, isChecked ->
                prefs.show3dCotas = isChecked
            }
        }
        showCotasCard.addView(switchShowCotas)

        // Opción: Mostrar Rampas Duras
        val showRampsCard = createCardContainer()
        val switchShowRamps = Switch(this).apply {
            text = getString(R.string.setting_show_3d_ramps)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.show3dRamps
            setOnCheckedChangeListener { _, isChecked ->
                prefs.show3dRamps = isChecked
            }
        }
        showRampsCard.addView(switchShowRamps)

        // Opción: Pendiente Mínima de Rampa
        val rampMinCard = createCardContainer()
        val rampMinLabel = createSectionLabel(getString(R.string.setting_ramp_min_slope))
        val rampMinValueText = createValueText("${prefs.rampMinSlopePct.toInt()}%")
        val rampMinRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val rampMinMinusBtn = createActionButton(getString(R.string.btn_reduce_1_pct)) {
            if (prefs.rampMinSlopePct > 5.0) {
                prefs.rampMinSlopePct -= 1.0
                rampMinValueText.text = "${prefs.rampMinSlopePct.toInt()}%"
            }
        }

        val rampMinPlusBtn = createActionButton(getString(R.string.btn_increase_1_pct)) {
            if (prefs.rampMinSlopePct < prefs.rampMaxSlopePct - 1.0) {
                prefs.rampMinSlopePct += 1.0
                rampMinValueText.text = "${prefs.rampMinSlopePct.toInt()}%"
            }
        }

        rampMinRow.addView(rampMinMinusBtn)
        rampMinRow.addView(rampMinPlusBtn)

        rampMinCard.addView(rampMinLabel)
        rampMinCard.addView(rampMinValueText)
        rampMinCard.addView(rampMinRow)

        // Opción: Pendiente Máxima de Rampa
        val rampMaxCard = createCardContainer()
        val rampMaxLabel = createSectionLabel(getString(R.string.setting_ramp_max_slope))
        val rampMaxValueText = createValueText("${prefs.rampMaxSlopePct.toInt()}%")
        val rampMaxRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val rampMaxMinusBtn = createActionButton(getString(R.string.btn_reduce_1_pct)) {
            if (prefs.rampMaxSlopePct > prefs.rampMinSlopePct + 1.0) {
                prefs.rampMaxSlopePct -= 1.0
                rampMaxValueText.text = "${prefs.rampMaxSlopePct.toInt()}%"
            }
        }

        val rampMaxPlusBtn = createActionButton(getString(R.string.btn_increase_1_pct)) {
            if (prefs.rampMaxSlopePct < 30.0) {
                prefs.rampMaxSlopePct += 1.0
                rampMaxValueText.text = "${prefs.rampMaxSlopePct.toInt()}%"
            }
        }

        rampMaxRow.addView(rampMaxMinusBtn)
        rampMaxRow.addView(rampMaxPlusBtn)

        rampMaxCard.addView(rampMaxLabel)
        rampMaxCard.addView(rampMaxValueText)
        rampMaxCard.addView(rampMaxRow)
        
        // Opción: Mostrar Curvas de Herradura
        val showHairpinsCard = createCardContainer()
        val switchShowHairpins = Switch(this).apply {
            text = getString(R.string.setting_show_hairpins)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showHairpins
            setOnCheckedChangeListener { _, isChecked ->
                prefs.showHairpins = isChecked
            }
        }
        showHairpinsCard.addView(switchShowHairpins)
        
        fun expandableDetails(title: String, content: LinearLayout): LinearLayout {
            content.visibility = View.GONE
            val label = TextView(this).apply {
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(PanelTheme.colors.accent)
                setPadding(0, fittingDp(10), 0, fittingDp(10))
                isFocusable = true
            }
            fun updateLabel() {
                val expanded = content.visibility == View.VISIBLE
                label.text = "$title  ${if (expanded) "▼" else "▶"}"
                label.contentDescription = getString(
                    if (expanded) R.string.settings_expanded else R.string.settings_collapsed, title
                )
            }
            label.setOnClickListener {
                content.visibility = if (content.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                updateLabel()
            }
            updateLabel()
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(label)
                addView(content)
            }
        }

        // Opción: Puntos de interés. El interruptor y la lista plegable son independientes.
        val poiFilterCard = createCardContainer()
        val poiTypesList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val poiTypesSection = expandableDetails(getString(R.string.setting_poi_filter), poiTypesList).apply {
            visibility = if (prefs.showPois) View.VISIBLE else View.GONE
        }
        val switchPois = Switch(this).apply {
            text = getString(R.string.setting_poi_enabled)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showPois
            setOnCheckedChangeListener { _, isChecked ->
                prefs.showPois = isChecked
                poiTypesSection.visibility = if (isChecked) View.VISIBLE else View.GONE
            }
        }
        for ((typeKey, labelRes) in PoiTypes.all) {
            poiTypesList.addView(CheckBox(this).apply {
                text = getString(labelRes)
                textSize = 14f
                setTextColor(Color.WHITE)
                isChecked = typeKey in prefs.poiTypesEnabled
                setOnCheckedChangeListener { _, isChecked ->
                    prefs.poiTypesEnabled = if (isChecked) prefs.poiTypesEnabled + typeKey else prefs.poiTypesEnabled - typeKey
                }
                setPadding(0, 4, 0, 4)
            })
        }
        poiFilterCard.addView(switchPois)
        poiFilterCard.addView(poiTypesSection)

        // Opción: Método de Cálculo Topográfico
        val topographicCard = createCardContainer()
        val switchTopographic = Switch(this).apply {
            text = getString(R.string.setting_use_topographic)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.useTopographicCalculation
            setOnCheckedChangeListener { _, isChecked ->
                prefs.useTopographicCalculation = isChecked
            }
        }
        topographicCard.addView(switchTopographic)

        // Opción: Mostrar pendientes (actual, media y máxima) en el encabezado 3D
        val showHeaderStatsCard = createCardContainer()
        val switchShowHeaderStats = Switch(this).apply {
            text = getString(R.string.setting_show_3d_header_stats)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.show3dHeaderStats
            setOnCheckedChangeListener { _, isChecked ->
                prefs.show3dHeaderStats = isChecked
            }
        }
        showHeaderStatsCard.addView(switchShowHeaderStats)
        val headerFieldList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        showHeaderStatsCard.addView(expandableDetails(getString(R.string.setting_header_stats_metrics), headerFieldList))
        val headerStatLabels = listOf(
            getString(R.string.hdr_none),
            getString(R.string.label_current_gradient),
            getString(R.string.label_avg_gradient_tramo),
            getString(R.string.label_max_gradient_tramo),
            getString(R.string.setting_header_stat_route),
            getString(R.string.setting_header_stat_left),
            getString(R.string.setting_header_stat_dist),
            getString(R.string.hdr_asc_total),
            getString(R.string.hdr_asc_left),
            getString(R.string.hdr_elev),
            getString(R.string.hdr_top_dist),
            getString(R.string.hdr_top_elev),
            getString(R.string.hdr_next_dist),
            getString(R.string.hdr_next_len),
            getString(R.string.hdr_next_gain),
            getString(R.string.hdr_next_grade),
            getString(R.string.hdr_resupply),
            getString(R.string.hdr_eta),
            getString(R.string.hdr_pace),
            getString(R.string.hdr_karoo_ascent),
            getString(R.string.hdr_karoo_grade),
            getString(R.string.hdr_normalized_power),
            getString(R.string.hdr_karoo_elevation),
            getString(R.string.hdr_karoo_speed),
            getString(R.string.hdr_karoo_distance),
            getString(R.string.hdr_karoo_power_weight),
            getString(R.string.hdr_karoo_avg_power)
        )
        val headerStatAccess = listOf(
            Pair({ prefs.headerStat1 }, { v: String -> prefs.headerStat1 = v }),
            Pair({ prefs.headerStat2 }, { v: String -> prefs.headerStat2 = v }),
            Pair({ prefs.headerStat3 }, { v: String -> prefs.headerStat3 = v }),
            Pair({ prefs.headerStat4 }, { v: String -> prefs.headerStat4 = v }),
            Pair({ prefs.headerStat5 }, { v: String -> prefs.headerStat5 = v })
        )
        for ((slotIdx, acc) in headerStatAccess.withIndex()) {
            val (get, set) = acc
            // Los campos 4 y 5 solo se ven con la pantalla en apaisado
            headerFieldList.addView(TextView(this).apply {
                text = getString(if (slotIdx < 3) R.string.setting_header_slot else R.string.setting_header_slot_landscape, slotIdx + 1)
                textSize = 12f
                setTextColor(Color.LTGRAY)
                setPadding(0, 6, 0, 0)
            })
            headerFieldList.addView(Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, headerStatLabels)
                setSelection(AppPreferences.HEADER_STAT_KEYS.indexOf(get()).coerceAtLeast(0))
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                        set(AppPreferences.HEADER_STAT_KEYS[position])
                    }
                    override fun onNothingSelected(parent: AdapterView<*>?) {}
                }
            })
        }

        // Opción: nombre de la ruta en el encabezado 3D
        val showRouteNameCard = createCardContainer()
        showRouteNameCard.addView(Switch(this).apply {
            text = getString(R.string.setting_show_3d_route_name)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.show3dRouteName
            setOnCheckedChangeListener { _, isChecked -> prefs.show3dRouteName = isChecked }
        })

        // Opción: barra de escala lateral junto a las altitudes
        val scaleBarCard = createCardContainer()
        scaleBarCard.addView(Switch(this).apply {
            text = getString(R.string.setting_show_3d_scale_bar)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.show3dScaleBar
            setOnCheckedChangeListener { _, isChecked -> prefs.show3dScaleBar = isChecked }
        })

        scaleBarCard.addView(Switch(this).apply {
            text = getString(R.string.setting_show_climb_scale_bar)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showClimbScaleBar
            setOnCheckedChangeListener { _, isChecked -> prefs.showClimbScaleBar = isChecked }
        })

        // Opción: leyenda de escala de bloques bajo la gráfica 3D
        scaleBarCard.addView(Switch(this).apply {
            text = getString(R.string.setting_show_block_legend)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.show3dBlockLegend
            setOnCheckedChangeListener { _, isChecked -> prefs.show3dBlockLegend = isChecked }
            setPadding(0, 12, 0, 4)
        })
        scaleBarCard.addView(TextView(this).apply {
            text = getString(R.string.setting_show_block_legend_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, 4)
        })

        // Opción: texto de pendiente adaptado al color del bloque (negro sobre amarillo y naranja); va en la tarjeta del estilo de etiqueta
        val adaptTextSwitch = Switch(this).apply {
            text = getString(R.string.setting_adapt_grade_text)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.adaptGradeTextColors
            setOnCheckedChangeListener { _, isChecked -> prefs.adaptGradeTextColors = isChecked }
        }

        // Opción: Mostrar Brujula en Ruta
        val showCompassCard = createCardContainer()
        val switchShowCompass = Switch(this).apply {
            text = getString(R.string.setting_show_route_compass)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showRouteCompass
            setOnCheckedChangeListener { _, isChecked ->
                prefs.showRouteCompass = isChecked
            }
        }
        // Opción: Posición de Flechas de Avance (< / >)
        val panPositionCard = createCardContainer()
        val panPositionLabel = createSectionLabel(getString(R.string.setting_pan_buttons_position_title))
        val panPositionDesc = TextView(this).apply {
            text = getString(R.string.setting_pan_buttons_position_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 8)
        }
        val panPositions = listOf(
            "bottom" to getString(R.string.pan_position_bottom),
            "top" to getString(R.string.pan_position_top),
            "none" to getString(R.string.pan_position_none)
        )
        val currentPanPosLabel = panPositions.find { it.first == prefs.panButtonsPosition }?.second ?: getString(R.string.pan_position_bottom)
        val panPosValueText = createValueText(currentPanPosLabel)
        val panPosRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val panPosButtons = mutableListOf<Button>()
        panPositions.forEach { (posKey, posLabel) ->
            val btn = createSegmentButton(posLabel, prefs.panButtonsPosition == posKey) {
                prefs.panButtonsPosition = posKey
                panPosValueText.text = posLabel
                updateSegmentActiveStates(panPosButtons, panPositions.indexOfFirst { it.first == posKey })
            }
            panPosButtons.add(btn)
            panPosRow.addView(btn)
        }
        panPositionCard.addView(panPositionLabel)
        panPositionCard.addView(panPositionDesc)
        panPositionCard.addView(panPosValueText)
        panPositionCard.addView(panPosRow)

        val beaconCard = createCardContainer()
        beaconCard.addView(createSectionLabel(getString(R.string.setting_beacon_title)))
        beaconCard.addView(TextView(this).apply {
            text = getString(R.string.setting_beacon_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 8)
        })
        beaconCard.addView(Switch(this).apply {
            text = getString(R.string.setting_show_rider_beacon)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showRiderBeacon
            setOnCheckedChangeListener { _, checked -> prefs.showRiderBeacon = checked }
        })
        fun <T> beaconRow(label: String, options: List<Pair<T, String>>, current: T, shared: MutableList<Button> = mutableListOf(), onPick: (T) -> Unit) {
            if (label.isNotEmpty()) beaconCard.addView(createValueText(label))
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            val btns = shared
            val base = btns.size
            options.forEachIndexed { idx, (key, text) ->
                val btn = createSegmentButton(text, key == current) {
                    onPick(key)
                    updateSegmentActiveStates(btns, base + idx)
                }
                btns.add(btn)
                row.addView(btn)
            }
            beaconCard.addView(row)
        }
        beaconRow(getString(R.string.beacon_label_size), listOf(
            "small" to getString(R.string.beacon_size_small),
            "medium" to getString(R.string.beacon_size_medium),
            "large" to getString(R.string.beacon_size_large)
        ), prefs.beaconSize) { prefs.beaconSize = it }
        beaconRow(getString(R.string.beacon_label_shape), listOf(
            "circle" to getString(R.string.beacon_shape_circle),
            "diamond" to getString(R.string.beacon_shape_diamond),
            "arrow" to getString(R.string.beacon_shape_arrow)
        ), prefs.beaconShape) { prefs.beaconShape = it }
        val colorBtns = mutableListOf<Button>()
        beaconRow(getString(R.string.beacon_label_color), listOf(
            0xFF38BDF8.toInt() to getString(R.string.beacon_color_cyan),
            0xFFEF4444.toInt() to getString(R.string.beacon_color_red),
            0xFFFACC15.toInt() to getString(R.string.beacon_color_yellow)
        ), prefs.beaconColor, colorBtns) { prefs.beaconColor = it }
        beaconRow("", listOf(
            0xFF22C55E.toInt() to getString(R.string.beacon_color_green),
            0xFFF97316.toInt() to getString(R.string.beacon_color_orange),
            0xFFFFFFFF.toInt() to getString(R.string.beacon_color_white)
        ), prefs.beaconColor, colorBtns) { prefs.beaconColor = it }

        val gearCard = createCardContainer()
        gearCard.addView(createSectionLabel(getString(R.string.setting_gear_title)))
        gearCard.addView(TextView(this).apply {
            text = getString(R.string.setting_gear_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 8)
        })
        gearCard.addView(Switch(this).apply {
            text = getString(R.string.setting_gear_show)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showGearBadge
            setOnCheckedChangeListener { _, isChecked -> prefs.showGearBadge = isChecked }
        })
        fun gearInput(label: String, current: String, onChange: (String) -> Unit) {
            gearCard.addView(createValueText(label))
            gearCard.addView(EditText(this).apply {
                inputType = android.text.InputType.TYPE_CLASS_TEXT
                // Lista larga de dientes: la letra baja lo justo para que se vea entera en una línea
                tag = PanelTheme.KEEP
                textSize = 14f
                setTextColor(PanelTheme.colors.text)
                setHintTextColor(PanelTheme.colors.hint)
                setText(current)
                val fitSize = {
                    val avail = width - compoundPaddingLeft - compoundPaddingRight
                    if (avail > 0) {
                        var sp = 14f
                        val p = android.text.TextPaint(paint)
                        while (sp > 10f) {
                            p.textSize = sp * resources.displayMetrics.scaledDensity
                            if (p.measureText(text.toString()) <= avail) break
                            sp -= 0.5f
                        }
                        if (kotlin.math.abs(textSize / resources.displayMetrics.scaledDensity - sp) > 0.01f) textSize = sp
                    }
                }
                addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitSize() }
                setSingleLine(true)
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: android.text.Editable?) {
                        val txt = s?.toString().orEmpty()
                        if (GearAdvisor.parseTeeth(txt).isNotEmpty()) onChange(txt)
                    }
                })
            })
        }
        gearInput(getString(R.string.setting_gear_chainrings), prefs.gearChainrings) { prefs.gearChainrings = it }
        gearInput(getString(R.string.setting_gear_cassette), prefs.gearCassette) { prefs.gearCassette = it }

        // Marcha según esfuerzo: cadencia objetivo por terreno con la velocidad esperada según FTP, peso y FC
        gearCard.addView(Switch(this).apply {
            text = getString(R.string.setting_gear_effort)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.gearEffortEnabled
            setPadding(0, 16, 0, 0)
            setOnCheckedChangeListener { _, isChecked -> prefs.gearEffortEnabled = isChecked }
        })
        gearCard.addView(TextView(this).apply {
            text = getString(R.string.setting_gear_effort_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 8)
        })
        var eliteFtpInfo: TextView? = null
        fun gearNumber(label: String, current: Int, onChange: (Int) -> Unit) {
            gearCard.addView(createValueText(label))
            gearCard.addView(EditText(this).apply {
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                setTextColor(Color.WHITE)
                setText(current.toString())
                setSingleLine(true)
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: android.text.Editable?) {
                        s?.toString()?.toIntOrNull()?.let { if (it > 0) onChange(it) }
                    }
                })
            })
        }
        gearNumber(getString(R.string.setting_gear_ftp), prefs.userFtp) {
            prefs.userFtp = it
            eliteFtpInfo?.text = getString(R.string.elite_ftp_from_3d, it)
        }
        gearNumber(getString(R.string.setting_gear_weight), prefs.riderWeightKg) { prefs.riderWeightKg = it }
        gearNumber(getString(R.string.setting_gear_maxhr), prefs.maxHeartRate) { prefs.maxHeartRate = it }

        // Comportamiento de la baliza: gráfica que se desplaza (baliza fija al 20%) o baliza que se mueve y salta de página
        val beaconModeCard = createCardContainer()
        beaconModeCard.addView(createSectionLabel(getString(R.string.setting_beacon_mode_title)))
        beaconModeCard.addView(TextView(this).apply {
            text = getString(R.string.setting_beacon_mode_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 8)
        })
        val beaconModes = listOf(
            AppPreferences.BEACON_MODE_ANCHOR to getString(R.string.beacon_mode_anchor),
            AppPreferences.BEACON_MODE_PAGED to getString(R.string.beacon_mode_paged)
        )
        val beaconModeBtns = mutableListOf<Button>()
        val beaconModeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        beaconModes.forEachIndexed { idx, (modeKey, modeLabel) ->
            val btn = createSegmentButton(modeLabel, prefs.beaconMode3d == modeKey) {
                prefs.beaconMode3d = modeKey
                updateSegmentActiveStates(beaconModeBtns, idx)
            }
            beaconModeBtns.add(btn)
            beaconModeRow.addView(btn)
        }
        beaconModeCard.addView(beaconModeRow)

        val routeDistancesCard = createCardContainer()
        routeDistancesCard.addView(Switch(this).apply {
            text = getString(R.string.setting_show_route_distances)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showRouteDistances3d
            setOnCheckedChangeListener { _, isChecked -> prefs.showRouteDistances3d = isChecked }
        })
        routeDistancesCard.addView(Switch(this).apply {
            text = getString(R.string.setting_show_route_elevation)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showRouteElevation3d
            setPadding(0, 12, 0, 0)
            setOnCheckedChangeListener { _, isChecked -> prefs.showRouteElevation3d = isChecked }
        })
        routeDistancesCard.addView(createValueText(getString(R.string.setting_route_info_side)))
        val routeInfoSides = listOf(
            AppPreferences.ROUTE_INFO_RIGHT to getString(R.string.route_info_right),
            AppPreferences.ROUTE_INFO_LEFT to getString(R.string.route_info_left)
        )
        val routeInfoBtns = mutableListOf<Button>()
        val routeInfoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        routeInfoSides.forEachIndexed { idx, (sideKey, sideLabel) ->
            val btn = createSegmentButton(sideLabel, prefs.routeInfoSide3d == sideKey) {
                prefs.routeInfoSide3d = sideKey
                updateSegmentActiveStates(routeInfoBtns, idx)
            }
            routeInfoBtns.add(btn)
            routeInfoRow.addView(btn)
        }
        routeDistancesCard.addView(routeInfoRow)
        routeDistancesCard.addView(Switch(this).apply {
            text = getString(R.string.setting_next_resupply)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showNextResupply
            setOnCheckedChangeListener { _, isChecked -> prefs.showNextResupply = isChecked }
            setPadding(0, 12, 0, 4)
        })
        routeDistancesCard.addView(TextView(this).apply {
            text = getString(R.string.setting_next_resupply_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, 4)
        })
        routeDistancesCard.addView(Switch(this).apply {
            text = getString(R.string.setting_show_eta)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showEta
            setOnCheckedChangeListener { _, isChecked -> prefs.showEta = isChecked }
            setPadding(0, 12, 0, 4)
        })
        routeDistancesCard.addView(TextView(this).apply {
            text = getString(R.string.setting_show_eta_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, 4)
        })
        routeDistancesCard.addView(Switch(this).apply {
            text = Units.localize(this@MainActivity, getString(R.string.setting_show_ascent_pace))
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showAscentPace
            setOnCheckedChangeListener { _, isChecked -> prefs.showAscentPace = isChecked }
            setPadding(0, 12, 0, 4)
        })
        routeDistancesCard.addView(TextView(this).apply {
            text = getString(R.string.setting_show_ascent_pace_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, 4)
        })
        // Limpieza del perfil: fusionar bloques vecinos del mismo color y ocultar porcentajes en un rango
        val blockCleanCard = createCardContainer()
        blockCleanCard.addView(createSectionLabel(getString(R.string.setting_block_clean_title)))
        // Estilo de la etiqueta de pendiente en el 3D global (prueba)
        blockCleanCard.addView(createValueText(getString(R.string.setting_pct_label_style)))
        val pctStyles = listOf(
            AppPreferences.PCT_STYLE_PILL to getString(R.string.pct_style_pill),
            AppPreferences.PCT_STYLE_CLEAN to getString(R.string.pct_style_clean)
        )
        val pctStyleBtns = mutableListOf<Button>()
        val pctStyleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        pctStyles.forEachIndexed { idx, (styleKey, styleLabel) ->
            val btn = createSegmentButton(styleLabel, prefs.pctLabelStyle3d == styleKey) {
                prefs.pctLabelStyle3d = styleKey
                updateSegmentActiveStates(pctStyleBtns, idx)
            }
            pctStyleBtns.add(btn)
            pctStyleRow.addView(btn)
        }
        blockCleanCard.addView(pctStyleRow)
        blockCleanCard.addView(TextView(this).apply {
            text = getString(R.string.setting_pct_label_style_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })
        // Separadores finos arriba y abajo del interruptor para distinguirlo del resto de opciones
        fun thinDivider() = View(this).apply {
            setBackgroundColor(Color.parseColor("#44FFFFFF"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (1 * resources.displayMetrics.density).toInt().coerceAtLeast(1)).apply {
                topMargin = (6 * resources.displayMetrics.density).toInt()
                bottomMargin = (6 * resources.displayMetrics.density).toInt()
            }
        }
        blockCleanCard.addView(thinDivider())
        blockCleanCard.addView(adaptTextSwitch)
        blockCleanCard.addView(thinDivider())
        blockCleanCard.addView(createValueText(getString(R.string.setting_merge_similar_blocks)))
        val mergeModes = listOf(
            AppPreferences.MERGE_OFF to getString(R.string.merge_mode_off),
            AppPreferences.MERGE_AUTO to getString(R.string.merge_mode_auto),
            AppPreferences.MERGE_ALWAYS to getString(R.string.merge_mode_always)
        )
        val mergeBtns = mutableListOf<Button>()
        val mergeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        mergeModes.forEachIndexed { idx, (modeKey, modeLabel) ->
            val btn = createSegmentButton(modeLabel, prefs.mergeBlocksMode3d == modeKey) {
                prefs.mergeBlocksMode3d = modeKey
                updateSegmentActiveStates(mergeBtns, idx)
            }
            mergeBtns.add(btn)
            mergeRow.addView(btn)
        }
        blockCleanCard.addView(mergeRow)
        blockCleanCard.addView(createValueText(getString(R.string.setting_merge_margin)))
        blockCleanCard.addView(EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.WHITE)
            setText(prefs.mergeMarginPct3d.toString())
            setSingleLine(true)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    val v = s?.toString()?.replace(',', '.')?.toFloatOrNull()
                    prefs.mergeMarginPct3d = v ?: 0f
                }
            })
        })
        blockCleanCard.addView(TextView(this).apply {
            text = getString(R.string.setting_merge_margin_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 12)
        })
        blockCleanCard.addView(TextView(this).apply {
            text = getString(R.string.setting_merge_similar_blocks_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 12)
        })
        val blockAvgSwitch = Switch(this).apply {
            text = getString(R.string.setting_block_avg_pct)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showBlockAvgPct3d
            setOnCheckedChangeListener { _, isChecked -> prefs.showBlockAvgPct3d = isChecked }
        }
        blockCleanCard.addView(blockAvgSwitch)
        blockCleanCard.addView(TextView(this).apply {
            text = getString(R.string.setting_block_avg_pct_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 12)
        })
        blockCleanCard.addView(Switch(this).apply {
            text = getString(R.string.setting_round_block_grades)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.roundBlockGrades3d
            setOnCheckedChangeListener { _, isChecked -> prefs.roundBlockGrades3d = isChecked }
        })
        blockCleanCard.addView(TextView(this).apply {
            text = getString(R.string.setting_round_block_grades_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 12)
        })
        val gradeRangeInputs = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (prefs.hideGradeRangeEnabled3d) View.VISIBLE else View.GONE
        }
        blockCleanCard.addView(Switch(this).apply {
            text = getString(R.string.setting_hide_grade_range)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.hideGradeRangeEnabled3d
            setOnCheckedChangeListener { _, isChecked ->
                prefs.hideGradeRangeEnabled3d = isChecked
                gradeRangeInputs.visibility = if (isChecked) View.VISIBLE else View.GONE
            }
        })
        blockCleanCard.addView(TextView(this).apply {
            text = getString(R.string.setting_hide_grade_range_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 8)
        })
        fun gradeInput(label: String, current: Float, onChange: (Float) -> Unit) {
            gradeRangeInputs.addView(createValueText(label))
            gradeRangeInputs.addView(EditText(this).apply {
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                    android.text.InputType.TYPE_NUMBER_FLAG_SIGNED or
                    android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                setTextColor(Color.WHITE)
                setText(current.toString())
                setSingleLine(true)
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: android.text.Editable?) {
                        s?.toString()?.replace(',', '.')?.toFloatOrNull()?.let(onChange)
                    }
                })
            })
        }
        gradeInput(getString(R.string.setting_hide_grade_min), prefs.hideGradeMin3d) { prefs.hideGradeMin3d = it }
        gradeInput(getString(R.string.setting_hide_grade_max), prefs.hideGradeMax3d) { prefs.hideGradeMax3d = it }
        blockCleanCard.addView(gradeRangeInputs)

        val climbAlertCard = createCardContainer()
        climbAlertCard.addView(Switch(this).apply {
            text = getString(R.string.setting_climb_alert)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.climbAlertEnabled
            setOnCheckedChangeListener { _, isChecked -> prefs.climbAlertEnabled = isChecked }
        })
        climbAlertCard.addView(TextView(this).apply {
            text = Units.localize(this@MainActivity, getString(R.string.setting_climb_alert_desc))
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 8)
        })

        fun settingState(enabled: Boolean) = getString(if (enabled) R.string.settings_on else R.string.settings_off)
        fun addSettingsGroup(
            title: String, icon: Int, darkAccent: String, lightAccent: String,
            darkBackground: String, lightBackground: String, summary: () -> String, children: List<View>,
            container: LinearLayout = tab3dContainer, refreshSummaries: MutableList<() -> Unit> = refresh3dGroupSummaries,
            expandedInitially: Boolean = false
        ) {
            val accent = Color.parseColor(if (PanelTheme.isLight) lightAccent else darkAccent)
            val backgroundColor = Color.parseColor(if (PanelTheme.isLight) lightBackground else darkBackground)
            val body = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = if (expandedInitially) View.VISIBLE else View.GONE
                setPadding(fittingDp(4), fittingDp(8), fittingDp(4), 0)
                children.forEach { addView(it) }
            }
            val summaryView = TextView(this).apply {
                textSize = 12f
                setTextColor(PanelTheme.colors.textSecondary)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val arrow = TextView(this).apply {
                tag = PanelTheme.KEEP
                textSize = 15f
                setTextColor(accent)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(fittingDp(20), fittingDp(12), fittingDp(12), fittingDp(12))
                isFocusable = true
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(icon)
                    if (icon != R.drawable.ic_fitting_road) {
                        setColorFilter(accent)
                        setPadding(fittingDp(5), fittingDp(5), fittingDp(5), fittingDp(5))
                        background = GradientDrawable().apply {
                            setColor(PanelTheme.colors.card)
                            shape = GradientDrawable.OVAL
                        }
                    }
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    layoutParams = LinearLayout.LayoutParams(fittingDp(30), fittingDp(30)).apply {
                        marginEnd = fittingDp(10)
                    }
                })
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    addView(TextView(this@MainActivity).apply {
                        tag = PanelTheme.KEEP
                        text = title
                        textSize = 13f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(accent)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    })
                    addView(summaryView)
                })
                addView(arrow)
            }
            fun updateHeader() {
                val expanded = body.visibility == View.VISIBLE
                summaryView.text = summary()
                summaryView.visibility = if (expanded) View.GONE else View.VISIBLE
                arrow.text = if (expanded) "▼" else "▶"
                header.contentDescription = getString(
                    if (expanded) R.string.settings_expanded else R.string.settings_collapsed, title
                ) + if (expanded) "" else ". ${summaryView.text}"
            }
            header.setOnClickListener {
                body.visibility = if (body.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                updateHeader()
            }
            refreshSummaries.add { updateHeader() }
            updateHeader()
            val headerFrame = FrameLayout(this).apply {
                background = android.graphics.drawable.LayerDrawable(arrayOf(
                    GradientDrawable().apply {
                        setColor(backgroundColor)
                        cornerRadius = fittingDp(10).toFloat()
                    },
                    GradientDrawable().apply {
                        setColor(accent)
                        cornerRadius = fittingDp(3).toFloat()
                    }
                )).apply {
                    setLayerWidth(1, fittingDp(4))
                    setLayerGravity(1, Gravity.START or Gravity.FILL_VERTICAL)
                    setLayerInsetRelative(1, fittingDp(5), fittingDp(10), 0, fittingDp(10))
                }
                addView(header, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
            }
            container.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = fittingDp(8)
                }
                addView(headerFrame)
                addView(body)
            })
        }
        addSettingsGroup(getString(R.string.group_style_templates), android.R.drawable.ic_menu_manage,
            "#8ACCF5", "#075985", "#1C2630", "#E6F3FB",
            { getString(R.string.group_style_templates_summary, getString(if (prefs.useImperialUnits) R.string.units_imperial else R.string.units_metric)) },
            listOf(presetsCard, unitsCard), tabEstiloContainer, refreshStyleGroupSummaries)
        addSettingsGroup(getString(R.string.group_style_profiles), android.R.drawable.ic_menu_gallery,
            "#D1B3F5", "#6B21A8", "#292231", "#F2EAF9",
            { getString(R.string.group_style_profiles_summary, getString(prefs.altimetriaStyle.titleRes),
                if (prefs.profileColorScheme == ProfileColorScheme.WAHOO) "WAHOO" else "Altgraph") },
            listOf(styleCard, colorSchemeCard, roadAheadShadingCard, lightBgCard), tabEstiloContainer, refreshStyleGroupSummaries)
        addSettingsGroup(getString(R.string.group_style_text), android.R.drawable.ic_menu_edit,
            "#FDBA74", "#9A3412", "#30251E", "#FFF0E4",
            { getString(R.string.group_style_text_summary) },
            listOf(fontCard, font3dCard, rotate90Card), tabEstiloContainer, refreshStyleGroupSummaries)
        addSettingsGroup(getString(R.string.group_style_climb), android.R.drawable.ic_menu_compass,
            "#87E2BC", "#126F49", "#1E2529", "#E5F4EB",
            { getString(prefs.climbAltimetriaStyle.titleRes) },
            listOf(climbStyleCard, climbRotate90Card, climbNameCard, climbDifficultyCard, showClimbZoomCard, climbZoomTopCard),
            tabEstiloContainer, refreshStyleGroupSummaries)
        addSettingsGroup(getString(R.string.group_3d_view), android.R.drawable.ic_menu_search,
            "#8ACCF5", "#075985", "#1C2630", "#E6F3FB",
            { getString(R.string.group_3d_view_summary, formatLookaheadText(prefs.lookaheadMeters3d)) },
            listOf(lookaheadCard, hwZoomCard, showZoomCard, flatProfileCard, speedZoomCard, panPositionCard))
        addSettingsGroup(getString(R.string.group_3d_blocks), android.R.drawable.ic_menu_sort_by_size,
            "#D1B3F5", "#6B21A8", "#292231", "#F2EAF9",
            { getString(R.string.group_3d_blocks_summary, settingState(prefs.showBlockAvgPct3d), settingState(prefs.roundBlockGrades3d)) },
            listOf(blockCleanCard, topographicCard))
        addSettingsGroup(getString(R.string.fitting_road_section), R.drawable.ic_fitting_road,
            "#87E2BC", "#126F49", "#1E2529", "#E5F4EB",
            { getString(R.string.group_3d_fitting_summary, settingState(prefs.chartFitAxis), settingState(prefs.fasterTurnDetection)) },
            listOf(fitAxisCard))
        addSettingsGroup(getString(R.string.group_3d_markers), android.R.drawable.ic_menu_mylocation,
            "#FDBA74", "#9A3412", "#30251E", "#FFF0E4",
            { getString(R.string.group_3d_markers_summary, settingState(prefs.showPois), settingState(prefs.showHairpins)) },
            listOf(climbAlertCard, showCompassCard, showRampsCard, rampMinCard, rampMaxCard, showHairpinsCard, poiFilterCard))
        addSettingsGroup(getString(R.string.group_3d_beacon), android.R.drawable.ic_menu_compass,
            "#FDA4A4", "#9F1239", "#302126", "#FCEAEC",
            { getString(R.string.group_3d_beacon_summary) },
            listOf(beaconModeCard, beaconCard, gearCard))
        addSettingsGroup(getString(R.string.group_3d_header), android.R.drawable.ic_menu_info_details,
            "#7DDDD1", "#0F766E", "#1D2D2C", "#E5F6F3",
            { getString(R.string.group_3d_header_summary, settingState(prefs.show3dHeaderStats)) },
            listOf(showRouteNameCard, showHeaderStatsCard, routeDistancesCard, showCotasCard, scaleBarCard))

        // ==========================================
        // PESTAÑA 3: ESTRATEGA 2D
        // ==========================================

        // Opción: Tamaño de Bloque (50m, 100m, 250m, 500m, 1km)
        val blockCard = createCardContainer()
        val blockLabel = createSectionLabel(getString(R.string.setting_block_size))
        val currentBlockText = if (Units.imperial(this)) Units.distImperial(prefs.blockSizeMeters, 2) else if (prefs.blockSizeMeters >= 1000.0) "${(prefs.blockSizeMeters / 1000).toInt()} km" else "${prefs.blockSizeMeters.toInt()} m"
        val blockValueText = createValueText(currentBlockText)
        val blockRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val blockButtons = mutableListOf<Button>()
        val blockSizes = listOf(50.0, 100.0, 250.0, 500.0, 1000.0)

        blockSizes.forEach { size ->
            val labelStr = if (Units.imperial(this)) Units.distImperial(size, 2) else if (size >= 1000.0) "${(size / 1000).toInt()}km" else "${size.toInt()}m"
            val btn = createSegmentButton(labelStr, prefs.blockSizeMeters == size) {
                prefs.blockSizeMeters = size
                blockValueText.text = if (Units.imperial(this@MainActivity)) Units.distImperial(size, 2) else if (size >= 1000.0) "${(size / 1000).toInt()} km" else "${size.toInt()} m"
                updateSegmentActiveStates(blockButtons, blockSizes.indexOf(size))
            }
            blockButtons.add(btn)
            blockRow.addView(btn)
        }

        blockCard.addView(blockLabel)
        blockCard.addView(blockValueText)
        blockCard.addView(blockRow)

        // Opción: Tramos Visibles
        val visibleBlocksCard = createCardContainer()
        val visibleBlocksLabel = createSectionLabel(getString(R.string.setting_visible_blocks_count))
        val visibleBlocksValueText = createValueText("${prefs.visibleBlocksCount} ${getString(R.string.label_tramos)}")
        val visibleBlocksRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val visibleMinusBtn = createActionButton(getString(R.string.btn_reduce_1)) {
            if (prefs.visibleBlocksCount > 1) {
                prefs.visibleBlocksCount -= 1
                visibleBlocksValueText.text = "${prefs.visibleBlocksCount} ${getString(R.string.label_tramos)}"
            }
        }

        val visiblePlusBtn = createActionButton(getString(R.string.btn_increase_1)) {
            if (prefs.visibleBlocksCount < 10) {
                prefs.visibleBlocksCount += 1
                visibleBlocksValueText.text = "${prefs.visibleBlocksCount} ${getString(R.string.label_tramos)}"
            }
        }

        visibleBlocksRow.addView(visibleMinusBtn)
        visibleBlocksRow.addView(visiblePlusBtn)

        visibleBlocksCard.addView(visibleBlocksLabel)
        visibleBlocksCard.addView(visibleBlocksValueText)
        visibleBlocksCard.addView(visibleBlocksRow)

        // Opción: Mostrar % en Bloques
        val showPctCard = createCardContainer()
        val switchShowPct = Switch(this).apply {
            text = getString(R.string.setting_show_block_percentages)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showBlockPercentages
            setOnCheckedChangeListener { _, isChecked ->
                prefs.showBlockPercentages = isChecked
            }
        }
        showPctCard.addView(switchShowPct)

        // Opción: Alertas de Ataque
        val alertCard = createCardContainer()
        val switchAlerts = Switch(this).apply {
            text = getString(R.string.setting_enable_alerts)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.attackAlertEnabled
            setOnCheckedChangeListener { _, isChecked ->
                prefs.attackAlertEnabled = isChecked
            }
        }
        alertCard.addView(switchAlerts)

        // Opción: Umbral de Ataque
        val attackCard = createCardContainer()
        val attackLabel = createSectionLabel(getString(R.string.setting_attack_threshold))
        val attackValueText = createValueText("${prefs.thresholdAttackPct.toInt()}%")
        val attackRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val attackButtons = mutableListOf<Button>()
        val thresholds = listOf(8.0, 10.0, 12.0, 15.0)

        thresholds.forEach { thresh ->
            val btn = createSegmentButton("${thresh.toInt()}%", prefs.thresholdAttackPct == thresh) {
                prefs.thresholdAttackPct = thresh
                attackValueText.text = "${thresh.toInt()}%"
                updateSegmentActiveStates(attackButtons, thresholds.indexOf(thresh))
            }
            attackButtons.add(btn)
            attackRow.addView(btn)
        }

        attackCard.addView(attackLabel)
        attackCard.addView(attackValueText)
        attackCard.addView(attackRow)

        addSettingsGroup(getString(R.string.group_2d_blocks), android.R.drawable.ic_menu_sort_by_size,
            "#8ACCF5", "#075985", "#1C2630", "#E6F3FB",
            { getString(R.string.group_2d_blocks_summary, formatLookaheadText(prefs.blockSizeMeters.toInt()), prefs.visibleBlocksCount) },
            listOf(blockCard, visibleBlocksCard, showPctCard), tab2dContainer, refresh2dGroupSummaries)
        addSettingsGroup(getString(R.string.group_2d_alerts), android.R.drawable.ic_dialog_alert,
            "#FDBA74", "#9A3412", "#30251E", "#FFF0E4",
            { getString(R.string.group_2d_alerts_summary, settingState(prefs.attackAlertEnabled), prefs.thresholdAttackPct.toInt()) },
            listOf(alertCard, attackCard), tab2dContainer, refresh2dGroupSummaries)

        // ==========================================
        // PESTAÑA 4: RENDIMIENTO Y VAM
        // ==========================================

        // Opción: VAM Objetivo
        val vamCard = createCardContainer()
        val vamLabel = createSectionLabel(Units.localize(this, getString(R.string.setting_target_vam)))
        val vamValueText = createValueText(Units.vam(this, prefs.targetVam))
        val vamRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val vamMinusBtn = createActionButton(Units.localize(this, getString(R.string.btn_reduce_50))) {
            if (prefs.targetVam > 500) {
                prefs.targetVam -= 50
                vamValueText.text = Units.vam(this@MainActivity, prefs.targetVam)
            }
        }

        val vamPlusBtn = createActionButton(Units.localize(this, getString(R.string.btn_increase_50))) {
            if (prefs.targetVam < 2000) {
                prefs.targetVam += 50
                vamValueText.text = Units.vam(this@MainActivity, prefs.targetVam)
            }
        }

        vamRow.addView(vamMinusBtn)
        vamRow.addView(vamPlusBtn)

        vamCard.addView(vamLabel)
        vamCard.addView(vamValueText)
        vamCard.addView(vamRow)

        // Opción: Calidad de Asfalto (TA)
        val asphaltCard = createCardContainer()
        val asphaltLabel = createSectionLabel(getString(R.string.setting_asphalt_factor))
        val currentAsphaltQuality = FatigueGradeCalculator.AsphaltQuality.entries.find { abs(it.factor - prefs.asphaltFactor) < 0.05 } ?: FatigueGradeCalculator.AsphaltQuality.GOOD
        val asphaltValueText = createValueText("${currentAsphaltQuality.getLocalizedLabel()} (TA = %.1f)".format(Locale.US, currentAsphaltQuality.factor))
        val asphaltRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val asphaltButtons = mutableListOf<Button>()
        val qualities = FatigueGradeCalculator.AsphaltQuality.entries

        qualities.forEach { q ->
            val isActive = abs(prefs.asphaltFactor - q.factor) < 0.05
            val btn = createSegmentButton(q.getLocalizedLabel(), isActive) {
                prefs.asphaltFactor = q.factor
                asphaltValueText.text = "${q.getLocalizedLabel()} (TA = %.1f)".format(Locale.US, q.factor)
                updateSegmentActiveStates(asphaltButtons, qualities.indexOf(q))
            }
            asphaltButtons.add(btn)
            asphaltRow.addView(btn)
        }

        asphaltCard.addView(asphaltLabel)
        asphaltCard.addView(asphaltValueText)
        asphaltCard.addView(asphaltRow)

        addSettingsGroup(getString(R.string.group_vam_target), android.R.drawable.ic_menu_compass,
            "#8ACCF5", "#075985", "#1C2630", "#E6F3FB",
            { Units.vam(this, prefs.targetVam) }, listOf(vamCard), tabVamContainer, refreshVamGroupSummaries, true)
        addSettingsGroup(getString(R.string.group_vam_surface), android.R.drawable.ic_menu_mapmode,
            "#87E2BC", "#126F49", "#1E2529", "#E5F4EB",
            { (FatigueGradeCalculator.AsphaltQuality.entries.find { abs(it.factor - prefs.asphaltFactor) < 0.05 }
                ?: FatigueGradeCalculator.AsphaltQuality.GOOD).getLocalizedLabel() },
            listOf(asphaltCard), tabVamContainer, refreshVamGroupSummaries, true)

        // Botón de Guardar y Salir Fijado al Final

        // ==========================================
        // PESTAÑA 5: PRO (MÁXIMO NIVEL SDK)
        // ==========================================

        val proLabel = createSectionLabel(getString(R.string.label_pro_features))
        tabProContainer.addView(proLabel)

        // Road Horizon 3D (Previsión sin ruta)
        val roadHorizonCard = createCardContainer()
        val predictionCard = createCardContainer()
        val terrainCard = createCardContainer()
        val diagnosticsCard = createCardContainer()
        val switchRoadHorizon = Switch(this).apply {
            text = getString(R.string.setting_road_horizon)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.roadHorizonEnabled
            setOnCheckedChangeListener { _, isChecked -> prefs.roadHorizonEnabled = isChecked }
        }
        val roadHorizonDesc = TextView(this).apply {
            text = getString(R.string.setting_road_horizon_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        }
        roadHorizonCard.addView(switchRoadHorizon)
        roadHorizonCard.addView(roadHorizonDesc)

        val switchHorizonMapLine = Switch(this).apply {
            text = getString(R.string.setting_horizon_map_line)
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 10, 0, 0)
            isChecked = prefs.horizonMapLine
            setOnCheckedChangeListener { _, isChecked -> prefs.horizonMapLine = isChecked }
        }
        roadHorizonCard.addView(switchHorizonMapLine)
        roadHorizonCard.addView(TextView(this).apply {
            text = getString(R.string.setting_horizon_map_line_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })
        roadHorizonCard.addView(Switch(this).apply {
            text = getString(R.string.setting_horizon_map_smooth)
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 10, 0, 0)
            isChecked = prefs.horizonMapSmooth
            setOnCheckedChangeListener { _, isChecked -> prefs.horizonMapSmooth = isChecked }
        })
        roadHorizonCard.addView(TextView(this).apply {
            text = getString(R.string.setting_horizon_map_smooth_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 4)
        })

        // Submenú: zoom del horizonte (de 500 en 500 m) y subbloque
        fun fmtDist(m: Int) = if (Units.imperial(this)) Units.distImperial(m.toDouble(), 2)
            else if (m < 1000) "$m m" else if (m % 1000 == 0) "${m / 1000} km" else "${m / 1000.0} km"
        fun horizonSpinner(title: String, values: List<Int>, current: Int, onPick: (Int) -> Unit): LinearLayout {
            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 8, 0, 4) }
            row.addView(TextView(this).apply { text = title; textSize = 13f; setTextColor(Color.WHITE) })
            row.addView(Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, values.map { fmtDist(it) })
                setSelection(values.indexOf(current).coerceAtLeast(0))
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                        (v as? TextView)?.setTextColor(Color.parseColor("#4CAF50"))
                        onPick(values[pos])
                    }
                    override fun onNothingSelected(p: AdapterView<*>?) {}
                }
            })
            return row
        }
        fun horizonSwitch(text: String, checked: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
            this.text = text; textSize = 14f; setTextColor(Color.WHITE); isChecked = checked
            setOnCheckedChangeListener { _, c -> onChange(c) }
        }
        fun horizonDivider() = View(this).apply {
            setBackgroundColor(Color.parseColor("#33FFFFFF"))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 2).apply { setMargins(0, 14, 0, 6) }
        }
        var horizonSection = roadHorizonCard
        var pendingDesc: Int? = null
        fun addDescNow(res: Int) { horizonSection.addView(TextView(this).apply { text = Units.localize(this@MainActivity, getString(res)); textSize = 11f; setTextColor(Color.GRAY); setPadding(0, 2, 0, 2) }) }
        fun addOpt(v: View) {
            horizonSection.addView(horizonDivider()); horizonSection.addView(v)
            pendingDesc?.let { addDescNow(it); pendingDesc = null }
        }
        val hzValues = listOf(1000, 2000, 3000, 4000, 5000, 6000, 7000, 8000, 9000, 10000, 15000, 20000)
        val hzCurrent = ZoomLadder.nearestHorizonLevel(prefs.horizonDistanceM)
        roadHorizonCard.addView(horizonSpinner(getString(R.string.setting_horizon_zoom), hzValues, hzCurrent) {
            // Al elegir otra distancia, la vista vuelve a ser esa distancia; abrir el panel sin cambiarla no toca el zoom
            if (it != prefs.horizonDistanceM) { prefs.horizonDistanceM = it; prefs.horizonViewM = 0 }
        })
        addDescNow(R.string.horizon_desc_zoom)
        pendingDesc = R.string.horizon_desc_subblock
        addOpt(horizonSpinner(getString(R.string.setting_horizon_subblock), listOf(50, 100, 250, 500), prefs.horizonSubBlockM) { prefs.horizonSubBlockM = it })
        // Zoom ligado al radar: con él activo los botones de zoom se ocultan y su ajuste desaparece del panel
        val horizonZoomBtnSwitch = horizonSwitch(getString(R.string.setting_show_horizon_zoom), prefs.showHorizonZoomControls) { prefs.showHorizonZoomControls = it }
        val horizonMatchSwitch = horizonSwitch(getString(R.string.setting_horizon_match_radar_zoom), prefs.horizonMatchRadarZoom) {
            prefs.horizonMatchRadarZoom = it
            horizonZoomBtnSwitch.visibility = if (it) View.GONE else View.VISIBLE
        }
        horizonZoomBtnSwitch.visibility = if (prefs.horizonMatchRadarZoom) View.GONE else View.VISIBLE
        addOpt(horizonMatchSwitch)
        roadHorizonCard.addView(horizonZoomBtnSwitch)

        fun labelSpinner(title: String, labels: List<String>, current: Int, onPick: (Int) -> Unit): LinearLayout {
            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 8, 0, 4) }
            row.addView(TextView(this).apply { text = title; textSize = 13f; setTextColor(Color.WHITE) })
            row.addView(Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, labels)
                setSelection(current.coerceIn(0, labels.size - 1))
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                        (v as? TextView)?.setTextColor(Color.parseColor("#4CAF50"))
                        onPick(pos)
                    }
                    override fun onNothingSelected(p: AdapterView<*>?) {}
                }
            })
            return row
        }

        horizonSection = predictionCard
        pendingDesc = R.string.horizon_desc_junction

        addOpt(labelSpinner(getString(R.string.horizon_junction_mode),
            listOf(getString(R.string.horizon_junction_lsr), getString(R.string.horizon_junction_name), getString(R.string.horizon_junction_turn)),
            prefs.horizonJunctionMode) { prefs.horizonJunctionMode = it })
        pendingDesc = R.string.horizon_desc_smoothing
        addOpt(labelSpinner(getString(R.string.horizon_smoothing),
            listOf(getString(R.string.horizon_level_low), getString(R.string.horizon_level_mid), getString(R.string.horizon_level_high)).map { Units.localize(this, it) },
            prefs.horizonSmoothing) { prefs.horizonSmoothing = it })
        pendingDesc = R.string.horizon_desc_heading
        addOpt(labelSpinner(getString(R.string.horizon_heading_mode),
            listOf(getString(R.string.horizon_heading_nearest), getString(R.string.horizon_heading_gps)),
            prefs.horizonHeadingMode) { prefs.horizonHeadingMode = it })
        pendingDesc = R.string.horizon_desc_target
        addOpt(labelSpinner(getString(R.string.horizon_target),
            listOf(getString(R.string.horizon_target_both), getString(R.string.horizon_target_radar), getString(R.string.horizon_target_3d)),
            prefs.horizonTarget) { prefs.horizonTarget = it })
        val alertValues = listOf(0, 6, 8, 10, 12, 15)
        pendingDesc = R.string.horizon_desc_alert
        addOpt(labelSpinner(getString(R.string.horizon_alert),
            alertValues.map { if (it == 0) getString(R.string.horizon_off) else "$it %" },
            alertValues.indexOf(prefs.horizonAlertPct).coerceAtLeast(0)) { prefs.horizonAlertPct = alertValues[it] })
        pendingDesc = R.string.horizon_desc_mark
        addOpt(horizonSwitch(getString(R.string.horizon_mark_guess), prefs.horizonMarkGuess) { prefs.horizonMarkGuess = it })
        pendingDesc = R.string.horizon_desc_baro
        addOpt(horizonSwitch(getString(R.string.horizon_baro_calib), prefs.horizonBaroCalib) { prefs.horizonBaroCalib = it })
        val maxGradeValues = listOf(20, 30, 45)
        pendingDesc = R.string.horizon_desc_max_grade
        addOpt(labelSpinner(getString(R.string.horizon_max_grade),
            maxGradeValues.map { "$it %" }, maxGradeValues.indexOf(prefs.horizonMaxGradePct).coerceAtLeast(1)) { prefs.horizonMaxGradePct = maxGradeValues[it] })
        pendingDesc = R.string.horizon_desc_cycleway
        addOpt(horizonSwitch(getString(R.string.horizon_cycleway), prefs.horizonPreferCycleway) { prefs.horizonPreferCycleway = it })

        // Descarga del terreno (MDT)
        horizonSection = terrainCard
        val radiusValues = listOf(10, 30, 60, 120, 150, 180, 210)
        pendingDesc = R.string.horizon_desc_radius
        addOpt(labelSpinner(getString(R.string.horizon_dl_radius),
            radiusValues.map { Units.localize(this, "$it km") }, radiusValues.indexOf(prefs.horizonDownloadRadiusKm).coerceAtLeast(0)) { prefs.horizonDownloadRadiusKm = radiusValues[it]; refreshHorizonStatus() })
        pendingDesc = R.string.horizon_desc_mobile
        addOpt(horizonSwitch(getString(R.string.horizon_mobile_data), prefs.horizonMobileData) { prefs.horizonMobileData = it })

        // Estado de mapas, permisos y terreno
        horizonStatusView = TextView(this).apply { textSize = 12f; setTextColor(Color.LTGRAY); setPadding(0, 10, 0, 6) }
        terrainCard.addView(horizonStatusView)
        fun horizonButton(label: String, action: () -> Unit) = Button(this).apply {
            text = label; isAllCaps = false; setOnClickListener { action() }
        }
        fun startHorizonDownload(lat: Double, lng: Double) {
            val res = ElevationManager.getInstance(this).downloadNow(lat, lng) { ok ->
                runOnUiThread {
                    android.widget.Toast.makeText(this, getString(R.string.horizon_dl_done, ok), android.widget.Toast.LENGTH_LONG).show()
                    refreshHorizonStatus()
                }
            }
            val msg = when (res) {
                ElevationManager.DL_STARTED -> R.string.horizon_dl_started
                ElevationManager.DL_NO_NETWORK -> R.string.horizon_dl_no_network
                else -> R.string.horizon_dl_nothing
            }
            android.widget.Toast.makeText(this, getString(msg), android.widget.Toast.LENGTH_LONG).show()
        }
        val downloadBtn = horizonButton(getString(R.string.horizon_btn_download)) {
            val lat = prefs.horizonLastLat.toDouble(); val lng = prefs.horizonLastLng.toDouble()
            if ((lat != 0.0 || lng != 0.0) && ElevationManager.getInstance(this).isUpToDate(lat, lng)) {
                android.widget.Toast.makeText(this, getString(R.string.horizon_dl_not_needed), android.widget.Toast.LENGTH_LONG).show()
            } else if (lat != 0.0 || lng != 0.0) {
                startHorizonDownload(lat, lng)
            } else {
                // Sin posición guardada: se pide una al sistema Karoo (solo una vez)
                android.widget.Toast.makeText(this, getString(R.string.horizon_dl_locating), android.widget.Toast.LENGTH_SHORT).show()
                val sys = io.hammerhead.karooext.KarooSystemService(this)
                var got = false
                sys.connect { connected ->
                    if (!connected) return@connect
                    var id: String? = null
                    id = sys.addConsumer<io.hammerhead.karooext.models.OnLocationChanged> { ev ->
                        if (got) return@addConsumer
                        got = true
                        prefs.horizonLastLat = ev.lat.toFloat(); prefs.horizonLastLng = ev.lng.toFloat()
                        id?.let { sys.removeConsumer(it) }
                        sys.disconnect()
                        runOnUiThread { startHorizonDownload(ev.lat, ev.lng); refreshHorizonStatus() }
                    }
                }
                window.decorView.postDelayed({
                    if (!got) {
                        got = true
                        sys.disconnect()
                        android.widget.Toast.makeText(this, getString(R.string.horizon_dl_no_pos), android.widget.Toast.LENGTH_LONG).show()
                    }
                }, 8000)
            }
        }
        horizonDownloadBtn = downloadBtn
        pendingDesc = R.string.horizon_desc_download
        addOpt(downloadBtn)
        // Espacio: limpieza automática del terreno que ya no se usa y borrado manual
        val cleanValues = listOf(0, 30, 60, 90, 180)
        pendingDesc = R.string.horizon_desc_autoclean
        addOpt(labelSpinner(getString(R.string.horizon_autoclean),
            cleanValues.map { if (it == 0) getString(R.string.horizon_off) else getString(R.string.horizon_days_fmt, it) },
            cleanValues.indexOf(prefs.horizonAutoCleanDays).coerceAtLeast(0)) { prefs.horizonAutoCleanDays = cleanValues[it] })
        pendingDesc = R.string.horizon_desc_delete_terrain
        addOpt(horizonButton(getString(R.string.horizon_btn_delete_terrain)) {
            val em = ElevationManager.getInstance(this)
            val mbHeld = (em.heldSummary().second / 1_048_576L).toInt()
            if (em.heldSummary().first == 0) {
                android.widget.Toast.makeText(this, getString(R.string.horizon_delete_nothing), android.widget.Toast.LENGTH_LONG).show()
            } else {
                android.app.AlertDialog.Builder(this)
                    .setMessage(getString(R.string.horizon_delete_confirm, mbHeld))
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        Thread {
                            val freed = (em.deleteDownloaded() / 1_048_576L).toInt()
                            runOnUiThread {
                                android.widget.Toast.makeText(this, getString(R.string.horizon_deleted, freed), android.widget.Toast.LENGTH_LONG).show()
                                refreshHorizonStatus()
                            }
                        }.start()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        })
        horizonSection = diagnosticsCard
        pendingDesc = R.string.horizon_desc_replay
        var replayBtn: Button? = null
        var lastReport: String? = null
        replayBtn = horizonButton(getString(R.string.horizon_btn_replay)) {
            val b = replayBtn!!
            if (lastReport != null) {
                // Ya probado: el botón en verde vuelve a mostrar el informe; mantener pulsado no hace falta, se repite con otro toque largo
                android.app.AlertDialog.Builder(this).setMessage(Units.localize(this, lastReport ?: "")).setPositiveButton(android.R.string.ok, null).show()
            } else if (!RoadHorizonReplay.gpxFile(this).isFile) {
                android.widget.Toast.makeText(this, getString(R.string.horizon_replay_nofile), android.widget.Toast.LENGTH_LONG).show()
            } else {
                b.isEnabled = false
                b.text = getString(R.string.horizon_replay_running)
                Thread {
                    val report = try { RoadHorizonReplay.run(this) } catch (e: Exception) { "Error: ${e.message}" }
                    runOnUiThread {
                        lastReport = report ?: ""
                        b.isEnabled = true
                        b.text = getString(R.string.horizon_replay_done)
                        b.setBackgroundColor(Color.parseColor("#2E7D32"))
                        b.setTextColor(Color.WHITE)
                        android.app.AlertDialog.Builder(this).setMessage(Units.localize(this, report ?: "")).setPositiveButton(android.R.string.ok, null).show()
                    }
                }.start()
            }
        }
        replayBtn.setOnLongClickListener {
            // Pulsación larga: vuelve a lanzar la prueba (por ejemplo con otro GPX)
            lastReport = null
            replayBtn.text = getString(R.string.horizon_btn_replay)
            replayBtn.setBackgroundResource(android.R.drawable.btn_default)
            replayBtn.setTextColor(Color.BLACK)
            true
        }
        addOpt(replayBtn)
        pendingDesc = R.string.horizon_desc_diag
        addOpt(horizonButton(getString(R.string.horizon_btn_diag)) {
            val diag = RoadHorizonPredictor.getInstance(this).lastDiagnostic.ifEmpty { getString(R.string.horizon_diag_empty) }
            val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("AltGraph Horizon", diag))
            android.widget.Toast.makeText(this, getString(R.string.horizon_diag_copied), android.widget.Toast.LENGTH_LONG).show()
        })
        pendingDesc = R.string.horizon_desc_reset
        addOpt(horizonButton(getString(R.string.horizon_btn_reset)) {
            prefs.resetHorizonOptions()
            recreate()
        })
        refreshHorizonStatus()
        val terrainCards = mutableListOf<View>(terrainCard)
        if (hasSpainMap()) terrainCards.add(buildTerrainPackCard())

        // Smart Zoom
        val smartZoomCard = createCardContainer()
        val switchSmartZoom = Switch(this).apply {
            text = getString(R.string.setting_smart_zoom)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.smartZoomEnabled
            setOnCheckedChangeListener { _, isChecked -> prefs.smartZoomEnabled = isChecked }
        }
        smartZoomCard.addView(switchSmartZoom)

        // Oasis Tracking
        val oasisCard = createCardContainer()
        val switchOasis = Switch(this).apply {
            text = getString(R.string.setting_oasis_tracking)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.oasisTrackingEnabled
            setOnCheckedChangeListener { _, isChecked -> prefs.oasisTrackingEnabled = isChecked }
        }
        oasisCard.addView(switchOasis)

        // Switchback Dynamics
        val switchbackCard = createCardContainer()
        val switchSwitchback = Switch(this).apply {
            text = getString(R.string.setting_switchback_rendering)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.switchbackRenderingEnabled
            setOnCheckedChangeListener { _, isChecked -> prefs.switchbackRenderingEnabled = isChecked }
        }
        switchbackCard.addView(switchSwitchback)

        // Energy Management
        val energyCard = createCardContainer()
        val switchEnergy = Switch(this).apply {
            text = getString(R.string.setting_energy_management)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.energyManagementEnabled
            setOnCheckedChangeListener { _, isChecked -> prefs.energyManagementEnabled = isChecked }
        }
        energyCard.addView(switchEnergy)

        // Encabezado 3D sin ruta cargada (Road Horizon)
        val noRouteHeaderCard = createCardContainer()
        noRouteHeaderCard.addView(TextView(this).apply {
            text = getString(R.string.setting_header_noroute_title)
            textSize = 15f
            setTextColor(Color.WHITE)
        })
        noRouteHeaderCard.addView(TextView(this).apply {
            text = getString(R.string.setting_header_noroute_desc)
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, 8, 0, 0)
        })
        val noRouteLabels = AppPreferences.NOROUTE_STAT_KEYS.map { key ->
            getString(when (key) {
                AppPreferences.HEADER_STAT_CURRENT -> R.string.label_current_gradient
                AppPreferences.HEADER_STAT_AVG -> R.string.label_avg_gradient_tramo
                AppPreferences.HEADER_STAT_MAX -> R.string.label_max_gradient_tramo
                AppPreferences.HEADER_STAT_ELEV -> R.string.hdr_elev
                AppPreferences.HEADER_STAT_RIDE_ASC -> R.string.hdr_ride_asc
                AppPreferences.HEADER_STAT_RIDE_DIST -> R.string.hdr_ride_dist
                AppPreferences.HEADER_STAT_SPEED -> R.string.hdr_speed
                AppPreferences.HEADER_STAT_AVG_SPEED -> R.string.hdr_avg_speed
                AppPreferences.HEADER_STAT_POWER -> R.string.hdr_power
                AppPreferences.HEADER_STAT_HEART_RATE -> R.string.hdr_heart_rate
                AppPreferences.HEADER_STAT_CADENCE -> R.string.hdr_cadence
                AppPreferences.HEADER_STAT_KAROO_ASCENT -> R.string.hdr_karoo_ascent
                AppPreferences.HEADER_STAT_KAROO_GRADE -> R.string.hdr_karoo_grade
                AppPreferences.HEADER_STAT_NORMALIZED_POWER -> R.string.hdr_normalized_power
                AppPreferences.HEADER_STAT_KAROO_ELEVATION -> R.string.hdr_karoo_elevation
                AppPreferences.HEADER_STAT_KAROO_SPEED -> R.string.hdr_karoo_speed
                AppPreferences.HEADER_STAT_KAROO_DISTANCE -> R.string.hdr_karoo_distance
                AppPreferences.HEADER_STAT_POWER_TO_WEIGHT -> R.string.hdr_karoo_power_weight
                AppPreferences.HEADER_STAT_AVERAGE_POWER -> R.string.hdr_karoo_avg_power
                else -> R.string.hdr_none
            })
        }
        for (slot in 1..5) {
            noRouteHeaderCard.addView(TextView(this).apply {
                text = getString(if (slot <= 3) R.string.setting_header_slot else R.string.setting_header_slot_landscape, slot)
                textSize = 12f
                setTextColor(Color.LTGRAY)
                setPadding(0, 6, 0, 0)
            })
            noRouteHeaderCard.addView(Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, noRouteLabels)
                setSelection(AppPreferences.NOROUTE_STAT_KEYS.indexOf(prefs.headerStatNoRoute(slot)).coerceAtLeast(0))
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                        prefs.setHeaderStatNoRoute(slot, AppPreferences.NOROUTE_STAT_KEYS[position])
                    }
                    override fun onNothingSelected(parent: AdapterView<*>?) {}
                }
            })
        }
        addSettingsGroup(getString(R.string.group_pro_horizon), android.R.drawable.ic_menu_directions,
            "#8ACCF5", "#075985", "#1C2630", "#E6F3FB",
            { getString(R.string.group_pro_horizon_summary, settingState(prefs.roadHorizonEnabled), fmtDist(prefs.horizonDistanceM)) },
            listOf(roadHorizonCard), tabProContainer, refreshProGroupSummaries)
        addSettingsGroup(getString(R.string.group_pro_prediction), android.R.drawable.ic_menu_compass,
            "#D1B3F5", "#6B21A8", "#292231", "#F2EAF9",
            { getString(R.string.group_pro_prediction_summary) },
            listOf(predictionCard), tabProContainer, refreshProGroupSummaries)
        addSettingsGroup(getString(R.string.group_pro_terrain), android.R.drawable.ic_menu_mapmode,
            "#87E2BC", "#126F49", "#1E2529", "#E5F4EB",
            { horizonCoverageSummary ?: getString(R.string.horizon_cover_unknown) },
            terrainCards, tabProContainer, refreshProGroupSummaries)
        addSettingsGroup(getString(R.string.group_pro_header), android.R.drawable.ic_menu_info_details,
            "#7DDDD1", "#0F766E", "#1D2D2C", "#E5F6F3",
            { getString(R.string.group_pro_header_summary) },
            listOf(noRouteHeaderCard), tabProContainer, refreshProGroupSummaries)
        addSettingsGroup(getString(R.string.group_pro_riding), android.R.drawable.ic_menu_mylocation,
            "#FDBA74", "#9A3412", "#30251E", "#FFF0E4",
            { getString(R.string.group_pro_riding_summary, listOf(prefs.smartZoomEnabled, prefs.oasisTrackingEnabled,
                prefs.switchbackRenderingEnabled, prefs.energyManagementEnabled).count { it }) },
            listOf(smartZoomCard, oasisCard, switchbackCard, energyCard), tabProContainer, refreshProGroupSummaries)
        addSettingsGroup(getString(R.string.group_pro_diagnostics), android.R.drawable.ic_menu_manage,
            "#FDA4A4", "#9F1239", "#302126", "#FCEAEC",
            { getString(R.string.group_pro_diagnostics_summary) },
            listOf(diagnosticsCard), tabProContainer, refreshProGroupSummaries)
        refreshProSummaries = { refreshProGroupSummaries.forEach { it() } }

        // ==========================================
        // PESTAÑA 6: ELITE (PAYWALL)
        // ==========================================
        val unlockTitle = TextView(this).apply {
            textSize = 14f
            gravity = Gravity.CENTER
            minHeight = headerDp(44)
            isFocusable = true
        }
        tabEliteContainer.addView(unlockTitle)
        
        val licenseCard = createCardContainer()
        val licenseInput = android.widget.EditText(this).apply {
            hint = getString(R.string.elite_hint_license)
            setHintTextColor(Color.parseColor("#71717A"))
            setTextColor(Color.WHITE)
            textSize = 14f
            setText(prefs.licenseKey)
            isSingleLine = true
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 8 }
        }
        
        val activateBtn = Button(this).apply {
            text = getString(R.string.elite_btn_activate)
            textSize = 12f
            tag = PanelTheme.KEEP
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2563EB")) // Blue
                cornerRadius = 12f
            }
        }
        
        licenseCard.addView(licenseInput)
        licenseCard.addView(activateBtn)
        tabEliteContainer.addView(licenseCard)
        fun updateLicenseSection(expanded: Boolean) {
            val unlocked = prefs.isEliteUnlocked
            val status = getString(if (unlocked) R.string.elite_status_unlocked else R.string.elite_status_locked)
            licenseCard.visibility = if (expanded) View.VISIBLE else View.GONE
            unlockTitle.text = "$status  ${if (expanded) "▼" else "▶"}"
            unlockTitle.setTextColor(if (unlocked) {
                if (PanelTheme.isLight) Color.parseColor("#047857") else Color.GREEN
            } else {
                if (PanelTheme.isLight) Color.parseColor("#B91C1C") else Color.RED
            })
            unlockTitle.contentDescription = getString(if (expanded) R.string.settings_expanded else R.string.settings_collapsed, status)
        }
        unlockTitle.setOnClickListener {
            val expanded = licenseCard.visibility != View.VISIBLE
            if (!expanded) {
                licenseInput.clearFocus()
                (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                    .hideSoftInputFromWindow(licenseInput.windowToken, 0)
            }
            updateLicenseSection(expanded)
        }
        updateLicenseSection(!prefs.isEliteUnlocked)
        


        // Strava Mock
        val stravaCard = createCardContainer()
        val switchStrava = Switch(this).apply {
            text = getString(R.string.elite_strava_segments)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.stravaSegmentsEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, isChecked -> prefs.stravaSegmentsEnabled = isChecked }
        }
        stravaCard.addView(switchStrava)
        
        // Weather Mock
        val weatherCard = createCardContainer()
        val switchWeather = Switch(this).apply {
            text = getString(R.string.elite_weather_overlay)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.weatherOverlayEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, isChecked -> prefs.weatherOverlayEnabled = isChecked }
        }
        weatherCard.addView(switchWeather)
        
        // Radar Altimetrico
        val radarCard = createCardContainer()
        val switchRadar = Switch(this).apply {
            text = getString(R.string.elite_radar_enabled)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteRadarEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, isChecked -> prefs.eliteRadarEnabled = isChecked }
        }
        radarCard.addView(switchRadar)
        // Esquinas del radar según su posición en la página (arriba: solo redondea las de arriba; abajo: solo las de abajo)
        radarCard.addView(TextView(this).apply {
            text = getString(R.string.setting_radar_corners)
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(0, 8, 0, 0)
        })
        val cornerModes = listOf("", "top", "bottom")
        val cornerLabels = listOf(getString(R.string.radar_corners_all), getString(R.string.radar_corners_top), getString(R.string.radar_corners_bottom))
        val cornerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 8, 0, 8) }
        }
        val cornerButtons = mutableListOf<android.widget.Button>()
        cornerModes.forEachIndexed { i, mode ->
            val btn = createSegmentButton(cornerLabels[i], prefs.eliteRadarCorners == mode) {
                prefs.eliteRadarCorners = mode
                updateSegmentActiveStates(cornerButtons, i)
            }
            cornerButtons.add(btn)
            cornerRow.addView(btn)
        }
        radarCard.addView(cornerRow)
        
        // Opción: Texturizado por Superficie (Gravel/MTB) (Elite)
        val showSurfaceTexturesCard = createCardContainer()
        val switchShowSurfaceTextures = Switch(this).apply {
            text = getString(R.string.setting_show_surface_textures)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.showSurfaceTextures
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, isChecked ->
                prefs.showSurfaceTextures = isChecked
            }
        }
        showSurfaceTexturesCard.addView(switchShowSurfaceTextures)
        
        // Radar Resolution Spinner (ahora en la pestaña 3D)
        val radarResLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 16)
        }
        val radarResTitle = TextView(this).apply {
            text = Units.localize(this@MainActivity, getString(R.string.label_radar_resolution))
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 8)
            alpha = if (prefs.isEliteUnlocked) 1.0f else 0.5f
        }
        radarResLayout.addView(radarResTitle)
        
        val radarResSpinner = Spinner(this).apply {
            isEnabled = prefs.isEliteUnlocked
            val options = arrayOf(
                getString(R.string.radar_resolution_auto),
                unitLabel(20, R.string.radar_resolution_20m),
                unitLabel(50, R.string.radar_resolution_50m),
                unitLabel(100, R.string.radar_resolution_100m),
                unitLabel(150, R.string.radar_resolution_150m),
                unitLabel(300, R.string.radar_resolution_300m),
                unitLabel(500, R.string.radar_resolution_500m),
                unitLabel(1000, R.string.radar_resolution_1km)
            )
            val adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, options)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            this.adapter = adapter
            
            val currentRes = prefs.eliteRadarResolution
            setSelection(when(currentRes) {
                1000 -> 7
                500 -> 6
                300 -> 5
                150 -> 4
                100 -> 3
                50 -> 2
                20 -> 1
                else -> 0
            })
            
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val newRes = when(position) {
                        7 -> 1000
                        6 -> 500
                        5 -> 300
                        4 -> 150
                        3 -> 100
                        2 -> 50
                        1 -> 20
                        else -> 0
                    }
                    prefs.eliteRadarResolution = newRes
                    (view as? TextView)?.setTextColor(Color.parseColor("#4CAF50"))
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        radarResLayout.addView(radarResSpinner)
        // La resolución de bloque afecta también al perfil 3D: va en la pestaña 3D justo encima de "% medio por bloque"
        val radarResIdx = blockCleanCard.indexOfChild(blockAvgSwitch)
        blockCleanCard.addView(radarResLayout, radarResIdx)
        blockCleanCard.addView(thinDivider(), radarResIdx + 1)
        val radarResNoteCard = createCardContainer()
        radarResNoteCard.addView(TextView(this).apply {
            text = getString(R.string.elite_block_resolution_moved)
            textSize = 13f
            setTextColor(Color.LTGRAY)
        })
        
        // Map Overlay Mode Spinner
        val mapOverlayCard = createCardContainer()
        val mapOverlayLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 16)
        }
        val mapOverlayTitle = TextView(this).apply {
            text = getString(R.string.elite_map_overlay_mode)
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 8)
            alpha = if (prefs.isEliteUnlocked) 1.0f else 0.5f
        }
        mapOverlayLayout.addView(mapOverlayTitle)
        
        val mapOverlaySpinner = Spinner(this).apply {
            isEnabled = prefs.isEliteUnlocked
            val options = arrayOf(
                getString(R.string.elite_map_overlay_off),
                getString(R.string.elite_map_overlay_climbs),
                getString(R.string.elite_map_overlay_all)
            )
            val adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, options)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            this.adapter = adapter
            
            // Set initial selection
            val currentMode = prefs.eliteMapOverlayMode
            setSelection(when(currentMode) {
                "all" -> 2
                "climbs" -> 1
                else -> 0
            })
            
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val newMode = when(position) {
                        2 -> "all"
                        1 -> "climbs"
                        else -> "off"
                    }
                    prefs.eliteMapOverlayMode = newMode
                    (view as? TextView)?.setTextColor(Color.parseColor("#4CAF50"))
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        mapOverlayLayout.addView(mapOverlaySpinner)
        
        val switchSmoothMap = Switch(this).apply {
            text = getString(R.string.setting_smooth_map_overlay)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteSmoothMapOverlayEnabled
            isEnabled = prefs.isEliteUnlocked
            setPadding(0, 16, 0, 0)
            setOnCheckedChangeListener { _, v -> prefs.eliteSmoothMapOverlayEnabled = v }
        }
        mapOverlayLayout.addView(switchSmoothMap)

        mapOverlayCard.addView(mapOverlayLayout)

        // ── Radar ELITE sub-features ─────────────────────────────────────────

        // Ghost / Virtual Pacer
        val ghostCard = createCardContainer()
        val ghostLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val switchGhost = Switch(this).apply {
            text = getString(R.string.label_ghost)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteGhostEnabled
            isEnabled = prefs.isEliteUnlocked
        }
        ghostLayout.addView(switchGhost)

        // Contenedor desplegable del estilo de visualización de KGhost
        val ghostStyleLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 10, 0, 0)
            visibility = if (prefs.eliteGhostEnabled) View.VISIBLE else View.GONE
        }
        val ghostStyleTitle = TextView(this).apply {
            text = getString(R.string.label_ghost_style)
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, 4)
            alpha = if (prefs.isEliteUnlocked) 1.0f else 0.5f
        }
        ghostStyleLayout.addView(ghostStyleTitle)

        val ghostStyleOptions = listOf(
            Pair("classic", getString(R.string.ghost_style_classic)),
            Pair("velon", getString(R.string.ghost_style_velon)),
            Pair("pursuit", getString(R.string.ghost_style_pursuit)),
            Pair("tissot", getString(R.string.ghost_style_tissot))
        )
        val ghostStyleSpinner = Spinner(this).apply {
            isEnabled = prefs.isEliteUnlocked
            val adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, ghostStyleOptions.map { it.second })
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            this.adapter = adapter

            val currentIdx = ghostStyleOptions.indexOfFirst { it.first == prefs.eliteGhostStyle }.coerceAtLeast(0)
            setSelection(currentIdx)

            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (position in ghostStyleOptions.indices) {
                        prefs.eliteGhostStyle = ghostStyleOptions[position].first
                        (view as? TextView)?.setTextColor(Color.parseColor("#38BDF8"))
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        ghostStyleLayout.addView(ghostStyleSpinner)
        ghostLayout.addView(ghostStyleLayout)

        switchGhost.setOnCheckedChangeListener { _, isChecked ->
            prefs.eliteGhostEnabled = isChecked
            ghostStyleLayout.visibility = if (isChecked) View.VISIBLE else View.GONE
        }

        ghostCard.addView(ghostLayout)

        // Energy Bar
        val energyBarCard = createCardContainer()
        val switchEnergyBar = Switch(this).apply {
            text = getString(R.string.label_energy_bar)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteEnergyBarEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.eliteEnergyBarEnabled = v }
        }
        energyBarCard.addView(switchEnergyBar)

        // POI Ruler
        val poiRulerCard = createCardContainer()
        val switchPoiRuler = Switch(this).apply {
            text = getString(R.string.label_poi_icons)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.elitePoiRulerEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.elitePoiRulerEnabled = v }
        }
        poiRulerCard.addView(switchPoiRuler)

        // Histogram
        val histCard = createCardContainer()
        val switchHist = Switch(this).apply {
            text = getString(R.string.label_histogram)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteHistogramEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.eliteHistogramEnabled = v }
        }
        histCard.addView(switchHist)

        // Radar 3D
        val radar3dCard = createCardContainer()
        val switchRadar3d = Switch(this).apply {
            text = getString(R.string.label_radar_3d)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteRadar3dEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.eliteRadar3dEnabled = v }
        }
        radar3dCard.addView(switchRadar3d)
        
        // --- THEME SELECTOR ---
        val themeLabel = TextView(this).apply {
            text = getString(R.string.label_radar_theme)
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(0, 16, 0, 8)
        }
        radar3dCard.addView(themeLabel)
        
        val themes = arrayOf(getString(R.string.theme_standard), getString(R.string.theme_oasis), getString(R.string.theme_crucibles), getString(R.string.theme_mist), getString(R.string.theme_forcefield))
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 8, 0, 8) }
        }
        val themeButtons = mutableListOf<android.widget.Button>()
        themes.forEach { theme ->
            val shortName = when (theme) {
                getString(R.string.theme_standard) -> getString(R.string.theme_classic_alt)
                getString(R.string.theme_crucibles) -> getString(R.string.theme_crucible_alt)
                getString(R.string.theme_forcefield) -> getString(R.string.theme_forcefield_alt)
                else -> theme
            }
            val btn = createSegmentButton(shortName, prefs.eliteRadarTheme == theme) {
                prefs.eliteRadarTheme = theme
                updateSegmentActiveStates(themeButtons, themes.indexOf(theme))
            }
            themeButtons.add(btn)
            themeRow.addView(btn)
        }
        radar3dCard.addView(themeRow)


        // Radar Alerts (Avisos Dinámicos)
        val radarAlertsCard = createCardContainer()
        val switchRadarAlerts = Switch(this).apply {
            text = getString(R.string.label_alerts_radar)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteRadarAlertsEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.eliteRadarAlertsEnabled = v }
        }
        radarAlertsCard.addView(switchRadarAlerts)
        // Power Guide (Pacing Dinámico)
        val powerGuideCard = createCardContainer()
        val switchPowerGuide = Switch(this).apply {
            text = getString(R.string.setting_power_guide)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.elitePowerGuideEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, isChecked ->
                prefs.elitePowerGuideEnabled = isChecked
            }
        }
        powerGuideCard.addView(switchPowerGuide)

        // Smooth Gradients
        val smoothGradientsCard = createCardContainer()
        val switchSmoothGradients = Switch(this).apply {
            text = getString(R.string.setting_smooth_gradients)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteSmoothGradientsEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, isChecked ->
                prefs.eliteSmoothGradientsEnabled = isChecked
            }
        }
        smoothGradientsCard.addView(switchSmoothGradients)

        // Profile TV 2D Rotate
        val profileTvRotateCard = createCardContainer()
        val switchProfileTvRotate = Switch(this).apply {
            text = getString(R.string.pref_elite_profile_tv_2d_rotate_title)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteProfileTv2dRotate
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, isChecked ->
                prefs.eliteProfileTv2dRotate = isChecked
            }
        }
        val textProfileTvRotateDesc = TextView(this).apply {
            text = getString(R.string.pref_elite_profile_tv_2d_rotate_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 0)
        }
        profileTvRotateCard.addView(switchProfileTvRotate)
        profileTvRotateCard.addView(textProfileTvRotateDesc)

        // Profile TV Neon Color Selector
        val profileTvColorCard = createCardContainer()
        val profileTvColorLabel = createSectionLabel(getString(R.string.pref_elite_profile_tv_color_title))
        profileTvColorCard.addView(profileTvColorLabel)

        val neonColors = listOf(
            "green" to getString(R.string.color_neon_green),
            "white" to getString(R.string.color_neon_white),
            "blue" to getString(R.string.color_neon_blue),
            "yellow" to getString(R.string.color_neon_yellow),
            "red" to getString(R.string.color_neon_red),
            "purple" to getString(R.string.color_neon_purple)
        )

        val colorButtons = mutableListOf<Button>()
        val colorRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 6 }
        }
        val colorRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        neonColors.forEachIndexed { idx, pair ->
            val colorKey = pair.first
            val colorName = pair.second
            val isActive = prefs.eliteProfileTvColor == colorKey
            val btn = createSegmentButton(colorName, isActive) {
                prefs.eliteProfileTvColor = colorKey
                updateSegmentActiveStates(colorButtons, idx)
            }.apply {
                isEnabled = prefs.isEliteUnlocked
            }
            colorButtons.add(btn)
            if (idx < 3) colorRow1.addView(btn) else colorRow2.addView(btn)
        }

        profileTvColorCard.addView(colorRow1)
        profileTvColorCard.addView(colorRow2)

        // Highlight Climbs on Route Profile
        val highlightClimbsCard = createCardContainer()
        val switchHighlightClimbs = Switch(this).apply {
            text = getString(R.string.pref_elite_highlight_climbs_title)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteHighlightClimbs
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, isChecked ->
                prefs.eliteHighlightClimbs = isChecked
            }
        }
        val textHighlightClimbsDesc = TextView(this).apply {
            text = getString(R.string.pref_elite_highlight_climbs_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 0)
        }
        highlightClimbsCard.addView(switchHighlightClimbs)
        highlightClimbsCard.addView(textHighlightClimbsDesc)

        // Show Climb Names in TV Profile
        val profileTvClimbNamesCard = createCardContainer()
        val switchProfileTvClimbNames = Switch(this).apply {
            text = getString(R.string.pref_elite_profile_tv_show_climb_names_title)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteProfileTvShowClimbNames
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, isChecked ->
                prefs.eliteProfileTvShowClimbNames = isChecked
            }
        }
        val textProfileTvClimbNamesDesc = TextView(this).apply {
            text = getString(R.string.pref_elite_profile_tv_show_climb_names_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 0)
        }
        profileTvClimbNamesCard.addView(switchProfileTvClimbNames)
        profileTvClimbNamesCard.addView(textProfileTvClimbNamesDesc)

        // Custom POI Climbs (Puertos Definidos por Usuario)
        val customClimbsCard = createCardContainer()
        customClimbsCard.orientation = LinearLayout.VERTICAL
        val switchCustomClimbs = Switch(this).apply {
            text = getString(R.string.pref_elite_custom_climbs_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.eliteCustomClimbsEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, isChecked ->
                prefs.eliteCustomClimbsEnabled = isChecked
            }
        }
        val textCustomClimbsDesc = TextView(this).apply {
            text = getString(R.string.pref_elite_custom_climbs_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 0)
        }
        customClimbsCard.addView(switchCustomClimbs)
        customClimbsCard.addView(textCustomClimbsDesc)

        // Power Zone Bar
        val powerBarCard = createCardContainer()
        powerBarCard.orientation = LinearLayout.VERTICAL

        val switchPowerBar = Switch(this).apply {
            text = getString(R.string.label_training_zone_bar)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.elitePowerBarEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.elitePowerBarEnabled = v }
        }
        powerBarCard.addView(switchPowerBar)

        eliteFtpInfo = TextView(this).apply {
            text = getString(R.string.elite_ftp_from_3d, prefs.userFtp)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 0)
        }
        powerBarCard.addView(eliteFtpInfo)

        // ── Voice Copilot Alerts (Elite) ───────────────────────────────────────

        val voiceCard = createCardContainer()
        voiceCard.orientation = LinearLayout.VERTICAL

        val switchVoiceMaster = Switch(this).apply {
            text = getString(R.string.elite_voice_director_title)
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = prefs.voiceDirectorEnabled
            isEnabled = prefs.isEliteUnlocked
        }
        val textVoiceMasterDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_director_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 12)
        }
        voiceCard.addView(switchVoiceMaster)
        voiceCard.addView(textVoiceMasterDesc)

        // Sub-opciones de voz contenidas en un layout desplegable
        val voiceOptionsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val switchVoiceClimbs = Switch(this).apply {
            text = getString(R.string.elite_voice_climbs_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voiceClimbsEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voiceClimbsEnabled = v }
        }
        val textVoiceClimbsDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_climbs_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 8)
        }
        voiceOptionsLayout.addView(switchVoiceClimbs)
        voiceOptionsLayout.addView(textVoiceClimbsDesc)
        val switchVoiceClimbSummary = Switch(this).apply {
            text = getString(R.string.elite_voice_climb_summary_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voiceClimbSummaryEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voiceClimbSummaryEnabled = v }
        }
        val textVoiceClimbSummaryDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_climb_summary_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 8)
        }
        voiceOptionsLayout.addView(switchVoiceClimbSummary)
        voiceOptionsLayout.addView(textVoiceClimbSummaryDesc)

        // Endurecimiento de pendiente
        val switchVoiceSteep = Switch(this).apply {
            text = getString(R.string.elite_voice_steep_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voiceSteepEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voiceSteepEnabled = v }
        }
        val textVoiceSteepDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_steep_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 4)
        }
        voiceOptionsLayout.addView(switchVoiceSteep)
        voiceOptionsLayout.addView(textVoiceSteepDesc)

        // Selector de umbral de pendiente (%)
        val steepThresholdLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 8)
        }
        val steepThresholdLabel = TextView(this).apply {
            text = getString(R.string.elite_voice_steep_threshold_title) + ": "
            textSize = 13f
            setTextColor(Color.LTGRAY)
        }
        val steepThresholdSpinner = Spinner(this).apply {
            isEnabled = prefs.isEliteUnlocked
            val options = arrayOf("6%", "7%", "8%", "9%", "10%", "12%")
            val values = doubleArrayOf(6.0, 7.0, 8.0, 9.0, 10.0, 12.0)
            val adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, options)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            this.adapter = adapter
            val currentVal = prefs.voiceSteepThreshold
            val idx = values.indexOfFirst { Math.abs(it - currentVal) < 0.5 }.coerceAtLeast(2)
            setSelection(idx)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    prefs.voiceSteepThreshold = values[pos]
                    (v as? TextView)?.setTextColor(Color.parseColor("#4CAF50"))
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        steepThresholdLayout.addView(steepThresholdLabel)
        steepThresholdLayout.addView(steepThresholdSpinner)
        voiceOptionsLayout.addView(steepThresholdLayout)

        // Muros extremos
        val switchVoiceWall = Switch(this).apply {
            text = getString(R.string.elite_voice_gear_wall_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voiceGearWallEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voiceGearWallEnabled = v }
        }
        val textVoiceWallDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_gear_wall_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 8)
        }
        voiceOptionsLayout.addView(switchVoiceWall)
        voiceOptionsLayout.addView(textVoiceWallDesc)

        // Herraduras (Apex)
        val switchVoiceHairpins = Switch(this).apply {
            text = getString(R.string.elite_voice_hairpins_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voiceHairpinsEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voiceHairpinsEnabled = v }
        }
        val textVoiceHairpinsDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_hairpins_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 8)
        }
        voiceOptionsLayout.addView(switchVoiceHairpins)
        voiceOptionsLayout.addView(textVoiceHairpinsDesc)

        // KGhost Rival Gap
        val switchVoiceKGhost = Switch(this).apply {
            text = getString(R.string.elite_voice_kghost_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voiceKGhostEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voiceKGhostEnabled = v }
        }
        val textVoiceKGhostDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_kghost_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 4)
        }
        voiceOptionsLayout.addView(switchVoiceKGhost)
        voiceOptionsLayout.addView(textVoiceKGhostDesc)

        // Intervalo KGhost
        val kghostIntervalLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 8)
        }
        val kghostIntervalLabel = TextView(this).apply {
            text = getString(R.string.elite_voice_kghost_interval_title) + ": "
            textSize = 13f
            setTextColor(Color.LTGRAY)
        }
        val kghostIntervalSpinner = Spinner(this).apply {
            isEnabled = prefs.isEliteUnlocked
            val options = arrayOf(withImperial("500 m", 500.0), withImperial("1000 m (1 km)", 1000.0), withImperial("2000 m (2 km)", 2000.0), withImperial("5000 m (5 km)", 5000.0))
            val values = doubleArrayOf(500.0, 1000.0, 2000.0, 5000.0)
            val adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, options)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            this.adapter = adapter
            val currentInterval = prefs.voiceKGhostIntervalMeters
            val idx = values.indexOfFirst { Math.abs(it - currentInterval) < 100.0 }.coerceAtLeast(1)
            setSelection(idx)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    prefs.voiceKGhostIntervalMeters = values[pos]
                    (v as? TextView)?.setTextColor(Color.parseColor("#4CAF50"))
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        kghostIntervalLayout.addView(kghostIntervalLabel)
        kghostIntervalLayout.addView(kghostIntervalSpinner)
        voiceOptionsLayout.addView(kghostIntervalLayout)

        // Puntos de agua (POIs)
        val switchVoicePois = Switch(this).apply {
            text = getString(R.string.elite_voice_pois_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voicePoisEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voicePoisEnabled = v }
        }
        val textVoicePoisDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_pois_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 8)
        }
        voiceOptionsLayout.addView(switchVoicePois)
        voiceOptionsLayout.addView(textVoicePoisDesc)

        // Hitos de Desnivel Acumulado (Elevation Milestones)
        val switchVoiceElevationMilestones = Switch(this).apply {
            text = getString(R.string.elite_voice_elevation_milestones_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voiceElevationMilestonesEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voiceElevationMilestonesEnabled = v }
        }
        val textVoiceElevationDesc = TextView(this).apply {
            text = Units.localize(this@MainActivity, getString(R.string.elite_voice_elevation_milestones_desc))
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 8)
        }
        voiceOptionsLayout.addView(switchVoiceElevationMilestones)
        voiceOptionsLayout.addView(textVoiceElevationDesc)

        // Resumen Periódico de Marcha (Periodic Summary)
        val switchVoicePeriodic = Switch(this).apply {
            text = getString(R.string.elite_voice_periodic_report_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voicePeriodicReportEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voicePeriodicReportEnabled = v }
        }
        val textVoicePeriodicDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_periodic_report_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 4)
        }
        voiceOptionsLayout.addView(switchVoicePeriodic)
        voiceOptionsLayout.addView(textVoicePeriodicDesc)

        // Intervalo del Resumen Periódico
        val periodicIntervalLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 8)
        }
        val periodicIntervalLabel = TextView(this).apply {
            text = getString(R.string.elite_voice_periodic_interval_title) + ": "
            textSize = 13f
            setTextColor(Color.LTGRAY)
        }
        val periodicIntervalSpinner = Spinner(this).apply {
            isEnabled = prefs.isEliteUnlocked
            val options = arrayOf(withImperial("3 km", 3000.0), withImperial("5 km", 5000.0), withImperial("10 km", 10000.0), withImperial("15 km", 15000.0), withImperial("20 km", 20000.0))
            val values = doubleArrayOf(3.0, 5.0, 10.0, 15.0, 20.0)
            val adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, options)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            this.adapter = adapter
            val currentInterval = prefs.voicePeriodicIntervalKm
            val idx = values.indexOfFirst { Math.abs(it - currentInterval) < 0.5 }.coerceAtLeast(1)
            setSelection(idx)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    prefs.voicePeriodicIntervalKm = values[pos]
                    (v as? TextView)?.setTextColor(Color.parseColor("#4CAF50"))
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        periodicIntervalLayout.addView(periodicIntervalLabel)
        periodicIntervalLayout.addView(periodicIntervalSpinner)
        voiceOptionsLayout.addView(periodicIntervalLayout)

        // Alerta de Cadencia Baja en Subida (<60 rpm en rampas >8%)
        val switchVoiceCadence = Switch(this).apply {
            text = getString(R.string.elite_voice_cadence_alert_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voiceCadenceAlertEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voiceCadenceAlertEnabled = v }
        }
        val textVoiceCadenceDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_cadence_alert_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 8)
        }
        voiceOptionsLayout.addView(switchVoiceCadence)
        voiceOptionsLayout.addView(textVoiceCadenceDesc)

        // Tono de Atención Previo (Pre-Chime)
        val switchVoicePreChime = Switch(this).apply {
            text = getString(R.string.elite_voice_pre_chime_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voicePreChimeEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voicePreChimeEnabled = v }
        }
        val textVoicePreChimeDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_pre_chime_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 8)
        }
        voiceOptionsLayout.addView(switchVoicePreChime)
        voiceOptionsLayout.addView(textVoicePreChimeDesc)

        // Cambios de Superficie de Terreno (Gravel/MTB/Asfalto)
        val switchVoiceSurfaces = Switch(this).apply {
            text = getString(R.string.elite_voice_surfaces_title)
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = prefs.voiceSurfacesEnabled
            isEnabled = prefs.isEliteUnlocked
            setOnCheckedChangeListener { _, v -> prefs.voiceSurfacesEnabled = v }
        }
        val textVoiceSurfacesDesc = TextView(this).apply {
            text = getString(R.string.elite_voice_surfaces_desc)
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 2, 0, 8)
        }
        voiceOptionsLayout.addView(switchVoiceSurfaces)
        voiceOptionsLayout.addView(textVoiceSurfacesDesc)

        val voiceDetails = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (switchVoiceMaster.isChecked && prefs.isEliteUnlocked) View.VISIBLE else View.GONE
        }
        addSettingsGroup(getString(R.string.group_elite_voice_options), android.R.drawable.ic_lock_silent_mode_off,
            "#D1B3F5", "#6B21A8", "#292231", "#F2EAF9",
            { getString(R.string.group_elite_voice_options_summary) }, listOf(voiceOptionsLayout),
            voiceDetails, refreshEliteGroupSummaries)
        switchVoiceMaster.setOnCheckedChangeListener { _, isChecked ->
            prefs.voiceDirectorEnabled = isChecked
            voiceDetails.visibility = if (isChecked && prefs.isEliteUnlocked) View.VISIBLE else View.GONE
        }

        voiceCard.addView(voiceDetails)
        addSettingsGroup(getString(R.string.group_elite_radar), android.R.drawable.ic_menu_mapmode,
            "#8ACCF5", "#075985", "#1C2630", "#E6F3FB",
            { getString(R.string.group_elite_radar_summary) },
            listOf(radarCard, radar3dCard, radarResNoteCard, mapOverlayCard, smoothGradientsCard, showSurfaceTexturesCard, poiRulerCard),
            tabEliteContainer, refreshEliteGroupSummaries)
        addSettingsGroup(getString(R.string.group_elite_profile), android.R.drawable.ic_menu_gallery,
            "#87E2BC", "#126F49", "#1E2529", "#E5F4EB",
            { getString(R.string.group_elite_profile_summary) },
            listOf(profileTvRotateCard, profileTvColorCard, highlightClimbsCard, profileTvClimbNamesCard, customClimbsCard),
            tabEliteContainer, refreshEliteGroupSummaries)
        addSettingsGroup(getString(R.string.group_elite_ghost), android.R.drawable.ic_menu_myplaces,
            "#FDBA74", "#9A3412", "#30251E", "#FFF0E4",
            { getString(R.string.group_elite_ghost_summary) },
            listOf(ghostCard, energyBarCard, histCard), tabEliteContainer, refreshEliteGroupSummaries)
        addSettingsGroup(getString(R.string.group_elite_power), android.R.drawable.ic_menu_compass,
            "#F9B8B8", "#9F2525", "#302222", "#FCEAEA",
            { getString(R.string.group_elite_power_summary) },
            listOf(powerGuideCard, powerBarCard), tabEliteContainer, refreshEliteGroupSummaries)
        addSettingsGroup(getString(R.string.group_elite_voice), android.R.drawable.ic_btn_speak_now,
            "#D1B3F5", "#6B21A8", "#292231", "#F2EAF9",
            { getString(R.string.group_elite_voice_summary, settingState(prefs.isEliteUnlocked && prefs.voiceDirectorEnabled)) },
            listOf(voiceCard), tabEliteContainer, refreshEliteGroupSummaries)
        addSettingsGroup(getString(R.string.group_elite_integrations), android.R.drawable.ic_menu_share,
            "#F4D783", "#785600", "#2C291D", "#FAF3DD",
            { getString(R.string.group_elite_integrations_summary) },
            listOf(stravaCard, weatherCard), tabEliteContainer, refreshEliteGroupSummaries)

        licenseInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                activateBtn.performClick()
                true
            } else false
        }

        activateBtn.setOnClickListener {
            // Cerrar el teclado para dejar el resto de opciones accesibles
            licenseInput.clearFocus()
            (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .hideSoftInputFromWindow(licenseInput.windowToken, 0)

            val key = licenseInput.text.toString().trim()
            prefs.licenseKey = key
            val unlocked = prefs.isEliteUnlocked
            updateLicenseSection(!unlocked)
            
            // Dynamically enable/disable switches
            switchStrava.isEnabled = unlocked
            switchWeather.isEnabled = unlocked
            switchRadar.isEnabled = unlocked
            switchGhost.isEnabled = unlocked
            ghostStyleSpinner.isEnabled = unlocked
            ghostStyleTitle.alpha = if (unlocked) 1.0f else 0.5f
            ghostStyleLayout.visibility = if (switchGhost.isChecked) View.VISIBLE else View.GONE
            switchEnergyBar.isEnabled = unlocked
            switchPoiRuler.isEnabled = unlocked
            switchHist.isEnabled = unlocked
            switchRadar3d.isEnabled = unlocked
            switchPowerBar.isEnabled = unlocked
            switchRadarAlerts.isEnabled = unlocked
            switchPowerGuide.isEnabled = unlocked
            switchSmoothGradients.isEnabled = unlocked
            switchShowSurfaceTextures.isEnabled = unlocked
            switchProfileTvRotate.isEnabled = unlocked
            switchHighlightClimbs.isEnabled = unlocked
            switchProfileTvClimbNames.isEnabled = unlocked
            switchCustomClimbs.isEnabled = unlocked
            colorButtons.forEach { it.isEnabled = unlocked }
            radarResSpinner.isEnabled = unlocked
            mapOverlaySpinner.isEnabled = unlocked
            switchSmoothMap.isEnabled = unlocked
            radarResTitle.alpha = if (unlocked) 1.0f else 0.5f
            mapOverlayTitle.alpha = if (unlocked) 1.0f else 0.5f
            switchVoiceMaster.isEnabled = unlocked
            switchVoiceClimbs.isEnabled = unlocked
            switchVoiceClimbSummary.isEnabled = unlocked
            switchVoiceSteep.isEnabled = unlocked
            steepThresholdSpinner.isEnabled = unlocked
            switchVoiceWall.isEnabled = unlocked
            switchVoiceHairpins.isEnabled = unlocked
            switchVoiceKGhost.isEnabled = unlocked
            kghostIntervalSpinner.isEnabled = unlocked
            switchVoicePois.isEnabled = unlocked
            switchVoiceElevationMilestones.isEnabled = unlocked
            switchVoicePeriodic.isEnabled = unlocked
            periodicIntervalSpinner.isEnabled = unlocked
            switchVoiceCadence.isEnabled = unlocked
            switchVoicePreChime.isEnabled = unlocked
            switchVoiceSurfaces.isEnabled = unlocked
            voiceDetails.visibility = if (unlocked && switchVoiceMaster.isChecked) View.VISIBLE else View.GONE

            // Los interruptores se crearon bloqueados (apagados): reflejar el estado real al desbloquear
            if (unlocked) {
                switchVoiceSurfaces.isChecked = prefs.voiceSurfacesEnabled
                switchStrava.isChecked = prefs.stravaSegmentsEnabled
                switchWeather.isChecked = prefs.weatherOverlayEnabled
                switchRadar.isChecked = prefs.eliteRadarEnabled
                switchGhost.isChecked = prefs.eliteGhostEnabled
                switchEnergyBar.isChecked = prefs.eliteEnergyBarEnabled
                switchPoiRuler.isChecked = prefs.elitePoiRulerEnabled
                switchHist.isChecked = prefs.eliteHistogramEnabled
                switchRadar3d.isChecked = prefs.eliteRadar3dEnabled
                switchPowerBar.isChecked = prefs.elitePowerBarEnabled
                switchRadarAlerts.isChecked = prefs.eliteRadarAlertsEnabled
                switchPowerGuide.isChecked = prefs.elitePowerGuideEnabled
                switchSmoothGradients.isChecked = prefs.eliteSmoothGradientsEnabled
                switchShowSurfaceTextures.isChecked = prefs.showSurfaceTextures
                switchProfileTvRotate.isChecked = prefs.eliteProfileTv2dRotate
                switchHighlightClimbs.isChecked = prefs.eliteHighlightClimbs
                switchProfileTvClimbNames.isChecked = prefs.eliteProfileTvShowClimbNames
                switchCustomClimbs.isChecked = prefs.eliteCustomClimbsEnabled
                switchSmoothMap.isChecked = prefs.eliteSmoothMapOverlayEnabled
                switchVoiceMaster.isChecked = prefs.voiceDirectorEnabled
                switchVoiceClimbs.isChecked = prefs.voiceClimbsEnabled
                switchVoiceClimbSummary.isChecked = prefs.voiceClimbSummaryEnabled
                switchVoiceSteep.isChecked = prefs.voiceSteepEnabled
                switchVoiceWall.isChecked = prefs.voiceGearWallEnabled
                switchVoiceHairpins.isChecked = prefs.voiceHairpinsEnabled
                switchVoiceKGhost.isChecked = prefs.voiceKGhostEnabled
                switchVoicePois.isChecked = prefs.voicePoisEnabled
                switchVoiceElevationMilestones.isChecked = prefs.voiceElevationMilestonesEnabled
                switchVoicePeriodic.isChecked = prefs.voicePeriodicReportEnabled
                switchVoiceCadence.isChecked = prefs.voiceCadenceAlertEnabled
                switchVoicePreChime.isChecked = prefs.voicePreChimeEnabled
                voiceDetails.visibility = if (switchVoiceMaster.isChecked) View.VISIBLE else View.GONE
                val currentMode = prefs.eliteMapOverlayMode
                mapOverlaySpinner.setSelection(when(currentMode) {
                    "all" -> 2
                    "climbs" -> 1
                    else -> 0
                })
                val activeColorIdx = neonColors.indexOfFirst { it.first == prefs.eliteProfileTvColor }
                if (activeColorIdx >= 0) updateSegmentActiveStates(colorButtons, activeColorIdx)
            }
            refreshEliteGroupSummaries.forEach { it() }
            
            if (unlocked) {
                Toast.makeText(this, getString(R.string.elite_toast_unlocked), Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, getString(R.string.elite_toast_invalid), Toast.LENGTH_SHORT).show()
            }
        }

        // Final Button Layout
        val saveExitButton = Button(this).apply {
            text = getString(R.string.btn_save_and_exit)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(PanelTheme.colors.onSave)
            background = GradientDrawable().apply {
                setColor(PanelTheme.colors.save)
                cornerRadius = 22f
            }
            setPadding(28, 20, 28, 20)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 16
                bottomMargin = 16
            }
            setOnClickListener {
                Toast.makeText(this@MainActivity, getString(R.string.status_saved), Toast.LENGTH_SHORT).show()
                finish()
            }
        }

        // Selector de modo en la esquina del logo: luna en modo claro (pulsar = oscuro), sol en modo oscuro (pulsar = claro)
        val headerFrame = FrameLayout(this).apply { layoutParams = headerCard.layoutParams }
        headerCard.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        )
        headerFrame.addView(headerCard)
        val themeToggleDensity = resources.displayMetrics.density
        val themeToggleSize = (44 * themeToggleDensity).toInt()
        val themeTogglePad = (10 * themeToggleDensity).toInt()
        val themeToggle = ImageView(this).apply {
            val toLight = !PanelTheme.isLight
            setImageResource(if (toLight) R.drawable.ic_theme_sun else R.drawable.ic_theme_moon)
            setColorFilter(if (toLight) Color.parseColor("#FBBF24") else PanelTheme.colors.accent)
            contentDescription = getString(if (toLight) R.string.panel_theme_light else R.string.panel_theme_dark)
            setPadding(themeTogglePad, themeTogglePad, themeTogglePad, themeTogglePad)
            tag = PanelTheme.KEEP
            // La tarjeta tiene elevación propia; sin esto el icono quedaría por debajo
            elevation = 12 * themeToggleDensity
            layoutParams = FrameLayout.LayoutParams(themeToggleSize, themeToggleSize, Gravity.TOP or Gravity.END).apply {
                topMargin = (6 * themeToggleDensity).toInt()
                rightMargin = (6 * themeToggleDensity).toInt()
            }
            setOnClickListener {
                prefs.panelTheme = if (PanelTheme.isLight) PanelTheme.DARK else PanelTheme.LIGHT
                recreate()
            }
        }
        headerFrame.addView(themeToggle)
        rootLayout.addView(headerFrame)
        rootLayout.addView(tabBar)
        rootLayout.addView(tabEstiloContainer)
        rootLayout.addView(tab3dContainer)
        rootLayout.addView(tab2dContainer)
        rootLayout.addView(tabVamContainer)
        rootLayout.addView(tabProContainer)
        rootLayout.addView(tabEliteContainer)
        rootLayout.addView(saveExitButton)

        scrollView.addView(rootLayout)
        val pinnedTabs = FrameLayout(this).apply {
            setBackgroundColor(PanelTheme.colors.bg)
            setPadding(20, 0, 20, 16)
            visibility = View.GONE
            addView(pinnedTabBar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        val screen = FrameLayout(this).apply {
            addView(scrollView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(pinnedTabs, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        }
        scrollView.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            val pinned = scrollY >= headerFrame.bottom
            pinnedTabs.visibility = if (pinned) View.VISIBLE else View.GONE
            tabBar.importantForAccessibility = if (pinned) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        setContentView(screen)

        // Una sola escala tipográfica y los colores del tema en todo el panel
        PanelTheme.apply(screen)

        // Seleccionar pestaña por defecto (Tab 0: Estilo)
        selectTab(0)
    }

    private fun hasSpainMap(): Boolean =
        java.io.File("/sdcard/offline/maps").listFiles { f -> f.name.equals("spain.map", ignoreCase = true) }?.isNotEmpty() == true

    // Tarjeta para instalar el terreno de 5 m por provincias (solo para quien tiene el mapa de España en la Karoo)
    private fun buildTerrainPackCard(): LinearLayout {
        val card = createCardContainer()
        val packs = TerrainPacks(this)
        card.addView(TextView(this).apply {
            text = getString(R.string.terrain_pack_title); textSize = 15f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = Units.localize(this@MainActivity, getString(R.string.terrain_pack_desc)); textSize = 12f; setTextColor(Color.LTGRAY); setPadding(0, 4, 0, 8)
        })
        val spinner = Spinner(this)
        val status = TextView(this).apply { textSize = 12f; setTextColor(Color.LTGRAY); setPadding(0, 8, 0, 6); text = getString(R.string.terrain_pack_loading) }
        val button = Button(this).apply { isAllCaps = false; isEnabled = false; text = getString(R.string.terrain_pack_install) }
        var list = emptyList<TerrainPacks.Province>()
        var busy = false

        fun mb(b: Long) = (b / 1_048_576L).toInt()
        fun labelOf(p: TerrainPacks.Province, installed: Set<String>) =
            p.name + if (p.id in installed) " ✓" else ""

        fun refreshUi(keepSelection: Boolean = true) {
            val installed = packs.installedIds()
            val sel = if (keepSelection) spinner.selectedItemPosition.coerceAtLeast(0) else 0
            spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, list.map { labelOf(it, installed) })
            if (list.isNotEmpty()) spinner.setSelection(sel.coerceAtMost(list.size - 1))
            val p = list.getOrNull(spinner.selectedItemPosition)
            button.isEnabled = p != null
            button.text = when {
                busy -> getString(R.string.terrain_pack_cancel)
                p != null && p.id in installed -> getString(R.string.terrain_pack_delete)
                else -> getString(R.string.terrain_pack_install)
            }
            spinner.isEnabled = !busy
            if (!busy && list.isNotEmpty()) {
                status.text = getString(R.string.terrain_pack_installed_count, installed.size, list.size)
            }
        }

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                (view as? TextView)?.setTextColor(Color.parseColor("#4CAF50"))
                val p = list.getOrNull(position) ?: return
                if (!busy) button.text = if (p.id in packs.installedIds()) getString(R.string.terrain_pack_delete) else getString(R.string.terrain_pack_install)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        button.setOnClickListener {
            if (busy) { packs.cancel.set(true); return@setOnClickListener }
            val p = list.getOrNull(spinner.selectedItemPosition) ?: return@setOnClickListener
            if (p.id in packs.installedIds()) {
                button.isEnabled = false
                Thread {
                    packs.delete(p.id)
                    runOnUiThread {
                        android.widget.Toast.makeText(this, getString(R.string.terrain_pack_deleted), android.widget.Toast.LENGTH_LONG).show()
                        refreshUi(); refreshHorizonStatus()
                    }
                }.start()
                return@setOnClickListener
            }
            if (!ElevationManager.getInstance(this).isNetworkAllowed()) {
                android.widget.Toast.makeText(this, getString(R.string.terrain_pack_no_network), android.widget.Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            if (packs.freeBytes() < p.bytes + 50L * 1_048_576L) {
                android.widget.Toast.makeText(this, getString(R.string.terrain_pack_no_space, mb(p.bytes) + 50), android.widget.Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            busy = true
            refreshUi()
            Thread {
                val ok = packs.install(p) { done ->
                    runOnUiThread { status.text = getString(R.string.terrain_pack_progress, p.name, mb(done), mb(p.bytes)) }
                }
                runOnUiThread {
                    busy = false
                    val msg = when {
                        ok -> R.string.terrain_pack_done
                        packs.cancel.get() -> R.string.terrain_pack_cancelled
                        else -> R.string.terrain_pack_failed
                    }
                    android.widget.Toast.makeText(this, getString(msg), android.widget.Toast.LENGTH_LONG).show()
                    refreshUi(); refreshHorizonStatus()
                }
            }.start()
        }

        card.addView(spinner)
        card.addView(status)
        card.addView(button)
        card.addView(TextView(this).apply {
            text = getString(R.string.terrain_pack_attribution); textSize = 11f; setTextColor(Color.GRAY); setPadding(0, 10, 0, 2)
        })

        Thread {
            try {
                val result = packs.fetchIndex()
                runOnUiThread { list = result; refreshUi(false) }
            } catch (e: Exception) {
                android.util.Log.w("TerrainPacks", "index failed: ${e.message}")
                runOnUiThread { status.text = getString(R.string.terrain_pack_error) }
            }
        }.start()
        return card
    }

    private fun createCardContainer(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable().apply {
                setColor(PanelTheme.colors.card)
                setStroke(2, PanelTheme.colors.stroke)
                cornerRadius = 20f
            }
            setPadding(20, 16, 20, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 12
            }
        }
    }

    private fun createSectionLabel(textStr: String): TextView {
        return TextView(this).apply {
            text = textStr
            textSize = PanelTheme.SECTION
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(PanelTheme.colors.accent)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 4)
        }
    }

    private fun createValueText(textStr: String): TextView {
        return TextView(this).apply {
            text = textStr
            textSize = PanelTheme.VALUE
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(PanelTheme.colors.text)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 10)
        }
    }

    // Etiqueta de distancia del panel en las unidades elegidas; en métrico se usa la cadena traducida de siempre
    private fun unitLabel(meters: Int, metricRes: Int): String =
        if (Units.imperial(this)) Units.distImperial(meters.toDouble(), 2) else getString(metricRes)

    // Los avisos por voz siguen en métrico: con unidades imperiales se muestra además el equivalente
    private fun withImperial(metricLabel: String, meters: Double): String =
        if (Units.imperial(this)) "$metricLabel (${Units.distImperial(meters, 2)})" else metricLabel

    private fun createSegmentButton(textStr: String, isActive: Boolean, onClick: () -> Unit): Button {
        return FitButton(this).apply {
            text = textStr
            textSize = PanelTheme.BUTTON
            typeface = Typeface.DEFAULT_BOLD
            setPadding(3, 10, 3, 10)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f).apply {
                leftMargin = 3
                rightMargin = 3
            }
            applyButtonStyle(this, isActive)
            setOnClickListener { onClick() }
        }
    }

    private fun createActionButton(textStr: String, onClick: () -> Unit): Button {
        return FitButton(this).apply {
            text = textStr
            textSize = PanelTheme.BUTTON
            typeface = Typeface.DEFAULT_BOLD
            setPadding(12, 12, 12, 12)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f).apply {
                leftMargin = 6
                rightMargin = 6
            }
            applyButtonStyle(this, false)
            setOnClickListener { onClick() }
        }
    }

    private fun updateSegmentActiveStates(buttons: List<Button>, activeIndex: Int) {
        buttons.forEachIndexed { idx, btn ->
            applyButtonStyle(btn, idx == activeIndex)
        }
    }

    private fun applyButtonStyle(btn: Button, isActive: Boolean) {
        val pc = PanelTheme.colors
        if (isActive) {
            btn.setTextColor(pc.onAccent)
            btn.background = GradientDrawable().apply {
                setColor(pc.accent)
                cornerRadius = 14f
            }
        } else {
            btn.setTextColor(pc.onChip)
            btn.background = GradientDrawable().apply {
                setColor(pc.chip)
                cornerRadius = 14f
            }
        }
    }
}
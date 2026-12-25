package com.harissabtulibur.harpalauncher.ui.search

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.harissabtulibur.harpalauncher.util.ThemeManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Popup mengambang setengah layar di bawah Search Bar untuk perintah "hpcalc".
 * Berisi 4 mode (menu vertikal di sisi kanan):
 * 1. Basic Calculator (default)
 * 2. Scientific Calculator
 * 3. Konversi Satuan (100% offline: Berat, Panjang, Suhu, Luas, Volume, Kecepatan, Waktu, Data)
 * 4. Konversi Kurs (offline default + ambil kurs terbaru HTTPS opsional HANYA saat tab Kurs dibuka)
 */
class HpCalcOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    enum class CalcMode { BASIC, SCIENTIFIC, UNIT, CURRENCY }

    private var currentMode: CalcMode = CalcMode.BASIC
    private var currentPalette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")
    private var accentColor: Int = Color.parseColor("#3B82F6")
    private var exprText: String = ""
    private var resultText: String = "0"
    private var onCloseListener: (() -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val contentContainer: FrameLayout
    private val modeButtons = linkedMapOf<CalcMode, TextView>()

    // Offline fallback rates (value of 1 USD in target currency)
    private val currencyCodes = listOf("USD", "IDR", "EUR", "JPY", "GBP", "SGD", "MYR", "AUD", "CNY", "KRW")
    private val liveRatesPerUsd = linkedMapOf(
        "USD" to 1.0,
        "IDR" to 16000.0,
        "EUR" to 0.92,
        "JPY" to 154.0,
        "GBP" to 0.79,
        "SGD" to 1.34,
        "MYR" to 4.45,
        "AUD" to 1.53,
        "CNY" to 7.25,
        "KRW" to 1390.0
    )
    private var ratesStatusLabel: String = "Kurs default offline"
    private var hasFetchedCurrencyThisSession = false
    private var isFetchingCurrency = false
    private var currencyStatusView: TextView? = null
    private var currencyResultUpdater: (() -> Unit)? = null

    private val unitCategories = listOf(
        "Berat", "Panjang", "Suhu", "Luas", "Volume", "Kecepatan", "Waktu", "Data"
    )
    private val unitTables: Map<String, List<Pair<String, Double>>> = mapOf(
        "Berat" to listOf("mg" to 0.001, "g" to 1.0, "ons" to 100.0, "kg" to 1000.0, "kw" to 100_000.0, "ton" to 1_000_000.0, "lb" to 453.592, "oz" to 28.3495),
        "Panjang" to listOf("mm" to 0.001, "cm" to 0.01, "m" to 1.0, "km" to 1000.0, "in" to 0.0254, "ft" to 0.3048, "yd" to 0.9144, "mi" to 1609.344),
        "Suhu" to listOf("°C" to 1.0, "°F" to 2.0, "K" to 3.0),
        "Luas" to listOf("mm²" to 1e-6, "cm²" to 1e-4, "m²" to 1.0, "are" to 100.0, "ha" to 10_000.0, "km²" to 1_000_000.0, "ft²" to 0.092903),
        "Volume" to listOf("mL" to 0.001, "L" to 1.0, "m³" to 1000.0, "cc" to 0.001, "gal" to 3.78541, "cup" to 0.236588),
        "Kecepatan" to listOf("m/s" to 1.0, "km/h" to 0.277778, "mph" to 0.44704, "knot" to 0.514444),
        "Waktu" to listOf("ms" to 0.001, "detik" to 1.0, "menit" to 60.0, "jam" to 3600.0, "hari" to 86400.0, "minggu" to 604800.0),
        "Data" to listOf("B" to 1.0, "KB" to 1024.0, "MB" to 1024.0 * 1024.0, "GB" to 1024.0 * 1024.0 * 1024.0, "TB" to 1024.0 * 1024.0 * 1024.0 * 1024.0)
    )

    private val rootCard: LinearLayout
    private val sideMenu: LinearLayout

    init {
        val density = resources.displayMetrics.density
        val pad = (10 * density).toInt()
        setPadding(pad, (4 * density).toInt(), pad, pad)

        rootCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            elevation = 10 * density
        }
        val screenH = resources.displayMetrics.heightPixels.coerceAtLeast(1000)
        val targetH = (screenH * 0.48f).toInt().coerceIn((300 * density).toInt(), (460 * density).toInt())

        contentContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setPadding(dp(10), dp(10), dp(8), dp(10))
        }

        sideMenu = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(8), dp(6), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(74), ViewGroup.LayoutParams.MATCH_PARENT)
        }

        val modes = listOf(
            CalcMode.BASIC to "Basic",
            CalcMode.SCIENTIFIC to "Sci",
            CalcMode.UNIT to "Satuan",
            CalcMode.CURRENCY to "Kurs"
        )
        modes.forEach { (mode, label) ->
            val btn = TextView(context).apply {
                text = label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(4), dp(10), dp(4), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                ).apply {
                    bottomMargin = dp(6)
                }
                setOnClickListener { switchMode(mode) }
            }
            modeButtons[mode] = btn
            sideMenu.addView(btn)
        }

        val closeBtn = TextView(context).apply {
            text = "Tutup"
            textSize = 11f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(4), dp(8), dp(4), dp(8))
            setTextColor(Color.parseColor("#EF4444"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onCloseListener?.invoke() }
        }
        sideMenu.addView(closeBtn)

        rootCard.addView(contentContainer)
        rootCard.addView(sideMenu)

        addView(
            rootCard,
            LayoutParams(LayoutParams.MATCH_PARENT, targetH)
        )

        applyTheme(currentPalette, accentColor)
        renderCurrentMode()
    }

    fun setOnCloseListener(listener: () -> Unit) {
        onCloseListener = listener
    }

    fun applyTheme(palette: ThemeManager.ThemePalette, accent: Int) {
        currentPalette = palette
        accentColor = accent
        rootCard.background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(palette.surface)
            setStroke(dp(1.5f), ThemeManager.getOutlineColor(palette.id, 170))
        }
        sideMenu.background = GradientDrawable().apply {
            cornerRadii = floatArrayOf(0f, 0f, dp(18).toFloat(), dp(18).toFloat(), dp(18).toFloat(), dp(18).toFloat(), 0f, 0f)
            setColor(palette.subtleBg)
        }
        updateModeButtonsUi()
        renderCurrentMode()
    }

    fun switchMode(mode: CalcMode) {
        currentMode = mode
        updateModeButtonsUi()
        renderCurrentMode()
        if (mode == CalcMode.CURRENCY && !hasFetchedCurrencyThisSession && !isFetchingCurrency) {
            fetchLiveCurrencyRates()
        }
    }

    private fun updateModeButtonsUi() {
        val p = currentPalette
        modeButtons.forEach { (mode, tv) ->
            val active = mode == currentMode
            tv.background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (active) accentColor else p.cardBg)
                if (!active) setStroke(dp(1), ThemeManager.getOutlineColor(p.id, 120))
            }
            tv.setTextColor(if (active) ThemeManager.getContrastTextColor(accentColor) else p.textPrimary)
        }
    }

    private fun renderCurrentMode() {
        contentContainer.removeAllViews()
        currencyStatusView = null
        currencyResultUpdater = null
        when (currentMode) {
            CalcMode.BASIC -> renderCalculator(scientific = false)
            CalcMode.SCIENTIFIC -> renderCalculator(scientific = true)
            CalcMode.UNIT -> renderUnitConverter()
            CalcMode.CURRENCY -> renderCurrencyConverter()
        }
    }

    private fun renderCalculator(scientific: Boolean) {
        val p = currentPalette
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val displayCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(p.cardBg)
                setStroke(dp(1), ThemeManager.getOutlineColor(p.id, 110))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val exprView = TextView(context).apply {
            text = exprText.ifEmpty { "hpcalc" }
            textSize = 13f
            gravity = Gravity.END
            maxLines = 1
            setTextColor(p.textSecondary)
        }
        val resView = TextView(context).apply {
            text = resultText
            textSize = 24f
            gravity = Gravity.END
            maxLines = 1
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.textPrimary)
            setOnClickListener { copyToClipboard(resultText) }
        }
        displayCard.addView(exprView)
        displayCard.addView(resView)
        root.addView(displayCard)

        fun refreshDisplay(preview: Boolean) {
            exprView.text = exprText.ifEmpty { "0" }
            if (preview && exprText.isNotEmpty()) {
                val evaluated = evalMath(exprText)
                if (evaluated != null) {
                    resultText = formatNum(evaluated)
                }
            }
            resView.text = resultText
        }

        val rows: List<List<String>> = if (scientific) {
            listOf(
                listOf("sin", "cos", "tan", "log", "ln"),
                listOf("√", "x²", "^", "π", "e"),
                listOf("C", "⌫", "(", ")", "÷"),
                listOf("7", "8", "9", "!", "×"),
                listOf("4", "5", "6", "%", "−"),
                listOf("1", "2", "3", "0", "+"),
                listOf(".", "00", "=")
            )
        } else {
            listOf(
                listOf("C", "⌫", "%", "÷"),
                listOf("7", "8", "9", "×"),
                listOf("4", "5", "6", "−"),
                listOf("1", "2", "3", "+"),
                listOf("0", ".", "00", "=")
            )
        }

        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        rows.forEach { rowKeys ->
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                ).apply { bottomMargin = dp(4) }
            }
            rowKeys.forEach { key ->
                val isEquals = key == "="
                val isOp = key in setOf("÷", "×", "−", "+", "%", "sin", "cos", "tan", "log", "ln", "√", "x²", "^", "!")
                val isClear = key == "C" || key == "⌫"
                val weight = if (isEquals && scientific) 2f else 1f
                val bgCol = when {
                    isEquals -> accentColor
                    isClear -> Color.argb(40, 239, 68, 68)
                    isOp -> Color.argb(34, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                    else -> p.cardBg
                }
                val txtCol = when {
                    isEquals -> ThemeManager.getContrastTextColor(accentColor)
                    isClear -> Color.parseColor("#EF4444")
                    isOp -> if (p.isLight) p.iconTint else accentColor
                    else -> p.textPrimary
                }
                val btn = TextView(context).apply {
                    text = key
                    textSize = if (scientific) 13f else 15.5f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(txtCol)
                    background = GradientDrawable().apply {
                        cornerRadius = dp(10).toFloat()
                        setColor(bgCol)
                        if (!isEquals) setStroke(dp(1), ThemeManager.getOutlineColor(p.id, 95))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        weight
                    ).apply { marginEnd = dp(4) }
                    setOnClickListener {
                        when (key) {
                            "C" -> {
                                exprText = ""
                                resultText = "0"
                                refreshDisplay(false)
                            }
                            "⌫" -> {
                                if (exprText.isNotEmpty()) exprText = exprText.dropLast(1)
                                if (exprText.isEmpty()) resultText = "0"
                                refreshDisplay(true)
                            }
                            "=" -> {
                                val evaluated = evalMath(exprText)
                                if (evaluated != null) {
                                    resultText = formatNum(evaluated)
                                    exprText = resultText.replace(".", "").replace(",", ".")
                                        .takeIf { evaluated == evaluated.toLong().toDouble() }
                                        ?: evaluated.toString()
                                    refreshDisplay(false)
                                } else {
                                    resView.text = "Error"
                                }
                            }
                            "sin", "cos", "tan", "log", "ln" -> {
                                exprText += "$key("
                                refreshDisplay(false)
                            }
                            "√" -> {
                                exprText += "sqrt("
                                refreshDisplay(false)
                            }
                            "x²" -> {
                                exprText += "^2"
                                refreshDisplay(true)
                            }
                            "×" -> { exprText += "*"; refreshDisplay(false) }
                            "÷" -> { exprText += "/"; refreshDisplay(false) }
                            "−" -> { exprText += "-"; refreshDisplay(false) }
                            else -> {
                                exprText += key
                                refreshDisplay(true)
                            }
                        }
                    }
                }
                rowLayout.addView(btn)
            }
            grid.addView(rowLayout)
        }
        root.addView(grid)
        contentContainer.addView(root)
    }

    private fun renderUnitConverter() {
        val p = currentPalette
        val scroll = ScrollView(context)
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val title = TextView(context).apply {
            text = "Konversi Satuan (100% Offline)"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.textPrimary)
            setPadding(0, 0, 0, dp(8))
        }
        col.addView(title)

        val catSpinner = Spinner(context).apply {
            adapter = makeSpinnerAdapter(unitCategories)
        }
        val fromSpinner = Spinner(context)
        val toSpinner = Spinner(context)

        val input = EditText(context).apply {
            hint = "Masukkan angka..."
            setText("1")
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            setTextColor(p.textPrimary)
            setHintTextColor(p.textSecondary)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(p.cardBg)
                setStroke(dp(1), ThemeManager.getOutlineColor(p.id, 130))
            }
        }

        val resultCard = TextView(context).apply {
            text = "—"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(ThemeManager.getContrastTextColor(accentColor))
            setPadding(dp(12), dp(14), dp(12), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(accentColor)
            }
            setOnClickListener { copyToClipboard(text.toString()) }
        }

        fun updateConversion() {
            val cat = catSpinner.selectedItem?.toString() ?: return
            val fromUnit = fromSpinner.selectedItem?.toString() ?: return
            val toUnit = toSpinner.selectedItem?.toString() ?: return
            val raw = input.text?.toString()?.replace(",", ".")?.toDoubleOrNull()
            if (raw == null) {
                resultCard.text = "—"
                return
            }
            val converted = convertUnit(cat, raw, fromUnit, toUnit)
            resultCard.text = "${formatNum(converted)} $toUnit"
        }

        fun loadUnitsFor(cat: String) {
            val units = unitTables[cat]?.map { it.first }.orEmpty()
            fromSpinner.adapter = makeSpinnerAdapter(units)
            toSpinner.adapter = makeSpinnerAdapter(units)
            if (units.size >= 2) toSpinner.setSelection(1)
            updateConversion()
        }

        catSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                loadUnitsFor(unitCategories[position])
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        val recalcListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = updateConversion()
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        fromSpinner.onItemSelectedListener = recalcListener
        toSpinner.onItemSelectedListener = recalcListener
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = updateConversion()
        })

        col.addView(makeLabeled("Kategori", catSpinner))
        col.addView(makeLabeled("Nilai", input))
        val pairRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        pairRow.addView(makeLabeled("Dari", fromSpinner), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        pairRow.addView(makeLabeled("Ke", toSpinner), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(pairRow)
        col.addView(resultCard)

        val hint = TextView(context).apply {
            text = "Ketuk hasil untuk menyalin."
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(p.textSecondary)
            setPadding(0, dp(6), 0, 0)
        }
        col.addView(hint)
        scroll.addView(col)
        contentContainer.addView(scroll)
    }

    private fun renderCurrencyConverter() {
        val p = currentPalette
        val scroll = ScrollView(context)
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val title = TextView(context).apply {
            text = "Konversi Kurs Mata Uang"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(p.textPrimary)
            setPadding(0, 0, 0, dp(2))
        }
        val status = TextView(context).apply {
            text = ratesStatusLabel
            textSize = 11f
            setTextColor(p.textSecondary)
            setPadding(0, 0, 0, dp(8))
        }
        currencyStatusView = status
        col.addView(title)
        col.addView(status)

        val fromSpinner = Spinner(context).apply {
            adapter = makeSpinnerAdapter(currencyCodes)
            setSelection(currencyCodes.indexOf("USD").coerceAtLeast(0))
        }
        val toSpinner = Spinner(context).apply {
            adapter = makeSpinnerAdapter(currencyCodes)
            setSelection(currencyCodes.indexOf("IDR").coerceAtLeast(0))
        }
        val input = EditText(context).apply {
            hint = "Nominal..."
            setText("1")
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(p.textPrimary)
            setHintTextColor(p.textSecondary)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(p.cardBg)
                setStroke(dp(1), ThemeManager.getOutlineColor(p.id, 130))
            }
        }
        val resultCard = TextView(context).apply {
            text = "—"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(ThemeManager.getContrastTextColor(accentColor))
            setPadding(dp(12), dp(14), dp(12), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(accentColor)
            }
            setOnClickListener { copyToClipboard(text.toString()) }
        }

        fun updateCurrency() {
            val amount = input.text?.toString()?.replace(",", ".")?.toDoubleOrNull()
            val from = fromSpinner.selectedItem?.toString() ?: return
            val to = toSpinner.selectedItem?.toString() ?: return
            if (amount == null) {
                resultCard.text = "—"
                return
            }
            val fromRate = liveRatesPerUsd[from] ?: 1.0
            val toRate = liveRatesPerUsd[to] ?: 1.0
            val usd = amount / fromRate
            val out = usd * toRate
            resultCard.text = "${formatNum(out, 2)} $to"
        }
        currencyResultUpdater = { updateCurrency() }

        val listener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = updateCurrency()
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        fromSpinner.onItemSelectedListener = listener
        toSpinner.onItemSelectedListener = listener
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = updateCurrency()
        })

        col.addView(makeLabeled("Nominal", input))
        val pairRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        pairRow.addView(makeLabeled("Dari", fromSpinner), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        pairRow.addView(makeLabeled("Ke", toSpinner), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(pairRow)
        col.addView(resultCard)

        val refreshBtn = TextView(context).apply {
            text = "↻ Perbarui Kurs Online (Opsional)"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (p.isLight) p.iconTint else accentColor)
            setPadding(dp(10), dp(10), dp(10), dp(4))
            setOnClickListener { fetchLiveCurrencyRates() }
        }
        col.addView(refreshBtn)
        updateCurrency()
        scroll.addView(col)
        contentContainer.addView(scroll)
    }

    private fun fetchLiveCurrencyRates() {
        if (isFetchingCurrency) return
        isFetchingCurrency = true
        ratesStatusLabel = "Mengambil kurs terbaru..."
        currencyStatusView?.text = ratesStatusLabel
        Thread {
            val fetched = runCatching {
                val conn = (URL("https://open.er-api.com/v6/latest/USD").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val code = conn.responseCode
                if (code == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val rates = json.getJSONObject("rates")
                    val map = HashMap<String, Double>()
                    for (c in currencyCodes) {
                        if (rates.has(c)) map[c] = rates.getDouble(c)
                    }
                    conn.disconnect()
                    map
                } else {
                    conn.disconnect()
                    null
                }
            }.getOrNull()

            mainHandler.post {
                isFetchingCurrency = false
                if (!fetched.isNullOrEmpty()) {
                    fetched.forEach { (k, v) -> if (v > 0.0) liveRatesPerUsd[k] = v }
                    hasFetchedCurrencyThisSession = true
                    ratesStatusLabel = "Kurs online diperbarui (opsional)"
                } else {
                    ratesStatusLabel = "Mode offline — memakai kurs estimasi lokal"
                }
                currencyStatusView?.text = ratesStatusLabel
                currencyResultUpdater?.invoke()
            }
        }.start()
    }

    private fun makeLabeled(label: String, view: View): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            addView(TextView(context).apply {
                text = label
                textSize = 11f
                setTextColor(currentPalette.textSecondary)
                setPadding(0, 0, 0, dp(3))
            })
            addView(view)
        }
    }

    private fun makeSpinnerAdapter(items: List<String>): ArrayAdapter<String> {
        return object : ArrayAdapter<String>(context, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val tv = super.getView(position, convertView, parent) as TextView
                tv.setTextColor(currentPalette.textPrimary)
                tv.textSize = 13f
                return tv
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val tv = super.getDropDownView(position, convertView, parent) as TextView
                tv.setBackgroundColor(currentPalette.surface)
                tv.setTextColor(currentPalette.textPrimary)
                tv.setPadding(dp(12), dp(10), dp(12), dp(10))
                return tv
            }
        }
    }

    private fun convertUnit(category: String, value: Double, from: String, to: String): Double {
        if (from == to) return value
        if (category == "Suhu") {
            val c = when (from) {
                "°C" -> value
                "°F" -> (value - 32.0) * 5.0 / 9.0
                else -> value - 273.15
            }
            return when (to) {
                "°C" -> c
                "°F" -> c * 9.0 / 5.0 + 32.0
                else -> c + 273.15
            }
        }
        val list = unitTables[category] ?: return value
        val fFactor = list.firstOrNull { it.first == from }?.second ?: 1.0
        val tFactor = list.firstOrNull { it.first == to }?.second ?: 1.0
        return (value * fFactor) / tFactor
    }

    private fun copyToClipboard(text: String) {
        if (text.isBlank() || text == "—" || text == "Error") return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("hpcalc", text))
        Toast.makeText(context, "Disalin: $text", Toast.LENGTH_SHORT).show()
    }

    private fun formatNum(value: Double, maxDecimals: Int = 6): String {
        val clean = if (abs(value) < 1e-12) 0.0 else value
        val symbols = DecimalFormatSymbols(Locale("id", "ID"))
        val pattern = if (maxDecimals <= 2) "#,##0.##" else "#,##0.######"
        return DecimalFormat(pattern, symbols).format(clean)
    }

    private fun evalMath(raw: String): Double? {
        val clean = raw
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("π", Math.PI.toString())
            .replace(Regex("(?<![a-z])e(?![a-z])"), Math.E.toString())
            .replace("%", "*0.01")
            .replace(",", ".")
            .replace(Regex("\\s+"), "")
            .lowercase(Locale.ROOT)
        if (clean.isEmpty()) return null
        return runCatching {
            val parser = SciParser(clean)
            val v = parser.parseExpression()
            if (!parser.isAtEnd() || v.isNaN() || v.isInfinite()) null else v
        }.getOrNull()
    }

    private class SciParser(private val s: String) {
        private var pos = 0
        fun isAtEnd(): Boolean = pos >= s.length
        private fun peek(): Char? = if (pos < s.length) s[pos] else null

        fun parseExpression(): Double {
            var x = parseTerm()
            while (peek() == '+' || peek() == '-') {
                val op = s[pos++]
                val y = parseTerm()
                x = if (op == '+') x + y else x - y
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (peek() == '*' || peek() == '/') {
                val op = s[pos++]
                val y = parsePower()
                x = if (op == '*') x * y else if (y == 0.0) Double.NaN else x / y
            }
            return x
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (peek() == '^') {
                pos++
                val exp = parsePower()
                base.pow(exp)
            } else {
                base
            }
        }

        private fun parseUnary(): Double {
            return when (peek()) {
                '+' -> { pos++; parseUnary() }
                '-' -> { pos++; -parseUnary() }
                else -> parsePostfix()
            }
        }

        private fun parsePostfix(): Double {
            var v = parsePrimary()
            while (peek() == '!') {
                pos++
                v = factorial(v)
            }
            return v
        }

        private fun parsePrimary(): Double {
            if (peek() == '(') {
                pos++
                val v = parseExpression()
                if (peek() != ')') return Double.NaN
                pos++
                return v
            }
            val start = pos
            if (peek()?.isLetter() == true) {
                while (pos < s.length && s[pos].isLetter()) pos++
                val fn = s.substring(start, pos)
                val arg = parsePrimary()
                return when (fn) {
                    "sin" -> sin(Math.toRadians(arg))
                    "cos" -> cos(Math.toRadians(arg))
                    "tan" -> tan(Math.toRadians(arg))
                    "log" -> if (arg <= 0) Double.NaN else log10(arg)
                    "ln" -> if (arg <= 0) Double.NaN else ln(arg)
                    "sqrt" -> if (arg < 0) Double.NaN else sqrt(arg)
                    else -> Double.NaN
                }
            }
            var dots = 0
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
                if (s[pos] == '.') dots++
                pos++
            }
            if (pos == start || dots > 1) return Double.NaN
            return s.substring(start, pos).toDoubleOrNull() ?: Double.NaN
        }

        private fun factorial(n: Double): Double {
            if (n < 0 || n > 170 || n % 1.0 != 0.0) return Double.NaN
            var res = 1.0
            for (i in 2..n.toInt()) res *= i
            return res
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()
}

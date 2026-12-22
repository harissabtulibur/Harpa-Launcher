package com.harissabtulibur.harpalauncher.util

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Mengelola setting "Warna Tema" secara terpisah dari "Warna Aksen".
 * Tersimpan di SharedPreferences dengan key "theme_color" dan disiarkan real-time melalui StateFlow
 * sehingga seluruh Activity/Fragment/View langsung berubah tanpa perlu restart aplikasi.
 */
object ThemeManager {

    const val PREFS_NAME = "harpa_theme_prefs"
    const val KEY_THEME_COLOR = "theme_color"
    const val DEFAULT_THEME_COLOR = "blue"

    data class ThemePalette(
        val id: String,
        val label: String,
        val primary: Int,
        val background: Int,
        val surface: Int,
        val cardBg: Int,
        val subtleBg: Int,
        val border: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val iconTint: Int,
        val isLight: Boolean
    )

    private val _themeColorFlow = MutableStateFlow(DEFAULT_THEME_COLOR)
    val themeColorFlow: StateFlow<String> = _themeColorFlow.asStateFlow()

    @Volatile
    private var initialized: Boolean = false

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = AccentColorHelper.sanitize(prefs.getString(KEY_THEME_COLOR, DEFAULT_THEME_COLOR))
        _themeColorFlow.value = stored
        initialized = true
    }

    /**
     * Mengambil ID warna tema tersimpan ("red", "orange", "yellow", "green", "teal", "blue", "purple", "pink", "white", "black").
     */
    fun getThemeColor(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = AccentColorHelper.sanitize(prefs.getString(KEY_THEME_COLOR, DEFAULT_THEME_COLOR))
        if (!initialized || _themeColorFlow.value != stored) {
            _themeColorFlow.value = stored
            initialized = true
        }
        return stored
    }

    /**
     * Mengambil nilai ARGB integer dari warna tema saat ini.
     */
    fun getThemeColorInt(context: Context): Int = getThemeColorInt(getThemeColor(context))

    fun getThemeColorInt(colorId: String?): Int = AccentColorHelper.getColorInt(colorId)

    /**
     * Menerapkan warna tema secara instan ke seluruh observer tanpa menyimpan Context (untuk perubahan live).
     */
    fun applyThemeColor(color: String) {
        val clean = AccentColorHelper.sanitize(color)
        _themeColorFlow.value = clean
    }

    /**
     * Menyimpan warna tema ke SharedPreferences key "theme_color" dan langsung menyiarkan ke seluruh aplikasi.
     */
    fun applyThemeColor(context: Context, color: String) {
        val clean = AccentColorHelper.sanitize(color)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_COLOR, clean)
            .apply()
        _themeColorFlow.value = clean
        initialized = true
    }

    fun isLightColor(colorInt: Int): Boolean {
        return ColorUtils.calculateLuminance(colorInt) > 0.55
    }

    fun getContrastTextColor(backgroundColor: Int): Int {
        return if (isLightColor(backgroundColor)) Color.parseColor("#0F172A") else Color.WHITE
    }

    fun getContrastSecondaryColor(backgroundColor: Int): Int {
        return if (isLightColor(backgroundColor)) Color.parseColor("#475569") else Color.parseColor("#CBD5E1")
    }

    fun getOption(colorId: String?): AccentColorHelper.AccentOption = AccentColorHelper.getOption(colorId)

    fun getPalette(context: Context): ThemePalette = getPalette(getThemeColor(context))

    fun getPalette(colorId: String?): ThemePalette {
        val opt = AccentColorHelper.getOption(colorId)
        val primary = AccentColorHelper.getColorInt(opt.id)

        val bg: Int
        val surface: Int
        val cardBg: Int
        val subtleBg: Int
        val border: Int
        val iconTint: Int
        val isLight: Boolean

        when (opt.id) {
            "white" -> {
                isLight = true
                bg = Color.parseColor("#F8FAFC")
                surface = Color.parseColor("#FFFFFF")
                cardBg = Color.parseColor("#FFFFFF")
                subtleBg = Color.parseColor("#E2E8F0")
                border = Color.parseColor("#CBD5E1")
                iconTint = Color.parseColor("#1E293B")
            }

            "yellow" -> {
                isLight = true
                bg = Color.parseColor("#FEFCE8")
                surface = Color.parseColor("#FEF9C3")
                cardBg = Color.parseColor("#FFFFFF")
                subtleBg = Color.parseColor("#FDE68A")
                border = Color.parseColor("#EAB308")
                iconTint = Color.parseColor("#B45309")
            }

            "black" -> {
                isLight = false
                bg = Color.parseColor("#09090B")
                surface = Color.parseColor("#18181B")
                cardBg = Color.parseColor("#1F1F23")
                subtleBg = Color.parseColor("#27272A")
                border = Color.parseColor("#52525B")
                iconTint = Color.parseColor("#E4E4E7")
            }

            "red" -> {
                isLight = false
                bg = Color.parseColor("#1C0B0D")
                surface = Color.parseColor("#2A1114")
                cardBg = Color.parseColor("#331519")
                subtleBg = Color.parseColor("#3F1A1F")
                border = primary
                iconTint = primary
            }

            "orange" -> {
                isLight = false
                bg = Color.parseColor("#1C1207")
                surface = Color.parseColor("#2B1B0A")
                cardBg = Color.parseColor("#36220D")
                subtleBg = Color.parseColor("#422A10")
                border = primary
                iconTint = primary
            }

            "green" -> {
                isLight = false
                bg = Color.parseColor("#071B14")
                surface = Color.parseColor("#0D291F")
                cardBg = Color.parseColor("#123528")
                subtleBg = Color.parseColor("#164030")
                border = primary
                iconTint = primary
            }

            "teal" -> {
                isLight = false
                bg = Color.parseColor("#06191E")
                surface = Color.parseColor("#0C272F")
                cardBg = Color.parseColor("#11333D")
                subtleBg = Color.parseColor("#153F4B")
                border = primary
                iconTint = primary
            }

            "purple" -> {
                isLight = false
                bg = Color.parseColor("#140B21")
                surface = Color.parseColor("#211235")
                cardBg = Color.parseColor("#2B1844")
                subtleBg = Color.parseColor("#341E52")
                border = primary
                iconTint = primary
            }

            "pink" -> {
                isLight = false
                bg = Color.parseColor("#1E0915")
                surface = Color.parseColor("#2E0F21")
                cardBg = Color.parseColor("#3A142A")
                subtleBg = Color.parseColor("#461933")
                border = primary
                iconTint = primary
            }

            else -> { // blue default
                isLight = false
                bg = Color.parseColor("#0F172A")
                surface = Color.parseColor("#1E293B")
                cardBg = Color.parseColor("#1E293B")
                subtleBg = Color.parseColor("#162032")
                border = primary
                iconTint = primary
            }
        }

        val textPrimary = if (isLight) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC")
        val textSecondary = if (isLight) Color.parseColor("#475569") else Color.parseColor("#CBD5E1")

        return ThemePalette(
            id = opt.id,
            label = opt.label,
            primary = primary,
            background = bg,
            surface = surface,
            cardBg = cardBg,
            subtleBg = subtleBg,
            border = border,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            iconTint = iconTint,
            isLight = isLight
        )
    }

    /**
     * Warna outline/border yang tetap terlihat jelas di HUD gelap/terang.
     */
    fun getOutlineColor(colorId: String?, alpha: Int = 220): Int {
        val base = when (AccentColorHelper.sanitize(colorId)) {
            "black" -> Color.parseColor("#94A3B8")
            else -> AccentColorHelper.getColorInt(colorId)
        }
        return Color.argb(alpha.coerceIn(0, 255), Color.red(base), Color.green(base), Color.blue(base))
    }

    fun makeOutlinedDrawable(
        fillColor: Int,
        borderColor: Int,
        cornerDp: Float,
        strokeDp: Float = 1.5f,
        density: Float = 2.5f
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerDp * density
            setColor(fillColor)
            setStroke((strokeDp * density).toInt().coerceAtLeast(1), borderColor)
        }
    }

    fun tintAllImageViews(root: View, colorInt: Int) {
        if (root is ImageView) {
            root.imageTintList = ColorStateList.valueOf(colorInt)
        } else if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                tintAllImageViews(root.getChildAt(i), colorInt)
            }
        }
    }
}

package com.harissabtulibur.harpalauncher.ui.games

import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.harissabtulibur.harpalauncher.HarpaLauncherApp
import com.harissabtulibur.harpalauncher.MainActivity
import com.harissabtulibur.harpalauncher.databinding.ActivityHarpaGamesBinding
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HarpaGamesActivity : AppCompatActivity() {

    private data class GameEntry(
        val id: String,
        val icon: String,
        val title: String,
        val desc: String,
        val color: String
    )

    private val games = listOf(
        GameEntry("pinball", "🕹️", "Pinball", "Space Cadet 3D • Tambah hpoint pasti!", "#38BDF8"),
        GameEntry("chess", "♟️", "Catur", "8×8 vs AI • Undo (-5.000 hpoint)", "#A78BFA"),
        GameEntry("ludo", "🎲", "Ludo", "Ludo King 4 Pemain • Dadu Animasi", "#34D399"),
        GameEntry("slot", "⚡", "Slot Olympus 5×5", "Scatter, Free Spin, Auto & Turbo", "#FBBF24"),
        GameEntry("spaceman", "🚀", "Spaceman", "Grafik 1.2x–120x • Cashout 50%", "#60A5FA"),
        GameEntry("dice", "🎲", "Dice Betting", "Animasi Lempar Dadu & Riwayat", "#FB923C")
    )

    private lateinit var binding: ActivityHarpaGamesBinding
    private var activeGameId: String? = null
    private var accentColorInt: Int = Color.parseColor("#3B82F6")
    private var currentPalette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")
    private var displayedPoints: Long = -1L
    private var pointsAnimator: ValueAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHarpaGamesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        currentPalette = ThemeManager.getPalette(ThemeManager.getThemeColor(this))
        applyTheme()
        lifecycleScope.launch {
            runCatching {
                val app = application as HarpaLauncherApp
                accentColorInt = AccentColorHelper.getColorInt(app.preferences.getSettings().accentColor)
                applyTheme()
                renderMenu()
            }
        }
        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest { id ->
                currentPalette = ThemeManager.getPalette(id)
                applyTheme()
                renderMenu()
            }
        }

        binding.btnGamesBack.setOnClickListener { handleBackAction() }
        binding.btnGamesHome.setOnClickListener { confirmReturnHome() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = handleBackAction()
        })

        updatePointsBadge()
        renderMenu()
    }

    private fun handleBackAction() {
        if (activeGameId != null) {
            AlertDialog.Builder(this)
                .setTitle("Kembali ke Menu Game?")
                .setMessage("Progres sesi game saat ini akan ditutup dan Anda kembali ke daftar Harpa Games.")
                .setPositiveButton("Ya, Kembali") { _, _ -> showMenu() }
                .setNegativeButton("Lanjut Main", null)
                .show()
        } else {
            finish()
        }
    }

    private fun confirmReturnHome() {
        AlertDialog.Builder(this)
            .setTitle("Kembali ke Home Screen?")
            .setMessage("Yakin ingin keluar dari Harpa Games dan kembali ke layar utama?")
            .setPositiveButton("Ya, ke Home") { _, _ ->
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(intent)
                finish()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun updatePointsBadge() {
        val target = HarpaGamesStore.getPoints(this)
        val badge = binding.gamesPointsBadge
        if (displayedPoints < 0L || displayedPoints == target) {
            displayedPoints = target
            badge.text = HarpaGamesStore.formatHpoint(target)
            badge.setTextColor(Color.parseColor("#FBBF24"))
            return
        }
        val start = displayedPoints
        val isGain = target > start
        pointsAnimator?.cancel()
        badge.setTextColor(Color.parseColor(if (isGain) "#34D399" else "#FB7185"))
        badge.animate().cancel()
        badge.animate()
            .scaleX(1.13f)
            .scaleY(1.13f)
            .setDuration(140L)
            .withEndAction {
                badge.animate().scaleX(1f).scaleY(1f).setDuration(220L).start()
            }
            .start()

        pointsAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (kotlin.math.abs(target - start) > 20_000L) 680L else 480L
            interpolator = DecelerateInterpolator(2.0f)
            addUpdateListener { anim ->
                val frac = anim.animatedValue as Float
                val cur = start + ((target - start) * frac).toLong()
                displayedPoints = cur
                badge.text = HarpaGamesStore.formatHpoint(cur)
                if (frac >= 0.999f) {
                    displayedPoints = target
                    badge.text = HarpaGamesStore.formatHpoint(target)
                    badge.setTextColor(Color.parseColor("#FBBF24"))
                }
            }
            start()
        }
    }

    override fun onDestroy() {
        pointsAnimator?.cancel()
        pointsAnimator = null
        super.onDestroy()
    }

    private fun applyTheme() {
        val p = currentPalette
        binding.gamesRoot.setBackgroundColor(p.background)
        binding.gamesTopBar.setBackgroundColor(p.surface)
        binding.gamesTitleText.setTextColor(p.textPrimary)
        binding.btnGamesBack.imageTintList = ColorStateList.valueOf(p.iconTint)
        binding.gamesPointsBadge.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(p.cardBg)
            setStroke(dp(1), Color.parseColor("#FBBF24"))
        }
        binding.btnGamesHome.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(p.cardBg)
            setStroke(dp(1), accentColorInt)
        }
        binding.btnGamesHome.setTextColor(p.textPrimary)
        window.statusBarColor = p.surface
    }

    private fun renderMenu() {
        val p = currentPalette
        val container = binding.gamesMenuContainer
        container.removeAllViews()

        val subtitle = TextView(this).apply {
            text = "Saldo awal 1.000.000 hpoint. Mainkan Pinball untuk menambah hpoint secara pasti!"
            textSize = 12.5f
            setTextColor(p.textSecondary)
            setPadding(dp(4), 0, dp(4), dp(12))
        }
        container.addView(subtitle)

        games.forEach { g ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(14), dp(14), dp(14))
                background = ThemeManager.makeOutlinedDrawable(
                    fillColor = p.cardBg,
                    borderColor = Color.parseColor(g.color),
                    cornerDp = 14f,
                    strokeDp = 1.2f,
                    density = resources.displayMetrics.density
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
                setOnClickListener { openGame(g) }
            }

            val iconTv = TextView(this).apply {
                text = g.icon
                textSize = 28f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(45, Color.red(Color.parseColor(g.color)), Color.green(Color.parseColor(g.color)), Color.blue(Color.parseColor(g.color))))
                }
            }
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(12)
                }
            }
            textCol.addView(TextView(this).apply {
                text = g.title
                textSize = 15f
                setTextColor(p.textPrimary)
                paint.isFakeBoldText = true
            })
            textCol.addView(TextView(this).apply {
                text = g.desc
                textSize = 12f
                setTextColor(p.textSecondary)
            })
            val playBadge = TextView(this).apply {
                text = "Main →"
                textSize = 12f
                setTextColor(Color.parseColor(g.color))
                paint.isFakeBoldText = true
            }

            card.addView(iconTv)
            card.addView(textCol)
            card.addView(playBadge)
            container.addView(card)
        }
    }

    private fun openGame(entry: GameEntry) {
        activeGameId = entry.id
        binding.gamesTitleText.text = entry.title
        binding.gamesMenuScroll.visibility = View.GONE
        binding.gamesPlayContainer.visibility = View.VISIBLE
        binding.gamesPlayContainer.removeAllViews()

        val accent = Color.parseColor(entry.color)
        val gameView: View = when (entry.id) {
            "pinball" -> PinballGameView(this, accent) { delta ->
                HarpaGamesStore.addPoints(this, delta)
                updatePointsBadge()
            }
            "chess" -> ChessGameView(this, accent) { updatePointsBadge() }
            "ludo" -> LudoGameView(this, accent)
            "slot" -> ClassicSlotGameView(this, accent) { updatePointsBadge() }
            "spaceman" -> SpacemanGameView(this, accent) { updatePointsBadge() }
            else -> DiceBetGameView(this, accent) { updatePointsBadge() }
        }
        binding.gamesPlayContainer.addView(
            gameView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun showMenu() {
        activeGameId = null
        binding.gamesTitleText.text = "Harpa Games"
        binding.gamesPlayContainer.removeAllViews()
        binding.gamesPlayContainer.visibility = View.GONE
        binding.gamesMenuScroll.visibility = View.VISIBLE
        updatePointsBadge()
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()
}

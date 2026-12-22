package com.harissabtulibur.harpalauncher.ui.manager

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.materialswitch.MaterialSwitch
import com.harissabtulibur.harpalauncher.HarpaLauncherApp
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.FileCategory
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import com.harissabtulibur.harpalauncher.data.indexer.FileIndexer
import com.harissabtulibur.harpalauncher.databinding.ActivityHarpaManagerBinding
import com.harissabtulibur.harpalauncher.system.PermissionHelper
import com.harissabtulibur.harpalauncher.ui.viewer.FileViewerActivity
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import com.harissabtulibur.harpalauncher.util.FileActionsHelper
import com.harissabtulibur.harpalauncher.util.FolderOpener
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Harpa Manager — File Explorer bawaan Harpa Launcher.
 * Mudah dipakai seperti file manager modern, dengan panel penyimpanan ala Windows (This PC),
 * fitur lengkap Copy / Cut / Paste / Rename / Buat Folder & File / Multi-select / Bookmark,
 * serta Tweak mendalam (warna aksen, folder tint, hidden files, view mode, sort, compact mode).
 */
class HarpaManagerActivity : AppCompatActivity() {

    data class ManagerEntry(
        val name: String,
        val path: String,
        val isDirectory: Boolean,
        val isHidden: Boolean,
        val sizeBytes: Long,
        val dateModified: Long,
        val extension: String,
        val fileItem: IndexedFileItem? = null
    )

    private data class DriveInfo(
        val label: String,
        val path: String,
        val totalBytes: Long,
        val usedBytes: Long,
        val freeBytes: Long,
        val usedPercent: Int,
        val isRemovable: Boolean
    )

    private lateinit var binding: ActivityHarpaManagerBinding
    private lateinit var adapter: ManagerEntryAdapter
    private lateinit var managerSettings: HarpaManagerSettings
    private var currentPalette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")

    private val primaryRoot: String = "/storage/emulated/0"
    private var currentPath: String = primaryRoot
    private var highlightPath: String = ""
    private var allEntriesInFolder: List<ManagerEntry> = emptyList()
    private var currentFilterQuery: String = ""
    private var isSelectionMode: Boolean = false
    private val selectedPaths = LinkedHashSet<String>()
    private var loadingDialog: Dialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHarpaManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySystemBarInsets()
        managerSettings = HarpaManagerPrefs.load(this)

        val initialRaw = intent.getStringExtra(EXTRA_INITIAL_PATH).orEmpty()
        highlightPath = intent.getStringExtra(EXTRA_HIGHLIGHT_PATH).orEmpty()
        currentPath = normalizeFolderPath(initialRaw.ifBlank { primaryRoot })

        adapter = ManagerEntryAdapter(
            onClick = { entry -> handleEntryClick(entry) },
            onLongClick = { entry -> handleEntryLongClick(entry) },
            onMenuClick = { entry -> showEntryActionsSheet(entry) }
        )
        binding.managerFilesRecycler.adapter = adapter
        binding.managerFilesRecycler.itemAnimator = null
        applyLayoutManager()

        setupToolbarControls()
        setupSelectionControls()
        setupClipboardControls()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                navigateBack()
            }
        })

        applyEffectiveTheme()
        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest {
                applyEffectiveTheme()
            }
        }

        renderStorageAndQuickAccess()
        loadFolder(currentPath)
    }

    override fun onResume() {
        super.onResume()
        updatePermissionBanner()
        syncClipboardBar()
        renderStorageAndQuickAccess()
    }

    override fun onDestroy() {
        hideLoadingPopup()
        super.onDestroy()
    }

    private fun applySystemBarInsets() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.managerRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.managerToolbar.setPadding(
                dp(6) + bars.left,
                dp(6) + bars.top,
                dp(6) + bars.right,
                dp(6)
            )
            binding.managerClipboardBar.setPadding(
                dp(14) + bars.left,
                dp(10),
                dp(14) + bars.right,
                dp(10) + bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(binding.managerRoot)
    }

    private fun setupToolbarControls() {
        binding.btnManagerBack.setOnClickListener { navigateBack() }
        binding.btnManagerSearchToggle.setOnClickListener { toggleSearchBar() }
        binding.btnManagerSearchClear.setOnClickListener {
            binding.managerSearchInput.setText("")
            currentFilterQuery = ""
            binding.managerSearchBar.visibility = View.GONE
            applyFilterAndRender()
        }
        binding.managerSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentFilterQuery = s?.toString().orEmpty().trim()
                applyFilterAndRender()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        binding.btnManagerAdd.setOnClickListener { showCreateNewDialog() }
        binding.btnManagerTweaks.setOnClickListener { showTweaksBottomSheet() }
        binding.btnGrantAllFiles.setOnClickListener { openAllFilesPermissionSettings() }
        binding.btnManagerToggleView.setOnClickListener {
            val nextMode = if (managerSettings.viewMode == "grid") "list" else "grid"
            managerSettings = managerSettings.copy(viewMode = nextMode)
            HarpaManagerPrefs.save(this, managerSettings)
            applyLayoutManager()
            updateStatusStrip()
            applyFilterAndRender()
        }
        binding.btnManagerBookmark.setOnClickListener { toggleBookmark(currentPath) }
    }

    private fun setupSelectionControls() {
        binding.btnSelAll.setOnClickListener {
            val visible = filteredEntries()
            if (selectedPaths.size == visible.size && visible.isNotEmpty()) {
                selectedPaths.clear()
            } else {
                selectedPaths.clear()
                selectedPaths.addAll(visible.map { it.path })
            }
            updateSelectionBar()
            adapter.notifyDataSetChanged()
        }
        binding.btnSelCopy.setOnClickListener {
            if (selectedPaths.isEmpty()) return@setOnClickListener
            HarpaClipboard.set(HarpaClipboard.Mode.COPY, selectedPaths.toList())
            Toast.makeText(this, "${selectedPaths.size} item siap disalin. Buka folder tujuan lalu Tempel.", Toast.LENGTH_SHORT).show()
            exitSelectionMode()
            syncClipboardBar()
        }
        binding.btnSelCut.setOnClickListener {
            if (selectedPaths.isEmpty()) return@setOnClickListener
            HarpaClipboard.set(HarpaClipboard.Mode.MOVE, selectedPaths.toList())
            Toast.makeText(this, "${selectedPaths.size} item siap dipindah. Buka folder tujuan lalu Tempel.", Toast.LENGTH_SHORT).show()
            exitSelectionMode()
            syncClipboardBar()
        }
        binding.btnSelDelete.setOnClickListener {
            if (selectedPaths.isEmpty()) return@setOnClickListener
            confirmDeletePaths(selectedPaths.toList())
        }
        binding.btnSelCancel.setOnClickListener { exitSelectionMode() }
    }

    private fun setupClipboardControls() {
        binding.btnClipboardPaste.setOnClickListener { executePasteHere() }
        binding.btnClipboardCancel.setOnClickListener {
            HarpaClipboard.clear()
            syncClipboardBar()
        }
    }

    private fun toggleSearchBar() {
        val show = binding.managerSearchBar.visibility != View.VISIBLE
        binding.managerSearchBar.visibility = if (show) View.VISIBLE else View.GONE
        if (show) {
            binding.managerSearchInput.requestFocus()
        } else {
            binding.managerSearchInput.setText("")
            currentFilterQuery = ""
            applyFilterAndRender()
        }
    }

    private fun navigateBack() {
        if (isSelectionMode) {
            exitSelectionMode()
            return
        }
        if (binding.managerSearchBar.visibility == View.VISIBLE) {
            binding.managerSearchInput.setText("")
            currentFilterQuery = ""
            binding.managerSearchBar.visibility = View.GONE
            applyFilterAndRender()
            return
        }
        val parent = File(currentPath).parentFile?.absolutePath
        if (currentPath != primaryRoot && !parent.isNullOrBlank() && parent.startsWith("/storage")) {
            if (parent == "/storage/emulated" || parent == "/storage") {
                finish()
            } else {
                loadFolder(parent)
            }
        } else {
            finish()
        }
    }

    private fun applyLayoutManager() {
        binding.managerFilesRecycler.layoutManager = if (managerSettings.viewMode == "grid") {
            GridLayoutManager(this, 3)
        } else {
            LinearLayoutManager(this)
        }
        adapter.updateSettings(managerSettings, currentPalette, isSelectionMode, selectedPaths, highlightPath)
    }

    private fun applyEffectiveTheme() {
        val p = HarpaManagerPrefs.resolveEffectivePalette(this, managerSettings)
        currentPalette = p
        val iconTint = ColorStateList.valueOf(p.iconTint)
        val secondaryTint = ColorStateList.valueOf(p.textSecondary)

        binding.managerRoot.setBackgroundColor(p.background)
        binding.managerToolbar.setBackgroundColor(p.surface)
        binding.managerToolbarDivider.setBackgroundColor(p.border)
        binding.managerSearchBar.setBackgroundColor(p.surface)
        binding.managerSelectionBar.setBackgroundColor(p.subtleBg)

        binding.btnManagerBack.imageTintList = iconTint
        binding.managerTitleIcon.imageTintList = ColorStateList.valueOf(
            HarpaManagerPrefs.resolveFolderColor(p, managerSettings.folderTintMode)
        )
        binding.btnManagerSearchToggle.imageTintList = iconTint
        binding.btnManagerAdd.imageTintList = iconTint
        binding.btnManagerTweaks.imageTintList = iconTint
        binding.managerSearchIcon.imageTintList = iconTint
        binding.btnManagerSearchClear.imageTintList = secondaryTint
        binding.btnSelCancel.imageTintList = secondaryTint
        binding.btnClipboardCancel.imageTintList = ColorStateList.valueOf(Color.WHITE)

        binding.managerTitleText.setTextColor(p.textPrimary)
        binding.managerSubtitleText.setTextColor(p.textSecondary)
        binding.managerSearchInput.setTextColor(p.textPrimary)
        binding.managerSearchInput.setHintTextColor(p.textSecondary)
        binding.managerStorageHeader.setTextColor(p.textSecondary)
        binding.managerSortBadge.setTextColor(p.textSecondary)
        binding.managerEmptyText.setTextColor(p.textSecondary)
        binding.managerSelectionCount.setTextColor(p.textPrimary)
        binding.btnSelAll.setTextColor(p.iconTint)
        binding.btnSelCopy.setTextColor(p.iconTint)
        binding.btnSelCut.setTextColor(p.iconTint)

        val btnBg = ThemeManager.makeOutlinedDrawable(
            fillColor = p.cardBg,
            borderColor = ThemeManager.getOutlineColor(p.id, 140),
            cornerDp = 8f,
            strokeDp = 1f,
            density = resources.displayMetrics.density
        )
        binding.btnManagerToggleView.background = btnBg
        binding.btnManagerToggleView.setTextColor(p.textPrimary)
        binding.btnManagerBookmark.background = btnBg.constantState?.newDrawable()?.mutate() ?: btnBg
        binding.btnManagerBookmark.setTextColor(
            if (currentPath in managerSettings.bookmarks) p.iconTint else p.textSecondary
        )

        binding.managerLoading.indeterminateTintList = ColorStateList.valueOf(p.primary)

        binding.managerPermissionBanner.background = ThemeManager.makeOutlinedDrawable(
            fillColor = Color.argb(42, 245, 158, 11),
            borderColor = Color.parseColor("#F59E0B"),
            cornerDp = 10f,
            strokeDp = 1f,
            density = resources.displayMetrics.density
        )
        binding.managerPermissionText.setTextColor(p.textPrimary)
        binding.btnGrantAllFiles.background = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(Color.parseColor("#D97706"))
        }

        binding.managerClipboardBar.setBackgroundColor(p.surface)
        binding.managerClipboardText.setTextColor(p.textPrimary)
        binding.managerClipboardIcon.imageTintList = iconTint
        binding.btnClipboardPaste.background = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(p.primary)
        }
        binding.btnClipboardPaste.setTextColor(ThemeManager.getContrastTextColor(p.primary))
        binding.btnClipboardCancel.imageTintList = ColorStateList.valueOf(p.textSecondary)

        window.statusBarColor = p.surface
        window.navigationBarColor = p.background

        renderBreadcrumbs()
        renderStorageAndQuickAccess()
        updateStatusStrip()
        adapter.updateSettings(managerSettings, p, isSelectionMode, selectedPaths, highlightPath)
    }

    private fun updatePermissionBanner() {
        val granted = PermissionHelper.hasAllFilesAccess()
        binding.managerPermissionBanner.visibility = if (granted) View.GONE else View.VISIBLE
    }

    private fun openAllFilesPermissionSettings() {
        val pkgUri = Uri.fromParts("package", packageName, null)
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
        }
        runCatching { startActivity(intent) }
    }

    private fun renderStorageAndQuickAccess() {
        val p = currentPalette
        val isRootView = currentPath == primaryRoot || currentPath.equals(Environment.getExternalStorageDirectory().absolutePath, true)
        val showPanel = managerSettings.showStoragePanel && isRootView
        binding.managerStorageSection.visibility = if (showPanel) View.VISIBLE else View.GONE
        if (!showPanel) return

        // Windows-style drive cards
        val drivesContainer = binding.managerDrivesContainer
        drivesContainer.removeAllViews()
        val drives = queryDriveInfos()
        val inflater = LayoutInflater.from(this)
        val density = resources.displayMetrics.density

        drives.forEachIndexed { idx, drive ->
            val card = inflater.inflate(R.layout.item_harpa_drive_card, drivesContainer, false)
            card.background = ThemeManager.makeOutlinedDrawable(
                fillColor = p.cardBg,
                borderColor = ThemeManager.getOutlineColor(p.id, if (p.isLight) 160 else 120),
                cornerDp = 12f,
                strokeDp = 1f,
                density = density
            )
            val letter = if (!drive.isRemovable) "C:" else "${('D' + (idx - 1).coerceAtLeast(0))}:"
            card.findViewById<TextView>(R.id.driveLabel).apply {
                text = "${drive.label} ($letter)"
                setTextColor(p.textPrimary)
            }
            val barColor = when {
                drive.usedPercent >= 92 -> Color.parseColor("#EF4444")
                drive.usedPercent >= 80 -> Color.parseColor("#F59E0B")
                else -> p.primary
            }
            card.findViewById<ImageView>(R.id.driveIcon).imageTintList = ColorStateList.valueOf(barColor)
            card.findViewById<TextView>(R.id.drivePercent).apply {
                text = "${drive.usedPercent}%"
                setTextColor(barColor)
            }
            card.findViewById<ProgressBar>(R.id.driveProgressBar).apply {
                progress = drive.usedPercent.coerceIn(0, 100)
                progressTintList = ColorStateList.valueOf(barColor)
                progressBackgroundTintList = ColorStateList.valueOf(p.subtleBg)
            }
            card.findViewById<TextView>(R.id.driveStats).apply {
                text = "${FileActionsHelper.formatSize(drive.freeBytes)} tersisa dari ${FileActionsHelper.formatSize(drive.totalBytes)} · Terpakai ${FileActionsHelper.formatSize(drive.usedBytes)}"
                setTextColor(p.textSecondary)
            }
            card.setOnClickListener {
                if (drive.path.isNotBlank()) loadFolder(drive.path)
            }
            drivesContainer.addView(card)
        }

        // Quick access chips (standard folders + pinned bookmarks)
        val qa = binding.managerQuickAccessContainer
        qa.removeAllViews()
        val quickItems = mutableListOf(
            "Internal" to primaryRoot,
            "Download" to "$primaryRoot/Download",
            "DCIM" to "$primaryRoot/DCIM",
            "Dokumen" to "$primaryRoot/Documents",
            "Gambar" to "$primaryRoot/Pictures",
            "Musik" to "$primaryRoot/Music",
            "Video" to "$primaryRoot/Movies",
            "WhatsApp" to "$primaryRoot/Android/media/com.whatsapp/WhatsApp/Media"
        )
        managerSettings.bookmarks.forEach { path ->
            val label = "★ " + FolderOpener.getFolderName(path)
            if (quickItems.none { it.second == path }) {
                quickItems.add(label to path)
            }
        }
        quickItems.forEach { (label, targetPath) ->
            val chip = TextView(this).apply {
                text = label
                textSize = 11.5f
                setPadding(dp(11), dp(6), dp(11), dp(6))
                val active = currentPath == targetPath
                setTextColor(if (active) ThemeManager.getContrastTextColor(p.primary) else p.textPrimary)
                background = ThemeManager.makeOutlinedDrawable(
                    fillColor = if (active) p.primary else p.cardBg,
                    borderColor = if (active) p.primary else ThemeManager.getOutlineColor(p.id, 110),
                    cornerDp = 16f,
                    strokeDp = 1f,
                    density = density
                )
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener { loadFolder(targetPath) }
            }
            qa.addView(chip)
        }
    }

    private fun queryDriveInfos(): List<DriveInfo> {
        val result = mutableListOf<DriveInfo>()
        val volumes = FileIndexer.getConnectedStorageVolumes(this)
        val seenPaths = LinkedHashSet<String>()

        for (vol in volumes) {
            if (!vol.isMounted || vol.path.isBlank()) continue
            if (!seenPaths.add(vol.path)) continue
            val stat = runCatching { StatFs(vol.path) }.getOrNull() ?: continue
            val total = stat.totalBytes
            val free = stat.availableBytes
            if (total <= 0L) continue
            val used = (total - free).coerceAtLeast(0L)
            val pct = ((used.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            result.add(
                DriveInfo(
                    label = vol.label,
                    path = vol.path,
                    totalBytes = total,
                    usedBytes = used,
                    freeBytes = free,
                    usedPercent = pct,
                    isRemovable = vol.isRemovable
                )
            )
        }

        if (result.isEmpty()) {
            runCatching {
                val stat = StatFs(Environment.getExternalStorageDirectory().absolutePath)
                val total = stat.totalBytes
                val free = stat.availableBytes
                val used = (total - free).coerceAtLeast(0L)
                val pct = if (total > 0L) ((used.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100) else 0
                result.add(
                    DriveInfo(
                        label = "Internal Storage",
                        path = primaryRoot,
                        totalBytes = total,
                        usedBytes = used,
                        freeBytes = free,
                        usedPercent = pct,
                        isRemovable = false
                    )
                )
            }
        }
        return result
    }

    private fun renderBreadcrumbs() {
        val container = binding.managerBreadcrumbContainer
        container.removeAllViews()
        val p = currentPalette

        val segments = mutableListOf<Pair<String, String>>()
        segments.add("Internal" to primaryRoot)

        val rel = FolderOpener.getRelativePath(currentPath)
        if (currentPath.startsWith("/storage/") && !currentPath.startsWith("/storage/emulated/0")) {
            val parts = currentPath.removePrefix("/storage/").split("/").filter { it.isNotBlank() }
            if (parts.isNotEmpty()) {
                segments.clear()
                var acc = "/storage/${parts[0]}"
                segments.add("Drive ${parts[0]}" to acc)
                for (i in 1 until parts.size) {
                    acc += "/${parts[i]}"
                    segments.add(parts[i] to acc)
                }
            }
        } else if (rel.isNotBlank()) {
            var acc = primaryRoot
            rel.split("/").filter { it.isNotBlank() }.forEach { part ->
                acc += "/$part"
                segments.add(part to acc)
            }
        }

        segments.forEachIndexed { idx, (label, path) ->
            val isLast = idx == segments.lastIndex
            val tv = TextView(this).apply {
                text = label
                textSize = 12f
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setTextColor(if (isLast) p.iconTint else p.textSecondary)
                if (isLast) setTypeface(typeface, android.graphics.Typeface.BOLD)
                setOnClickListener { loadFolder(path) }
            }
            container.addView(tv)
            if (!isLast) {
                val sep = TextView(this).apply {
                    text = "›"
                    textSize = 13f
                    setTextColor(p.textSecondary)
                }
                container.addView(sep)
            }
        }

        binding.managerBreadcrumbScroll.post {
            binding.managerBreadcrumbScroll.fullScroll(HorizontalScrollView.FOCUS_RIGHT)
        }
    }

    private fun updateStatusStrip() {
        val sortLabel = when (managerSettings.sortBy) {
            "size" -> "Ukuran"
            "date" -> "Tanggal"
            "ext" -> "Ekstensi"
            else -> "Nama"
        }
        val dirArrow = if (managerSettings.sortAsc) "↑" else "↓"
        val hiddenLabel = if (managerSettings.showHiddenFiles) "On" else "Off"
        binding.managerSortBadge.text = "Urut: $sortLabel $dirArrow · Hidden: $hiddenLabel"
        binding.btnManagerToggleView.text = if (managerSettings.viewMode == "grid") "Grid" else "List"
        val pinned = currentPath in managerSettings.bookmarks
        binding.btnManagerBookmark.text = if (pinned) "★ Disemat" else "☆ Pin"
        binding.btnManagerBookmark.setTextColor(if (pinned) currentPalette.iconTint else currentPalette.textSecondary)
    }

    private fun syncClipboardBar() {
        val mode = HarpaClipboard.mode
        val count = HarpaClipboard.paths.size
        if (mode == null || count == 0) {
            binding.managerClipboardBar.visibility = View.GONE
            return
        }
        binding.managerClipboardBar.visibility = View.VISIBLE
        binding.managerClipboardText.text = when (mode) {
            HarpaClipboard.Mode.COPY -> "$count item siap disalin"
            HarpaClipboard.Mode.MOVE -> "$count item siap dipindah"
        }
    }

    private fun toggleBookmark(path: String) {
        val updated = managerSettings.bookmarks.toMutableSet()
        val added = if (updated.contains(path)) {
            updated.remove(path)
            false
        } else {
            updated.add(path)
            true
        }
        managerSettings = managerSettings.copy(bookmarks = updated)
        HarpaManagerPrefs.save(this, managerSettings)
        updateStatusStrip()
        renderStorageAndQuickAccess()
        Toast.makeText(
            this,
            if (added) "Folder disematkan ke Akses Cepat." else "Pin folder dilepas.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun normalizeFolderPath(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return primaryRoot
        val file = File(trimmed)
        return when {
            file.isDirectory -> file.absolutePath
            file.exists() && file.isFile -> file.parentFile?.absolutePath ?: primaryRoot
            trimmed.substringAfterLast('/').contains('.') ->
                trimmed.substringBeforeLast('/').ifBlank { primaryRoot }
            else -> trimmed
        }
    }

    private fun loadFolder(path: String) {
        currentPath = normalizeFolderPath(path)
        binding.managerTitleText.text = if (currentPath == primaryRoot) {
            "Harpa Manager"
        } else {
            FolderOpener.getFolderName(currentPath)
        }
        binding.managerSubtitleText.text = currentPath
        binding.managerLoading.visibility = View.VISIBLE
        binding.managerEmptyText.visibility = View.GONE
        renderBreadcrumbs()
        renderStorageAndQuickAccess()
        updateStatusStrip()

        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                readFolderEntries(currentPath)
            }
            allEntriesInFolder = loaded
            binding.managerLoading.visibility = View.GONE
            applyFilterAndRender()
        }
    }

    private suspend fun readFolderEntries(dirPath: String): List<ManagerEntry> {
        val includeHidden = managerSettings.showHiddenFiles
        val dir = File(dirPath)
        val directList = runCatching { dir.listFiles()?.toList() }.getOrNull()
        if (directList != null && (directList.isNotEmpty() || PermissionHelper.hasAllFilesAccess())) {
            return directList
                .filter { includeHidden || !it.name.startsWith(".") }
                .map { file ->
                    val ext = file.extension.lowercase(Locale.ROOT)
                    ManagerEntry(
                        name = file.name,
                        path = file.absolutePath,
                        isDirectory = file.isDirectory,
                        isHidden = file.isHidden || file.name.startsWith("."),
                        sizeBytes = if (file.isFile) file.length() else 0L,
                        dateModified = file.lastModified(),
                        extension = if (file.isDirectory) "" else ext,
                        fileItem = if (file.isFile) buildIndexedItemFromFile(file) else null
                    )
                }
        }

        // Fallback 1: Room index
        val prefix = dirPath.trimEnd('/') + "/"
        val dbItems = runCatching {
            (application as HarpaLauncherApp).fileDatabase.fileDao().getFilesInFolder(prefix, 800)
        }.getOrDefault(emptyList())

        val resultMap = LinkedHashMap<String, ManagerEntry>()
        for (entity in dbItems) {
            if (!entity.path.startsWith(prefix)) continue
            val remainder = entity.path.substring(prefix.length)
            if (remainder.contains('/')) {
                val sub = remainder.substringBefore('/')
                if (sub.isNotBlank() && (includeHidden || !sub.startsWith(".")) && !resultMap.containsKey("d:$sub")) {
                    resultMap["d:$sub"] = ManagerEntry(
                        name = sub,
                        path = prefix + sub,
                        isDirectory = true,
                        isHidden = sub.startsWith("."),
                        sizeBytes = 0L,
                        dateModified = entity.dateModified,
                        extension = ""
                    )
                }
            } else if (includeHidden || !entity.name.startsWith(".")) {
                val item = IndexedFileItem(
                    id = entity.id,
                    name = entity.name,
                    path = entity.path,
                    mimeType = entity.mimeType,
                    extension = entity.extension,
                    category = runCatching { FileCategory.valueOf(entity.category) }.getOrDefault(FileCategory.OTHER),
                    sizeBytes = entity.sizeBytes,
                    dateModified = entity.dateModified,
                    folderName = entity.folderName,
                    contentUri = entity.contentUri
                )
                resultMap["f:${entity.name}"] = ManagerEntry(
                    name = entity.name,
                    path = entity.path,
                    isDirectory = false,
                    isHidden = entity.name.startsWith("."),
                    sizeBytes = entity.sizeBytes,
                    dateModified = entity.dateModified,
                    extension = entity.extension.lowercase(Locale.ROOT),
                    fileItem = item
                )
            }
        }
        if (resultMap.isNotEmpty()) return resultMap.values.toList()

        // Fallback 2: MediaStore query
        return queryMediaStoreFallback(prefix, includeHidden)
    }

    @Suppress("DEPRECATION")
    private fun queryMediaStoreFallback(prefix: String, includeHidden: Boolean): List<ManagerEntry> {
        val resultMap = LinkedHashMap<String, ManagerEntry>()
        runCatching {
            val uri = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED
            )
            contentResolver.query(
                uri,
                projection,
                "${MediaStore.Files.FileColumns.DATA} LIKE ?",
                arrayOf("$prefix%"),
                null
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                while (c.moveToNext()) {
                    val path = c.getString(dataCol).orEmpty()
                    if (!path.startsWith(prefix)) continue
                    val remainder = path.substring(prefix.length)
                    val modifiedMs = c.getLong(dateCol) * 1000L
                    if (remainder.contains('/')) {
                        val sub = remainder.substringBefore('/')
                        if (sub.isNotBlank() && (includeHidden || !sub.startsWith(".")) && !resultMap.containsKey("d:$sub")) {
                            resultMap["d:$sub"] = ManagerEntry(
                                name = sub,
                                path = prefix + sub,
                                isDirectory = true,
                                isHidden = sub.startsWith("."),
                                sizeBytes = 0L,
                                dateModified = modifiedMs,
                                extension = ""
                            )
                        }
                    } else {
                        val name = c.getString(nameCol).orEmpty().ifBlank { remainder }
                        if (!includeHidden && name.startsWith(".")) continue
                        val fileId = c.getLong(idCol)
                        val mime = c.getString(mimeCol).orEmpty()
                        val size = c.getLong(sizeCol)
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val contentUri = ContentUris.withAppendedId(uri, fileId).toString()
                        val item = IndexedFileItem(
                            id = fileId,
                            name = name,
                            path = path,
                            mimeType = mime,
                            extension = ext,
                            category = classifyCategory(ext, mime),
                            sizeBytes = size,
                            dateModified = modifiedMs,
                            folderName = FolderOpener.getFolderName(prefix),
                            contentUri = contentUri
                        )
                        resultMap["f:$path"] = ManagerEntry(
                            name = name,
                            path = path,
                            isDirectory = false,
                            isHidden = name.startsWith("."),
                            sizeBytes = size,
                            dateModified = modifiedMs,
                            extension = ext,
                            fileItem = item
                        )
                    }
                }
            }
        }
        return resultMap.values.toList()
    }

    private fun filteredEntries(): List<ManagerEntry> {
        val q = currentFilterQuery.lowercase(Locale.ROOT)
        val filtered = if (q.isEmpty()) {
            allEntriesInFolder
        } else {
            allEntriesInFolder.filter {
                it.name.lowercase(Locale.ROOT).contains(q) ||
                    it.extension.lowercase(Locale.ROOT).contains(q)
            }
        }

        val comparator = when (managerSettings.sortBy) {
            "size" -> compareBy<ManagerEntry> { it.sizeBytes }.thenBy { it.name.lowercase(Locale.ROOT) }
            "date" -> compareBy<ManagerEntry> { it.dateModified }.thenBy { it.name.lowercase(Locale.ROOT) }
            "ext" -> compareBy<ManagerEntry> { it.extension.lowercase(Locale.ROOT) }.thenBy { it.name.lowercase(Locale.ROOT) }
            else -> compareBy<ManagerEntry> { it.name.lowercase(Locale.ROOT) }
        }
        val directional = if (managerSettings.sortAsc) comparator else comparator.reversed()
        val finalComparator = if (managerSettings.foldersFirst) {
            compareByDescending<ManagerEntry> { it.isDirectory }.then(directional)
        } else {
            directional
        }
        return filtered.sortedWith(finalComparator)
    }

    private fun applyFilterAndRender() {
        val list = filteredEntries()
        val dirCount = list.count { it.isDirectory }
        val fileCount = list.size - dirCount
        binding.managerSubtitleText.text = "$dirCount folder · $fileCount file"
        adapter.updateSettings(managerSettings, currentPalette, isSelectionMode, selectedPaths, highlightPath)
        adapter.submitList(list)

        if (list.isEmpty()) {
            binding.managerEmptyText.visibility = View.VISIBLE
            binding.managerFilesRecycler.visibility = View.GONE
        } else {
            binding.managerEmptyText.visibility = View.GONE
            binding.managerFilesRecycler.visibility = View.VISIBLE
        }

        if (highlightPath.isNotBlank()) {
            val idx = list.indexOfFirst { it.path == highlightPath }
            if (idx >= 0) {
                binding.managerFilesRecycler.post {
                    binding.managerFilesRecycler.scrollToPosition(idx)
                }
            }
        }
    }

    private fun handleEntryClick(entry: ManagerEntry) {
        if (isSelectionMode) {
            toggleSelection(entry.path)
            return
        }
        if (entry.isDirectory) {
            highlightPath = ""
            loadFolder(entry.path)
        } else {
            val item = entry.fileItem ?: buildIndexedItemFromFile(File(entry.path))
            if (managerSettings.openWithViewerFirst) {
                FileActionsHelper.openFile(this, item)
            } else {
                FileActionsHelper.openExternal(this, item)
            }
        }
    }

    private fun handleEntryLongClick(entry: ManagerEntry) {
        if (isSelectionMode) {
            toggleSelection(entry.path)
            return
        }
        showEntryActionsSheet(entry)
    }

    private fun toggleSelection(path: String) {
        if (selectedPaths.contains(path)) selectedPaths.remove(path) else selectedPaths.add(path)
        updateSelectionBar()
        adapter.notifyDataSetChanged()
    }

    private fun enterSelectionMode(initialPath: String) {
        isSelectionMode = true
        selectedPaths.clear()
        selectedPaths.add(initialPath)
        binding.managerSelectionBar.visibility = View.VISIBLE
        updateSelectionBar()
        adapter.updateSettings(managerSettings, currentPalette, true, selectedPaths, highlightPath)
    }

    private fun exitSelectionMode() {
        isSelectionMode = false
        selectedPaths.clear()
        binding.managerSelectionBar.visibility = View.GONE
        adapter.updateSettings(managerSettings, currentPalette, false, selectedPaths, highlightPath)
    }

    private fun updateSelectionBar() {
        binding.managerSelectionCount.text = "${selectedPaths.size} dipilih"
    }

    private fun showEntryActionsSheet(entry: ManagerEntry) {
        val options = mutableListOf<Pair<String, () -> Unit>>()
        if (entry.isDirectory) {
            options.add("Buka Folder" to { loadFolder(entry.path) })
            options.add("Buka dengan Explorer Lain" to {
                showExternalFolderChooser(entry.path)
            })
            options.add(
                (if (entry.path in managerSettings.bookmarks) "Lepas Pin Bookmark" else "Sematkan ke Akses Cepat") to {
                    toggleBookmark(entry.path)
                }
            )
        } else {
            val item = entry.fileItem ?: buildIndexedItemFromFile(File(entry.path))
            options.add("Buka (Harpa Viewer)" to {
                if (FileViewerActivity.isSupported(item)) {
                    startActivity(FileViewerActivity.createIntent(this, item))
                } else {
                    FileActionsHelper.openExternal(this, item)
                }
            })
            options.add("Buka dengan..." to {
                FileActionsHelper.openExternal(this, item)
            })
            options.add("Bagikan" to { FileActionsHelper.shareFile(this, item) })
        }

        options.add("Salin (Copy)" to {
            HarpaClipboard.set(HarpaClipboard.Mode.COPY, listOf(entry.path))
            syncClipboardBar()
            Toast.makeText(this, "\"${entry.name}\" siap disalin. Pilih folder lalu Tempel.", Toast.LENGTH_SHORT).show()
        })
        options.add("Pindah (Cut)" to {
            HarpaClipboard.set(HarpaClipboard.Mode.MOVE, listOf(entry.path))
            syncClipboardBar()
            Toast.makeText(this, "\"${entry.name}\" siap dipindah. Pilih folder lalu Tempel.", Toast.LENGTH_SHORT).show()
        })
        options.add("Ganti Nama (Rename)" to { showRenameDialog(entry) })
        options.add("Pilih Banyak (Multi-Select)" to { enterSelectionMode(entry.path) })
        options.add("Detail & Salin Path" to { showEntryDetailsDialog(entry) })
        options.add("Hapus" to { confirmDeletePaths(listOf(entry.path)) })

        val labels = options.map { it.first }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(entry.name)
            .setItems(labels) { _, idx ->
                options[idx].second.invoke()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun showExternalFolderChooser(folderPath: String) {
        val managers = FolderOpener.getInstalledFileManagers(this)
        if (managers.isEmpty()) {
            Toast.makeText(this, "Tidak ada file explorer eksternal lain yang terinstall.", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = managers.map { if (it.isBuiltIn) "${it.label} (Bawaan)" else it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Buka Folder dengan")
            .setItems(labels) { _, which ->
                val target = managers[which]
                val prev = FolderOpener.getPreferredFileManager(this)
                FolderOpener.savePreferredFileManager(this, target.packageName)
                FolderOpener.openFolderUniversal(this, folderPath)
                FolderOpener.savePreferredFileManager(this, prev)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showCreateNewDialog() {
        val choices = arrayOf("Buat Folder Baru", "Buat File Teks (.txt)", "Buat File Kustom")
        AlertDialog.Builder(this)
            .setTitle("Tambah di ${FolderOpener.getFolderName(currentPath)}")
            .setItems(choices) { _, idx ->
                when (idx) {
                    0 -> promptCreateEntry(isDir = true, defaultName = "Folder Baru")
                    1 -> promptCreateEntry(isDir = false, defaultName = "catatan.txt")
                    2 -> promptCreateEntry(isDir = false, defaultName = "file_baru.md")
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun promptCreateEntry(isDir: Boolean, defaultName: String) {
        val input = EditText(this).apply {
            setText(defaultName)
            setSelection(defaultName.length)
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        AlertDialog.Builder(this)
            .setTitle(if (isDir) "Buat Folder Baru" else "Buat File Baru")
            .setView(input)
            .setPositiveButton("Buat") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                val target = File(currentPath, name)
                if (target.exists()) {
                    Toast.makeText(this, "\"$name\" sudah ada.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val ok = runCatching {
                    if (isDir) target.mkdirs() else {
                        target.parentFile?.mkdirs()
                        target.createNewFile()
                    }
                }.getOrDefault(false)
                if (ok) {
                    Toast.makeText(this, if (isDir) "Folder dibuat." else "File dibuat.", Toast.LENGTH_SHORT).show()
                    loadFolder(currentPath)
                } else {
                    Toast.makeText(this, "Gagal membuat item. Pastikan izin Akses Semua File aktif.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showRenameDialog(entry: ManagerEntry) {
        val input = EditText(this).apply {
            setText(entry.name)
            val dot = entry.name.lastIndexOf('.')
            if (!entry.isDirectory && dot > 0) setSelection(0, dot) else setSelection(entry.name.length)
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        AlertDialog.Builder(this)
            .setTitle("Ganti Nama")
            .setView(input)
            .setPositiveButton("Simpan") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isEmpty() || newName == entry.name) return@setPositiveButton
                val src = File(entry.path)
                val dest = File(src.parentFile, newName)
                if (dest.exists()) {
                    Toast.makeText(this, "Nama \"$newName\" sudah digunakan.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val ok = if (src.exists()) {
                    runCatching { src.renameTo(dest) }.getOrDefault(false)
                } else if (entry.fileItem != null) {
                    FileActionsHelper.renameFile(this, entry.fileItem, newName) != null
                } else {
                    false
                }
                if (ok) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        runCatching {
                            (application as HarpaLauncherApp).fileDatabase.fileDao()
                                .renameByPath(entry.path, newName, dest.absolutePath)
                        }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@HarpaManagerActivity, "Berhasil diganti menjadi $newName", Toast.LENGTH_SHORT).show()
                            loadFolder(currentPath)
                        }
                    }
                } else {
                    Toast.makeText(this, "Gagal mengganti nama. Periksa izin Akses Semua File.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun executePasteHere() {
        val mode = HarpaClipboard.mode ?: return
        val sourcePaths = HarpaClipboard.paths.toList()
        if (sourcePaths.isEmpty()) return

        val destDir = File(currentPath)
        if (!destDir.exists() || !destDir.isDirectory) {
            Toast.makeText(this, "Folder tujuan tidak valid.", Toast.LENGTH_SHORT).show()
            return
        }

        val actionWord = if (mode == HarpaClipboard.Mode.COPY) "Menyalin" else "Memindahkan"
        showLoadingPopup("$actionWord File", "Memproses ${sourcePaths.size} item ke ${FolderOpener.getFolderName(currentPath)}...")

        lifecycleScope.launch {
            val (okCount, failCount) = withContext(Dispatchers.IO) {
                var ok = 0
                var fail = 0
                val dao = (application as HarpaLauncherApp).fileDatabase.fileDao()
                for (srcPath in sourcePaths) {
                    val src = File(srcPath)
                    if (!src.exists()) {
                        fail++
                        continue
                    }
                    // Cegah menyalin/memindah folder ke dalam dirinya sendiri
                    if (src.isDirectory && (destDir.absolutePath == src.absolutePath || destDir.absolutePath.startsWith(src.absolutePath + File.separator))) {
                        fail++
                        continue
                    }
                    val target = uniqueDestination(destDir, src.name)
                    val succeeded = runCatching {
                        if (mode == HarpaClipboard.Mode.COPY) {
                            if (src.isDirectory) src.copyRecursively(target, overwrite = false)
                            else {
                                src.copyTo(target, overwrite = false)
                                true
                            }
                        } else {
                            if (src.renameTo(target)) {
                                true
                            } else {
                                val copied = if (src.isDirectory) src.copyRecursively(target, overwrite = false)
                                else {
                                    src.copyTo(target, overwrite = false)
                                    true
                                }
                                if (copied) src.deleteRecursively() else false
                            }
                        }
                    }.getOrDefault(false)

                    if (succeeded) {
                        ok++
                        if (mode == HarpaClipboard.Mode.MOVE) {
                            runCatching { dao.renameByPath(src.absolutePath, target.name, target.absolutePath) }
                        }
                    } else {
                        fail++
                    }
                }
                ok to fail
            }

            hideLoadingPopup()
            if (mode == HarpaClipboard.Mode.MOVE) {
                HarpaClipboard.clear()
                syncClipboardBar()
            }
            val verb = if (mode == HarpaClipboard.Mode.COPY) "disalin" else "dipindahkan"
            val msg = if (failCount == 0) {
                "$okCount item berhasil $verb."
            } else {
                "$okCount berhasil $verb, $failCount gagal (cek izin penyimpanan)."
            }
            Toast.makeText(this@HarpaManagerActivity, msg, Toast.LENGTH_SHORT).show()
            loadFolder(currentPath)
        }
    }

    private fun uniqueDestination(parent: File, rawName: String): File {
        var candidate = File(parent, rawName)
        if (!candidate.exists()) return candidate
        val dot = rawName.lastIndexOf('.')
        val base = if (dot > 0) rawName.substring(0, dot) else rawName
        val ext = if (dot > 0) rawName.substring(dot) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(parent, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }

    private fun confirmDeletePaths(paths: List<String>) {
        if (!managerSettings.confirmBeforeDelete) {
            performDeletePaths(paths)
            return
        }
        val title = if (paths.size == 1) "Hapus Item" else "Hapus ${paths.size} Item"
        val msg = if (paths.size == 1) {
            "Hapus permanen \"${File(paths.first()).name}\"?"
        } else {
            "Hapus permanen ${paths.size} item terpilih?"
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton("Hapus") { _, _ -> performDeletePaths(paths) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun performDeletePaths(paths: List<String>) {
        showLoadingPopup("Menghapus", "Menghapus ${paths.size} item...")
        lifecycleScope.launch {
            val (okCount, failCount) = withContext(Dispatchers.IO) {
                var ok = 0
                var fail = 0
                val dao = (application as HarpaLauncherApp).fileDatabase.fileDao()
                for (path in paths) {
                    val f = File(path)
                    val deleted = runCatching {
                        if (f.exists()) {
                            if (f.isDirectory) f.deleteRecursively() else f.delete()
                        } else {
                            false
                        }
                    }.getOrDefault(false)
                    if (deleted) {
                        ok++
                        runCatching { dao.deleteByPath(path) }
                    } else {
                        fail++
                    }
                }
                ok to fail
            }
            hideLoadingPopup()
            if (isSelectionMode) exitSelectionMode()
            Toast.makeText(
                this@HarpaManagerActivity,
                if (failCount == 0) "$okCount item dihapus." else "$okCount dihapus, $failCount gagal (izin terbatas).",
                Toast.LENGTH_SHORT
            ).show()
            loadFolder(currentPath)
        }
    }

    private fun showEntryDetailsDialog(entry: ManagerEntry) {
        val file = File(entry.path)
        val perms = buildString {
            append(if (file.canRead()) "r" else "-")
            append(if (file.canWrite()) "w" else "-")
            append(if (file.canExecute()) "x" else "-")
        }
        val msgView = TextView(this).apply {
            setPadding(dp(20), dp(12), dp(20), dp(8))
            textSize = 13f
            setTextIsSelectable(true)
            setTextColor(currentPalette.textPrimary)
            text = buildString {
                appendLine("Nama: ${entry.name}")
                appendLine("Tipe: ${if (entry.isDirectory) "Folder" else entry.extension.uppercase(Locale.ROOT).ifBlank { "File" }}")
                appendLine("Ukuran: ${if (entry.isDirectory) "Menghitung..." else FileActionsHelper.formatSize(entry.sizeBytes)}")
                appendLine("Diubah: ${FileActionsHelper.formatDate(entry.dateModified)}")
                appendLine("Izin: $perms · Hidden: ${if (entry.isHidden) "Ya" else "Tidak"}")
                append("Lokasi / Path:\n${entry.path}")
            }
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle("Detail Item")
            .setView(msgView)
            .setPositiveButton("Salin Path") { _, _ ->
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cb?.setPrimaryClip(ClipData.newPlainText("Path File", entry.path))
                Toast.makeText(this, "Path disalin ke clipboard.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Tutup", null)
            .show()

        if (entry.isDirectory) {
            lifecycleScope.launch(Dispatchers.IO) {
                var totalSize = 0L
                var count = 0
                runCatching {
                    file.walkTopDown().maxDepth(6).forEach { f ->
                        if (f != file) {
                            count++
                            if (f.isFile) totalSize += f.length()
                        }
                    }
                }
                withContext(Dispatchers.Main) {
                    if (dlg.isShowing) {
                        msgView.text = buildString {
                            appendLine("Nama: ${entry.name}")
                            appendLine("Tipe: Folder ($count item)")
                            appendLine("Total Ukuran: ${FileActionsHelper.formatSize(totalSize)}")
                            appendLine("Diubah: ${FileActionsHelper.formatDate(entry.dateModified)}")
                            appendLine("Izin: $perms · Hidden: ${if (entry.isHidden) "Ya" else "Tidak"}")
                            append("Lokasi / Path:\n${entry.path}")
                        }
                    }
                }
            }
        }
    }

    private fun showTweaksBottomSheet() {
        val sheet = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_harpa_manager_tweaks, null)
        val root = view.findViewById<LinearLayout>(R.id.tweakSheetRoot)
        val accentRow = view.findViewById<LinearLayout>(R.id.tweakAccentRow)
        val folderTintRow = view.findViewById<LinearLayout>(R.id.tweakFolderTintRow)
        val sortRow = view.findViewById<LinearLayout>(R.id.tweakSortRow)
        val btnAsc = view.findViewById<TextView>(R.id.btnTweakSortAsc)
        val btnDesc = view.findViewById<TextView>(R.id.btnTweakSortDesc)
        val btnList = view.findViewById<TextView>(R.id.btnTweakViewList)
        val btnGrid = view.findViewById<TextView>(R.id.btnTweakViewGrid)

        val swHidden = view.findViewById<MaterialSwitch>(R.id.switchHiddenFiles)
        val swFoldersFirst = view.findViewById<MaterialSwitch>(R.id.switchFoldersFirst)
        val swExt = view.findViewById<MaterialSwitch>(R.id.switchShowExtensions)
        val swDetails = view.findViewById<MaterialSwitch>(R.id.switchShowDetails)
        val swCompact = view.findViewById<MaterialSwitch>(R.id.switchCompactMode)
        val swStorage = view.findViewById<MaterialSwitch>(R.id.switchStoragePanel)
        val swConfirm = view.findViewById<MaterialSwitch>(R.id.switchConfirmDelete)
        val swViewer = view.findViewById<MaterialSwitch>(R.id.switchViewerFirst)

        fun styleToggleBtn(btn: TextView, active: Boolean) {
            val p = HarpaManagerPrefs.resolveEffectivePalette(this, managerSettings)
            btn.setTextColor(if (active) ThemeManager.getContrastTextColor(p.primary) else p.textPrimary)
            btn.background = ThemeManager.makeOutlinedDrawable(
                fillColor = if (active) p.primary else p.cardBg,
                borderColor = if (active) p.primary else p.border,
                cornerDp = 10f,
                strokeDp = 1f,
                density = resources.displayMetrics.density
            )
        }

        fun paintSheet() {
            val p = HarpaManagerPrefs.resolveEffectivePalette(this, managerSettings)
            root.setBackgroundColor(p.surface)
            view.findViewById<TextView>(R.id.tweakSheetTitle).setTextColor(p.textPrimary)
            view.findViewById<TextView>(R.id.tweakSheetSubtitle).setTextColor(p.textSecondary)
            view.findViewById<TextView>(R.id.tweakColorLabel).setTextColor(p.textSecondary)
            view.findViewById<TextView>(R.id.tweakFolderTintLabel).setTextColor(p.textSecondary)
            view.findViewById<TextView>(R.id.tweakSortLabel).setTextColor(p.textSecondary)
            view.findViewById<TextView>(R.id.tweakViewModeLabel).setTextColor(p.textSecondary)
            listOf(swHidden, swFoldersFirst, swExt, swDetails, swCompact, swStorage, swConfirm, swViewer).forEach {
                it.setTextColor(p.textPrimary)
            }
            styleToggleBtn(btnAsc, managerSettings.sortAsc)
            styleToggleBtn(btnDesc, !managerSettings.sortAsc)
            styleToggleBtn(btnList, managerSettings.viewMode == "list")
            styleToggleBtn(btnGrid, managerSettings.viewMode == "grid")
            view.findViewById<TextView>(R.id.btnTweakReset).background = ThemeManager.makeOutlinedDrawable(
                fillColor = Color.TRANSPARENT,
                borderColor = Color.parseColor("#EF4444"),
                cornerDp = 10f,
                strokeDp = 1f,
                density = resources.displayMetrics.density
            )
            val doneBtn = view.findViewById<TextView>(R.id.btnTweakDone)
            doneBtn.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(p.primary)
            }
            doneBtn.setTextColor(ThemeManager.getContrastTextColor(p.primary))

            // Accent override chips
            accentRow.removeAllViews()
            val accentOptions = listOf("theme" to "Ikut Tema") + AccentColorHelper.OPTIONS.map { it.id to it.label }
            accentOptions.forEach { (id, label) ->
                val active = managerSettings.accentOverride == id
                val chipColor = if (id == "theme") ThemeManager.getThemeColorInt(this) else AccentColorHelper.getColorInt(id)
                val chip = TextView(this).apply {
                    text = label
                    textSize = 11.5f
                    setPadding(dp(11), dp(6), dp(11), dp(6))
                    setTextColor(if (active) ThemeManager.getContrastTextColor(chipColor) else p.textPrimary)
                    background = ThemeManager.makeOutlinedDrawable(
                        fillColor = if (active) chipColor else p.cardBg,
                        borderColor = chipColor,
                        cornerDp = 16f,
                        strokeDp = if (active) 2f else 1f,
                        density = resources.displayMetrics.density
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                    setOnClickListener {
                        managerSettings = managerSettings.copy(accentOverride = id)
                        HarpaManagerPrefs.save(this@HarpaManagerActivity, managerSettings)
                        applyEffectiveTheme()
                        paintSheet()
                    }
                }
                accentRow.addView(chip)
            }

            // Folder tint chips
            folderTintRow.removeAllViews()
            listOf(
                "accent" to "Aksen",
                "amber" to "Amber",
                "cyan" to "Cyan",
                "emerald" to "Emerald"
            ).forEach { (id, label) ->
                val chip = TextView(this).apply {
                    text = label
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(7), dp(8), dp(7))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(4)
                    }
                    styleToggleBtn(this, managerSettings.folderTintMode == id)
                    setOnClickListener {
                        managerSettings = managerSettings.copy(folderTintMode = id)
                        HarpaManagerPrefs.save(this@HarpaManagerActivity, managerSettings)
                        applyEffectiveTheme()
                        paintSheet()
                    }
                }
                folderTintRow.addView(chip)
            }

            // Sort chips
            sortRow.removeAllViews()
            listOf(
                "name" to "Nama",
                "size" to "Ukuran",
                "date" to "Tanggal",
                "ext" to "Ekstensi"
            ).forEach { (id, label) ->
                val chip = TextView(this).apply {
                    text = label
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(7), dp(8), dp(7))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(4)
                    }
                    styleToggleBtn(this, managerSettings.sortBy == id)
                    setOnClickListener {
                        managerSettings = managerSettings.copy(sortBy = id)
                        HarpaManagerPrefs.save(this@HarpaManagerActivity, managerSettings)
                        updateStatusStrip()
                        applyFilterAndRender()
                        paintSheet()
                    }
                }
                sortRow.addView(chip)
            }
        }

        swHidden.isChecked = managerSettings.showHiddenFiles
        swFoldersFirst.isChecked = managerSettings.foldersFirst
        swExt.isChecked = managerSettings.showExtensions
        swDetails.isChecked = managerSettings.showFileDetails
        swCompact.isChecked = managerSettings.compactMode
        swStorage.isChecked = managerSettings.showStoragePanel
        swConfirm.isChecked = managerSettings.confirmBeforeDelete
        swViewer.isChecked = managerSettings.openWithViewerFirst

        swHidden.setOnCheckedChangeListener { _, checked ->
            managerSettings = managerSettings.copy(showHiddenFiles = checked)
            HarpaManagerPrefs.save(this, managerSettings)
            updateStatusStrip()
            loadFolder(currentPath)
        }
        swFoldersFirst.setOnCheckedChangeListener { _, checked ->
            managerSettings = managerSettings.copy(foldersFirst = checked)
            HarpaManagerPrefs.save(this, managerSettings)
            applyFilterAndRender()
        }
        swExt.setOnCheckedChangeListener { _, checked ->
            managerSettings = managerSettings.copy(showExtensions = checked)
            HarpaManagerPrefs.save(this, managerSettings)
            applyFilterAndRender()
        }
        swDetails.setOnCheckedChangeListener { _, checked ->
            managerSettings = managerSettings.copy(showFileDetails = checked)
            HarpaManagerPrefs.save(this, managerSettings)
            applyFilterAndRender()
        }
        swCompact.setOnCheckedChangeListener { _, checked ->
            managerSettings = managerSettings.copy(compactMode = checked)
            HarpaManagerPrefs.save(this, managerSettings)
            applyFilterAndRender()
        }
        swStorage.setOnCheckedChangeListener { _, checked ->
            managerSettings = managerSettings.copy(showStoragePanel = checked)
            HarpaManagerPrefs.save(this, managerSettings)
            renderStorageAndQuickAccess()
        }
        swConfirm.setOnCheckedChangeListener { _, checked ->
            managerSettings = managerSettings.copy(confirmBeforeDelete = checked)
            HarpaManagerPrefs.save(this, managerSettings)
        }
        swViewer.setOnCheckedChangeListener { _, checked ->
            managerSettings = managerSettings.copy(openWithViewerFirst = checked)
            HarpaManagerPrefs.save(this, managerSettings)
        }

        btnAsc.setOnClickListener {
            managerSettings = managerSettings.copy(sortAsc = true)
            HarpaManagerPrefs.save(this, managerSettings)
            updateStatusStrip()
            applyFilterAndRender()
            paintSheet()
        }
        btnDesc.setOnClickListener {
            managerSettings = managerSettings.copy(sortAsc = false)
            HarpaManagerPrefs.save(this, managerSettings)
            updateStatusStrip()
            applyFilterAndRender()
            paintSheet()
        }
        btnList.setOnClickListener {
            managerSettings = managerSettings.copy(viewMode = "list")
            HarpaManagerPrefs.save(this, managerSettings)
            applyLayoutManager()
            updateStatusStrip()
            applyFilterAndRender()
            paintSheet()
        }
        btnGrid.setOnClickListener {
            managerSettings = managerSettings.copy(viewMode = "grid")
            HarpaManagerPrefs.save(this, managerSettings)
            applyLayoutManager()
            updateStatusStrip()
            applyFilterAndRender()
            paintSheet()
        }
        view.findViewById<TextView>(R.id.btnTweakReset).setOnClickListener {
            managerSettings = HarpaManagerPrefs.reset(this)
            sheet.dismiss()
            applyEffectiveTheme()
            applyLayoutManager()
            loadFolder(currentPath)
            Toast.makeText(this, "Tweak Harpa Manager dikembalikan ke default.", Toast.LENGTH_SHORT).show()
        }
        view.findViewById<TextView>(R.id.btnTweakDone).setOnClickListener { sheet.dismiss() }

        paintSheet()
        sheet.setContentView(view)
        sheet.show()
    }

    private fun showLoadingPopup(title: String, message: String) {
        if (isFinishing || isDestroyed) return
        hideLoadingPopup()
        val view = layoutInflater.inflate(R.layout.dialog_loading, null)
        view.findViewById<TextView>(R.id.loadingPopupTitle).text = title
        view.findViewById<TextView>(R.id.loadingPopupMessage).text = message
        view.findViewById<ProgressBar>(R.id.loadingPopupSpinner).indeterminateTintList =
            ColorStateList.valueOf(currentPalette.primary)
        val dlg = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(false)
            .create()
        dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
        runCatching { dlg.show() }
        loadingDialog = dlg
    }

    private fun hideLoadingPopup() {
        runCatching { loadingDialog?.dismiss() }
        loadingDialog = null
    }

    private fun buildIndexedItemFromFile(file: File): IndexedFileItem {
        val ext = file.extension.lowercase(Locale.ROOT)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext).orEmpty()
        return IndexedFileItem(
            id = file.absolutePath.hashCode().toLong(),
            name = file.name,
            path = file.absolutePath,
            mimeType = mime,
            extension = ext,
            category = classifyCategory(ext, mime),
            sizeBytes = file.length(),
            dateModified = file.lastModified(),
            folderName = file.parentFile?.name.orEmpty().ifBlank { "Internal" },
            contentUri = ""
        )
    }

    private fun classifyCategory(ext: String, mime: String): FileCategory = when {
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") -> FileCategory.IMAGE
        mime.startsWith("video/") || ext in setOf("mp4", "mkv", "avi", "mov", "webm") -> FileCategory.VIDEO
        mime.startsWith("audio/") || ext in setOf("mp3", "wav", "m4a", "flac", "ogg") -> FileCategory.AUDIO
        ext == "apk" -> FileCategory.APK
        ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "txt", "md", "json", "xml") -> FileCategory.DOCUMENT
        else -> FileCategory.OTHER
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private class ManagerEntryAdapter(
        private val onClick: (ManagerEntry) -> Unit,
        private val onLongClick: (ManagerEntry) -> Unit,
        private val onMenuClick: (ManagerEntry) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private val items = mutableListOf<ManagerEntry>()
        private var settings = HarpaManagerSettings()
        private var palette = ThemeManager.getPalette("blue")
        private var selectionMode = false
        private var selectedPaths: Set<String> = emptySet()
        private var highlightPath: String = ""

        fun updateSettings(
            nextSettings: HarpaManagerSettings,
            nextPalette: ThemeManager.ThemePalette,
            inSelection: Boolean,
            selected: Set<String>,
            highlight: String
        ) {
            settings = nextSettings
            palette = nextPalette
            selectionMode = inSelection
            selectedPaths = selected
            highlightPath = highlight
            notifyDataSetChanged()
        }

        fun submitList(list: List<ManagerEntry>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int = if (settings.viewMode == "grid") 1 else 0

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == 1) {
                GridVH(inflater.inflate(R.layout.item_harpa_manager_grid, parent, false))
            } else {
                ListVH(inflater.inflate(R.layout.item_harpa_manager_list, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val entry = items[position]
            if (holder is GridVH) holder.bind(entry) else (holder as ListVH).bind(entry)
        }

        override fun getItemCount(): Int = items.size

        private fun displayName(entry: ManagerEntry): String {
            if (entry.isDirectory || settings.showExtensions || entry.extension.isBlank()) return entry.name
            val dot = entry.name.lastIndexOf('.')
            return if (dot > 0) entry.name.substring(0, dot) else entry.name
        }

        private fun iconResFor(entry: ManagerEntry): Int {
            if (entry.isDirectory) return R.drawable.ic_folder
            return when (entry.fileItem?.category ?: FileCategory.OTHER) {
                FileCategory.IMAGE -> R.drawable.ic_file_image
                FileCategory.VIDEO -> R.drawable.ic_file_video
                FileCategory.AUDIO -> R.drawable.ic_file_audio
                FileCategory.DOCUMENT -> R.drawable.ic_file_doc
                FileCategory.APK -> R.drawable.ic_file_apk
                else -> R.drawable.ic_file_generic
            }
        }

        inner class ListVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val card: View = itemView.findViewById(R.id.hmItemCard)
            private val check: CheckBox = itemView.findViewById(R.id.hmItemCheck)
            private val icon: ImageView = itemView.findViewById(R.id.hmItemIcon)
            private val name: TextView = itemView.findViewById(R.id.hmItemName)
            private val meta: TextView = itemView.findViewById(R.id.hmItemMeta)
            private val menu: ImageView = itemView.findViewById(R.id.hmItemMenu)

            fun bind(entry: ManagerEntry) {
                val density = itemView.resources.displayMetrics.density
                val isSelected = entry.path in selectedPaths
                val isHighlighted = highlightPath.isNotBlank() && entry.path == highlightPath
                val padV = (if (settings.compactMode) 5 else 9) * density
                card.setPadding((10 * density).toInt(), padV.toInt(), (10 * density).toInt(), padV.toInt())

                val borderCol = when {
                    isSelected || isHighlighted -> palette.primary
                    else -> ThemeManager.getOutlineColor(palette.id, if (palette.isLight) 140 else 80)
                }
                val fillCol = when {
                    isSelected || isHighlighted -> Color.argb(46, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary))
                    else -> palette.cardBg
                }
                card.background = ThemeManager.makeOutlinedDrawable(fillCol, borderCol, 11f, if (isSelected || isHighlighted) 1.8f else 1f, density)

                check.visibility = if (selectionMode) View.VISIBLE else View.GONE
                check.isChecked = isSelected
                check.buttonTintList = ColorStateList.valueOf(palette.primary)
                check.setOnClickListener { onClick(entry) }

                icon.setImageResource(iconResFor(entry))
                val tint = if (entry.isDirectory) {
                    HarpaManagerPrefs.resolveFolderColor(palette, settings.folderTintMode)
                } else {
                    palette.iconTint
                }
                icon.imageTintList = ColorStateList.valueOf(tint)
                icon.alpha = if (entry.isHidden) 0.55f else 1f

                name.text = displayName(entry)
                name.setTextColor(palette.textPrimary)
                name.alpha = if (entry.isHidden) 0.72f else 1f

                if (settings.showFileDetails) {
                    meta.visibility = View.VISIBLE
                    meta.setTextColor(palette.textSecondary)
                    meta.text = if (entry.isDirectory) {
                        val date = FileActionsHelper.formatDate(entry.dateModified)
                        if (date != "-") "Folder · $date" else "Folder"
                    } else {
                        listOfNotNull(
                            FileActionsHelper.formatSize(entry.sizeBytes),
                            entry.extension.uppercase(Locale.ROOT).takeIf { it.isNotBlank() && settings.showExtensions },
                            FileActionsHelper.formatDate(entry.dateModified).takeIf { it != "-" }
                        ).joinToString(" · ")
                    }
                } else {
                    meta.visibility = View.GONE
                }

                menu.imageTintList = ColorStateList.valueOf(palette.textSecondary)
                menu.setOnClickListener { onMenuClick(entry) }
                card.setOnClickListener { onClick(entry) }
                card.setOnLongClickListener {
                    onLongClick(entry)
                    true
                }
            }
        }

        inner class GridVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val card: View = itemView.findViewById(R.id.hmGridCard)
            private val icon: ImageView = itemView.findViewById(R.id.hmGridIcon)
            private val name: TextView = itemView.findViewById(R.id.hmGridName)
            private val meta: TextView = itemView.findViewById(R.id.hmGridMeta)

            fun bind(entry: ManagerEntry) {
                val density = itemView.resources.displayMetrics.density
                val isSelected = entry.path in selectedPaths
                val isHighlighted = highlightPath.isNotBlank() && entry.path == highlightPath
                val borderCol = if (isSelected || isHighlighted) palette.primary else ThemeManager.getOutlineColor(palette.id, 90)
                val fillCol = if (isSelected || isHighlighted) {
                    Color.argb(48, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary))
                } else {
                    palette.cardBg
                }
                card.background = ThemeManager.makeOutlinedDrawable(fillCol, borderCol, 12f, if (isSelected || isHighlighted) 1.8f else 1f, density)

                icon.setImageResource(iconResFor(entry))
                val tint = if (entry.isDirectory) {
                    HarpaManagerPrefs.resolveFolderColor(palette, settings.folderTintMode)
                } else {
                    palette.iconTint
                }
                icon.imageTintList = ColorStateList.valueOf(tint)
                icon.alpha = if (entry.isHidden) 0.55f else 1f

                name.text = displayName(entry)
                name.setTextColor(palette.textPrimary)
                name.alpha = if (entry.isHidden) 0.72f else 1f

                if (settings.showFileDetails) {
                    meta.visibility = View.VISIBLE
                    meta.setTextColor(palette.textSecondary)
                    meta.text = if (entry.isDirectory) "Folder" else FileActionsHelper.formatSize(entry.sizeBytes)
                } else {
                    meta.visibility = View.GONE
                }

                card.setOnClickListener { onClick(entry) }
                card.setOnLongClickListener {
                    onLongClick(entry)
                    true
                }
            }
        }
    }

    companion object {
        const val EXTRA_INITIAL_PATH = "initialPath"
        const val EXTRA_HIGHLIGHT_PATH = "highlightPath"

        fun createIntent(
            context: Context,
            initialPath: String = "/storage/emulated/0",
            highlightPath: String = ""
        ): Intent {
            return Intent(context, HarpaManagerActivity::class.java).apply {
                putExtra(EXTRA_INITIAL_PATH, initialPath)
                if (highlightPath.isNotBlank()) {
                    putExtra(EXTRA_HIGHLIGHT_PATH, highlightPath)
                }
            }
        }
    }
}

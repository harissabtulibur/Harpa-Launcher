package com.harissabtulibur.harpalauncher.ui.manager

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.MimeTypeMap
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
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
import com.harissabtulibur.harpalauncher.ui.hud.RadialHudView
import com.harissabtulibur.harpalauncher.ui.viewer.FileViewerActivity
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import com.harissabtulibur.harpalauncher.util.FileActionsHelper
import com.harissabtulibur.harpalauncher.util.FolderOpener
import com.harissabtulibur.harpalauncher.util.SystemAccessBridge
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.coroutines.coroutineContext
import rikka.shizuku.Shizuku
import java.io.File
import java.util.Locale

/**
 * Harpa Manager — File Explorer bawaan Harpa Launcher.
 * Fitur lengkap: Radial HUD aksi tahan file/folder, panel penyimpanan ala Windows (This PC)
 * termasuk SD Card, Copy/Cut/Paste/Rename/Multi-select/Bookmark, tombol panah atas mengambang
 * dengan transparansi dapat diatur, pemindaian folder besar kooperatif dengan progress & Cancel,
 * konfirmasi hapus 2 lapis, highlight warna aksen, pelestarian last view, serta dukungan
 * Read & Write penuh untuk Android/data, Android/obb & folder sistem via Shizuku / ADB / SAF.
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
        val fileItem: IndexedFileItem? = null,
        val accessMode: SystemAccessBridge.AccessMode = SystemAccessBridge.AccessMode.DIRECT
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
    private var highlightAccentColor: Int = Color.parseColor("#3B82F6")

    private val primaryRoot: String = "/storage/emulated/0"
    private var currentPath: String = primaryRoot
    private var highlightPath: String = ""
    private var allEntriesInFolder: List<ManagerEntry> = emptyList()
    private var cachedDriveRoots: Set<String> = emptySet()
    private var currentFilterQuery: String = ""
    private var isSelectionMode: Boolean = false
    private val selectedPaths = LinkedHashSet<String>()

    private var loadingDialog: Dialog? = null
    private var scanningDialog: Dialog? = null
    private var protectedDialog: Dialog? = null
    private var folderLoadJob: Job? = null
    private var recursiveSearchJob: Job? = null
    private var recursiveSearchResults: List<ManagerEntry> = emptyList()
    private var isRecursiveSearching: Boolean = false
    private var pendingProtectedPath: String = ""

    private var isSaveNoteMode: Boolean = false
    private var saveNoteFileName: String = ""
    private var saveNoteContent: String = ""

    private var hudTargetEntry: ManagerEntry? = null
    private var isManagerHudVisible: Boolean = false
    private var lastTouchRawX: Float = -1f
    private var lastTouchRawY: Float = -1f
    private var pendingRestoreScrollY: Int = -1
    private var lastFolderSignature: String = ""
    private var mediaRefreshRunnable: Runnable? = null
    private val mediaRefreshHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val mediaStoreObserver = object : android.database.ContentObserver(mediaRefreshHandler) {
        override fun onChange(selfChange: Boolean) {
            scheduleAutoRefreshCurrentFolder()
        }
    }

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SystemAccessBridge.REQUEST_CODE_SHIZUKU) {
            runOnUiThread {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, "Shizuku aktif! Akses R/W folder sistem dibuka.", Toast.LENGTH_SHORT).show()
                    dismissProtectedPopup()
                    val retryPath = pendingProtectedPath.ifBlank { currentPath }
                    pendingProtectedPath = ""
                    loadFolder(retryPath, preserveScrollY = false)
                } else {
                    Toast.makeText(this, "Izin Shizuku ditolak.", Toast.LENGTH_SHORT).show()
                    refreshProtectedPopupStatus()
                }
            }
        }
    }

    private val shizukuBinderReceivedListener = Shizuku.OnBinderReceivedListener {
        runOnUiThread { refreshProtectedPopupStatus() }
    }

    private val shizukuBinderDeadListener = Shizuku.OnBinderDeadListener {
        runOnUiThread { refreshProtectedPopupStatus() }
    }

    private val safTreeLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
                .onFailure {
                    runCatching {
                        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
            Toast.makeText(this, "Izin folder SAF tersimpan.", Toast.LENGTH_SHORT).show()
            dismissProtectedPopup()
            val retryPath = pendingProtectedPath.ifBlank { currentPath }
            pendingProtectedPath = ""
            loadFolder(retryPath, preserveScrollY = false)
        } else {
            refreshProtectedPopupStatus()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHarpaManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySystemBarInsets()
        managerSettings = HarpaManagerPrefs.load(this)
        highlightAccentColor = HarpaManagerPrefs.resolveHighlightAccentColor(this, managerSettings)

        applyLaunchIntent(intent, isInitialCreate = true)

        adapter = ManagerEntryAdapter(
            onClick = { entry -> handleEntryClick(entry) },
            onLongClick = { entry -> handleEntryLongClick(entry) },
            onMenuClick = { entry -> openEntryRadialHud(entry) }
        )
        binding.managerFilesRecycler.adapter = adapter
        binding.managerFilesRecycler.itemAnimator = null
        applyLayoutManager()

        setupToolbarControls()
        setupSelectionControls()
        setupClipboardControls()
        setupSaveNoteControls()
        setupScrollToTopControl()
        setupRadialHud()

        SystemAccessBridge.addPermissionListener(shizukuPermissionListener)
        SystemAccessBridge.addBinderReceivedListener(shizukuBinderReceivedListener)
        SystemAccessBridge.addBinderDeadListener(shizukuBinderDeadListener)
        runCatching {
            contentResolver.registerContentObserver(
                MediaStore.Files.getContentUri("external"),
                true,
                mediaStoreObserver
            )
        }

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
        syncLauncherAccentFromDataStore()

        renderStorageAndQuickAccess()
        loadFolder(currentPath, preserveScrollY = false, restoreScrollY = pendingRestoreScrollY)
        pendingRestoreScrollY = -1
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val hasExplicitHighlight = !intent.getStringExtra(EXTRA_HIGHLIGHT_PATH).isNullOrBlank()
        val resumeLast = intent.getBooleanExtra(EXTRA_RESUME_LAST, false)
        val incomingSaveNote = intent.getBooleanExtra(EXTRA_SAVE_NOTE_MODE, false)
        if (resumeLast && !hasExplicitHighlight && !incomingSaveNote) {
            // Tetap pada tampilan terakhir tanpa reset ke beranda
            syncClipboardBar()
            return
        }
        applyLaunchIntent(intent, isInitialCreate = false)
        setupSaveNoteControls()
        syncClipboardBar()
        loadFolder(currentPath, preserveScrollY = false, restoreScrollY = pendingRestoreScrollY)
        pendingRestoreScrollY = -1
    }

    private fun applyLaunchIntent(sourceIntent: Intent?, isInitialCreate: Boolean) {
        isSaveNoteMode = sourceIntent?.getBooleanExtra(EXTRA_SAVE_NOTE_MODE, false) == true
        if (isSaveNoteMode) {
            saveNoteFileName = sourceIntent?.getStringExtra(EXTRA_SAVE_NOTE_NAME).orEmpty().ifBlank { "Catatan.txt" }
            saveNoteContent = sourceIntent?.getStringExtra(EXTRA_SAVE_NOTE_CONTENT).orEmpty()
            highlightPath = ""
            currentPath = normalizeFolderPath(sourceIntent?.getStringExtra(EXTRA_INITIAL_PATH).orEmpty().ifBlank { primaryRoot })
            pendingRestoreScrollY = -1
            return
        }
        val resumeLast = sourceIntent?.getBooleanExtra(EXTRA_RESUME_LAST, false) == true
        val rawInitial = sourceIntent?.getStringExtra(EXTRA_INITIAL_PATH).orEmpty()
        val rawHighlight = sourceIntent?.getStringExtra(EXTRA_HIGHLIGHT_PATH).orEmpty()

        if (rawHighlight.isNotBlank()) {
            highlightPath = rawHighlight
            currentPath = normalizeFolderPath(rawInitial.ifBlank { File(rawHighlight).parentFile?.absolutePath ?: primaryRoot })
            pendingRestoreScrollY = -1
        } else if (resumeLast && isInitialCreate) {
            val savedPath = HarpaManagerPrefs.loadLastPath(this)
            highlightPath = ""
            currentPath = normalizeFolderPath(savedPath.ifBlank { rawInitial.ifBlank { primaryRoot } })
            pendingRestoreScrollY = HarpaManagerPrefs.loadLastScrollY(this)
        } else if (rawInitial.isNotBlank()) {
            highlightPath = ""
            currentPath = normalizeFolderPath(rawInitial)
            pendingRestoreScrollY = -1
        } else {
            val savedPath = HarpaManagerPrefs.loadLastPath(this)
            highlightPath = ""
            currentPath = normalizeFolderPath(savedPath.ifBlank { primaryRoot })
            pendingRestoreScrollY = if (isInitialCreate) HarpaManagerPrefs.loadLastScrollY(this) else -1
        }
    }

    private fun syncLauncherAccentFromDataStore() {
        lifecycleScope.launch {
            runCatching {
                val app = application as HarpaLauncherApp
                val settings = app.preferences.settingsFlow.first()
                HarpaManagerPrefs.saveLauncherAccent(this@HarpaManagerActivity, settings.accentColor)
                val nextHighlight = HarpaManagerPrefs.resolveHighlightAccentColor(this@HarpaManagerActivity, managerSettings)
                if (nextHighlight != highlightAccentColor) {
                    highlightAccentColor = nextHighlight
                    applyEffectiveTheme()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updatePermissionBanner()
        syncClipboardBar()
        syncLauncherAccentFromDataStore()
        renderStorageAndQuickAccess()
        updateScrollTopButtonVisibility(binding.managerScroll.scrollY)
        checkFolderSignatureAndRefreshIfNeeded()
    }

    private fun computeQuickFolderSignature(path: String): String {
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return ""
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return ""
        var count = 0
        var maxMod = 0L
        var nameHash = 0
        for (c in children) {
            count++
            val m = runCatching { c.lastModified() }.getOrDefault(0L)
            if (m > maxMod) maxMod = m
            nameHash = 31 * nameHash + c.name.hashCode()
        }
        return "$count:$maxMod:$nameHash"
    }

    private fun checkFolderSignatureAndRefreshIfNeeded() {
        val targetPath = currentPath
        lifecycleScope.launch {
            val sig = withContext(Dispatchers.IO) { computeQuickFolderSignature(targetPath) }
            if (sig.isNotEmpty() && lastFolderSignature.isNotEmpty() && sig != lastFolderSignature) {
                lastFolderSignature = sig
                loadFolder(targetPath, preserveScrollY = true)
            } else if (sig.isNotEmpty() && lastFolderSignature.isEmpty()) {
                lastFolderSignature = sig
            }
        }
    }

    private fun scheduleAutoRefreshCurrentFolder() {
        mediaRefreshRunnable?.let { mediaRefreshHandler.removeCallbacks(it) }
        val r = Runnable {
            if (!isFinishing && !isDestroyed && !isSelectionMode && folderLoadJob?.isActive != true) {
                checkFolderSignatureAndRefreshIfNeeded()
            }
        }
        mediaRefreshRunnable = r
        mediaRefreshHandler.postDelayed(r, 450L)
    }

    override fun onPause() {
        super.onPause()
        HarpaManagerPrefs.saveLastState(this, currentPath, binding.managerScroll.scrollY)
    }

    override fun onStop() {
        super.onStop()
        HarpaManagerPrefs.saveLastState(this, currentPath, binding.managerScroll.scrollY)
    }

    override fun onDestroy() {
        folderLoadJob?.cancel()
        recursiveSearchJob?.cancel()
        mediaRefreshRunnable?.let { mediaRefreshHandler.removeCallbacks(it) }
        runCatching { contentResolver.unregisterContentObserver(mediaStoreObserver) }
        SystemAccessBridge.removePermissionListener(shizukuPermissionListener)
        SystemAccessBridge.removeBinderReceivedListener(shizukuBinderReceivedListener)
        SystemAccessBridge.removeBinderDeadListener(shizukuBinderDeadListener)
        hideLoadingPopup()
        hideScanningPopup()
        dismissProtectedPopup()
        super.onDestroy()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN || ev.actionMasked == MotionEvent.ACTION_MOVE) {
            lastTouchRawX = ev.rawX
            lastTouchRawY = ev.rawY
        }
        if (isManagerHudVisible) {
            binding.managerRadialHud.handleForwardedTouch(ev.rawX, ev.rawY, ev.actionMasked)
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun applySystemBarInsets() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.managerRootFrame) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(bars.bottom, ime.bottom)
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
                dp(10) + bottomInset
            )
            binding.managerSaveNoteBar.setPadding(
                dp(14) + bars.left,
                dp(12),
                dp(14) + bars.right,
                dp(12) + bottomInset
            )
            val lp = binding.btnScrollToTop.layoutParams as? ViewGroup.MarginLayoutParams
            if (lp != null) {
                lp.bottomMargin = dp(if (isSaveNoteMode) 96 else 78) + bottomInset
                lp.marginEnd = dp(16) + bars.right
                binding.btnScrollToTop.layoutParams = lp
            }
            insets
        }
        ViewCompat.requestApplyInsets(binding.managerRootFrame)
    }

    private fun setupToolbarControls() {
        binding.btnManagerBack.setOnClickListener { navigateBack() }
        binding.btnManagerSearchToggle.setOnClickListener { toggleSearchBar() }
        binding.btnManagerSearchClear.setOnClickListener {
            binding.managerSearchInput.setText("")
            currentFilterQuery = ""
            recursiveSearchJob?.cancel()
            recursiveSearchResults = emptyList()
            isRecursiveSearching = false
            hideSearchKeyboard()
            binding.managerSearchBar.visibility = View.GONE
            applyFilterAndRender()
        }
        binding.managerSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                currentFilterQuery = s?.toString().orEmpty().trim()
                startRecursiveStorageSearch(currentFilterQuery)
            }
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

    private fun setupScrollToTopControl() {
        binding.btnScrollToTop.setOnClickListener {
            binding.managerScroll.smoothScrollTo(0, 0)
        }
        binding.managerScroll.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, scrollY, _, _ ->
                updateScrollTopButtonVisibility(scrollY)
            }
        )
    }

    private fun updateScrollTopButtonVisibility(scrollY: Int) {
        val threshold = if (binding.managerStorageSection.visibility == View.VISIBLE &&
            binding.managerStorageSection.height > 0
        ) {
            binding.managerStorageSection.height
        } else {
            dp(160)
        }
        val shouldShow = scrollY > threshold
        binding.btnScrollToTop.alpha = managerSettings.scrollTopAlphaPercent.coerceIn(20, 100) / 100f
        binding.btnScrollToTop.visibility = if (shouldShow) View.VISIBLE else View.GONE
    }

    private fun setupRadialHud() {
        binding.managerRadialHud.onWedgeSelected = { wedge ->
            val target = hudTargetEntry
            closeRadialHud()
            if (target != null) {
                handleRadialHudAction(wedge.id, target)
            }
        }
        binding.managerRadialHud.onDismissRequested = {
            closeRadialHud()
        }
    }

    private fun openEntryRadialHud(entry: ManagerEntry) {
        hudTargetEntry = entry
        val accent = highlightAccentColor
        val wedges = if (entry.isDirectory) {
            val isPinned = entry.path in managerSettings.bookmarks
            listOf(
                RadialHudView.HudWedge("open", "Buka", "Masuk Folder", Color.parseColor("#38BDF8")),
                RadialHudView.HudWedge("pin", if (isPinned) "Lepas Pin" else "Pin", "Akses Cepat", Color.parseColor("#FBBF24")),
                RadialHudView.HudWedge("copy", "Salin", "Copy Folder", Color.parseColor("#34D399")),
                RadialHudView.HudWedge("move", "Pindah", "Cut Folder", Color.parseColor("#FB923C")),
                RadialHudView.HudWedge("rename", "Rename", "Ganti Nama", Color.parseColor("#A78BFA")),
                RadialHudView.HudWedge("select", "Pilih", "Multi-Select", Color.parseColor("#2DD4BF")),
                RadialHudView.HudWedge("detail", "Detail", "Path & Info", Color.parseColor("#60A5FA")),
                RadialHudView.HudWedge("delete", "Hapus", "Konfirmasi 2x", Color.parseColor("#F87171"))
            )
        } else {
            listOf(
                RadialHudView.HudWedge("open", "Buka", "Harpa Viewer", Color.parseColor("#38BDF8")),
                RadialHudView.HudWedge("open_with", "Buka dgn", "Pilih Sistem", Color.parseColor("#60A5FA")),
                RadialHudView.HudWedge("share", "Bagikan", "Kirim File", Color.parseColor("#F472B6")),
                RadialHudView.HudWedge("copy", "Salin", "Copy File", Color.parseColor("#34D399")),
                RadialHudView.HudWedge("move", "Pindah", "Cut File", Color.parseColor("#FB923C")),
                RadialHudView.HudWedge("rename", "Rename", "Ganti Nama", Color.parseColor("#A78BFA")),
                RadialHudView.HudWedge("detail", "Detail", "Path & Info", Color.parseColor("#2DD4BF")),
                RadialHudView.HudWedge("delete", "Hapus", "Konfirmasi 2x", Color.parseColor("#F87171"))
            )
        }

        val loc = IntArray(2)
        binding.managerRadialHud.getLocationOnScreen(loc)
        val anchorX = if (lastTouchRawX >= 0f) lastTouchRawX - loc[0] else -1f
        val anchorY = if (lastTouchRawY >= 0f) lastTouchRawY - loc[1] else -1f

        binding.managerRadialHud.setHudAppearance(95, "random", accent)
        binding.managerRadialHud.setThemeOutlineColor(accent)
        binding.managerRadialHud.setCustomWedges(
            wedges,
            if (entry.isDirectory) "FOLDER" else "FILE",
            entry.name
        )
        binding.managerRadialHud.setAnchorPoint(anchorX, anchorY)
        binding.managerRadialHud.setOpenedByLongPress(true)
        binding.managerRadialHud.visibility = View.VISIBLE
        isManagerHudVisible = true
    }

    private fun closeRadialHud() {
        isManagerHudVisible = false
        hudTargetEntry = null
        binding.managerRadialHud.clearSelection()
        binding.managerRadialHud.visibility = View.GONE
    }

    private fun handleRadialHudAction(actionId: String, entry: ManagerEntry) {
        when (actionId) {
            "open" -> {
                if (entry.isDirectory) {
                    highlightPath = ""
                    loadFolder(entry.path)
                } else {
                    openManagerFile(entry, preferViewer = true)
                }
            }
            "open_with" -> {
                if (entry.isDirectory) {
                    showExternalFolderChooser(entry.path)
                } else {
                    openManagerFile(entry, preferViewer = false)
                }
            }
            "share" -> {
                if (!entry.isDirectory) {
                    openManagerFileForShare(entry)
                }
            }
            "pin" -> toggleBookmark(entry.path)
            "copy" -> {
                HarpaClipboard.set(HarpaClipboard.Mode.COPY, listOf(entry.path))
                syncClipboardBar()
                Toast.makeText(this, "\"${entry.name}\" siap disalin. Buka folder tujuan lalu Tempel.", Toast.LENGTH_SHORT).show()
            }
            "move" -> {
                HarpaClipboard.set(HarpaClipboard.Mode.MOVE, listOf(entry.path))
                syncClipboardBar()
                Toast.makeText(this, "\"${entry.name}\" siap dipindah. Buka folder tujuan lalu Tempel.", Toast.LENGTH_SHORT).show()
            }
            "rename" -> showRenameDialog(entry)
            "select" -> enterSelectionMode(entry.path)
            "detail" -> showEntryDetailsDialog(entry)
            "delete" -> confirmDeletePaths(listOf(entry.path))
        }
    }

    private fun openManagerFile(entry: ManagerEntry, preferViewer: Boolean) {
        if (entry.accessMode == SystemAccessBridge.AccessMode.SHIZUKU ||
            (SystemAccessBridge.isProtectedPath(entry.path) && !File(entry.path).canRead())
        ) {
            showLoadingPopup("Membuka File Sistem", "Menyiapkan ${entry.name} via Shizuku...")
            lifecycleScope.launch {
                val tmp = withContext(Dispatchers.IO) {
                    SystemAccessBridge.copyToTempFileViaShizuku(this@HarpaManagerActivity, entry.path)
                }
                hideLoadingPopup()
                if (tmp == null) {
                    showProtectedSystemPopup(entry.path)
                    return@launch
                }
                val item = buildIndexedItemFromFile(tmp).copy(name = entry.name)
                if (preferViewer) {
                    FileActionsHelper.openFile(
                        this@HarpaManagerActivity,
                        item,
                        com.harissabtulibur.harpalauncher.player.HarpaVidPlayActivity.SOURCE_MANAGER
                    )
                } else {
                    FileActionsHelper.openExternal(this@HarpaManagerActivity, item)
                }
            }
            return
        }
        val item = entry.fileItem ?: buildIndexedItemFromFile(File(entry.path))
        if (preferViewer) {
            FileActionsHelper.openFile(
                this,
                item,
                com.harissabtulibur.harpalauncher.player.HarpaVidPlayActivity.SOURCE_MANAGER
            )
        } else {
            FileActionsHelper.openExternal(this, item)
        }
    }

    private fun openManagerFileForShare(entry: ManagerEntry) {
        if (entry.accessMode == SystemAccessBridge.AccessMode.SHIZUKU ||
            (SystemAccessBridge.isProtectedPath(entry.path) && !File(entry.path).canRead())
        ) {
            showLoadingPopup("Menyiapkan File", "Menyalin sementara ${entry.name} via Shizuku...")
            lifecycleScope.launch {
                val tmp = withContext(Dispatchers.IO) {
                    SystemAccessBridge.copyToTempFileViaShizuku(this@HarpaManagerActivity, entry.path)
                }
                hideLoadingPopup()
                if (tmp == null) {
                    showProtectedSystemPopup(entry.path)
                    return@launch
                }
                FileActionsHelper.shareFile(this@HarpaManagerActivity, buildIndexedItemFromFile(tmp).copy(name = entry.name))
            }
            return
        }
        val item = entry.fileItem ?: buildIndexedItemFromFile(File(entry.path))
        FileActionsHelper.shareFile(this, item)
    }

    private fun setupSaveNoteControls() {
        if (!isSaveNoteMode) {
            binding.managerSaveNoteBar.visibility = View.GONE
            binding.btnManagerSaveNoteTop.visibility = View.GONE
            return
        }
        binding.managerClipboardBar.visibility = View.GONE
        binding.managerSaveNoteBar.visibility = View.VISIBLE
        binding.btnManagerSaveNoteTop.visibility = View.VISIBLE
        binding.managerSaveNoteTitle.text = "Simpan: $saveNoteFileName"
        binding.managerSaveNoteHint.text = "Tujuan: $currentPath"
        binding.btnSaveNoteCancel.setOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }
        val saveAction = View.OnClickListener {
            performSaveNoteToCurrentFolder()
        }
        binding.btnSaveNoteConfirm.setOnClickListener(saveAction)
        binding.btnManagerSaveNoteTop.setOnClickListener(saveAction)
        binding.managerSaveNoteBar.bringToFront()
        updateSaveNoteBarTheme()
        ViewCompat.requestApplyInsets(binding.managerRootFrame)
    }

    private fun updateSaveNoteBarTheme() {
        if (!isSaveNoteMode) {
            binding.btnManagerSaveNoteTop.visibility = View.GONE
            return
        }
        val p = currentPalette
        val saveGreen = Color.parseColor("#16A34A")
        binding.managerSaveNoteBar.setBackgroundColor(p.surface)
        binding.managerSaveNoteTitle.setTextColor(p.textPrimary)
        binding.managerSaveNoteHint.setTextColor(p.textSecondary)
        binding.btnSaveNoteCancel.setTextColor(p.textSecondary)
        binding.btnSaveNoteConfirm.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(saveGreen)
        }
        binding.btnSaveNoteConfirm.setTextColor(Color.WHITE)
        binding.btnManagerSaveNoteTop.background = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(saveGreen)
        }
        binding.btnManagerSaveNoteTop.setTextColor(Color.WHITE)
    }

    private fun performSaveNoteToCurrentFolder() {
        val safeName = saveNoteFileName
            .replace('/', '_')
            .replace('\\', '_')
            .trim()
            .ifBlank { "Catatan.txt" }
        val targetDir = File(currentPath)
        lifecycleScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    if (!targetDir.exists()) targetDir.mkdirs()
                    var outFile = File(targetDir, safeName)
                    if (outFile.exists()) {
                        val dotIdx = safeName.lastIndexOf('.')
                        val base = if (dotIdx > 0) safeName.substring(0, dotIdx) else safeName
                        val ext = if (dotIdx > 0) safeName.substring(dotIdx) else ""
                        var idx = 1
                        while (outFile.exists() && idx < 999) {
                            outFile = File(targetDir, "${base}_$idx$ext")
                            idx++
                        }
                    }
                    outFile.writeText(saveNoteContent, Charsets.UTF_8)
                    outFile.absolutePath
                }.getOrElse {
                    if (SystemAccessBridge.isProtectedPath(currentPath) && SystemAccessBridge.hasShizukuPermission()) {
                        val tmp = File(cacheDir, safeName)
                        runCatching {
                            tmp.writeText(saveNoteContent, Charsets.UTF_8)
                            val dest = "${currentPath.trimEnd('/')}/$safeName"
                            val copied = SystemAccessBridge.writeLocalFileViaShizuku(tmp, dest).isSuccess
                            tmp.delete()
                            if (copied) dest else null
                        }.getOrNull()
                    } else {
                        null
                    }
                }
            }
            if (savedPath != null) {
                val resultIntent = Intent().apply {
                    putExtra(EXTRA_SAVED_FILE_PATH, savedPath)
                }
                setResult(RESULT_OK, resultIntent)
                finish()
            } else {
                Toast.makeText(
                    this@HarpaManagerActivity,
                    "Gagal menyimpan ke folder ini. Pilih folder lain atau aktifkan izin penyimpanan.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun resolveActiveStorageRoot(): String {
        val clean = currentPath.trimEnd('/')
        if (clean.startsWith(primaryRoot)) return primaryRoot
        val matchDrive = cachedDriveRoots
            .filter { it.isNotBlank() && (clean == it || clean.startsWith("$it/")) }
            .maxByOrNull { it.length }
        if (matchDrive != null) return matchDrive
        if (clean.startsWith("/storage/")) {
            val parts = clean.removePrefix("/storage/").split("/").filter { it.isNotBlank() }
            if (parts.isNotEmpty() && parts[0] != "emulated") {
                return "/storage/${parts[0]}"
            }
            if (parts.size >= 2 && parts[0] == "emulated") {
                return "/storage/emulated/${parts[1]}"
            }
        }
        return primaryRoot
    }

    private fun startRecursiveStorageSearch(rawQuery: String) {
        recursiveSearchJob?.cancel()
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            recursiveSearchResults = emptyList()
            isRecursiveSearching = false
            binding.managerLoading.visibility = View.GONE
            applyFilterAndRender()
            return
        }
        val storageRoot = resolveActiveStorageRoot()
        val showHidden = managerSettings.showHiddenFiles
        isRecursiveSearching = true
        binding.managerLoading.visibility = View.VISIBLE
        binding.managerSubtitleText.text = "Mencari di seluruh penyimpanan..."
        recursiveSearchJob = lifecycleScope.launch {
            kotlinx.coroutines.delay(180L)
            val found = withContext(Dispatchers.IO) {
                val results = mutableListOf<ManagerEntry>()
                val queue = ArrayDeque<File>()
                val rootFile = File(storageRoot)
                if (rootFile.exists() && rootFile.canRead()) {
                    queue.add(rootFile)
                }
                var scannedDirs = 0
                val maxDirs = if (com.harissabtulibur.harpalauncher.BuildConfig.IS_LITE) 1800 else 5000
                val maxResults = 350
                while (queue.isNotEmpty() && scannedDirs < maxDirs && results.size < maxResults) {
                    coroutineContext.ensureActive()
                    val dir = queue.removeFirst()
                    scannedDirs++
                    val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
                    for (child in children) {
                        val name = child.name
                        if (!showHidden && name.startsWith(".")) continue
                        val lower = name.lowercase(Locale.ROOT)
                        val isDir = child.isDirectory
                        val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        if (lower.contains(q) || ext.contains(q)) {
                            results.add(
                                ManagerEntry(
                                    name = name,
                                    path = child.absolutePath,
                                    isDirectory = isDir,
                                    isHidden = name.startsWith("."),
                                    sizeBytes = if (isDir) 0L else runCatching { child.length() }.getOrDefault(0L),
                                    dateModified = runCatching { child.lastModified() }.getOrDefault(0L),
                                    extension = ext,
                                    fileItem = if (isDir) null else buildIndexedItemFromFile(child)
                                )
                            )
                            if (results.size >= maxResults) break
                        }
                        if (isDir) {
                            // Jangan loop ke folder Android/data terkunci jika tidak bisa dibaca
                            if (child.canRead()) {
                                queue.add(child)
                            }
                        }
                    }
                    if (scannedDirs % 60 == 0) yield()
                }
                if (results.size < maxResults && storageRoot == primaryRoot) {
                    val seen = results.mapTo(HashSet()) { it.path }
                    val mediaHits = queryMediaStoreSearchFallback(q, showHidden, maxResults - results.size)
                    for (item in mediaHits) {
                        if (seen.add(item.path)) {
                            results.add(item)
                            if (results.size >= maxResults) break
                        }
                    }
                }
                results
            }
            if (q == currentFilterQuery.trim().lowercase(Locale.ROOT)) {
                recursiveSearchResults = found
                isRecursiveSearching = false
                binding.managerLoading.visibility = View.GONE
                applyFilterAndRender()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun queryMediaStoreSearchFallback(
        queryLower: String,
        includeHidden: Boolean,
        limit: Int
    ): List<ManagerEntry> {
        if (limit <= 0) return emptyList()
        val out = mutableListOf<ManagerEntry>()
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
            val like = "%$queryLower%"
            contentResolver.query(
                uri,
                projection,
                "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? OR ${MediaStore.Files.FileColumns.DATA} LIKE ?",
                arrayOf(like, like),
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndex(MediaStore.Files.FileColumns._ID)
                val nameCol = c.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataCol = c.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                val mimeCol = c.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeCol = c.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val dateCol = c.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)
                while (c.moveToNext() && out.size < limit) {
                    val path = if (dataCol >= 0) c.getString(dataCol).orEmpty() else ""
                    if (path.isBlank()) continue
                    val lowerPath = path.lowercase(Locale.ROOT)
                    if (lowerPath.contains("/android/data/") || lowerPath.contains("/android/obb/")) continue
                    val name = (if (nameCol >= 0) c.getString(nameCol) else null).orEmpty()
                        .ifBlank { File(path).name }
                    if (!includeHidden && name.startsWith(".")) continue
                    val fileId = if (idCol >= 0) c.getLong(idCol) else path.hashCode().toLong()
                    val mime = if (mimeCol >= 0) c.getString(mimeCol).orEmpty() else ""
                    val size = if (sizeCol >= 0) c.getLong(sizeCol) else 0L
                    val modifiedMs = if (dateCol >= 0) c.getLong(dateCol) * 1000L else 0L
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
                        folderName = FolderOpener.getFolderName(File(path).parent.orEmpty()),
                        contentUri = contentUri
                    )
                    out.add(
                        ManagerEntry(
                            name = name,
                            path = path,
                            isDirectory = false,
                            isHidden = name.startsWith("."),
                            sizeBytes = size,
                            dateModified = modifiedMs,
                            extension = ext,
                            fileItem = item
                        )
                    )
                }
            }
        }
        return out
    }

    private fun hideSearchKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(binding.managerSearchInput.windowToken, 0)
    }

    private fun toggleSearchBar() {
        val show = binding.managerSearchBar.visibility != View.VISIBLE
        binding.managerSearchBar.visibility = if (show) View.VISIBLE else View.GONE
        if (show) {
            binding.managerSearchInput.isFocusableInTouchMode = true
            binding.managerSearchInput.requestFocus()
            binding.managerSearchInput.postDelayed({
                if (!isFinishing && !isDestroyed && binding.managerSearchBar.visibility == View.VISIBLE) {
                    binding.managerSearchInput.requestFocus()
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showSoftInput(binding.managerSearchInput, InputMethodManager.SHOW_IMPLICIT)
                }
            }, 90L)
        } else {
            hideSearchKeyboard()
            recursiveSearchJob?.cancel()
            recursiveSearchResults = emptyList()
            isRecursiveSearching = false
            binding.managerSearchInput.setText("")
            currentFilterQuery = ""
            applyFilterAndRender()
        }
    }

    private fun navigateBack() {
        if (isManagerHudVisible) {
            closeRadialHud()
            return
        }
        if (isSelectionMode) {
            exitSelectionMode()
            return
        }
        if (binding.managerSearchBar.visibility == View.VISIBLE) {
            hideSearchKeyboard()
            recursiveSearchJob?.cancel()
            recursiveSearchResults = emptyList()
            isRecursiveSearching = false
            binding.managerSearchInput.setText("")
            currentFilterQuery = ""
            binding.managerSearchBar.visibility = View.GONE
            applyFilterAndRender()
            return
        }
        val cleanCur = currentPath.trimEnd('/')
        if (cleanCur == primaryRoot || cleanCur in cachedDriveRoots) {
            finish()
            return
        }
        val parent = File(currentPath).parentFile?.absolutePath
        if (!parent.isNullOrBlank() && parent.startsWith("/storage")) {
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
        adapter.updateSettings(managerSettings, currentPalette, highlightAccentColor, isSelectionMode, selectedPaths, highlightPath)
    }

    private fun applyEffectiveTheme() {
        val p = HarpaManagerPrefs.resolveEffectivePalette(this, managerSettings)
        currentPalette = p
        highlightAccentColor = HarpaManagerPrefs.resolveHighlightAccentColor(this, managerSettings)
        val iconTint = ColorStateList.valueOf(p.iconTint)
        val secondaryTint = ColorStateList.valueOf(p.textSecondary)

        binding.managerRootFrame.setBackgroundColor(p.background)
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
        binding.btnClipboardCancel.imageTintList = ColorStateList.valueOf(p.textSecondary)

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

        binding.managerLoading.indeterminateTintList = ColorStateList.valueOf(highlightAccentColor)

        binding.btnScrollToTop.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(highlightAccentColor)
            setStroke(dp(1), Color.argb(110, 255, 255, 255))
        }
        binding.btnScrollToTop.imageTintList = ColorStateList.valueOf(
            ThemeManager.getContrastTextColor(highlightAccentColor)
        )
        binding.btnScrollToTop.alpha = managerSettings.scrollTopAlphaPercent.coerceIn(20, 100) / 100f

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
            setColor(highlightAccentColor)
        }
        binding.btnClipboardPaste.setTextColor(ThemeManager.getContrastTextColor(highlightAccentColor))

        window.statusBarColor = p.surface
        window.navigationBarColor = p.background

        renderBreadcrumbs()
        renderStorageAndQuickAccess()
        updateStatusStrip()
        updateSaveNoteBarTheme()
        adapter.updateSettings(managerSettings, p, highlightAccentColor, isSelectionMode, selectedPaths, highlightPath)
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
        val drives = queryDriveInfos()
        cachedDriveRoots = drives.map { it.path.trimEnd('/') }.toSet()

        val cleanCurrent = currentPath.trimEnd('/')
        val primaryEnv = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
        val isRootView = cleanCurrent == primaryRoot ||
            cleanCurrent.equals(primaryEnv, ignoreCase = true) ||
            cleanCurrent in cachedDriveRoots

        val showPanel = managerSettings.showStoragePanel && isRootView
        binding.managerStorageSection.visibility = if (showPanel) View.VISIBLE else View.GONE
        if (!showPanel) return

        val drivesContainer = binding.managerDrivesContainer
        drivesContainer.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val density = resources.displayMetrics.density

        drives.forEachIndexed { idx, drive ->
            val card = inflater.inflate(R.layout.item_harpa_drive_card, drivesContainer, false)
            val isActiveDrive = cleanCurrent == drive.path.trimEnd('/')
            card.background = ThemeManager.makeOutlinedDrawable(
                fillColor = if (isActiveDrive) {
                    Color.argb(38, Color.red(highlightAccentColor), Color.green(highlightAccentColor), Color.blue(highlightAccentColor))
                } else {
                    p.cardBg
                },
                borderColor = if (isActiveDrive) {
                    highlightAccentColor
                } else {
                    ThemeManager.getOutlineColor(p.id, if (p.isLight) 160 else 120)
                },
                cornerDp = 12f,
                strokeDp = if (isActiveDrive) 2f else 1f,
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
                else -> if (isActiveDrive) highlightAccentColor else p.primary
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
                if (drive.path.isNotBlank()) {
                    highlightPath = ""
                    loadFolder(drive.path, preserveScrollY = false, restoreScrollY = 0)
                }
            }
            drivesContainer.addView(card)
        }

        // Quick access chips (standard folders + Android/data + Android/obb + pinned bookmarks)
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
            "Android/data" to "$primaryRoot/Android/data",
            "Android/obb" to "$primaryRoot/Android/obb",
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
                setTextColor(if (active) ThemeManager.getContrastTextColor(highlightAccentColor) else p.textPrimary)
                background = ThemeManager.makeOutlinedDrawable(
                    fillColor = if (active) highlightAccentColor else p.cardBg,
                    borderColor = if (active) highlightAccentColor else ThemeManager.getOutlineColor(p.id, 110),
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
                setOnClickListener {
                    highlightPath = ""
                    loadFolder(targetPath)
                }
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
                setOnClickListener {
                    highlightPath = ""
                    loadFolder(path)
                }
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
        val modeTag = if (SystemAccessBridge.isProtectedPath(currentPath)) {
            when {
                SystemAccessBridge.hasShizukuPermission() -> " · Shizuku R/W"
                SystemAccessBridge.getPersistedSafTreeUriFor(this, currentPath) != null -> " · SAF"
                else -> " · Sistem"
            }
        } else {
            ""
        }
        binding.managerSortBadge.text = "Urut: $sortLabel $dirArrow · Hidden: $hiddenLabel$modeTag"
        binding.btnManagerToggleView.text = if (managerSettings.viewMode == "grid") "Grid" else "List"
        val pinned = currentPath in managerSettings.bookmarks
        binding.btnManagerBookmark.text = if (pinned) "★ Disemat" else "☆ Pin"
        binding.btnManagerBookmark.setTextColor(if (pinned) currentPalette.iconTint else currentPalette.textSecondary)
    }

    private fun syncClipboardBar() {
        if (isSaveNoteMode) {
            binding.managerClipboardBar.visibility = View.GONE
            binding.managerSaveNoteBar.visibility = View.VISIBLE
            binding.btnManagerSaveNoteTop.visibility = View.VISIBLE
            binding.managerSaveNoteTitle.text = "Simpan: $saveNoteFileName"
            binding.managerSaveNoteHint.text = "Tujuan: $currentPath"
            updateSaveNoteBarTheme()
            return
        }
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

    private fun loadFolder(
        path: String,
        preserveScrollY: Boolean = false,
        restoreScrollY: Int = -1
    ) {
        val targetPath = normalizeFolderPath(path)
        val savedScrollY = if (restoreScrollY >= 0) {
            restoreScrollY
        } else if (preserveScrollY) {
            binding.managerScroll.scrollY
        } else {
            0
        }

        val previousPath = currentPath
        currentPath = targetPath
        HarpaManagerPrefs.saveLastState(this, currentPath, savedScrollY)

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
        if (isSaveNoteMode) {
            binding.managerSaveNoteBar.visibility = View.VISIBLE
            binding.btnManagerSaveNoteTop.visibility = View.VISIBLE
            binding.managerSaveNoteHint.text = "Tujuan: $currentPath"
            updateSaveNoteBarTheme()
        }

        folderLoadJob?.cancel()
        val needsProtectedWarning = SystemAccessBridge.isProtectedPath(targetPath)
        var lastProgressUpdateMs = 0L

        folderLoadJob = lifecycleScope.launch {
            try {
                val (loaded, requiresProtectedPopup) = withContext(Dispatchers.IO) {
                    readFolderEntriesWithProgress(targetPath) { scanned, total ->
                        val now = System.currentTimeMillis()
                        if (total >= 60 && (scanned == 1 || scanned == total || now - lastProgressUpdateMs >= 75L)) {
                            lastProgressUpdateMs = now
                            lifecycleScope.launch(Dispatchers.Main) {
                                if (!isFinishing && !isDestroyed) {
                                    showOrUpdateScanningPopup(FolderOpener.getFolderName(targetPath), scanned, total)
                                }
                            }
                        }
                    }
                }
                hideScanningPopup()
                binding.managerLoading.visibility = View.GONE
                allEntriesInFolder = loaded
                applyFilterAndRender()

                if (savedScrollY > 0 && highlightPath.isBlank()) {
                    binding.managerScroll.post {
                        binding.managerScroll.scrollTo(0, savedScrollY)
                        updateScrollTopButtonVisibility(savedScrollY)
                    }
                } else if (highlightPath.isBlank()) {
                    binding.managerScroll.post {
                        binding.managerScroll.scrollTo(0, 0)
                        updateScrollTopButtonVisibility(0)
                    }
                }

                if (requiresProtectedPopup && needsProtectedWarning) {
                    showProtectedSystemPopup(targetPath)
                }
            } catch (_: CancellationException) {
                hideScanningPopup()
                binding.managerLoading.visibility = View.GONE
                // Restore previous valid path label if user cancelled mid-navigation
                if (allEntriesInFolder.isNotEmpty() && previousPath != targetPath) {
                    currentPath = previousPath
                    binding.managerTitleText.text = if (currentPath == primaryRoot) {
                        "Harpa Manager"
                    } else {
                        FolderOpener.getFolderName(currentPath)
                    }
                    binding.managerSubtitleText.text = currentPath
                    renderBreadcrumbs()
                    renderStorageAndQuickAccess()
                    updateStatusStrip()
                }
            }
        }
    }

    private suspend fun readFolderEntriesWithProgress(
        dirPath: String,
        onProgress: (scanned: Int, total: Int) -> Unit
    ): Pair<List<ManagerEntry>, Boolean> {
        val includeHidden = managerSettings.showHiddenFiles
        val isProtected = SystemAccessBridge.isProtectedPath(dirPath)

        // 1. Jika path dilindungi sistem & Shizuku sudah berizin, gunakan Shizuku R/W langsung
        if (isProtected && SystemAccessBridge.hasShizukuPermission()) {
            val shizukuList = SystemAccessBridge.listDirectoryViaShizuku(dirPath, includeHidden)
            if (shizukuList != null) {
                val total = shizukuList.size
                val mapped = ArrayList<ManagerEntry>(total)
                shizukuList.forEachIndexed { idx, entry ->
                    if (idx % 40 == 0) {
                        coroutineContext.ensureActive()
                        yield()
                    }
                    onProgress(idx + 1, total)
                    val ext = if (entry.isDirectory) "" else entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val mime = if (entry.isDirectory) "" else MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext).orEmpty()
                    mapped.add(
                        ManagerEntry(
                            name = entry.name,
                            path = entry.path,
                            isDirectory = entry.isDirectory,
                            isHidden = entry.name.startsWith("."),
                            sizeBytes = entry.sizeBytes,
                            dateModified = entry.lastModifiedMillis,
                            extension = ext,
                            fileItem = if (entry.isDirectory) null else IndexedFileItem(
                                id = entry.path.hashCode().toLong(),
                                name = entry.name,
                                path = entry.path,
                                mimeType = mime,
                                extension = ext,
                                category = classifyCategory(ext, mime),
                                sizeBytes = entry.sizeBytes,
                                dateModified = entry.lastModifiedMillis,
                                folderName = FolderOpener.getFolderName(dirPath),
                                contentUri = ""
                            ),
                            accessMode = SystemAccessBridge.AccessMode.SHIZUKU
                        )
                    )
                }
                return mapped to false
            }
        }

        // 2. Akses langsung File API menggunakan dir.list() agar hemat RAM untuk folder besar
        val dir = File(dirPath)
        val rawNames = if (isProtected && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !dir.canRead()) {
            null
        } else {
            runCatching { dir.list() }.getOrNull()
        }

        if (rawNames != null && (rawNames.isNotEmpty() || (!isProtected && PermissionHelper.hasAllFilesAccess()))) {
            val total = rawNames.size
            val entries = ArrayList<ManagerEntry>(total)
            for (i in rawNames.indices) {
                if (i % 35 == 0) {
                    coroutineContext.ensureActive()
                    yield()
                }
                onProgress(i + 1, total)
                val name = rawNames[i]
                if (!includeHidden && name.startsWith(".")) continue
                val file = File(dir, name)
                val isDir = file.isDirectory
                val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val size = if (isDir) 0L else file.length()
                val mod = file.lastModified()
                entries.add(
                    ManagerEntry(
                        name = name,
                        path = file.absolutePath,
                        isDirectory = isDir,
                        isHidden = name.startsWith(".") || file.isHidden,
                        sizeBytes = size,
                        dateModified = mod,
                        extension = ext,
                        fileItem = if (isDir) null else buildIndexedItemFromFile(file),
                        accessMode = SystemAccessBridge.AccessMode.DIRECT
                    )
                )
            }
            return entries to false
        }

        // 3. Jika path dilindungi sistem & SAF sudah diizinkan
        if (isProtected && SystemAccessBridge.getPersistedSafTreeUriFor(this, dirPath) != null) {
            val safList = SystemAccessBridge.listDirectoryViaSaf(this, dirPath, includeHidden)
            if (safList != null) {
                val total = safList.size
                val mapped = ArrayList<ManagerEntry>(total)
                safList.forEachIndexed { idx, entry ->
                    if (idx % 40 == 0) {
                        coroutineContext.ensureActive()
                        yield()
                    }
                    onProgress(idx + 1, total)
                    val ext = if (entry.isDirectory) "" else entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val mime = if (entry.isDirectory) "" else MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext).orEmpty()
                    mapped.add(
                        ManagerEntry(
                            name = entry.name,
                            path = entry.path,
                            isDirectory = entry.isDirectory,
                            isHidden = entry.name.startsWith("."),
                            sizeBytes = entry.sizeBytes,
                            dateModified = entry.lastModifiedMillis,
                            extension = ext,
                            fileItem = if (entry.isDirectory) null else IndexedFileItem(
                                id = entry.path.hashCode().toLong(),
                                name = entry.name,
                                path = entry.path,
                                mimeType = mime,
                                extension = ext,
                                category = classifyCategory(ext, mime),
                                sizeBytes = entry.sizeBytes,
                                dateModified = entry.lastModifiedMillis,
                                folderName = FolderOpener.getFolderName(dirPath),
                                contentUri = ""
                            ),
                            accessMode = SystemAccessBridge.AccessMode.SAF
                        )
                    )
                }
                return mapped to false
            }
        }

        // 4. Jika path dilindungi sistem dan belum ada akses Shizuku/SAF -> tampilkan popup
        if (isProtected) {
            return emptyList<ManagerEntry>() to true
        }

        // 5. Fallback Room Index
        val prefix = dirPath.trimEnd('/') + "/"
        val dbItems = runCatching {
            (application as HarpaLauncherApp).fileDatabase.fileDao().getFilesInFolder(prefix, 800)
        }.getOrDefault(emptyList())

        val resultMap = LinkedHashMap<String, ManagerEntry>()
        for (entity in dbItems) {
            coroutineContext.ensureActive()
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
        if (resultMap.isNotEmpty()) return resultMap.values.toList() to false

        // 6. Fallback MediaStore
        return queryMediaStoreFallback(prefix, includeHidden) to false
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
            val localMatches = allEntriesInFolder.filter {
                it.name.lowercase(Locale.ROOT).contains(q) ||
                    it.extension.lowercase(Locale.ROOT).contains(q)
            }
            if (recursiveSearchResults.isNotEmpty()) {
                val merged = LinkedHashMap<String, ManagerEntry>()
                localMatches.forEach { merged[it.path] = it }
                recursiveSearchResults.forEach { merged[it.path] = it }
                merged.values.toList()
            } else {
                localMatches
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
        binding.managerSubtitleText.text = when {
            isRecursiveSearching -> "Mencari di seluruh ${FolderOpener.getFolderName(resolveActiveStorageRoot())}... ($dirCount folder · $fileCount file)"
            currentFilterQuery.isNotBlank() -> "Hasil pencarian: $dirCount folder · $fileCount file"
            else -> "$dirCount folder · $fileCount file"
        }
        adapter.updateSettings(managerSettings, currentPalette, highlightAccentColor, isSelectionMode, selectedPaths, highlightPath)
        adapter.submitList(list)

        if (list.isEmpty()) {
            binding.managerEmptyText.visibility = View.VISIBLE
            binding.managerEmptyText.text = if (SystemAccessBridge.isProtectedPath(currentPath) &&
                !SystemAccessBridge.hasShizukuPermission() &&
                SystemAccessBridge.getPersistedSafTreeUriFor(this, currentPath) == null
            ) {
                "Folder ini dilindungi sistem.\nKetuk di sini untuk sinkronkan Shizuku / ADB."
            } else {
                "Folder kosong."
            }
            binding.managerEmptyText.setOnClickListener {
                if (SystemAccessBridge.isProtectedPath(currentPath)) {
                    showProtectedSystemPopup(currentPath)
                }
            }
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
            openManagerFile(entry, preferViewer = managerSettings.openWithViewerFirst)
        }
    }

    private fun handleEntryLongClick(entry: ManagerEntry) {
        if (isSelectionMode) {
            toggleSelection(entry.path)
            return
        }
        openEntryRadialHud(entry)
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
        adapter.updateSettings(managerSettings, currentPalette, highlightAccentColor, true, selectedPaths, highlightPath)
    }

    private fun exitSelectionMode() {
        isSelectionMode = false
        selectedPaths.clear()
        binding.managerSelectionBar.visibility = View.GONE
        adapter.updateSettings(managerSettings, currentPalette, highlightAccentColor, false, selectedPaths, highlightPath)
    }

    private fun updateSelectionBar() {
        binding.managerSelectionCount.text = "${selectedPaths.size} dipilih"
    }

    private fun showExternalFolderChooser(folderPath: String) {
        val targetFolder = File(folderPath)
        val uri = Uri.parse("content://com.android.externalstorage.documents/document/${Uri.encode("primary:" + FolderOpener.getRelativePath(targetFolder.absolutePath))}")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "vnd.android.document/directory")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Buka Folder dengan")
        if (runCatching { startActivity(chooser) }.isFailure) {
            Toast.makeText(this, "Tidak ada file explorer eksternal yang tersedia.", Toast.LENGTH_SHORT).show()
        }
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
                lifecycleScope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        val directOk = runCatching {
                            if (target.exists()) return@runCatching false
                            if (isDir) target.mkdirs() else {
                                target.parentFile?.mkdirs()
                                target.createNewFile()
                            }
                        }.getOrDefault(false)
                        if (directOk) {
                            true
                        } else if (SystemAccessBridge.hasShizukuPermission()) {
                            val res = if (isDir) {
                                SystemAccessBridge.mkdirViaShizuku(target.absolutePath)
                            } else {
                                SystemAccessBridge.createFileViaShizuku(target.absolutePath)
                            }
                            res.isSuccess
                        } else {
                            false
                        }
                    }
                    if (ok) {
                        Toast.makeText(this@HarpaManagerActivity, if (isDir) "Folder dibuat." else "File dibuat.", Toast.LENGTH_SHORT).show()
                        loadFolder(currentPath, preserveScrollY = true)
                    } else if (SystemAccessBridge.isProtectedPath(currentPath)) {
                        showProtectedSystemPopup(currentPath)
                    } else {
                        Toast.makeText(this@HarpaManagerActivity, "Gagal membuat item. Pastikan izin Akses Semua File atau Shizuku aktif.", Toast.LENGTH_LONG).show()
                    }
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
                lifecycleScope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        val directOk = when {
                            dest.exists() -> false
                            src.exists() -> runCatching { src.renameTo(dest) }.getOrDefault(false)
                            entry.fileItem != null -> FileActionsHelper.renameFile(this@HarpaManagerActivity, entry.fileItem, newName) != null
                            else -> false
                        }
                        if (directOk) {
                            true
                        } else if (SystemAccessBridge.hasShizukuPermission()) {
                            SystemAccessBridge.renameViaShizuku(entry.path, dest.absolutePath).isSuccess
                        } else {
                            false
                        }
                    }
                    if (ok) {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                (application as HarpaLauncherApp).fileDatabase.fileDao()
                                    .renameByPath(entry.path, newName, dest.absolutePath)
                            }
                        }
                        Toast.makeText(this@HarpaManagerActivity, "Berhasil diganti menjadi $newName", Toast.LENGTH_SHORT).show()
                        loadFolder(currentPath, preserveScrollY = true)
                    } else if (SystemAccessBridge.isProtectedPath(entry.path)) {
                        showProtectedSystemPopup(entry.path)
                    } else {
                        Toast.makeText(this@HarpaManagerActivity, "Gagal mengganti nama. Periksa izin penyimpanan / Shizuku.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun executePasteHere() {
        val mode = HarpaClipboard.mode ?: return
        val sourcePaths = HarpaClipboard.paths.toList()
        if (sourcePaths.isEmpty()) return

        val destPath = currentPath
        val destDir = File(destPath)
        val isDestProtected = SystemAccessBridge.isProtectedPath(destPath)
        if (!isDestProtected && (!destDir.exists() || !destDir.isDirectory)) {
            Toast.makeText(this, "Folder tujuan tidak valid.", Toast.LENGTH_SHORT).show()
            return
        }

        val actionWord = if (mode == HarpaClipboard.Mode.COPY) "Menyalin" else "Memindahkan"
        showLoadingPopup("$actionWord File", "Memproses ${sourcePaths.size} item ke ${FolderOpener.getFolderName(destPath)}...")

        lifecycleScope.launch {
            val (okCount, failCount) = withContext(Dispatchers.IO) {
                var ok = 0
                var fail = 0
                val dao = (application as HarpaLauncherApp).fileDatabase.fileDao()
                val shizukuReady = SystemAccessBridge.hasShizukuPermission()

                for (srcPath in sourcePaths) {
                    val src = File(srcPath)
                    val srcName = src.name.ifBlank { srcPath.substringAfterLast('/') }
                    val target = uniqueDestination(destDir, srcName)
                    val useShizukuFirst = shizukuReady && (
                        isDestProtected || SystemAccessBridge.isProtectedPath(srcPath) || !src.exists()
                    )

                    val succeeded = if (useShizukuFirst) {
                        val res = if (mode == HarpaClipboard.Mode.COPY) {
                            SystemAccessBridge.copyViaShizuku(srcPath, target.absolutePath)
                        } else {
                            SystemAccessBridge.moveViaShizuku(srcPath, target.absolutePath)
                        }
                        res.isSuccess
                    } else {
                        if (!src.exists()) {
                            false
                        } else if (src.isDirectory && (destDir.absolutePath == src.absolutePath || destDir.absolutePath.startsWith(src.absolutePath + File.separator))) {
                            false
                        } else {
                            val directOk = runCatching {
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

                            if (directOk) {
                                true
                            } else if (shizukuReady) {
                                val res = if (mode == HarpaClipboard.Mode.COPY) {
                                    SystemAccessBridge.copyViaShizuku(srcPath, target.absolutePath)
                                } else {
                                    SystemAccessBridge.moveViaShizuku(srcPath, target.absolutePath)
                                }
                                res.isSuccess
                            } else {
                                false
                            }
                        }
                    }

                    if (succeeded) {
                        ok++
                        if (mode == HarpaClipboard.Mode.MOVE) {
                            runCatching { dao.renameByPath(srcPath, target.name, target.absolutePath) }
                        }
                    } else {
                        fail++
                    }
                }
                ok to fail
            }

            hideLoadingPopup()
            // FIX BUG: selalu bersihkan notifikasi clipboard baik COPY maupun MOVE agar tidak stuck!
            HarpaClipboard.clear()
            syncClipboardBar()

            val verb = if (mode == HarpaClipboard.Mode.COPY) "disalin" else "dipindahkan"
            val msg = if (failCount == 0) {
                "$okCount item berhasil $verb."
            } else {
                "$okCount berhasil $verb, $failCount gagal (cek izin penyimpanan / Shizuku)."
            }
            Toast.makeText(this@HarpaManagerActivity, msg, Toast.LENGTH_SHORT).show()
            // Tetap di folder saat ini dan jaga posisi scroll
            loadFolder(destPath, preserveScrollY = true)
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

    /**
     * Double-layer confirmation dialog untuk mencegah hapus tidak sengaja.
     */
    private fun confirmDeletePaths(paths: List<String>) {
        if (!managerSettings.confirmBeforeDelete) {
            performDeletePaths(paths)
            return
        }
        val itemLabel = if (paths.size == 1) {
            "\"${File(paths.first()).name}\""
        } else {
            "${paths.size} item terpilih"
        }

        // Lapis 1
        AlertDialog.Builder(this)
            .setTitle("Hapus Item (Langkah 1/2)")
            .setMessage("Anda akan menghapus $itemLabel.\nLanjutkan ke konfirmasi akhir?")
            .setPositiveButton("Lanjutkan") { _, _ ->
                // Lapis 2 (double layer)
                AlertDialog.Builder(this)
                    .setTitle("Konfirmasi Hapus Permanen (2/2)")
                    .setMessage("Yakin ingin menghapus permanen $itemLabel?\n\nTindakan ini TIDAK DAPAT dibatalkan.")
                    .setPositiveButton("Ya, Hapus Permanen") { _, _ ->
                        performDeletePaths(paths)
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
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
                val shizukuReady = SystemAccessBridge.hasShizukuPermission()
                for (path in paths) {
                    val f = File(path)
                    val directOk = runCatching {
                        if (f.exists()) {
                            if (f.isDirectory) f.deleteRecursively() else f.delete()
                        } else {
                            false
                        }
                    }.getOrDefault(false)

                    val deleted = if (directOk) {
                        true
                    } else if (shizukuReady) {
                        SystemAccessBridge.deleteViaShizuku(path).isSuccess
                    } else {
                        false
                    }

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
                if (failCount == 0) "$okCount item dihapus." else "$okCount dihapus, $failCount gagal (cek izin / Shizuku).",
                Toast.LENGTH_SHORT
            ).show()
            loadFolder(currentPath, preserveScrollY = true)
        }
    }

    private fun showEntryDetailsDialog(entry: ManagerEntry) {
        val file = File(entry.path)
        val perms = buildString {
            append(if (file.canRead()) "r" else "-")
            append(if (file.canWrite()) "w" else "-")
            append(if (file.canExecute()) "x" else "-")
        }
        val modeName = when (entry.accessMode) {
            SystemAccessBridge.AccessMode.SHIZUKU -> "Shizuku (R/W)"
            SystemAccessBridge.AccessMode.SAF -> "SAF Dokumen"
            SystemAccessBridge.AccessMode.DIRECT -> "Langsung"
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
                appendLine("Izin: $perms · Mode: $modeName · Hidden: ${if (entry.isHidden) "Ya" else "Tidak"}")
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

        if (entry.isDirectory && file.canRead()) {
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
                            appendLine("Izin: $perms · Mode: $modeName · Hidden: ${if (entry.isHidden) "Ya" else "Tidak"}")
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
        val labelScrollAlpha = view.findViewById<TextView>(R.id.labelScrollTopAlpha)
        val seekScrollAlpha = view.findViewById<SeekBar>(R.id.seekScrollTopAlpha)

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
            labelScrollAlpha.setTextColor(p.textSecondary)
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

        val currentAlpha = managerSettings.scrollTopAlphaPercent.coerceIn(20, 100)
        labelScrollAlpha.text = "Transparansi Tombol Panah Atas: $currentAlpha%"
        seekScrollAlpha.progress = (currentAlpha - 20).coerceIn(0, 80)
        seekScrollAlpha.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val pct = (progress + 20).coerceIn(20, 100)
                labelScrollAlpha.text = "Transparansi Tombol Panah Atas: $pct%"
                managerSettings = managerSettings.copy(scrollTopAlphaPercent = pct)
                binding.btnScrollToTop.alpha = pct / 100f
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                HarpaManagerPrefs.save(this@HarpaManagerActivity, managerSettings)
            }
        })

        swHidden.setOnCheckedChangeListener { _, checked ->
            managerSettings = managerSettings.copy(showHiddenFiles = checked)
            HarpaManagerPrefs.save(this, managerSettings)
            updateStatusStrip()
            loadFolder(currentPath, preserveScrollY = true)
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
            loadFolder(currentPath, preserveScrollY = true)
            Toast.makeText(this, "Tweak Harpa Manager dikembalikan ke default.", Toast.LENGTH_SHORT).show()
        }
        view.findViewById<TextView>(R.id.btnTweakDone).setOnClickListener { sheet.dismiss() }

        paintSheet()
        sheet.setContentView(view)
        sheet.show()
    }

    private fun showOrUpdateScanningPopup(folderName: String, scanned: Int, total: Int) {
        if (isFinishing || isDestroyed) return
        val existing = scanningDialog
        val pct = if (total > 0) ((scanned * 100f) / total).toInt().coerceIn(0, 100) else 0
        if (existing != null && existing.isShowing) {
            existing.findViewById<TextView>(R.id.scanDialogTitle)?.text = "Memindai $folderName..."
            existing.findViewById<TextView>(R.id.scanDialogCount)?.text = "Scan ke - $scanned / $total files"
            existing.findViewById<ProgressBar>(R.id.scanProgressBar)?.progress = pct
            return
        }

        val view = layoutInflater.inflate(R.layout.dialog_folder_scanning, null)
        val p = currentPalette
        view.findViewById<LinearLayout>(R.id.scanDialogRoot).background = ThemeManager.makeOutlinedDrawable(
            fillColor = p.surface,
            borderColor = highlightAccentColor,
            cornerDp = 18f,
            strokeDp = 1.5f,
            density = resources.displayMetrics.density
        )
        view.findViewById<ProgressBar>(R.id.scanProgressCircle).indeterminateTintList =
            ColorStateList.valueOf(highlightAccentColor)
        view.findViewById<ProgressBar>(R.id.scanProgressBar).progressTintList =
            ColorStateList.valueOf(highlightAccentColor)
        view.findViewById<TextView>(R.id.scanDialogTitle).apply {
            text = "Memindai $folderName..."
            setTextColor(p.textPrimary)
        }
        view.findViewById<TextView>(R.id.scanDialogCount).apply {
            text = "Scan ke - $scanned / $total files"
            setTextColor(p.textSecondary)
        }
        view.findViewById<ProgressBar>(R.id.scanProgressBar).progress = pct
        view.findViewById<TextView>(R.id.btnScanCancel).apply {
            background = ThemeManager.makeOutlinedDrawable(
                fillColor = p.cardBg,
                borderColor = Color.parseColor("#EF4444"),
                cornerDp = 10f,
                strokeDp = 1.2f,
                density = resources.displayMetrics.density
            )
            setOnClickListener {
                folderLoadJob?.cancel()
                hideScanningPopup()
                Toast.makeText(this@HarpaManagerActivity, "Pemindaian dibatalkan.", Toast.LENGTH_SHORT).show()
            }
        }

        val dlg = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(false)
            .create()
        dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
        runCatching { dlg.show() }
        scanningDialog = dlg
    }

    private fun hideScanningPopup() {
        runCatching { scanningDialog?.dismiss() }
        scanningDialog = null
    }

    private fun showProtectedSystemPopup(targetPath: String) {
        if (isFinishing || isDestroyed) return
        dismissProtectedPopup()
        pendingProtectedPath = targetPath
        val view = layoutInflater.inflate(R.layout.dialog_protected_system, null)
        val p = currentPalette

        view.findViewById<LinearLayout>(R.id.protectedDialogRoot).background = ThemeManager.makeOutlinedDrawable(
            fillColor = p.surface,
            borderColor = Color.parseColor("#F59E0B"),
            cornerDp = 18f,
            strokeDp = 1.5f,
            density = resources.displayMetrics.density
        )
        view.findViewById<ImageView>(R.id.protectedDialogIcon).imageTintList =
            ColorStateList.valueOf(Color.parseColor("#F59E0B"))
        view.findViewById<TextView>(R.id.protectedDialogTitle).setTextColor(p.textPrimary)
        view.findViewById<TextView>(R.id.protectedDialogPath).apply {
            text = targetPath
            setTextColor(p.textSecondary)
        }
        view.findViewById<TextView>(R.id.protectedDialogMessage).setTextColor(p.textSecondary)

        val btnShizuku = view.findViewById<TextView>(R.id.btnProtectedShizuku)
        btnShizuku.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(highlightAccentColor)
        }
        btnShizuku.setTextColor(ThemeManager.getContrastTextColor(highlightAccentColor))
        btnShizuku.setOnClickListener {
            val status = SystemAccessBridge.getStatus(this, targetPath)
            when {
                status.shizukuAuthorized -> {
                    dismissProtectedPopup()
                    loadFolder(targetPath, preserveScrollY = false)
                }
                status.shizukuRunning -> {
                    SystemAccessBridge.requestShizukuPermission()
                }
                else -> {
                    Toast.makeText(
                        this,
                        if (status.shizukuInstalled) {
                            "Buka Shizuku lalu jalankan lewat Wireless Debugging / ADB."
                        } else {
                            "Install Shizuku terlebih dahulu untuk akses R/W penuh."
                        },
                        Toast.LENGTH_LONG
                    ).show()
                    SystemAccessBridge.openShizukuApp(this)
                }
            }
        }

        val btnCopyAdb = view.findViewById<TextView>(R.id.btnProtectedCopyAdb)
        btnCopyAdb.background = ThemeManager.makeOutlinedDrawable(
            fillColor = p.cardBg,
            borderColor = p.border,
            cornerDp = 10f,
            strokeDp = 1f,
            density = resources.displayMetrics.density
        )
        btnCopyAdb.setTextColor(p.textPrimary)
        btnCopyAdb.setOnClickListener {
            SystemAccessBridge.copyAdbGuideToClipboard(this, SystemAccessBridge.ADB_START_SHIZUKU)
            Toast.makeText(
                this,
                "Perintah ADB Shizuku disalin! Jalankan di PC atau Wireless ADB.",
                Toast.LENGTH_LONG
            ).show()
        }

        val btnSaf = view.findViewById<TextView>(R.id.btnProtectedSaf)
        btnSaf.background = ThemeManager.makeOutlinedDrawable(
            fillColor = p.cardBg,
            borderColor = p.border,
            cornerDp = 10f,
            strokeDp = 1f,
            density = resources.displayMetrics.density
        )
        btnSaf.setTextColor(p.textPrimary)
        btnSaf.setOnClickListener {
            runCatching {
                safTreeLauncher.launch(SystemAccessBridge.buildInitialSafUriFor(targetPath))
            }.onFailure {
                Toast.makeText(this, "Tidak dapat membuka pemilih folder SAF.", Toast.LENGTH_SHORT).show()
            }
        }

        val btnClose = view.findViewById<TextView>(R.id.btnProtectedClose)
        btnClose.setTextColor(p.textSecondary)
        btnClose.setOnClickListener { dismissProtectedPopup() }

        val dlg = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(true)
            .create()
        dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
        protectedDialog = dlg
        refreshProtectedPopupStatus()
        runCatching { dlg.show() }
    }

    private fun refreshProtectedPopupStatus() {
        val dlg = protectedDialog ?: return
        val status = SystemAccessBridge.getStatus(this, pendingProtectedPath.ifBlank { currentPath })
        val shizukuTv = dlg.findViewById<TextView>(R.id.protectedShizukuStatus)
        val safTv = dlg.findViewById<TextView>(R.id.protectedSafStatus)
        shizukuTv?.text = when {
            status.shizukuAuthorized -> "Shizuku: Aktif & Diizinkan (R/W Penuh)"
            status.shizukuRunning -> "Shizuku: Berjalan — Ketuk Izinkan"
            status.shizukuInstalled -> "Shizuku: Terinstall (belum dijalankan)"
            else -> "Shizuku: Belum terinstall"
        }
        shizukuTv?.setTextColor(
            when {
                status.shizukuAuthorized -> Color.parseColor("#10B981")
                status.shizukuRunning -> Color.parseColor("#F59E0B")
                else -> currentPalette.textPrimary
            }
        )
        safTv?.text = if (status.safAuthorized) {
            "SAF Dokumen Sistem: Diizinkan"
        } else {
            "SAF Dokumen Sistem: Belum diizinkan"
        }
        safTv?.setTextColor(
            if (status.safAuthorized) Color.parseColor("#10B981") else currentPalette.textSecondary
        )
    }

    private fun dismissProtectedPopup() {
        runCatching { protectedDialog?.dismiss() }
        protectedDialog = null
    }

    private fun showLoadingPopup(title: String, message: String) {
        if (isFinishing || isDestroyed) return
        hideLoadingPopup()
        val view = layoutInflater.inflate(R.layout.dialog_loading, null)
        view.findViewById<TextView>(R.id.loadingPopupTitle).text = title
        view.findViewById<TextView>(R.id.loadingPopupMessage).text = message
        view.findViewById<ProgressBar>(R.id.loadingPopupSpinner).indeterminateTintList =
            ColorStateList.valueOf(highlightAccentColor)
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
        private var accentHighlightColor: Int = Color.parseColor("#3B82F6")
        private var selectionMode = false
        private var selectedPaths: Set<String> = emptySet()
        private var highlightPath: String = ""

        fun updateSettings(
            nextSettings: HarpaManagerSettings,
            nextPalette: ThemeManager.ThemePalette,
            nextAccentHighlight: Int,
            inSelection: Boolean,
            selected: Set<String>,
            highlight: String
        ) {
            settings = nextSettings
            palette = nextPalette
            accentHighlightColor = nextAccentHighlight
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
                    isSelected || isHighlighted -> accentHighlightColor
                    else -> ThemeManager.getOutlineColor(palette.id, if (palette.isLight) 140 else 80)
                }
                val fillCol = when {
                    isSelected || isHighlighted -> Color.argb(
                        54,
                        Color.red(accentHighlightColor),
                        Color.green(accentHighlightColor),
                        Color.blue(accentHighlightColor)
                    )
                    else -> palette.cardBg
                }
                card.background = ThemeManager.makeOutlinedDrawable(
                    fillColor = fillCol,
                    borderColor = borderCol,
                    cornerDp = 11f,
                    strokeDp = if (isSelected || isHighlighted) 2.4f else 1f,
                    density = density
                )

                check.visibility = if (selectionMode) View.VISIBLE else View.GONE
                check.isChecked = isSelected
                check.buttonTintList = ColorStateList.valueOf(accentHighlightColor)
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
                val borderCol = if (isSelected || isHighlighted) {
                    accentHighlightColor
                } else {
                    ThemeManager.getOutlineColor(palette.id, 90)
                }
                val fillCol = if (isSelected || isHighlighted) {
                    Color.argb(
                        56,
                        Color.red(accentHighlightColor),
                        Color.green(accentHighlightColor),
                        Color.blue(accentHighlightColor)
                    )
                } else {
                    palette.cardBg
                }
                card.background = ThemeManager.makeOutlinedDrawable(
                    fillColor = fillCol,
                    borderColor = borderCol,
                    cornerDp = 12f,
                    strokeDp = if (isSelected || isHighlighted) 2.4f else 1f,
                    density = density
                )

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
        const val EXTRA_RESUME_LAST = "resumeLast"
        const val EXTRA_SAVE_NOTE_MODE = "saveNoteMode"
        const val EXTRA_SAVE_NOTE_NAME = "saveNoteName"
        const val EXTRA_SAVE_NOTE_CONTENT = "saveNoteContent"
        const val EXTRA_SAVED_FILE_PATH = "savedFilePath"

        fun createIntent(
            context: Context,
            initialPath: String = "/storage/emulated/0",
            highlightPath: String = "",
            resumeLast: Boolean = false
        ): Intent {
            return Intent(context, HarpaManagerActivity::class.java).apply {
                putExtra(EXTRA_INITIAL_PATH, initialPath)
                if (highlightPath.isNotBlank()) {
                    putExtra(EXTRA_HIGHLIGHT_PATH, highlightPath)
                }
                if (resumeLast) {
                    putExtra(EXTRA_RESUME_LAST, true)
                }
            }
        }

        fun createSaveNoteIntent(
            context: Context,
            fileName: String,
            content: String,
            initialPath: String = "/storage/emulated/0"
        ): Intent {
            return Intent(context, HarpaManagerActivity::class.java).apply {
                putExtra(EXTRA_INITIAL_PATH, initialPath)
                putExtra(EXTRA_SAVE_NOTE_MODE, true)
                putExtra(EXTRA_SAVE_NOTE_NAME, fileName)
                putExtra(EXTRA_SAVE_NOTE_CONTENT, content)
            }
        }
    }
}

package com.harissabtulibur.harpalauncher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.app.WallpaperManager
import android.app.admin.DevicePolicyManager
import android.bluetooth.BluetoothManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.harissabtulibur.harpalauncher.data.ActivityEntryItem
import com.harissabtulibur.harpalauncher.data.AppInfo
import com.harissabtulibur.harpalauncher.data.AppLaunchMode
import com.harissabtulibur.harpalauncher.data.AppRepository
import com.harissabtulibur.harpalauncher.data.ContactSearchItem
import com.harissabtulibur.harpalauncher.data.CustomSearchKeyword
import com.harissabtulibur.harpalauncher.data.DesktopFolder
import com.harissabtulibur.harpalauncher.data.DesktopItem
import com.harissabtulibur.harpalauncher.data.FileCategory
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import com.harissabtulibur.harpalauncher.data.LauncherPreferences
import com.harissabtulibur.harpalauncher.data.LauncherSettings
import com.harissabtulibur.harpalauncher.data.PinnedActivityItem
import com.harissabtulibur.harpalauncher.data.PlacedWidgetItem
import com.harissabtulibur.harpalauncher.data.SearchFilter
import com.harissabtulibur.harpalauncher.data.SearchResultItem
import com.harissabtulibur.harpalauncher.data.WidgetInfoItem
import com.harissabtulibur.harpalauncher.data.contacts.ContactSearchRepository
import com.harissabtulibur.harpalauncher.data.indexer.FileIndexWorker
import com.harissabtulibur.harpalauncher.data.indexer.FileIndexer
import com.harissabtulibur.harpalauncher.data.system.ActivityLauncherRepository
import com.harissabtulibur.harpalauncher.data.system.SystemSettingMap
import com.harissabtulibur.harpalauncher.databinding.ActivityMainBinding
import com.harissabtulibur.harpalauncher.system.LauncherNotificationListenerService
import com.harissabtulibur.harpalauncher.system.NovaActionManager
import com.harissabtulibur.harpalauncher.system.PackageChangeReceiver
import com.harissabtulibur.harpalauncher.system.PermissionHelper
import com.harissabtulibur.harpalauncher.system.SystemTelemetryMonitor
import com.harissabtulibur.harpalauncher.ui.LauncherHomeViewModel
import com.harissabtulibur.harpalauncher.ui.desktop.DesktopPagerAdapter
import com.harissabtulibur.harpalauncher.ui.desktop.DockAdapter
import com.harissabtulibur.harpalauncher.ui.drawer.AppDrawerAdapter
import com.harissabtulibur.harpalauncher.ui.drawer.WidgetsAdapter
import com.harissabtulibur.harpalauncher.ui.help.HelpActivity
import com.harissabtulibur.harpalauncher.ui.hud.RadialHudView
import com.harissabtulibur.harpalauncher.ui.notes.QuickNotesActivity
import com.harissabtulibur.harpalauncher.ui.search.SearchAdapter
import com.harissabtulibur.harpalauncher.ui.settings.LauncherSettingsActivity
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import com.harissabtulibur.harpalauncher.util.AppCategoryHelper
import com.harissabtulibur.harpalauncher.util.FileActionsHelper
import com.harissabtulibur.harpalauncher.util.FolderOpener
import com.harissabtulibur.harpalauncher.util.IconShapeHelper
import com.harissabtulibur.harpalauncher.util.FuzzySearchHelper
import com.harissabtulibur.harpalauncher.util.QuickCalcHelper
import com.harissabtulibur.harpalauncher.util.QuickConvertHelper
import com.harissabtulibur.harpalauncher.util.ThemeManager
import androidx.lifecycle.ViewModelProvider
import android.app.usage.StorageStatsManager
import android.content.res.ColorStateList
import android.os.Process
import android.os.storage.StorageManager
import android.widget.ProgressBar
import com.harissabtulibur.harpalauncher.ui.manager.HarpaManagerActivity
import com.harissabtulibur.harpalauncher.ui.manager.HarpaManagerPrefs
import com.harissabtulibur.harpalauncher.ui.viewer.FileViewerActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var preferences: LauncherPreferences
    private lateinit var appRepository: AppRepository
    private lateinit var contactRepository: ContactSearchRepository
    private lateinit var activityRepository: ActivityLauncherRepository
    private lateinit var telemetryMonitor: SystemTelemetryMonitor
    private lateinit var fileIndexer: FileIndexer
    private lateinit var novaActionManager: NovaActionManager
    private lateinit var homeViewModel: LauncherHomeViewModel

    private lateinit var desktopAdapter: DesktopPagerAdapter
    private lateinit var dockAdapter: DockAdapter
    private lateinit var drawerAdapter: AppDrawerAdapter
    private lateinit var widgetsAdapter: WidgetsAdapter
    private lateinit var searchAdapter: SearchAdapter

    private var currentSettings = LauncherSettings()
    private var allInstalledApps: List<AppInfo> = emptyList()
    private var allWidgets: List<WidgetInfoItem> = emptyList()
    private var activeFilter: SearchFilter = SearchFilter.ALL
    private var activeDrawerTab: String = "apps"
    private var activeDrawerCategory: String = "Semua"
    private var isDrawerOpen = false
    private var isSearchOpen = false
    private var isRadialHudOpen = false
    private var currentHudLevel: String = "home"
    private var hudActionTargetApp: AppInfo? = null
    private var hudActionTargetFile: IndexedFileItem? = null
    private var hudActionTargetFromDock: Boolean = false
    private var hudActionTargetFromHome: Boolean = false
    private var hudPointerLockActive: Boolean = false
    private var lastTouchRawX: Float = -1f
    private var lastTouchRawY: Float = -1f
    private var searchJob: Job? = null
    private var searchGeneration: Long = 0L
    private var activeSearchCommand: String? = null
    private var isUpdatingSearchInput = false
    private var lastSearchHasRealResults = false
    private var lastCompletedSearchQuery: String = ""
    private var lastDispatchedSearchQuery: String = ""
    private var hasLoadedSettings = false
    private var hasAttemptedDefaultDockSeed = false
    private var isInteractingWithHudSliders = false
    private var activeFloatingFolderId: String? = null
    private var activeFloatingFolderAdapter: AppDrawerAdapter? = null
    private var packageChangeReceiver: PackageChangeReceiver? = null
    private var pendingUninstallPackage: String? = null
    private var isDraggingClock = false
    private var isClockEditMode = false
    private var isRecoveringFromBlank = false
    private var activeDialog: Dialog? = null
    private var loadingDialog: Dialog? = null
    private var pendingModeTextLoading: Boolean = false
    private var pendingColdStartLoading: Boolean = false
    private var pendingPermissionsPopup: Boolean = false
    private var permissionsOnboardingDialog: AlertDialog? = null
    private var permissionsOnboardingList: LinearLayout? = null
    private var pendingModeTextTarget: Boolean? = null
    private var pendingAccentTarget: String? = null
    private val modeTextLoaderFallback = Runnable {
        if (pendingModeTextLoading) {
            pendingModeTextLoading = false
            pendingModeTextTarget = null
            pendingAccentTarget = null
            hideLoadingPopup()
        }
    }
    private val coldStartLoaderFallback = Runnable {
        if (pendingColdStartLoading) {
            pendingColdStartLoading = false
            hideLoadingPopup()
        }
    }

    private lateinit var gestureDetector: GestureDetector
    private lateinit var scaleGestureDetector: ScaleGestureDetector

    // Drawer swipe-down-to-close tracking
    private var drawerTouchDownY = 0f
    private var drawerTouchDownX = 0f
    private var drawerCanDismissFromDown = false

    private var lastLoadedIconTheme: String = ""
    private var lastDrawerStyle: String = ""
    private var lastDrawerGrid: Int = -1
    private var latestUnreadBadges: Map<String, Int> = emptyMap()
    private var dockTouchHelper: ItemTouchHelper? = null

    private val clockSyncHandler = Handler(Looper.getMainLooper())
    private val clockSyncRunnable = object : Runnable {
        override fun run() {
            updateHomeClock()
            scheduleNextClockTick()
        }
    }
    private var isTimeReceiverRegistered = false
    private val timeChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateHomeClock()
            scheduleNextClockTick()
        }
    }
    private var isStorageReceiverRegistered = false
    private val storageMountReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (currentSettings.fileSearchEnabled) {
                startBackgroundFileIndexing()
            }
        }
    }

    private lateinit var appWidgetManager: AppWidgetManager
    private lateinit var appWidgetHost: AppWidgetHost
    private val widgetViewCache = mutableMapOf<Int, AppWidgetHostView>()
    private var pendingWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingWidgetProvider: ComponentName? = null
    private var pendingWidgetPage: Int = 0

    private val widgetBindLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val widgetId = pendingWidgetId
        val provider = pendingWidgetProvider
        if (result.resultCode == Activity.RESULT_OK && widgetId != AppWidgetManager.INVALID_APPWIDGET_ID && provider != null) {
            val info = runCatching { appWidgetManager.getAppWidgetInfo(widgetId) }.getOrNull()
            if (info != null) {
                continueWithWidgetConfiguration(widgetId, info)
            } else {
                cleanupPendingWidget()
            }
        } else {
            cleanupPendingWidget()
        }
    }

    private val widgetConfigLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val widgetId = pendingWidgetId
        val provider = pendingWidgetProvider
        if (result.resultCode == Activity.RESULT_OK && widgetId != AppWidgetManager.INVALID_APPWIDGET_ID && provider != null) {
            val info = runCatching { appWidgetManager.getAppWidgetInfo(widgetId) }.getOrNull()
            finalizePlacedWidget(widgetId, provider, info)
        } else {
            cleanupPendingWidget()
        }
    }

    private val runtimePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            autoIndexOnFirstPermissionGrant()
        }
        if (permissionsOnboardingDialog?.isShowing == true) {
            refreshPermissionsOnboardingRows()
        } else {
            checkSpecialPermissionsSequentially()
        }
    }

    private val uninstallLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pkg = pendingUninstallPackage
        pendingUninstallPackage = null
        if (result.resultCode == Activity.RESULT_OK && !pkg.isNullOrBlank()) {
            handleUninstalledPackage(pkg)
        }
        // Jika RESULT_CANCELED (user membatalkan uninstall), jangan hapus apapun.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySystemBarInsets()

        val app = application as HarpaLauncherApp
        preferences = app.preferences
        fileIndexer = app.fileIndexer
        appRepository = AppRepository(this)
        contactRepository = ContactSearchRepository(this, app.fileDatabase.whatsAppChatDao())
        activityRepository = ActivityLauncherRepository(this, app.fileDatabase.activityDao())
        telemetryMonitor = SystemTelemetryMonitor(this)
        novaActionManager = NovaActionManager(
            context = this,
            onOpenDrawer = { openDrawer() },
            onOpenSearch = { openUnifiedSearch() }
        )

        appWidgetManager = AppWidgetManager.getInstance(this)
        appWidgetHost = AppWidgetHost(this, APPWIDGET_HOST_ID)
        homeViewModel = ViewModelProvider(this)[LauncherHomeViewModel::class.java]

        // Render cached ViewModel apps & placeholder grid immediately so Home never flashes blank
        allInstalledApps = homeViewModel.cachedApps
        setupAdapters()
        setupDockDragReorder()
        setupDraggableClock()
        setupSearchBarAndFilters()
        setupDrawerControls()
        setupRadialHud()
        setupHudSliders()
        setupGestures()
        setupBackNavigation()
        observeHomeViewModel()
        observeSettings()
        observeThemeColor()
        observeTelemetryAndNotifications()
        packageChangeReceiver = PackageChangeReceiver.registerDynamic(this)
        observePackageChanges()
        updateHomeClock()

        requestInitialPermissionsIfNeeded()
        // Schedule non-blocking periodic file indexing via WorkManager (never blocks onCreate/onResume!)
        FileIndexWorker.schedulePeriodic(this)
        lifecycleScope.launch { activityRepository.ensureIndexedInBackground() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            resetToHomeScreen()
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { appWidgetHost.startListening() }
    }

    override fun onStop() {
        runCatching { appWidgetHost.stopListening() }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        updateHomeClock()
        registerSystemSyncReceivers()
        scheduleNextClockTick()
        telemetryMonitor.start()
        autoIndexOnFirstPermissionGrant()
        // Never relaunch heavy FileIndexer synchronously in onResume — delegate strictly to WorkManager!
        if (currentSettings.fileSearchEnabled) {
            FileIndexWorker.schedulePeriodic(this)
        }
        // Wait for real DataStore settings before loading so default empty homeApps/dockApps never overwrite Home/Dock
        if (hasLoadedSettings && homeViewModel.cachedApps.isEmpty()) {
            homeViewModel.loadAppsIfNeeded(currentSettings, force = false)
        }
        if (isRadialHudOpen) {
            syncHudQuickToggleStates()
        }
        if (permissionsOnboardingDialog?.isShowing == true) {
            refreshPermissionsOnboardingRows()
        }
        recoverFromBlankIfNeeded()
        syncUninstalledAppsOnResume()
    }

    private fun syncUninstalledAppsOnResume() {
        if (allInstalledApps.isEmpty()) return
        val snapshot = allInstalledApps
        lifecycleScope.launch(Dispatchers.IO) {
            val pm = packageManager
            val removedPkgs = snapshot.mapNotNull { app ->
                val exists = runCatching { pm.getPackageInfo(app.packageName, 0) }.isSuccess
                if (!exists) app.packageName else null
            }
            if (removedPkgs.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    removedPkgs.forEach { handleUninstalledPackage(it) }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            updateHomeClock()
            recoverFromBlankIfNeeded()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            if (currentSettings.performanceMode == "light") {
                allWidgets = emptyList()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        clockSyncHandler.removeCallbacks(clockSyncRunnable)
        unregisterSystemSyncReceivers()
        telemetryMonitor.stop()
        fileIndexer.unregisterObserver()
    }

    override fun onDestroy() {
        PackageChangeReceiver.unregisterDynamic(this, packageChangeReceiver)
        packageChangeReceiver = null
        clockSyncHandler.removeCallbacks(modeTextLoaderFallback)
        clockSyncHandler.removeCallbacks(coldStartLoaderFallback)
        runCatching { permissionsOnboardingDialog?.dismiss() }
        permissionsOnboardingDialog = null
        permissionsOnboardingList = null
        hideLoadingPopup()
        dismissActiveDialogs()
        widgetViewCache.clear()
        super.onDestroy()
    }

    private fun resetToHomeScreen() {
        dismissActiveDialogs()
        if (!pendingColdStartLoading && !pendingModeTextLoading) {
            hideLoadingPopup()
        }
        if (isRadialHudOpen) closeRadialHud()
        if (isSearchOpen) closeUnifiedSearch()
        if (isDrawerOpen) closeDrawer()
        clearDrawerSearchInput()
        hideKeyboard(binding.root)
        binding.desktopTouchOverlay.visibility = View.VISIBLE
        binding.desktopTouchOverlay.alpha = 1f
        if (binding.desktopViewPager.currentItem != 0) {
            binding.desktopViewPager.setCurrentItem(0, false)
        }
        recoverFromBlankIfNeeded()
    }

    private fun clearDrawerSearchInput() {
        if (!binding.drawerLayout.drawerSearchInput.text.isNullOrEmpty()) {
            binding.drawerLayout.drawerSearchInput.setText("")
        }
        activeDrawerCategory = "Semua"
    }

    private fun showColdStartLoadingPopupIfNeeded() {
        if (isFinishing || isDestroyed) return
        if (pendingModeTextLoading) return
        if (loadingDialog?.isShowing == true && pendingColdStartLoading) return
        pendingColdStartLoading = true
        showLoadingPopup(
            "Memuat Harpa Launcher",
            "Menyiapkan desktop, dock, folder & daftar aplikasi..."
        )
        clockSyncHandler.removeCallbacks(coldStartLoaderFallback)
        clockSyncHandler.postDelayed(coldStartLoaderFallback, 8000L)
    }

    private fun recoverFromBlankIfNeeded() {
        if (isRecoveringFromBlank) return
        val pagerEmpty = binding.desktopViewPager.adapter == null || desktopAdapter.itemCount == 0
        val dockEmpty = currentSettings.dockEnabled &&
            (binding.dockRecyclerView.adapter == null ||
                (currentSettings.dockApps.isNotEmpty() && dockAdapter.itemCount == 0))
        val appsEmpty = allInstalledApps.isEmpty() && homeViewModel.cachedApps.isEmpty()

        if (pagerEmpty || dockEmpty || appsEmpty) {
            isRecoveringFromBlank = true
            showColdStartLoadingPopupIfNeeded()
            if (binding.desktopViewPager.adapter == null) {
                binding.desktopViewPager.adapter = desktopAdapter
            }
            if (binding.dockRecyclerView.adapter == null) {
                binding.dockRecyclerView.adapter = dockAdapter
            }
            // Show instant placeholder grid immediately while ViewModel loads real icons off the main thread
            if (desktopAdapter.itemCount == 0) {
                val pageSize = (currentSettings.desktopColumns * currentSettings.desktopRows).coerceAtLeast(16)
                val placeholderPage = (0 until pageSize).map { DesktopItem.EmptySlot(it) }
                desktopAdapter.updateData(
                    pages = listOf(placeholderPage),
                    columns = currentSettings.desktopColumns,
                    rows = currentSettings.desktopRows,
                    iconSizePercent = currentSettings.iconSize,
                    showLabels = currentSettings.showLabels,
                    snapToGrid = currentSettings.snapToGrid,
                    widgetsByPage = emptyMap(),
                    showAddPage = false,
                    lockLayout = currentSettings.lockLayout,
                    ultraMinimalMode = currentSettings.ultraMinimalMode,
                    accentColor = currentSettings.accentColor,
                    themeColor = ThemeManager.getThemeColor(this)
                )
            }
            // Only call ViewModel with real loaded DataStore settings — prevents empty pinned icons after process kill!
            if (hasLoadedSettings) {
                homeViewModel.loadAppsIfNeeded(currentSettings, force = appsEmpty)
            }
            isRecoveringFromBlank = false
        }
    }

    private fun dismissActiveDialogs() {
        runCatching { activeDialog?.dismiss() }
        activeDialog = null
    }

    private fun showLoadingPopup(title: String, message: String) {
        if (isFinishing || isDestroyed) return
        hideLoadingPopup()
        val view = layoutInflater.inflate(R.layout.dialog_loading, null)
        val palette = ThemeManager.getPalette(ThemeManager.getThemeColor(this))
        view.findViewById<ProgressBar>(R.id.loadingPopupSpinner)?.indeterminateTintList =
            ColorStateList.valueOf(palette.primary)
        view.findViewById<TextView>(R.id.loadingPopupTitle).text = title
        view.findViewById<TextView>(R.id.loadingPopupMessage).text = message
        val dlg = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(false)
            .create()
        dlg.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setWindowAnimations(0)
        }
        runCatching { dlg.show() }
        loadingDialog = dlg
    }

    private fun hideLoadingPopup() {
        runCatching { loadingDialog?.dismiss() }
        loadingDialog = null
        if (pendingPermissionsPopup && !pendingColdStartLoading && !pendingModeTextLoading && !isFinishing && !isDestroyed) {
            pendingPermissionsPopup = false
            binding.rootLauncher.post { showPermissionsOnboardingDialog() }
        }
    }

    private fun <T> runWithDelayedLoader(
        title: String,
        message: String,
        delayMs: Long = 200L,
        work: suspend () -> T,
        onComplete: (T) -> Unit
    ) {
        lifecycleScope.launch {
            var shown = false
            val loaderJob = launch {
                delay(delayMs)
                if (!isFinishing && !isDestroyed) {
                    shown = true
                    showLoadingPopup(title, message)
                }
            }
            try {
                val result = work()
                loaderJob.cancel()
                if (shown) hideLoadingPopup()
                onComplete(result)
            } catch (ce: CancellationException) {
                loaderJob.cancel()
                if (shown) hideLoadingPopup()
                throw ce
            } catch (e: Exception) {
                loaderJob.cancel()
                if (shown) hideLoadingPopup()
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        lastTouchRawX = ev.rawX
        lastTouchRawY = ev.rawY
        if (isClockEditMode && ev.actionMasked == MotionEvent.ACTION_DOWN) {
            if (!isTouchInsideView(binding.homeClockContainer, ev.rawX, ev.rawY)) {
                setClockEditMode(false)
            }
        }
        if (isRadialHudOpen) {
            val card = binding.hudSlidersCard
            val slidersVisible = card.visibility == View.VISIBLE &&
                hudActionTargetApp == null &&
                hudActionTargetFile == null &&
                currentHudLevel == "home"
            if (slidersVisible) {
                val insideCard = isTouchInsideView(card, ev.rawX, ev.rawY)
                if (ev.actionMasked == MotionEvent.ACTION_DOWN && insideCard) {
                    hudPointerLockActive = false
                    isInteractingWithHudSliders = true
                    binding.radialHudView.clearSelection()
                    return super.dispatchTouchEvent(ev)
                }
                if (isInteractingWithHudSliders) {
                    if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                        isInteractingWithHudSliders = false
                    }
                    return super.dispatchTouchEvent(ev)
                }
                if (insideCard) {
                    binding.radialHudView.clearSelection()
                    if (ev.actionMasked == MotionEvent.ACTION_UP) {
                        // Finger released over slider card: keep HUD open and unlock for direct slider taps
                        hudPointerLockActive = false
                        return true
                    }
                    if (ev.actionMasked == MotionEvent.ACTION_MOVE) {
                        return true
                    }
                    if (ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                        return true
                    }
                    return super.dispatchTouchEvent(ev)
                }
            }
            return binding.radialHudView.handleForwardedTouch(ev.rawX, ev.rawY, ev.actionMasked)
        }
        if (isDraggingClock) {
            return super.dispatchTouchEvent(ev)
        }
        if (isDrawerOpen && !isSearchOpen) {
            handleDrawerSwipeDownToClose(ev)
        } else if (!isDrawerOpen && !isSearchOpen) {
            scaleGestureDetector.onTouchEvent(ev)
            if (ev.pointerCount <= 1) {
                gestureDetector.onTouchEvent(ev)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun handleDrawerSwipeDownToClose(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                drawerTouchDownY = ev.rawY
                drawerTouchDownX = ev.rawX
                val activeRv = if (activeDrawerTab == "widgets") {
                    binding.drawerLayout.drawerWidgetsRecyclerView
                } else {
                    binding.drawerLayout.drawerAppsRecyclerView
                }
                val isAtTop = !activeRv.canScrollVertically(-1)
                drawerCanDismissFromDown = isAtTop
            }

            MotionEvent.ACTION_UP -> {
                val dy = ev.rawY - drawerTouchDownY
                val dx = kotlin.math.abs(ev.rawX - drawerTouchDownX)
                if (drawerCanDismissFromDown && dy > dp(85) && dy > dx * 1.4f) {
                    closeDrawer()
                }
                drawerCanDismissFromDown = false
            }

            MotionEvent.ACTION_CANCEL -> {
                drawerCanDismissFromDown = false
            }
        }
    }

    /**
     * Never overlap system notification bar or navigation bar!
     * Keeps system bars visible and transparent over wallpaper, with safe padding.
     */
    private fun applySystemBarInsets() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLauncher) { _, windowInsets ->
            val bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.desktopTouchOverlay.setPadding(
                bars.left,
                bars.top + dp(4),
                bars.right,
                bars.bottom + dp(6)
            )
            binding.drawerLayout.root.setPadding(
                bars.left,
                bars.top + dp(4),
                bars.right,
                bars.bottom
            )
            binding.searchOverlay.root.setPadding(
                bars.left,
                bars.top + dp(4),
                bars.right,
                bars.bottom
            )
            binding.radialHudView.setPadding(
                bars.left,
                bars.top,
                bars.right,
                bars.bottom
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(binding.rootLauncher)
    }

    private fun setupAdapters() {
        desktopAdapter = DesktopPagerAdapter(
            onAppClick = { launchApp(it) },
            onAppLongClick = { showAppContextMenu(it, fromDock = false, fromHome = true) },
            onShortcutClick = { shortcut ->
                activityRepository.launchActivityComponent(
                    shortcut.packageName,
                    shortcut.activityName,
                    shortcut.label
                )
            },
            onShortcutLongClick = { shortcut -> showShortcutContextMenu(shortcut) },
            onFolderClick = { folder, apps -> showFolderDialog(folder, apps) },
            onFolderLongClick = { folder, apps -> showFolderContextMenu(folder, apps) },
            onMergeIntoFolder = { sourcePkg, targetPkg ->
                if (currentSettings.lockLayout) {
                    notifyLayoutLocked()
                } else {
                    lifecycleScope.launch {
                        preferences.mergeIntoFolder(sourcePkg, targetPkg)
                        Toast.makeText(this@MainActivity, "Aplikasi digabungkan ke folder.", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onMoveToSlot = { itemKey, targetSlot ->
                if (currentSettings.lockLayout) {
                    notifyLayoutLocked()
                } else {
                    lifecycleScope.launch {
                        preferences.moveItemToSlot(itemKey, targetSlot)
                    }
                }
            },
            onEmptyLongClick = { rawX, rawY -> openRadialHud(rawX, rawY) },
            onAddHomePage = {
                if (currentSettings.lockLayout) {
                    notifyLayoutLocked()
                } else {
                    lifecycleScope.launch {
                        val newCount = preferences.addHomePage()
                        binding.desktopViewPager.post {
                            binding.desktopViewPager.setCurrentItem((newCount - 1).coerceAtLeast(0), true)
                        }
                        Toast.makeText(this@MainActivity, "Halaman Home $newCount ditambahkan.", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            widgetViewProvider = { widgetItem -> getOrCreateWidgetView(widgetItem) },
            onWidgetOptionsClick = { widgetItem -> showWidgetOptionsDialog(widgetItem) },
            onWidgetBoundsChanged = { widgetItem, xDp, yDp, widthDp, heightDp ->
                lifecycleScope.launch {
                    preferences.updatePlacedWidgetBounds(
                        appWidgetId = widgetItem.appWidgetId,
                        xDp = xDp,
                        yDp = yDp,
                        widthDp = widthDp,
                        heightDp = heightDp
                    )
                }
            }
        )
        binding.desktopViewPager.offscreenPageLimit = 1
        binding.desktopViewPager.adapter = desktopAdapter
        binding.desktopViewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                renderPageIndicators(position, desktopAdapter.getRealPageCount())
                val realCount = desktopAdapter.getRealPageCount()
                if (currentSettings.wallpaperScrolling && realCount > 1) {
                    val clampedPos = position.coerceAtMost(realCount - 1)
                    val offset = clampedPos.toFloat() / (realCount - 1).coerceAtLeast(1)
                    runCatching {
                        WallpaperManager.getInstance(this@MainActivity)
                            .setWallpaperOffsets(binding.root.windowToken, offset, 0.5f)
                    }
                }
            }
        })

        dockAdapter = DockAdapter(
            onAppClick = { launchApp(it) },
            onAppLongClick = { showAppContextMenu(it, fromDock = true) },
            onAddSlotClick = { showPinDockAppPicker() }
        )
        binding.dockRecyclerView.apply {
            setHasFixedSize(true)
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
            adapter = dockAdapter
        }

        drawerAdapter = AppDrawerAdapter(
            onAppClick = { launchApp(it) },
            onAppLongClick = { showAppContextMenu(it, fromDock = false) },
            onArrowClick = { showAppInfoShortcutDialog(it) }
        )
        binding.drawerLayout.drawerAppsRecyclerView.apply {
            setHasFixedSize(true)
            itemAnimator = null
            setItemViewCacheSize(20)
            overScrollMode = View.OVER_SCROLL_NEVER
            adapter = drawerAdapter
        }

        widgetsAdapter = WidgetsAdapter(
            onWidgetClick = { widget ->
                beginAddWidget(widget)
            }
        )
        binding.drawerLayout.drawerWidgetsRecyclerView.apply {
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = widgetsAdapter
        }

        searchAdapter = SearchAdapter(
            onActionClick = { action ->
                closeUnifiedSearch()
                novaActionManager.execute(action.id)
            },
            onSmartIntentClick = { smart ->
                closeUnifiedSearch()
                if (smart.targetType == "calc") {
                    val cb = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("Harpa Calc", smart.query))
                    Toast.makeText(this, "Hasil disalin: ${smart.query}", Toast.LENGTH_SHORT).show()
                } else if (smart.targetType == "url") {
                    val chromeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(smart.query)).apply {
                        setPackage("com.android.chrome")
                    }
                    runCatching { startActivity(chromeIntent) }
                        .onFailure {
                            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(smart.query))) }
                        }
                } else if (smart.targetType == "help") {
                    startActivity(Intent(this, HelpActivity::class.java))
                } else if (smart.targetType.startsWith("custom:")) {
                    val kw = smart.targetType.removePrefix("custom:")
                    val found = findCustomOrEnabledKeyword(kw)
                        ?: CustomSearchKeyword(kw, smart.customPackage, kw, smart.customUrlTemplate)
                    ContactSearchRepository.openCustomKeywordAction(this, found, smart.query)
                } else {
                    ContactSearchRepository.openPresetKeywordAction(this, smart.targetType, smart.query)
                }
            },
            onAppClick = { app ->
                closeUnifiedSearch()
                launchApp(app, AppLaunchMode.NORMAL)
            },
            onAppArrowClick = { app -> showAppInfoShortcutDialog(app) },
            onAppLongClick = { app -> showAppContextMenu(app, fromDock = false) },
            onActivityClick = { entry -> showActivityDetailDialog(entry) },
            onContactClick = { contact -> showContactActionsDialog(contact) },
            onSettingClick = { setting ->
                closeUnifiedSearch()
                SystemSettingMap.openSetting(this, setting)
            },
            onFileClick = { file ->
                closeUnifiedSearch()
                FileActionsHelper.openFile(
                    this,
                    file,
                    com.harissabtulibur.harpalauncher.player.HarpaVidPlayActivity.SOURCE_SEARCH
                )
            },
            onFileLongClick = { file -> showFileContextMenu(file) },
            onWebFallbackClick = { query ->
                val ytQuery = ContactSearchRepository.parseYouTubeQuery(query)
                if (ytQuery != null) {
                    ContactSearchRepository.openYouTubeSearch(this, ytQuery)
                } else {
                    val url = "https://www.google.com/search?q=" + Uri.encode(query)
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }
                closeUnifiedSearch()
            },
            customIconProvider = { pkg ->
                allInstalledApps.find { it.packageName == pkg }?.icon
                    ?: runCatching {
                        IconShapeHelper.getCachedOrLoad(this, currentSettings.iconTheme, "cmd:$pkg") {
                            packageManager.getApplicationIcon(pkg)
                        }
                    }.getOrNull()
            }
        )
        binding.searchOverlay.searchResultsRecyclerView.apply {
            setHasFixedSize(true)
            itemAnimator = null
            setItemViewCacheSize(16)
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = searchAdapter
        }
    }

    private fun setupDockDragReorder() {
        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            0
        ) {
            private var dragged = false

            override fun isLongPressDragEnabled(): Boolean =
                currentSettings.dockDraggable && !currentSettings.lockLayout

            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                val pos = viewHolder.bindingAdapterPosition
                if (!currentSettings.dockDraggable || currentSettings.lockLayout || !dockAdapter.isAppPosition(pos)) {
                    return 0
                }
                return makeMovementFlags(ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT, 0)
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (!dockAdapter.isAppPosition(from) || !dockAdapter.isAppPosition(to)) return false
                dragged = dockAdapter.moveItem(from, to) || dragged
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                if (dragged) {
                    dragged = false
                    val reordered = dockAdapter.getCurrentPackages()
                    lifecycleScope.launch { preferences.setDockApps(reordered) }
                }
            }
        }
        dockTouchHelper = ItemTouchHelper(callback)
        dockTouchHelper?.attachToRecyclerView(binding.dockRecyclerView)
    }

    private fun setClockEditMode(enabled: Boolean) {
        isClockEditMode = enabled
        val container = binding.homeClockContainer
        container.isActivated = enabled
        val vis = if (enabled) View.VISIBLE else View.GONE
        binding.homeClockDragHint.visibility = vis
        binding.homeClockDoneBtn.visibility = vis
        binding.homeClockResizeHandle.visibility = vis
        if (enabled) {
            val accent = com.harissabtulibur.harpalauncher.util.AccentColorHelper.getColorInt(currentSettings.accentColor)
            val frame = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#33000000"))
                setStroke(dp(2), accent)
            }
            container.background = frame
            val badgeBg = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(accent)
            }
            binding.homeClockDragHint.background = badgeBg
            binding.homeClockResizeHandle.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(accent)
            }
            binding.homeClockDoneBtn.background = GradientDrawable().apply {
                cornerRadius = dp(11).toFloat()
                setColor(Color.parseColor("#DD0F172A"))
                setStroke(dp(1), accent)
            }
        } else {
            container.setBackgroundResource(R.drawable.bg_clock_touch_area)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDraggableClock() {
        var downRawX = 0f
        var downRawY = 0f
        var startTransX = 0f
        var startTransY = 0f
        var moved = false
        var startClockSp = 28
        var startDateSp = 12
        var activatedByHold = false
        val touchSlop = dp(10)
        val holdHandler = Handler(Looper.getMainLooper())
        val holdRunnable = Runnable {
            if (currentSettings.homeClockDraggable && !currentSettings.lockLayout && !moved) {
                activatedByHold = true
                isDraggingClock = true
                setClockEditMode(true)
                binding.homeClockContainer.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                binding.homeClockContainer.parent?.requestDisallowInterceptTouchEvent(true)
            }
        }

        // Done button exits widget-style edit mode
        binding.homeClockDoneBtn.setOnClickListener {
            setClockEditMode(false)
        }

        // Dedicated corner resize handle (just like resizable widgets!)
        binding.homeClockResizeHandle.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    binding.homeClockContainer.parent?.requestDisallowInterceptTouchEvent(true)
                    isDraggingClock = true
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startClockSp = currentSettings.homeClockSizeSp
                    startDateSp = currentSettings.homeDateSizeSp
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    val deltaSp = (((dx + dy) * 0.65f) / dp(6)).toInt()
                    val nextClock = (startClockSp + deltaSp).coerceIn(18, 64)
                    val nextDate = (startDateSp + (deltaSp / 2)).coerceIn(10, 26)
                    binding.homeClockTime.textSize = nextClock.toFloat()
                    binding.homeClockDate.textSize = nextDate.toFloat()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    binding.homeClockContainer.parent?.requestDisallowInterceptTouchEvent(false)
                    isDraggingClock = false
                    val finalClockSp = (binding.homeClockTime.textSize / resources.displayMetrics.scaledDensity).toInt().coerceIn(18, 64)
                    val finalDateSp = (binding.homeClockDate.textSize / resources.displayMetrics.scaledDensity).toInt().coerceIn(10, 26)
                    currentSettings = currentSettings.copy(homeClockSizeSp = finalClockSp, homeDateSizeSp = finalDateSp)
                    lifecycleScope.launch {
                        preferences.setHomeClockSize(finalClockSp)
                        preferences.setHomeDateSize(finalDateSp)
                    }
                    true
                }
                else -> false
            }
        }

        // Body & full padding/margin area: hold enters move/resize mode and immediately allows dragging
        binding.homeClockContainer.setOnTouchListener { v, event ->
            val container = binding.homeClockContainer
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startTransX = container.translationX
                    startTransY = container.translationY
                    moved = false
                    activatedByHold = false
                    isDraggingClock = isClockEditMode
                    container.parent?.requestDisallowInterceptTouchEvent(true)
                    if (!isClockEditMode && currentSettings.homeClockDraggable && !currentSettings.lockLayout) {
                        holdHandler.removeCallbacks(holdRunnable)
                        holdHandler.postDelayed(holdRunnable, 220L)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if ((isClockEditMode || isDraggingClock) && currentSettings.homeClockDraggable && !currentSettings.lockLayout) {
                        if (kotlin.math.abs(dx) > touchSlop || kotlin.math.abs(dy) > touchSlop) {
                            moved = true
                            val maxX = (binding.desktopTouchOverlay.width - container.width).coerceAtLeast(0).toFloat()
                            val maxY = (binding.desktopTouchOverlay.height - dp(120)).coerceAtLeast(0).toFloat()
                            container.translationX = (startTransX + dx).coerceIn(-dp(12).toFloat(), maxX)
                            container.translationY = (startTransY + dy).coerceIn(-dp(6).toFloat(), maxY)
                        }
                    } else if (currentSettings.homeClockDraggable && !currentSettings.lockLayout &&
                        (kotlin.math.abs(dx) > touchSlop || kotlin.math.abs(dy) > touchSlop)) {
                        // Direct drag without waiting also moves immediately and shows handles!
                        holdHandler.removeCallbacks(holdRunnable)
                        isDraggingClock = true
                        setClockEditMode(true)
                        moved = true
                        val maxX = (binding.desktopTouchOverlay.width - container.width).coerceAtLeast(0).toFloat()
                        val maxY = (binding.desktopTouchOverlay.height - dp(120)).coerceAtLeast(0).toFloat()
                        container.translationX = (startTransX + dx).coerceIn(-dp(12).toFloat(), maxX)
                        container.translationY = (startTransY + dy).coerceIn(-dp(6).toFloat(), maxY)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    holdHandler.removeCallbacks(holdRunnable)
                    container.parent?.requestDisallowInterceptTouchEvent(false)
                    if (moved) {
                        val finalX = container.translationX.toInt()
                        val finalY = container.translationY.toInt()
                        currentSettings = currentSettings.copy(homeClockOffsetX = finalX, homeClockOffsetY = finalY)
                        lifecycleScope.launch { preferences.setHomeClockOffset(finalX, finalY) }
                    } else if (!activatedByHold && !isClockEditMode) {
                        v.performClick()
                        openAndroidClockApp()
                    }
                    isDraggingClock = false
                    moved = false
                    activatedByHold = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    holdHandler.removeCallbacks(holdRunnable)
                    container.parent?.requestDisallowInterceptTouchEvent(false)
                    isDraggingClock = false
                    moved = false
                    activatedByHold = false
                    true
                }
                else -> false
            }
        }
    }

    private fun openAndroidClockApp() {
        val candidates = listOf(
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Intent(AlarmClock.ACTION_SHOW_TIMERS),
            packageManager.getLaunchIntentForPackage("com.google.android.deskclock"),
            packageManager.getLaunchIntentForPackage("com.android.deskclock"),
            packageManager.getLaunchIntentForPackage("com.android.alarmclock"),
            packageManager.getLaunchIntentForPackage("com.sec.android.app.clockpackage"),
            packageManager.getLaunchIntentForPackage("com.miui.clock"),
            packageManager.getLaunchIntentForPackage("com.coloros.alarmclock"),
            packageManager.getLaunchIntentForPackage("com.oplus.alarmclock"),
            packageManager.getLaunchIntentForPackage("com.vivo.alarmclock"),
            packageManager.getLaunchIntentForPackage("com.asus.deskclock")
        )
        for (intent in candidates) {
            if (intent == null) continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { startActivity(intent) }.isSuccess) return
        }
        Toast.makeText(this, "Aplikasi Jam tidak ditemukan.", Toast.LENGTH_SHORT).show()
    }

    private fun buildEnabledAppKeywords(): List<CustomSearchKeyword> {
        if (currentSettings.enabledKeywordPackages.isEmpty()) return emptyList()
        return allInstalledApps
            .filter { it.packageName in currentSettings.enabledKeywordPackages }
            .map { app ->
                CustomSearchKeyword(
                    keyword = app.label.lowercase(Locale.ROOT).replace(" ", ""),
                    packageName = app.packageName,
                    label = app.label
                )
            }
    }

    private fun findCustomOrEnabledKeyword(kw: String): CustomSearchKeyword? {
        return currentSettings.customSearchKeywords.find { it.keyword.equals(kw, true) }
            ?: buildEnabledAppKeywords().find { it.keyword.equals(kw, true) }
    }

    private fun setupSearchBarAndFilters() {
        binding.homeSearchBar.setOnClickListener { openUnifiedSearch() }
        binding.homeFilesButton.setOnClickListener {
            FolderOpener.openInAppFolderViewer(this, "/storage/emulated/0")
        }
        binding.homeSettingsButton.setOnClickListener {
            startActivity(Intent(this, LauncherSettingsActivity::class.java))
        }

        binding.searchOverlay.searchBackButton.setOnClickListener { closeUnifiedSearch() }
        binding.searchOverlay.searchHelpButton.setOnClickListener {
            startActivity(Intent(this, HelpActivity::class.java))
        }
        binding.searchOverlay.searchClearButton.setOnClickListener {
            setSearchPrefixCommand(null)
            binding.searchOverlay.searchInput.setText("")
        }
        binding.searchOverlay.searchPrefixIconChip.setOnClickListener {
            setSearchPrefixCommand(null)
        }

        val chipGroup = binding.searchOverlay.searchFilterChips
        chipGroup.removeAllViews()
        SearchFilter.entries.forEach { filter ->
            val chip = Chip(this).apply {
                text = filter.label
                isCheckable = true
                isChecked = filter == activeFilter
                setEnsureMinTouchTargetSize(false)
                setOnClickListener {
                    activeFilter = filter
                    styleSearchFilterChips(ThemeManager.getThemeColor(this@MainActivity))
                    performUnifiedSearch(binding.searchOverlay.searchInput.text?.toString().orEmpty())
                }
            }
            chipGroup.addView(chip)
        }
        styleSearchFilterChips(ThemeManager.getThemeColor(this))

        // Horizontal swipe on Search Results switches filter tabs
        val searchSwipeDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val diffX = e2.x - e1.x
                val diffY = e2.y - e1.y
                if (kotlin.math.abs(diffX) > kotlin.math.abs(diffY) * 1.3f && kotlin.math.abs(diffX) > dp(60)) {
                    val entries = SearchFilter.entries
                    val curIdx = entries.indexOf(activeFilter).coerceAtLeast(0)
                    val nextIdx = if (diffX < 0) (curIdx + 1).coerceAtMost(entries.lastIndex)
                    else (curIdx - 1).coerceAtLeast(0)
                    if (nextIdx != curIdx) {
                        selectSearchFilter(entries[nextIdx])
                        return true
                    }
                }
                return false
            }
        })
        binding.searchOverlay.searchResultsRecyclerView.addOnItemTouchListener(
            object : RecyclerView.SimpleOnItemTouchListener() {
                override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                    return searchSwipeDetector.onTouchEvent(e)
                }
            }
        )

        binding.searchOverlay.searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (isUpdatingSearchInput) return
                val raw = s?.toString().orEmpty()

                if (activeSearchCommand == null && raw.isNotEmpty()) {
                    val parsed = ContactSearchRepository.parseCommandPrefix(
                        rawText = raw,
                        customKeywords = currentSettings.customSearchKeywords,
                        disabledBuiltIn = currentSettings.disabledBuiltInKeywords,
                        extraAppKeywords = buildEnabledAppKeywords()
                    )
                    if (parsed != null) {
                        val (cmd, rest) = parsed
                        isUpdatingSearchInput = true
                        setSearchPrefixCommand(cmd)
                        if (s != null) {
                            s.replace(0, s.length, rest)
                        } else {
                            binding.searchOverlay.searchInput.setText(rest)
                        }
                        binding.searchOverlay.searchInput.setSelection(rest.length)
                        isUpdatingSearchInput = false
                        binding.searchOverlay.searchClearButton.visibility = View.VISIBLE
                        lastDispatchedSearchQuery = rest.trim()
                        performUnifiedSearch(rest)
                        return
                    }
                }

                val isHpCalcTrigger = activeSearchCommand == null &&
                    raw.trimStart().startsWith("hpcalc", ignoreCase = true)
                binding.searchOverlay.hpCalcOverlay.visibility = if (isHpCalcTrigger) View.VISIBLE else View.GONE
                binding.searchOverlay.searchFilterScroll.visibility = if (isHpCalcTrigger) View.GONE else View.VISIBLE
                binding.searchOverlay.searchResultsRecyclerView.visibility = if (isHpCalcTrigger) View.GONE else View.VISIBLE
                if (isHpCalcTrigger) {
                    binding.searchOverlay.hpCalcOverlay.applyTheme(
                        ThemeManager.getPalette(ThemeManager.getThemeColor(this@MainActivity)),
                        AccentColorHelper.getColorInt(currentSettings.accentColor)
                    )
                    binding.searchOverlay.hpCalcOverlay.setOnCloseListener {
                        binding.searchOverlay.searchInput.setText("")
                        binding.searchOverlay.hpCalcOverlay.visibility = View.GONE
                        binding.searchOverlay.searchFilterScroll.visibility = View.VISIBLE
                        binding.searchOverlay.searchResultsRecyclerView.visibility = View.VISIBLE
                    }
                    hideKeyboard(binding.searchOverlay.searchInput)
                }

                binding.searchOverlay.searchClearButton.visibility =
                    if (raw.isNotEmpty() || activeSearchCommand != null) View.VISIBLE else View.GONE
                val latestTrimmed = raw.trim()
                if (latestTrimmed != lastDispatchedSearchQuery || raw.isEmpty()) {
                    lastDispatchedSearchQuery = latestTrimmed
                    performUnifiedSearch(raw)
                }
            }
        })

        binding.searchOverlay.searchInput.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_DEL &&
                event.action == KeyEvent.ACTION_DOWN &&
                binding.searchOverlay.searchInput.text.isNullOrEmpty() &&
                activeSearchCommand != null
            ) {
                setSearchPrefixCommand(null)
                performUnifiedSearch("")
                true
            } else {
                false
            }
        }

        binding.searchOverlay.searchInput.setOnEditorActionListener { _, actionId, event ->
            val isEnter = actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isEnter) {
                handleSearchSubmit(binding.searchOverlay.searchInput.text?.toString().orEmpty())
                true
            } else {
                false
            }
        }
    }

    private fun selectSearchFilter(filter: SearchFilter) {
        activeFilter = filter
        val chipGroup = binding.searchOverlay.searchFilterChips
        val idx = SearchFilter.entries.indexOf(filter)
        val chip = chipGroup.getChildAt(idx) as? Chip
        if (chip != null) {
            chip.isChecked = true
            styleSearchFilterChips(ThemeManager.getThemeColor(this))
            binding.searchOverlay.searchFilterScroll.post {
                val targetX = (chip.left - dp(24)).coerceAtLeast(0)
                binding.searchOverlay.searchFilterScroll.smoothScrollTo(targetX, 0)
            }
        }
        performUnifiedSearch(binding.searchOverlay.searchInput.text?.toString().orEmpty())
    }

    private fun setSearchPrefixCommand(cmd: String?) {
        activeSearchCommand = cmd
        val chip = binding.searchOverlay.searchPrefixIconChip
        val input = binding.searchOverlay.searchInput
        if (cmd == null) {
            chip.visibility = View.GONE
            input.hint = "Cari app, activity, kontak, youtube ..., chatgpt ..."
            return
        }
        if (cmd.startsWith("custom:")) {
            val kw = cmd.removePrefix("custom:")
            val entry = findCustomOrEnabledKeyword(kw)
            if (currentSettings.ultraMinimalMode) {
                chip.setImageDrawable(
                    AccentColorHelper.makeMonogramDrawable(
                        this, entry?.label ?: kw, currentSettings.accentColor, dp(24), isFolder = false
                    )
                )
            } else {
                val customIcon = entry?.let { ck ->
                    allInstalledApps.find { it.packageName == ck.packageName }?.icon
                        ?: runCatching {
                            IconShapeHelper.getCachedOrLoad(this, currentSettings.iconTheme, "cmd:${ck.packageName}") {
                                packageManager.getApplicationIcon(ck.packageName)
                            }
                        }.getOrNull()
                }
                if (customIcon != null) chip.setImageDrawable(customIcon)
                else chip.setImageResource(R.drawable.ic_search)
            }
            chip.visibility = View.VISIBLE
            input.hint = "Cari / kirim ke ${entry?.label ?: kw}..."
            return
        }
        val preset = ContactSearchRepository.PRESET_KEYWORDS.find { it.key == cmd }
        if (currentSettings.ultraMinimalMode) {
            chip.setImageDrawable(
                AccentColorHelper.makeMonogramDrawable(
                    this, preset?.label ?: cmd, currentSettings.accentColor, dp(24), isFolder = false
                )
            )
        } else {
            val appIcon = preset?.let { p ->
                allInstalledApps.find { it.packageName == p.packageName }?.icon
                    ?: runCatching { packageManager.getApplicationIcon(p.packageName) }.getOrNull()
            }
            if (appIcon != null) {
                chip.setImageDrawable(appIcon)
            } else {
                val iconRes = when (cmd) {
                    "youtube" -> R.drawable.ic_youtube
                    "chrome" -> R.drawable.ic_chrome
                    "whatsapp" -> R.drawable.ic_whatsapp
                    "google" -> R.drawable.ic_google
                    "shopee" -> R.drawable.ic_shopee
                    "tokopedia" -> R.drawable.ic_tokopedia
                    "gmail" -> R.drawable.ic_mail
                    "maps" -> R.drawable.ic_layers
                    "spotify" -> R.drawable.ic_file_audio
                    "playstore" -> R.drawable.ic_apps
                    else -> R.drawable.ic_search
                }
                chip.setImageResource(iconRes)
            }
        }
        chip.visibility = View.VISIBLE
        input.hint = preset?.let { "Cari di ${it.label}..." } ?: "Cari di Google..."
    }

    private fun handleSearchSubmit(rawQuery: String) {
        val query = rawQuery.trim()
        val cmd = activeSearchCommand
        if (cmd != null && query.isNotEmpty()) {
            closeUnifiedSearch()
            if (cmd.startsWith("custom:")) {
                val kw = cmd.removePrefix("custom:")
                val found = findCustomOrEnabledKeyword(kw)
                if (found != null) {
                    ContactSearchRepository.openCustomKeywordAction(this, found, query)
                } else {
                    ContactSearchRepository.openGoogleSearch(this, query)
                }
                return
            }
            ContactSearchRepository.openPresetKeywordAction(this, cmd, query)
            return
        }
        if (query.isEmpty()) {
            hideKeyboard(binding.searchOverlay.searchInput)
            return
        }
        if (query.equals("help", ignoreCase = true) || query.equals("bantuan", ignoreCase = true)) {
            closeUnifiedSearch()
            startActivity(Intent(this, HelpActivity::class.java))
            return
        }
        FuzzySearchHelper.detectDirectUrl(query)?.let { direct ->
            closeUnifiedSearch()
            val chromeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(direct.fullUrl)).apply {
                setPackage("com.android.chrome")
            }
            runCatching { startActivity(chromeIntent) }
                .onFailure {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(direct.fullUrl))) }
                }
            return
        }
        // Hindari membuka Chrome jika pencarian karakter terakhir belum selesai atau berbeda!
        if (searchJob?.isActive == true || query != lastCompletedSearchQuery) {
            lastDispatchedSearchQuery = query
            performUnifiedSearch(query, immediate = true)
            hideKeyboard(binding.searchOverlay.searchInput)
            return
        }
        // If there are already matching local results, ONLY hide keyboard (do NOT open Chrome!)
        if (lastSearchHasRealResults) {
            hideKeyboard(binding.searchOverlay.searchInput)
            return
        }
        // Zero results on confirmed completed search -> fallback to Chrome / Google search
        val url = "https://www.google.com/search?q=" + Uri.encode(query)
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        closeUnifiedSearch()
    }

    private fun setupDrawerControls() {
        val drawer = binding.drawerLayout
        drawer.drawerFooterVersion.text =
            "${AppConstants.APP_NAME} · v${AppConstants.VERSION_NAME} (${AppConstants.VERSION_CODE})"

        drawer.drawerHandleBar.setOnClickListener { closeDrawer() }
        binding.drawerDragIndicator.setOnClickListener { openDrawer() }

        drawer.drawerSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (activeDrawerTab == "apps") {
                    filterDrawerApps(s?.toString().orEmpty())
                } else if (activeDrawerTab == "search") {
                    closeDrawer()
                    openUnifiedSearch(s?.toString().orEmpty())
                }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        drawer.tabApps.setOnClickListener { switchDrawerTab("apps") }
        drawer.tabWidgets.setOnClickListener { switchDrawerTab("widgets") }
        drawer.tabSearch.setOnClickListener {
            activeDrawerTab = "search"
            closeDrawer()
            openUnifiedSearch(drawer.drawerSearchInput.text?.toString().orEmpty())
        }
    }

    private fun setupRadialHud() {
        binding.radialHudView.onDismissRequested = { closeRadialHud() }
        binding.radialHudView.onBoundsComputed = { _, cy, outerRadius ->
            positionHudSlidersCard(cy, outerRadius)
        }
        binding.radialHudView.onWedgeHoldTriggered = { wedge ->
            if (hudActionTargetApp == null && hudActionTargetFile == null) {
                when (wedge.id) {
                    "quick_actions" -> openQuickActionsRadialHud()
                    "hud_system" -> openSystemActionsRadialHud()
                }
            }
        }
        binding.radialHudView.onCenterHoldTriggered = {
            if (hudActionTargetApp == null && hudActionTargetFile == null && currentHudLevel != "home") {
                returnToHomeRadialHud()
            }
        }
        binding.radialHudView.onWedgeSelected = { wedge ->
            val targetApp = hudActionTargetApp
            val targetFile = hudActionTargetFile
            val fromDock = hudActionTargetFromDock
            val fromHome = hudActionTargetFromHome

            // Transform HUD wheel into Action or System submenus (NO list dialog!)
            if (targetApp == null && targetFile == null && wedge.id == "quick_actions") {
                openQuickActionsRadialHud()
            } else if (targetApp == null && targetFile == null && wedge.id == "hud_system") {
                openSystemActionsRadialHud()
            } else {
                closeRadialHud()
                if (targetFile != null) {
                    handleFileHudAction(wedge.id, targetFile)
                } else if (targetApp != null) {
                    handleAppHudAction(wedge.id, targetApp, fromDock, fromHome)
                } else {
                    when (wedge.id) {
                        "settings" -> startActivity(Intent(this, LauncherSettingsActivity::class.java))
                        "widgets" -> {
                            openDrawer()
                            switchDrawerTab("widgets")
                        }
                        "search" -> openUnifiedSearch()
                        "my_apps" -> showMyAppsFloatingPopup()
                        "harpa_manager" -> {
                            val hmIntent = HarpaManagerActivity.createIntent(
                                this,
                                initialPath = "",
                                highlightPath = "",
                                resumeLast = true
                            ).apply {
                                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                            }
                            startActivity(hmIntent)
                        }
                        "quick_notes" -> startActivity(Intent(this, QuickNotesActivity::class.java))
                        "harpa_viewer" -> openLastFileInHarpaViewer()
                        "act_wifi" -> handleQuickSystemToggle("wifi")
                        "act_bt" -> handleQuickSystemToggle("bluetooth")
                        "act_location" -> handleQuickSystemToggle("location")
                        "act_text_mode" -> {
                            lifecycleScope.launch {
                                val next = !currentSettings.ultraMinimalMode
                                preferences.updateSettings { it.copy(ultraMinimalMode = next) }
                                Toast.makeText(
                                    this@MainActivity,
                                    if (next) "Mode Teks Ultra-Minimalis aktif" else "Mode ikon aktif",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        "act_focus_mode" -> {
                            lifecycleScope.launch {
                                val next = !currentSettings.focusMode
                                preferences.updateSettings { it.copy(focusMode = next) }
                                Toast.makeText(
                                    this@MainActivity,
                                    if (next) "Mode Fokus aktif" else "Mode Fokus mati",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        "act_lock_layout" -> {
                            lifecycleScope.launch {
                                val next = !currentSettings.lockLayout
                                preferences.updateSettings { it.copy(lockLayout = next) }
                                Toast.makeText(
                                    this@MainActivity,
                                    if (next) "Tata letak dikunci" else "Tata letak dibuka",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        else -> {
                            if (wedge.id.startsWith("nova_")) {
                                novaActionManager.execute(wedge.id.removePrefix("nova_"))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openLastFileInHarpaViewer() {
        val last = com.harissabtulibur.harpalauncher.player.LastOpenedFileStore.load(this)
        if (last == null) {
            Toast.makeText(this, "Belum ada file yang dibuka sebelumnya.", Toast.LENGTH_SHORT).show()
            return
        }
        FileActionsHelper.openFile(
            this,
            last,
            com.harissabtulibur.harpalauncher.player.HarpaVidPlayActivity.SOURCE_VIEWER
        )
    }

    private fun returnToHomeRadialHud() {
        currentHudLevel = "home"
        val accent = AccentColorHelper.getColorInt(currentSettings.accentColor)
        binding.radialHudView.setHudAppearance(
            currentSettings.hudSizePercent,
            currentSettings.hudColorMode,
            accent
        )
        binding.radialHudView.setThemeOutlineColor(accent)
        binding.radialHudView.enableNestedHold = true
        binding.radialHudView.allowCenterHoldBack = false
        binding.radialHudView.resetToHomeWedges()
        syncHudSliderValues()
        binding.hudSlidersCard.bringToFront()
        binding.hudSlidersCard.visibility = View.VISIBLE
        binding.radialHudView.visibility = View.VISIBLE
        isRadialHudOpen = true
        hudPointerLockActive = true
    }

    private fun openQuickActionsRadialHud() {
        // HUD Action: strictly 7 items (WiFi, Bluetooth, Lokasi, Mode Teks, Fokus, Kunci Home, System)
        val actionWedges = listOf(
            RadialHudView.HudWedge("act_wifi", "WiFi", if (isWifiCurrentlyOn()) "Status: ON" else "Status: OFF", Color.parseColor("#38BDF8")),
            RadialHudView.HudWedge("act_bt", "Bluetooth", if (isBluetoothCurrentlyOn()) "Status: ON" else "Status: OFF", Color.parseColor("#60A5FA")),
            RadialHudView.HudWedge("act_location", "Lokasi", if (isLocationCurrentlyOn()) "Status: ON" else "Status: OFF", Color.parseColor("#34D399")),
            RadialHudView.HudWedge("act_text_mode", if (currentSettings.ultraMinimalMode) "Teks: ON" else "Mode Teks", "Teks Minimalis", Color.parseColor("#A78BFA")),
            RadialHudView.HudWedge("act_focus_mode", if (currentSettings.focusMode) "Fokus: ON" else "Fokus", "Mode Fokus", Color.parseColor("#2DD4BF")),
            RadialHudView.HudWedge("act_lock_layout", if (currentSettings.lockLayout) "Kunci: ON" else "Kunci Home", "Kunci Layout", Color.parseColor("#FBBF24")),
            RadialHudView.HudWedge("hud_system", "System", "Tahan 0.7d → Sistem", Color.parseColor("#FB923C"))
        )
        currentHudLevel = "actions"
        val accent = AccentColorHelper.getColorInt(currentSettings.accentColor)
        binding.radialHudView.setHudAppearance(
            currentSettings.hudSizePercent.coerceIn(80, 120),
            currentSettings.hudColorMode,
            accent
        )
        binding.radialHudView.setThemeOutlineColor(accent)
        binding.radialHudView.enableNestedHold = true
        binding.radialHudView.allowCenterHoldBack = true
        binding.radialHudView.setCustomWedges(actionWedges, "ACTIONS", "Tahan tengah: Home")
        binding.radialHudView.setOpenedByLongPress(true)
        binding.hudSlidersCard.visibility = View.GONE
        binding.radialHudView.bringToFront()
        binding.radialHudView.visibility = View.VISIBLE
        isRadialHudOpen = true
        hudPointerLockActive = true
    }

    private fun openSystemActionsRadialHud() {
        // HUD System: strictly 8 items (Notif, Kamera, Senter, Recent, SS, Lock Screen, NFC, Orientasi)
        val systemWedges = listOf(
            RadialHudView.HudWedge("nova_expand_notifications", "Notif", "Panel Notif", Color.parseColor("#818CF8")),
            RadialHudView.HudWedge("nova_open_camera", "Kamera", "Buka Kamera", Color.parseColor("#4ADE80")),
            RadialHudView.HudWedge("nova_toggle_flashlight", "Senter", "Torch LED", Color.parseColor("#FDE047")),
            RadialHudView.HudWedge("nova_recent_apps", "Recent", "Aplikasi Baru", Color.parseColor("#FB923C")),
            RadialHudView.HudWedge("nova_screenshot", "SS", "Screenshot", Color.parseColor("#F472B6")),
            RadialHudView.HudWedge("nova_lock_screen", "Lock Screen", "Kunci Layar", Color.parseColor("#F87171")),
            RadialHudView.HudWedge("nova_nfc_settings", "NFC", "Setelan NFC", Color.parseColor("#2DD4BF")),
            RadialHudView.HudWedge("nova_toggle_rotation", "Orientasi", "Rotasi Layar", Color.parseColor("#38BDF8"))
        )
        currentHudLevel = "system"
        val accent = AccentColorHelper.getColorInt(currentSettings.accentColor)
        binding.radialHudView.setHudAppearance(
            currentSettings.hudSizePercent.coerceIn(80, 120),
            currentSettings.hudColorMode,
            accent
        )
        binding.radialHudView.setThemeOutlineColor(accent)
        binding.radialHudView.enableNestedHold = true
        binding.radialHudView.allowCenterHoldBack = true
        binding.radialHudView.setCustomWedges(systemWedges, "SYSTEM", "Tahan tengah: Home")
        binding.radialHudView.setOpenedByLongPress(true)
        binding.hudSlidersCard.visibility = View.GONE
        binding.radialHudView.bringToFront()
        binding.radialHudView.visibility = View.VISIBLE
        isRadialHudOpen = true
        hudPointerLockActive = true
    }

    private fun setupHudSliders() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        binding.hudVolumeSeek.max = maxVol

        binding.hudBrightnessSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val pct = (10 + progress).coerceIn(10, 100)
                binding.hudBrightnessLabel.text = "Kecerahan: $pct%"
                if (fromUser) {
                    val lp = window.attributes
                    lp.screenBrightness = pct / 100f
                    window.attributes = lp
                    if (Settings.System.canWrite(this@MainActivity)) {
                        runCatching {
                            Settings.System.putInt(
                                contentResolver,
                                Settings.System.SCREEN_BRIGHTNESS,
                                (pct * 255 / 100).coerceIn(15, 255)
                            )
                        }
                    }
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        binding.hudVolumeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val mv = binding.hudVolumeSeek.max.coerceAtLeast(1)
                binding.hudVolumeLabel.text = "Volume Media: ${(progress * 100) / mv}%"
                if (fromUser) {
                    runCatching {
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
                    }
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        binding.hudToggleWifi.setOnClickListener {
            handleQuickSystemToggle("wifi")
        }
        binding.hudToggleBluetooth.setOnClickListener {
            handleQuickSystemToggle("bluetooth")
        }
        binding.hudToggleLocation.setOnClickListener {
            handleQuickSystemToggle("location")
        }
    }

    private fun isWifiCurrentlyOn(): Boolean = runCatching {
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wm?.isWifiEnabled == true
    }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    private fun isBluetoothCurrentlyOn(): Boolean = runCatching {
        val bm = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bm?.adapter?.isEnabled == true
    }.getOrDefault(false)

    private fun isLocationCurrentlyOn(): Boolean = runCatching {
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true ||
            lm?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
    }.getOrDefault(false)

    private fun styleQuickToggleChip(view: TextView, label: String, active: Boolean) {
        val accent = AccentColorHelper.getColorInt(currentSettings.accentColor)
        view.text = "$label ${if (active) "ON" else "OFF"}"
        view.setTextColor(if (active) Color.WHITE else Color.parseColor("#CBD5E1"))
        view.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(if (active) AccentColorHelper.getAlphaColor(currentSettings.accentColor, 210) else Color.parseColor("#331E293B"))
            val outline = ThemeManager.getOutlineColor(ThemeManager.getThemeColor(this@MainActivity), 210)
            setStroke(dp(1).coerceAtLeast(1), if (active) accent else outline)
        }
    }

    private fun syncHudQuickToggleStates() {
        styleQuickToggleChip(binding.hudToggleWifi, "WiFi", isWifiCurrentlyOn())
        styleQuickToggleChip(binding.hudToggleBluetooth, "BT", isBluetoothCurrentlyOn())
        styleQuickToggleChip(binding.hudToggleLocation, "Lokasi", isLocationCurrentlyOn())
    }

    private fun showDeviceAdminRequiredDialog() {
        val adminComponent = ComponentName(this, com.harissabtulibur.harpalauncher.system.LauncherDeviceAdminReceiver::class.java)
        AlertDialog.Builder(this)
            .setTitle("Device Admin Belum Diizinkan")
            .setMessage("Fitur toggle cepat WiFi, Bluetooth, dan Lokasi memerlukan izin Device Admin. Silakan aktifkan terlebih dahulu.")
            .setPositiveButton("Izinkan Sekarang") { _, _ ->
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                    putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Aktifkan izin Device Admin Harpa Launcher untuk mengakses toggle cepat WiFi, Bluetooth, Lokasi, dan Lock Screen."
                    )
                }
                runCatching { startActivity(intent) }.onFailure {
                    runCatching { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                }
            }
            .setNegativeButton("Nanti", null)
            .show()
    }

    private fun handleQuickSystemToggle(type: String) {
        if (!PermissionHelper.hasDeviceAdmin(this)) {
            showDeviceAdminRequiredDialog()
            return
        }
        when (type) {
            "wifi" -> novaActionManager.execute("toggle_wifi")
            "bluetooth" -> novaActionManager.execute("toggle_bluetooth")
            "location" -> novaActionManager.execute("toggle_location")
        }
        binding.rootLauncher.postDelayed({ syncHudQuickToggleStates() }, 350L)
    }

    private fun syncHudSliderValues() {
        val currentWinBrightness = window.attributes.screenBrightness
        val initialBrightPct = if (currentWinBrightness in 0.05f..1f) {
            (currentWinBrightness * 100f).toInt()
        } else {
            runCatching {
                (Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) * 100 / 255)
            }.getOrDefault(75)
        }.coerceIn(10, 100)
        binding.hudBrightnessSeek.progress = initialBrightPct - 10
        binding.hudBrightnessLabel.text = "Kecerahan: $initialBrightPct%"

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
        binding.hudVolumeSeek.max = maxVol
        binding.hudVolumeSeek.progress = curVol
        binding.hudVolumeLabel.text = "Volume Media: ${(curVol * 100) / maxVol}%"
        syncHudQuickToggleStates()
    }

    private fun positionHudSlidersCard(hudCenterY: Float, outerRadius: Float) {
        if (!isRadialHudOpen || hudActionTargetApp != null || hudActionTargetFile != null || currentHudLevel != "home") {
            binding.hudSlidersCard.visibility = View.GONE
            return
        }
        val card = binding.hudSlidersCard
        card.visibility = View.VISIBLE
        card.post {
            val parentHeight = binding.rootLauncher.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
            val cardHeight = card.height.takeIf { it > 0 } ?: dp(156)
            val gap = dp(18).toFloat()
            val showAbove = hudCenterY >= parentHeight / 2f
            val targetY = if (showAbove) {
                (hudCenterY - outerRadius - cardHeight - gap).coerceAtLeast(dp(36).toFloat())
            } else {
                (hudCenterY + outerRadius + gap).coerceAtMost((parentHeight - cardHeight - dp(24)).toFloat())
            }
            card.y = targetY
        }
    }

    private fun openRadialHud(rawX: Float = -1f, rawY: Float = -1f) {
        if (isRadialHudOpen || isDraggingClock || isClockEditMode) return
        if (rawX >= 0f && rawY >= 0f && isTouchInsideClockArea(rawX, rawY)) return
        if (activeFloatingFolderId != null) closeFloatingFolder()
        currentHudLevel = "home"
        hudActionTargetApp = null
        hudActionTargetFile = null
        hudActionTargetFromDock = false
        hudActionTargetFromHome = false
        isInteractingWithHudSliders = false
        binding.radialHudView.enableNestedHold = true
        binding.radialHudView.allowCenterHoldBack = false
        binding.radialHudView.setHudAppearance(
            currentSettings.hudSizePercent,
            currentSettings.hudColorMode,
            AccentColorHelper.getColorInt(currentSettings.accentColor)
        )
        binding.radialHudView.resetToHomeWedges()
        binding.radialHudView.setOpenedByLongPress(rawX >= 0f && rawY >= 0f)
        isRadialHudOpen = true
        hudPointerLockActive = true
        syncHudSliderValues()
        if (rawX >= 0f && rawY >= 0f) {
            val loc = IntArray(2)
            binding.radialHudView.getLocationOnScreen(loc)
            binding.radialHudView.setAnchorPoint(rawX - loc[0], rawY - loc[1])
        } else {
            binding.radialHudView.setAnchorPoint(-1f, -1f)
        }
        binding.radialHudView.bringToFront()
        binding.radialHudView.alpha = 1f
        binding.radialHudView.visibility = View.VISIBLE
        binding.hudSlidersCard.bringToFront()
        binding.hudSlidersCard.visibility = View.VISIBLE
    }

    private fun closeRadialHud() {
        isRadialHudOpen = false
        currentHudLevel = "home"
        hudPointerLockActive = false
        isInteractingWithHudSliders = false
        hudActionTargetApp = null
        hudActionTargetFile = null
        hudActionTargetFromDock = false
        hudActionTargetFromHome = false
        binding.radialHudView.cancelHoldTimer()
        binding.radialHudView.enableNestedHold = false
        binding.radialHudView.allowCenterHoldBack = false
        binding.radialHudView.visibility = View.GONE
        binding.hudSlidersCard.visibility = View.GONE
    }

    private fun switchDrawerTab(tab: String) {
        activeDrawerTab = tab
        val drawer = binding.drawerLayout
        val isApps = tab == "apps"
        drawer.drawerAppsContainer.visibility = if (isApps) View.VISIBLE else View.GONE
        drawer.drawerWidgetsRecyclerView.visibility = if (tab == "widgets") View.VISIBLE else View.GONE

        drawer.tabApps.alpha = if (isApps) 1f else 0.6f
        drawer.tabWidgets.alpha = if (tab == "widgets") 1f else 0.6f
        drawer.tabSearch.alpha = if (tab == "search") 1f else 0.6f

        if (tab == "widgets" && allWidgets.isEmpty()) {
            lifecycleScope.launch {
                allWidgets = runCatching { appRepository.loadAvailableWidgets() }.getOrDefault(emptyList())
                widgetsAdapter.submitList(allWidgets)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupGestures() {
        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null || isDrawerOpen || isSearchOpen || isRadialHudOpen) return false
                val diffY = e2.y - e1.y
                val diffX = e2.x - e1.x
                val absY = kotlin.math.abs(diffY)
                val absX = kotlin.math.abs(diffX)
                if (absY > absX * 1.15f && (absY > dp(52) || kotlin.math.abs(velocityY) > 600f)) {
                    if (diffY < 0) {
                        executeGestureAction(currentSettings.gestureSwipeUp)
                    } else {
                        executeGestureAction(currentSettings.gestureSwipeDown)
                    }
                    return true
                }
                return false
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!isDrawerOpen && !isSearchOpen && !isRadialHudOpen) {
                    executeGestureAction(currentSettings.gestureDoubleTap)
                    return true
                }
                return false
            }

            override fun onLongPress(e: MotionEvent) {
                if (!isDrawerOpen && !isSearchOpen && !isRadialHudOpen && !isDraggingClock) {
                    if (!isTouchInsideView(binding.homeSearchBar, e.rawX, e.rawY) &&
                        !isTouchInsideClockArea(e.rawX, e.rawY) &&
                        !isTouchInsideView(binding.dockContainer, e.rawX, e.rawY) &&
                        !isTouchInsideView(binding.desktopViewPager, e.rawX, e.rawY)
                    ) {
                        binding.root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        openRadialHud(e.rawX, e.rawY)
                    }
                }
            }
        })

        scaleGestureDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScaleEnd(detector: ScaleGestureDetector) {
                    if (detector.scaleFactor < 0.85f && !isDrawerOpen && !isSearchOpen && !isRadialHudOpen) {
                        executeGestureAction(currentSettings.gesturePinch)
                    }
                }
            }
        )

        binding.desktopTouchOverlay.setOnLongClickListener {
            if (!isDrawerOpen && !isSearchOpen && !isRadialHudOpen && !isDraggingClock &&
                !isTouchInsideClockArea(lastTouchRawX, lastTouchRawY)
            ) {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                openRadialHud(lastTouchRawX, lastTouchRawY)
                true
            } else {
                false
            }
        }
    }

    private fun isTouchInsideClockArea(rawX: Float, rawY: Float): Boolean {
        val v = binding.homeClockContainer
        if (v.visibility != View.VISIBLE) return false
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        // Include full layout margin & extra generous padding around clock + date so hold never opens HUD
        val marginX = dp(16)
        val marginY = dp(12)
        return rawX >= loc[0] - marginX && rawX <= loc[0] + v.width + marginX &&
            rawY >= loc[1] - marginY && rawY <= loc[1] + v.height + marginY
    }

    private fun isTouchInsideView(view: View, rawX: Float, rawY: Float): Boolean {
        if (view.visibility != View.VISIBLE) return false
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return rawX >= loc[0] && rawX <= loc[0] + view.width &&
            rawY >= loc[1] && rawY <= loc[1] + view.height
    }

    private fun executeGestureAction(action: String) {
        when (action) {
            "app_drawer" -> openDrawer()
            "search" -> openUnifiedSearch()
            "notifications" -> novaActionManager.execute("expand_notifications")
            "lock_screen" -> novaActionManager.execute("lock_screen")
            "overview" -> openRadialHud()
            "nothing" -> Unit
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    isRadialHudOpen -> closeRadialHud()
                    activeFloatingFolderId != null -> closeFloatingFolder()
                    isSearchOpen -> closeUnifiedSearch()
                    isDrawerOpen -> closeDrawer()
                    else -> {
                        if (binding.desktopViewPager.currentItem != 0) {
                            binding.desktopViewPager.setCurrentItem(0, true)
                        }
                    }
                }
            }
        })
    }

    private fun observeHomeViewModel() {
        lifecycleScope.launch {
            homeViewModel.state.collectLatest { state ->
                allInstalledApps = state.apps
                val effectiveMinimal = state.ultraMinimalMode
                val effectiveAccent = state.accentColor
                if (state.pages.isNotEmpty()) {
                    desktopAdapter.updateData(
                        pages = state.pages,
                        columns = currentSettings.desktopColumns,
                        rows = currentSettings.desktopRows,
                        iconSizePercent = currentSettings.iconSize,
                        showLabels = currentSettings.showLabels,
                        snapToGrid = currentSettings.snapToGrid,
                        widgetsByPage = state.widgetsByPage,
                        showAddPage = state.pageCount < 8 && !currentSettings.lockLayout,
                        lockLayout = currentSettings.lockLayout,
                        ultraMinimalMode = effectiveMinimal,
                        accentColor = effectiveAccent,
                        themeColor = ThemeManager.getThemeColor(this@MainActivity)
                    )
                    renderPageIndicators(binding.desktopViewPager.currentItem, state.pages.size)
                }
                val dockLp = binding.dockContainer.layoutParams
                val targetDockH = dp(if (effectiveMinimal) 82 else 72)
                if (dockLp != null && dockLp.height != targetDockH) {
                    dockLp.height = targetDockH
                    binding.dockContainer.layoutParams = dockLp
                }
                dockAdapter.updateData(
                    apps = state.dockApps,
                    iconSizePercent = currentSettings.iconSize,
                    maxVisible = LauncherPreferences.MAX_DOCK_ICONS,
                    showAddSlot = state.dockApps.size < LauncherPreferences.MAX_DOCK_ICONS,
                    ultraMinimalMode = effectiveMinimal,
                    accentColor = effectiveAccent,
                    textModeFontSizeSp = currentSettings.textModeFontSizeSp
                )
                searchAdapter.updateConfig(
                    ultraMinimalMode = effectiveMinimal,
                    accentColor = effectiveAccent
                )
                pushBadgesToAdapters()
                filterDrawerApps(binding.drawerLayout.drawerSearchInput.text?.toString().orEmpty())

                if (!hasAttemptedDefaultDockSeed && state.builtWithRealSettings && state.apps.isNotEmpty()) {
                    hasAttemptedDefaultDockSeed = true
                    seedDefaultDockIfNeeded(state.apps)
                }

                if (pendingColdStartLoading && !state.isLoadingApps && state.builtWithRealSettings && state.apps.isNotEmpty()) {
                    clockSyncHandler.removeCallbacks(coldStartLoaderFallback)
                    pendingColdStartLoading = false
                    if (!pendingModeTextLoading) {
                        binding.rootLauncher.post { hideLoadingPopup() }
                    }
                }

                if (pendingModeTextLoading) {
                    val modeMatched = pendingModeTextTarget == null || state.ultraMinimalMode == pendingModeTextTarget
                    val accentMatched = pendingAccentTarget == null || state.accentColor == pendingAccentTarget
                    val iconsReady = !state.isLoadingApps && (state.ultraMinimalMode || state.loadedWithIcons)
                    if (modeMatched && accentMatched && iconsReady) {
                        clockSyncHandler.removeCallbacks(modeTextLoaderFallback)
                        pendingModeTextLoading = false
                        pendingModeTextTarget = null
                        pendingAccentTarget = null
                        binding.rootLauncher.post { hideLoadingPopup() }
                    }
                }
            }
        }
    }

    private fun seedDefaultDockIfNeeded(installedApps: List<AppInfo>) {
        lifecycleScope.launch {
            val alreadySeeded = runCatching { preferences.isDefaultDockSeeded() }.getOrDefault(true)
            if (alreadySeeded) return@launch
            if (currentSettings.dockApps.isNotEmpty()) {
                runCatching { preferences.markDefaultDockSeeded() }
                return@launch
            }
            val defaults = withContext(Dispatchers.IO) {
                resolveDefaultDockPackages(installedApps)
            }
            runCatching { preferences.markDefaultDockSeeded(defaults) }
        }
    }

    private fun resolveDefaultDockPackages(installedApps: List<AppInfo>): List<String> {
        val byPkg = installedApps.associateBy { it.packageName }
        val result = mutableListOf<String>()

        fun pickFirstInstalled(candidates: List<String>, labelPredicate: (String) -> Boolean): String? {
            candidates.firstOrNull { it in byPkg && it !in result }?.let { return it }
            return installedApps.firstOrNull { app ->
                app.packageName !in result && labelPredicate(app.label.lowercase(Locale.ROOT))
            }?.packageName
        }

        fun resolveIntentPackage(intent: Intent): String? {
            return runCatching {
                packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                    ?.activityInfo?.packageName
                    ?.takeIf { it in byPkg && it !in result }
            }.getOrNull()
        }

        // 1. WhatsApp
        pickFirstInstalled(
            listOf("com.whatsapp", "com.whatsapp.w4b")
        ) { it.contains("whatsapp") }?.let { result.add(it) }

        // 2. Chrome
        pickFirstInstalled(
            listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev")
        ) { it == "chrome" || it == "google chrome" }?.let { result.add(it) }

        // 3. Camera
        (resolveIntentPackage(Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            ?: pickFirstInstalled(
                listOf(
                    "com.google.android.GoogleCamera",
                    "com.android.camera2",
                    "com.android.camera",
                    "com.sec.android.app.camera",
                    "com.oppo.camera",
                    "com.oplus.camera",
                    "com.vivo.camera",
                    "com.huawei.camera",
                    "com.transsion.camera",
                    "com.asus.camera"
                )
            ) { it == "camera" || it == "kamera" })?.let { result.add(it) }

        // 4. System Settings
        (pickFirstInstalled(
            listOf("com.android.settings")
        ) { it == "settings" || it == "setelan" || it == "pengaturan" }
            ?: resolveIntentPackage(Intent(Settings.ACTION_SETTINGS)))?.let { result.add(it) }

        // 5. YouTube
        pickFirstInstalled(
            listOf("com.google.android.youtube", "app.revanced.android.youtube")
        ) { it == "youtube" }?.let { result.add(it) }

        // 6. Telepon (Phone)
        (resolveIntentPackage(Intent(Intent.ACTION_DIAL))
            ?: pickFirstInstalled(
                listOf(
                    "com.google.android.dialer",
                    "com.samsung.android.dialer",
                    "com.android.dialer",
                    "com.oppo.dialer",
                    "com.oplus.dialer",
                    "com.vivo.dialer",
                    "com.sh.smart.caller",
                    "com.miui.contacts",
                    "com.android.contacts"
                )
            ) { it == "telepon" || it == "phone" })?.let { result.add(it) }

        return result.distinct().take(LauncherPreferences.MAX_DOCK_ICONS)
    }

    private fun observeSettings() {
        lifecycleScope.launch {
            preferences.settingsFlow.collectLatest { settings ->
                val isFirstEmission = !hasLoadedSettings
                hasLoadedSettings = true
                HarpaManagerPrefs.saveLauncherAccent(this@MainActivity, settings.accentColor)
                val themeChanged = lastLoadedIconTheme != settings.iconTheme
                val modeTextChanged = !isFirstEmission && currentSettings.ultraMinimalMode != settings.ultraMinimalMode
                val accentChanged = !isFirstEmission && currentSettings.accentColor != settings.accentColor
                val needsFullAppReload = isFirstEmission ||
                    allInstalledApps.isEmpty() ||
                    themeChanged ||
                    modeTextChanged ||
                    currentSettings.hiddenApps != settings.hiddenApps
                val needsDesktopRebuild = needsFullAppReload ||
                    accentChanged ||
                    currentSettings.textModeFontSizeSp != settings.textModeFontSizeSp ||
                    currentSettings.drawerTextSizeSp != settings.drawerTextSizeSp ||
                    currentSettings.drawerSliderAnimSizeSp != settings.drawerSliderAnimSizeSp ||
                    currentSettings.drawerTransparencyPercent != settings.drawerTransparencyPercent ||
                    currentSettings.folderTransparencyPercent != settings.folderTransparencyPercent ||
                    currentSettings.desktopGrid != settings.desktopGrid ||
                    currentSettings.iconSize != settings.iconSize ||
                    currentSettings.showLabels != settings.showLabels ||
                    currentSettings.snapToGrid != settings.snapToGrid ||
                    currentSettings.homeApps != settings.homeApps ||
                    currentSettings.homePlacements != settings.homePlacements ||
                    currentSettings.homePageCount != settings.homePageCount ||
                    currentSettings.placedWidgets != settings.placedWidgets ||
                    currentSettings.pinnedActivities != settings.pinnedActivities ||
                    currentSettings.folders != settings.folders ||
                    currentSettings.dockApps != settings.dockApps

                currentSettings = settings
                val activeThemeColor = ThemeManager.getThemeColor(this@MainActivity)
                binding.radialHudView.setHudAppearance(
                    settings.hudSizePercent,
                    settings.hudColorMode,
                    AccentColorHelper.getColorInt(settings.accentColor)
                )
                binding.radialHudView.setThemeOutlineColor(
                    ThemeManager.getOutlineColor(activeThemeColor, 220)
                )
                applyThemeMode(settings.darkMode)
                applyLauncherAppearance(settings)
                applyThemeToMainUi(activeThemeColor)
                pushBadgesToAdapters()

                if (modeTextChanged || accentChanged) {
                    pendingModeTextLoading = true
                    pendingModeTextTarget = settings.ultraMinimalMode
                    pendingAccentTarget = settings.accentColor
                    val loadTitle = when {
                        modeTextChanged && settings.ultraMinimalMode -> "Mengaktifkan Mode Teks"
                        modeTextChanged -> "Mengaktifkan Mode Normal"
                        else -> "Menerapkan Warna Aksen"
                    }
                    val loadMsg = when {
                        modeTextChanged && settings.ultraMinimalMode -> "Mengubah ikon ke rounded square & list teks hemat RAM..."
                        modeTextChanged -> "Memuat ulang ikon aplikasi asli..."
                        else -> "Memperbarui warna monogram & aksen..."
                    }
                    showLoadingPopup(loadTitle, loadMsg)
                    clockSyncHandler.removeCallbacks(modeTextLoaderFallback)
                    clockSyncHandler.postDelayed(modeTextLoaderFallback, 4000L)
                }

                if (needsFullAppReload) {
                    if (allInstalledApps.isEmpty() && homeViewModel.cachedApps.isEmpty() && !modeTextChanged && !accentChanged) {
                        showColdStartLoadingPopupIfNeeded()
                    }
                    lastLoadedIconTheme = settings.iconTheme
                    homeViewModel.loadAppsIfNeeded(
                        settings,
                        force = themeChanged || modeTextChanged || allInstalledApps.isEmpty()
                    )
                } else if (needsDesktopRebuild) {
                    homeViewModel.rebuildHomeState(settings)
                } else {
                    filterDrawerApps(binding.drawerLayout.drawerSearchInput.text?.toString().orEmpty())
                }
            }
        }
    }

    private fun observeTelemetryAndNotifications() {
        lifecycleScope.launch {
            telemetryMonitor.state.collectLatest { snap ->
                val chargingSuffix = if (snap.isCharging) " ⚡" else ""
                binding.statusBatteryText.text = "${snap.batteryPercent}%$chargingSuffix"
                binding.statusNetSpeed.text = snap.speedLabel
            }
        }
        lifecycleScope.launch {
            LauncherNotificationListenerService.activePackages.collectLatest { pkgs ->
                val container = binding.statusNotifIconsContainer
                container.removeAllViews()
                pkgs.take(5).forEach { pkg ->
                    val iconDrawable = runCatching {
                        IconShapeHelper.getCachedOrLoad(this@MainActivity, currentSettings.iconTheme, "sb:$pkg") {
                            packageManager.getApplicationIcon(pkg)
                        }
                    }.getOrNull()
                    if (iconDrawable != null) {
                        val iv = ImageView(this@MainActivity).apply {
                            val size = dp(14)
                            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                                marginEnd = dp(4)
                            }
                            setImageDrawable(iconDrawable)
                        }
                        container.addView(iv)
                    }
                }
            }
        }
        lifecycleScope.launch {
            LauncherNotificationListenerService.unreadCounts.collectLatest { counts ->
                latestUnreadBadges = counts
                pushBadgesToAdapters()
            }
        }
    }

    private fun pushBadgesToAdapters() {
        val enabled = currentSettings.notificationBadgesEnabled
        desktopAdapter.updateBadges(latestUnreadBadges, enabled)
        dockAdapter.updateBadges(latestUnreadBadges, enabled)
        drawerAdapter.updateBadges(latestUnreadBadges, enabled)
    }

    private fun observeThemeColor() {
        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest { colorId ->
                applyThemeToMainUi(colorId)
            }
        }
    }

    private fun applyThemeToMainUi(colorId: String) {
        val palette = ThemeManager.getPalette(colorId)
        val iconTint = android.content.res.ColorStateList.valueOf(palette.iconTint)
        val outlineColor = ThemeManager.getOutlineColor(colorId, 220)
        val density = resources.displayMetrics.density

        // 5d. Ikon-ikon di dalam Search Bar (Home, Overlay Search, Drawer Search)
        binding.homeSearchIcon.imageTintList = iconTint
        binding.homeFilesButton.imageTintList = iconTint
        binding.homeSettingsButton.imageTintList = iconTint
        binding.searchOverlay.searchBackButton.imageTintList = iconTint
        binding.searchOverlay.searchClearButton.imageTintList = iconTint
        binding.drawerLayout.drawerSearchIcon.imageTintList = iconTint
        // 5e. Ikon Panduan / Guide di Search Bar
        binding.searchOverlay.searchHelpButton.imageTintList = iconTint
        binding.searchOverlay.searchProgressBar.indeterminateTintList =
            android.content.res.ColorStateList.valueOf(palette.primary)

        // 5c. Outline HUD (Radial HUD, slider card, toggle buttons, floating folder, widget cards)
        binding.radialHudView.setThemeOutlineColor(outlineColor)
        binding.hudSlidersCard.background = ThemeManager.makeOutlinedDrawable(
            fillColor = Color.argb(232, 15, 23, 42),
            borderColor = outlineColor,
            cornerDp = 16f,
            strokeDp = 1.5f,
            density = density
        )
        if (isRadialHudOpen) {
            syncHudQuickToggleStates()
        }
        binding.homeSearchBar.background = ThemeManager.makeOutlinedDrawable(
            fillColor = if (currentSettings.searchBarStyle == "pixel") Color.parseColor("#E61E293B") else Color.parseColor("#D90F172A"),
            borderColor = ThemeManager.getOutlineColor(colorId, 175),
            cornerDp = 24f,
            strokeDp = 1.25f,
            density = density
        )
        binding.drawerLayout.drawerSearchContainer.background = ThemeManager.makeOutlinedDrawable(
            fillColor = Color.parseColor("#D91E293B"),
            borderColor = ThemeManager.getOutlineColor(colorId, 175),
            cornerDp = 24f,
            strokeDp = 1.25f,
            density = density
        )
        binding.searchOverlay.searchBarContainer.background = ThemeManager.makeOutlinedDrawable(
            fillColor = Color.parseColor("#E61E293B"),
            borderColor = ThemeManager.getOutlineColor(colorId, 185),
            cornerDp = 24f,
            strokeDp = 1.25f,
            density = density
        )
        styleSearchFilterChips(colorId)
        searchAdapter.updateThemeColor(colorId)
        applyFloatingFolderAppearance(currentSettings, colorId)
        desktopAdapter.updateThemeColor(colorId)
    }

    private fun styleSearchFilterChips(colorId: String) {
        val palette = ThemeManager.getPalette(colorId)
        val strokeColor = ThemeManager.getOutlineColor(colorId, 165)
        val checkedBg = palette.primary
        val uncheckedBg = Color.parseColor("#CC1E293B")
        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf()
        )
        val bgColors = ColorStateList(states, intArrayOf(checkedBg, uncheckedBg))
        val strokeColors = ColorStateList(states, intArrayOf(checkedBg, strokeColor))
        val textColors = ColorStateList(states, intArrayOf(Color.WHITE, Color.parseColor("#E2E8F0")))

        val group = binding.searchOverlay.searchFilterChips
        for (i in 0 until group.childCount) {
            val chip = group.getChildAt(i) as? Chip ?: continue
            chip.chipBackgroundColor = bgColors
            chip.chipStrokeColor = strokeColors
            chip.chipStrokeWidth = resources.displayMetrics.density * 1f
            chip.setTextColor(textColors)
            chip.checkedIconTint = ColorStateList.valueOf(Color.WHITE)
        }
    }

    private fun observePackageChanges() {
        lifecycleScope.launch {
            PackageChangeReceiver.events.collectLatest { event ->
                when (event.type) {
                    PackageChangeReceiver.EventType.ADDED -> {
                        handleInstalledPackage(event.packageName)
                    }
                    PackageChangeReceiver.EventType.REMOVED -> {
                        if (!event.isReplacing) {
                            handleUninstalledPackage(event.packageName)
                        }
                    }
                    PackageChangeReceiver.EventType.CHANGED -> {
                        reloadApps()
                    }
                }
            }
        }
    }

    /**
     * Point 2: Hapus aplikasi dari App Drawer, semua Folder Homescreen (hapus folder jika kosong),
     * Dock, serta SharedPreferences/DataStore secara bersamaan tanpa meninggalkan ikon hantu.
     */
    private fun handleUninstalledPackage(packageName: String) {
        if (packageName.isBlank()) return
        // 1. Hapus langsung dari App Drawer adapter dengan notifyItemRemoved
        drawerAdapter.removeAppByPackage(packageName)

        // 2. Hapus dari floating folder yang sedang terbuka jika ada
        val openFolderId = activeFloatingFolderId
        if (openFolderId != null) {
            val openFolder = currentSettings.folders.find { it.id == openFolderId }
            if (openFolder != null && packageName in openFolder.packageNames) {
                val remainingInFolder = openFolder.packageNames.filterNot { it == packageName }
                if (remainingInFolder.isEmpty()) {
                    closeFloatingFolder()
                } else {
                    activeFloatingFolderAdapter?.removeAppByPackage(packageName)
                }
            }
        }

        // 3. Bersihkan daftar in-memory dan perbarui Home, Folder, Dock secara bersamaan
        allInstalledApps = allInstalledApps.filterNot { it.packageName == packageName }
        currentSettings = homeViewModel.removeAppImmediately(packageName, currentSettings)
        persistDrawerAppCache(allInstalledApps)

        // 4. Hapus langsung dari hasil Search Bar jika sedang terbuka atau tersimpan
        searchAdapter.removePackage(packageName)
        if (binding.searchOverlay.root.visibility == View.VISIBLE) {
            val q = binding.searchOverlay.searchInput.text?.toString().orEmpty()
            performUnifiedSearch(q, immediate = true)
        }

        // 5. Refresh index rel A–Z jika drawer menampilkan daftar tanpa filter
        val currentQuery = binding.drawerLayout.drawerSearchInput.text?.toString().orEmpty()
        renderDrawerIndexRail(
            drawerAdapter.currentList,
            currentQuery.isBlank() && currentSettings.drawerStyle != "horizontal"
        )

        // 6. Bersihkan seluruh data persisten (DataStore + folder_prefs, dock_prefs, hidden_apps)
        lifecycleScope.launch {
            preferences.removePackageEverywhere(packageName)
            activityRepository.removePackageIndex(packageName)
        }
    }

    /**
     * Point 3: Tambahkan aplikasi baru ter-install secara otomatis HANYA ke App Drawer
     * (terurut abjad, anti-duplikat, patuhi hiddenApps, simpan ke cache) tanpa menambah ke Home/Dock.
     */
    private fun handleInstalledPackage(packageName: String) {
        if (packageName.isBlank() || packageName == this.packageName) return
        // Anti-duplikat: cek berdasarkan packageName sebelum menambahkan
        if (allInstalledApps.any { it.packageName == packageName }) return

        lifecycleScope.launch {
            val newApp = appRepository.loadAppInfo(
                packageName = packageName,
                hiddenPackages = currentSettings.hiddenApps,
                homePackages = emptySet(),
                iconTheme = currentSettings.iconTheme,
                loadIcons = !currentSettings.ultraMinimalMode
            ) ?: return@launch

            // Cek ulang duplikat setelah IO selesai
            if (allInstalledApps.any { it.packageName == packageName }) return@launch

            // Tambahkan ke cache ViewModel / state internal
            homeViewModel.addAppImmediately(newApp, currentSettings)
            allInstalledApps = (allInstalledApps + newApp)
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase(Locale.ROOT) }
            persistDrawerAppCache(allInstalledApps)

            // Jika aplikasi termasuk hiddenApps, jangan tampilkan di App Drawer
            if (packageName !in currentSettings.hiddenApps) {
                val query = binding.drawerLayout.drawerSearchInput.text?.toString().orEmpty()
                val matchesQuery = query.isBlank() ||
                    newApp.label.contains(query, ignoreCase = true) ||
                    newApp.packageName.contains(query, ignoreCase = true)
                if (matchesQuery) {
                    drawerAdapter.insertAppSorted(newApp)
                    val effectiveStyle = if (currentSettings.ultraMinimalMode) "list" else currentSettings.drawerStyle
                    renderDrawerIndexRail(
                        drawerAdapter.currentList,
                        query.isBlank() && effectiveStyle != "horizontal"
                    )
                }
            }

            activityRepository.ensureIndexedInBackground(forceRefresh = true)
        }
    }

    private fun persistDrawerAppCache(apps: List<AppInfo>) {
        val pkgs = apps.map { it.packageName }.toSet()
        getSharedPreferences("harpa_app_cache", Context.MODE_PRIVATE)
            .edit()
            .putStringSet("cached_packages", pkgs)
            .putLong("updated_at", System.currentTimeMillis())
            .apply()
    }

    private fun requestUninstallWithResult(packageName: String) {
        pendingUninstallPackage = packageName
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$packageName")
            putExtra(Intent.EXTRA_RETURN_RESULT, true)
        }
        val launched = runCatching {
            uninstallLauncher.launch(intent)
            true
        }.getOrDefault(false)
        if (!launched) {
            pendingUninstallPackage = null
            appRepository.requestUninstall(packageName)
        }
    }

    private fun reloadApps() {
        homeViewModel.loadAppsIfNeeded(currentSettings, force = true)
    }

    private fun rebuildDesktopAndDock() {
        homeViewModel.rebuildHomeState(currentSettings)
    }

    private fun renderDrawerCategoryChips(visibleApps: List<AppInfo>) {
        val scroll = binding.drawerLayout.drawerCategoryScroll
        val chips = binding.drawerLayout.drawerCategoryChips
        if (!currentSettings.autoOrganizeFolders || currentSettings.ultraMinimalMode) {
            scroll.visibility = View.GONE
            activeDrawerCategory = "Semua"
            return
        }
        scroll.visibility = View.VISIBLE
        chips.removeAllViews()

        val counts = mutableMapOf<String, Int>()
        visibleApps.forEach { app ->
            val cat = AppCategoryHelper.resolveCategory(app.packageName, app.label, currentSettings.appCategoryOverrides)
            counts[cat] = (counts[cat] ?: 0) + 1
        }
        val categories = AppCategoryHelper.DEFAULT_CATEGORIES.filter { it == "Semua" || (counts[it] ?: 0) > 0 }
        if (activeDrawerCategory !in categories) activeDrawerCategory = "Semua"

        categories.forEach { cat ->
            val selected = cat == activeDrawerCategory
            val labelText = if (cat == "Semua") "Semua (${visibleApps.size})" else "$cat (${counts[cat] ?: 0})"
            val chip = TextView(this).apply {
                text = labelText
                textSize = 11.5f
                setTextColor(if (selected) Color.parseColor("#0B0F17") else Color.WHITE)
                setPadding(dp(11), dp(5), dp(11), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(if (selected) Color.parseColor("#38BDF8") else Color.parseColor("#33FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener {
                    activeDrawerCategory = cat
                    filterDrawerApps(binding.drawerLayout.drawerSearchInput.text?.toString().orEmpty())
                }
            }
            chips.addView(chip)
        }
    }

    private fun filterDrawerApps(query: String) {
        val visible = allInstalledApps
            .filterNot { it.packageName in currentSettings.hiddenApps }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
        renderDrawerCategoryChips(visible)

        val categoryFiltered = if (currentSettings.autoOrganizeFolders && !currentSettings.ultraMinimalMode && activeDrawerCategory != "Semua") {
            visible.filter {
                AppCategoryHelper.resolveCategory(it.packageName, it.label, currentSettings.appCategoryOverrides) == activeDrawerCategory
            }
        } else {
            visible
        }

        val filtered = if (query.isBlank()) {
            categoryFiltered
        } else {
            val q = query.trim().lowercase(Locale.ROOT)
            categoryFiltered
                .map { app ->
                    val labelScore = FuzzySearchHelper.fuzzyScore(q, app.label)
                    val pkgMatch = if (app.packageName.lowercase(Locale.ROOT).contains(q)) 60 else 0
                    app to maxOf(labelScore, pkgMatch)
                }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
                .map { it.first }
        }
        val effectiveStyle = if (currentSettings.ultraMinimalMode) "list" else currentSettings.drawerStyle
        drawerAdapter.updateConfig(
            style = effectiveStyle,
            iconSizePercent = currentSettings.iconSize,
            showLabels = currentSettings.showLabels,
            badgesEnabled = currentSettings.notificationBadgesEnabled && !currentSettings.focusMode,
            ultraMinimalMode = currentSettings.ultraMinimalMode,
            monogramGridMode = false,
            accentColor = currentSettings.accentColor,
            textModeFontSizeSp = currentSettings.textModeFontSizeSp,
            drawerTextSizeSp = currentSettings.drawerTextSizeSp
        )
        binding.drawerLayout.drawerAppsRecyclerView.setItemViewCacheSize(
            if (currentSettings.ultraMinimalMode) 28 else 14
        )
        if (lastDrawerStyle != effectiveStyle || lastDrawerGrid != currentSettings.drawerGrid) {
            lastDrawerStyle = effectiveStyle
            lastDrawerGrid = currentSettings.drawerGrid
            val layoutManager = when (effectiveStyle) {
                "list" -> LinearLayoutManager(this)
                "horizontal" -> GridLayoutManager(this, currentSettings.drawerGrid, GridLayoutManager.HORIZONTAL, false)
                else -> GridLayoutManager(this, currentSettings.drawerGrid)
            }
            binding.drawerLayout.drawerAppsRecyclerView.layoutManager = layoutManager
        }
        drawerAdapter.submitList(filtered)
        renderDrawerIndexRail(filtered, query.isBlank() && effectiveStyle != "horizontal")
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun renderDrawerIndexRail(apps: List<AppInfo>, visible: Boolean) {
        val rail = binding.drawerLayout.drawerIndexRail
        val bubble = binding.drawerLayout.drawerIndexBubble
        rail.removeAllViews()
        // Never show the separate floating bubble — Mode Text enlarges ONLY the active rail letter itself
        bubble.visibility = View.GONE
        bubble.alpha = 0f
        if (!visible || apps.isEmpty()) {
            rail.visibility = View.GONE
            return
        }
        val letterToIndex = linkedMapOf<String, Int>()
        apps.forEachIndexed { idx, app ->
            val letter = app.label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#"
            if (!letterToIndex.containsKey(letter)) {
                letterToIndex[letter] = idx
            }
        }
        val letters = letterToIndex.keys.toList()
        if (letters.isEmpty()) {
            rail.visibility = View.GONE
            return
        }
        val isTextMode = currentSettings.ultraMinimalMode
        val accentInt = AccentColorHelper.getColorInt(currentSettings.accentColor)
        val animTargetSp = currentSettings.drawerSliderAnimSizeSp.coerceIn(18, 100).toFloat()
        // Pada Mode Teks, selalu tampilkan indikator RoundedSquare + huruf terpilih dengan animasi zoom
        val useFloatingBubble = isTextMode || animTargetSp > 24f
        val bubbleSizeDp = if (isTextMode) {
            (animTargetSp * 1.9f).toInt().coerceIn(58, 96)
        } else {
            (animTargetSp * 1.6f).toInt().coerceIn(48, 84)
        }
        rail.layoutParams = rail.layoutParams?.apply {
            width = dp(if (isTextMode) 30 else 22)
        }
        val railViews = mutableListOf<TextView>()
        rail.visibility = View.VISIBLE
        letters.forEach { letter ->
            val tv = TextView(this).apply {
                text = letter
                textSize = if (isTextMode) 10f else 9f
                setTextColor(Color.parseColor("#CCFFFFFF"))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            }
            railViews.add(tv)
            rail.addView(tv)
        }

        fun scrollToLetter(letter: String) {
            val targetPos = letterToIndex[letter] ?: 0
            val lm = binding.drawerLayout.drawerAppsRecyclerView.layoutManager
            when (lm) {
                is GridLayoutManager -> lm.scrollToPositionWithOffset(targetPos, 0)
                is LinearLayoutManager -> lm.scrollToPositionWithOffset(targetPos, 0)
                else -> binding.drawerLayout.drawerAppsRecyclerView.scrollToPosition(targetPos)
            }
        }

        var lastLetter = ""
        rail.setOnTouchListener { v, event ->
            val h = v.height.coerceAtLeast(1)
            val idx = ((event.y / h) * letters.size).toInt().coerceIn(0, letters.lastIndex)
            val letter = letters[idx]
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    if (useFloatingBubble) {
                        val sizePx = dp(bubbleSizeDp)
                        val bubbleLp = bubble.layoutParams
                        if (bubbleLp != null && (bubbleLp.width != sizePx || bubbleLp.height != sizePx)) {
                            bubbleLp.width = sizePx
                            bubbleLp.height = sizePx
                            bubble.layoutParams = bubbleLp
                        }
                        bubble.gravity = Gravity.CENTER
                        bubble.text = letter
                        bubble.textSize = animTargetSp.coerceIn(22f, 44f)
                        bubble.setTextColor(Color.WHITE)
                        bubble.background = android.graphics.drawable.GradientDrawable().apply {
                            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                            cornerRadius = dp(18).toFloat()
                            setColor(Color.argb(238, Color.red(accentInt) / 3 + 12, Color.green(accentInt) / 3 + 12, Color.blue(accentInt) / 3 + 18))
                            setStroke(dp(2), accentInt)
                        }
                        val maxY = (binding.drawerLayout.drawerAppsContainer.height - sizePx).coerceAtLeast(0).toFloat()
                        bubble.translationY = (event.y - sizePx / 2f).coerceIn(0f, maxY)
                        if (bubble.visibility != View.VISIBLE || bubble.alpha < 1f) {
                            bubble.visibility = View.VISIBLE
                            bubble.scaleX = 0.65f
                            bubble.scaleY = 0.65f
                            bubble.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(120L).start()
                        } else if (letter != lastLetter) {
                            bubble.animate().scaleX(1.12f).scaleY(1.12f).setDuration(75L).withEndAction {
                                bubble.animate().scaleX(1f).scaleY(1f).setDuration(85L).start()
                            }.start()
                        }
                    }
                    if (letter != lastLetter) {
                        lastLetter = letter
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        railViews.forEachIndexed { rIdx, tv ->
                            val isActive = rIdx == idx
                            tv.setTextColor(if (isActive) accentInt else Color.parseColor("#CCFFFFFF"))
                            tv.setTypeface(null, if (isActive) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                            if (isTextMode) {
                                tv.animate()
                                    .scaleX(if (isActive) 1.38f else 1f)
                                    .scaleY(if (isActive) 1.38f else 1f)
                                    .setDuration(90L)
                                    .start()
                            } else if (!useFloatingBubble) {
                                val targetSp = if (isActive) animTargetSp else 9f
                                android.animation.ValueAnimator.ofFloat(
                                    tv.textSize / resources.displayMetrics.scaledDensity,
                                    targetSp
                                ).apply {
                                    duration = 120L
                                    addUpdateListener { anim ->
                                        tv.textSize = anim.animatedValue as Float
                                    }
                                    start()
                                }
                            }
                        }
                        scrollToLetter(letter)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    lastLetter = ""
                    if (useFloatingBubble && bubble.visibility == View.VISIBLE) {
                        bubble.animate().alpha(0f).scaleX(0.55f).scaleY(0.55f).setDuration(140L).withEndAction {
                            bubble.visibility = View.GONE
                        }.start()
                    }
                    railViews.forEach { tv ->
                        tv.setTextColor(Color.parseColor("#CCFFFFFF"))
                        tv.setTypeface(null, android.graphics.Typeface.NORMAL)
                        if (isTextMode) {
                            tv.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                        } else if (!useFloatingBubble) {
                            android.animation.ValueAnimator.ofFloat(
                                tv.textSize / resources.displayMetrics.scaledDensity,
                                9f
                            ).apply {
                                duration = 140L
                                addUpdateListener { anim ->
                                    tv.textSize = anim.animatedValue as Float
                                }
                                start()
                            }
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun applyLauncherAppearance(settings: LauncherSettings) {
        binding.customStatusBar.visibility =
            if (settings.showCustomStatusBar) View.VISIBLE else View.GONE
        binding.homeClockTime.textSize = settings.homeClockSizeSp.toFloat()
        binding.homeClockDate.textSize = settings.homeDateSizeSp.toFloat()
        binding.homeClockContainer.translationX = settings.homeClockOffsetX.toFloat()
        binding.homeClockContainer.translationY = settings.homeClockOffsetY.toFloat()

        val searchBgRes = if (settings.searchBarStyle == "pixel") {
            R.drawable.bg_search_pixel
        } else {
            R.drawable.bg_search_nova
        }
        binding.homeSearchBar.setBackgroundResource(searchBgRes)

        val targetSlot = if (settings.searchBarPosition == "bottom") {
            binding.searchBarSlotBottom
        } else {
            binding.searchBarSlotTop
        }
        val otherSlot = if (settings.searchBarPosition == "bottom") {
            binding.searchBarSlotTop
        } else {
            binding.searchBarSlotBottom
        }
        if (binding.homeSearchBar.parent !== targetSlot) {
            (binding.homeSearchBar.parent as? ViewGroup)?.removeView(binding.homeSearchBar)
            targetSlot.addView(binding.homeSearchBar)
        }
        targetSlot.visibility = View.VISIBLE
        otherSlot.visibility = View.GONE

        binding.dockContainer.visibility = if (settings.dockEnabled) View.VISIBLE else View.GONE
        val dockBgRes = when (settings.dockBackground) {
            "rect" -> R.drawable.bg_dock_rect
            "none" -> android.R.color.transparent
            else -> R.drawable.bg_dock_rounded
        }
        binding.dockContainer.setBackgroundResource(dockBgRes)

        binding.drawerLayout.drawerSearchContainer.visibility =
            if (settings.drawerSearchBar) View.VISIBLE else View.GONE
        val targetDrawerSlot = if (settings.drawerSearchBarPosition == "bottom") {
            binding.drawerLayout.drawerSearchSlotBottom
        } else {
            binding.drawerLayout.drawerSearchSlotTop
        }
        val otherDrawerSlot = if (settings.drawerSearchBarPosition == "bottom") {
            binding.drawerLayout.drawerSearchSlotTop
        } else {
            binding.drawerLayout.drawerSearchSlotBottom
        }
        if (binding.drawerLayout.drawerSearchContainer.parent !== targetDrawerSlot) {
            (binding.drawerLayout.drawerSearchContainer.parent as? ViewGroup)
                ?.removeView(binding.drawerLayout.drawerSearchContainer)
            targetDrawerSlot.addView(binding.drawerLayout.drawerSearchContainer)
        }
        targetDrawerSlot.visibility = if (settings.drawerSearchBar) View.VISIBLE else View.GONE
        otherDrawerSlot.visibility = View.GONE

        binding.drawerLayout.drawerTabsContainer.visibility =
            if (settings.drawerTabBar) View.VISIBLE else View.GONE

        val baseDrawerRgb = when (settings.drawerBackground) {
            "putih" -> Color.parseColor("#F8FAFC")
            "hitam" -> Color.parseColor("#0B0F17")
            "transparan" -> Color.parseColor("#0F172A")
            else -> Color.parseColor("#111827")
        }
        val drawerAlpha = (((100 - settings.drawerTransparencyPercent.coerceIn(0, 100)) / 100f) * 255f).toInt().coerceIn(0, 255)
        val bgColor = Color.argb(
            drawerAlpha,
            Color.red(baseDrawerRgb),
            Color.green(baseDrawerRgb),
            Color.blue(baseDrawerRgb)
        )
        binding.drawerLayout.root.setBackgroundColor(bgColor)
        applyFloatingFolderAppearance(settings)

        val accentInt = com.harissabtulibur.harpalauncher.util.AccentColorHelper.getColorInt(settings.accentColor)
        val accentTintList = android.content.res.ColorStateList.valueOf(accentInt)
        val themeIconTint = ColorStateList.valueOf(
            ThemeManager.getPalette(ThemeManager.getThemeColor(this)).iconTint
        )
        binding.homeSearchIcon.imageTintList = themeIconTint
        binding.hudBrightnessSeek.progressTintList = accentTintList
        binding.hudBrightnessSeek.thumbTintList = accentTintList
        binding.hudVolumeSeek.progressTintList = accentTintList
        binding.hudVolumeSeek.thumbTintList = accentTintList
        binding.btnFloatingFolderSave.setTextColor(accentInt)
        searchAdapter.updateConfig(settings.ultraMinimalMode, settings.accentColor)
    }

    private fun applyThemeMode(mode: String) {
        val target = when (mode) {
            "always_dark" -> AppCompatDelegate.MODE_NIGHT_YES
            "always_light" -> AppCompatDelegate.MODE_NIGHT_NO
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        if (AppCompatDelegate.getDefaultNightMode() != target) {
            AppCompatDelegate.setDefaultNightMode(target)
        }
    }

    private fun renderPageIndicators(selected: Int, totalRealPages: Int) {
        val container = binding.pageIndicatorContainer
        container.removeAllViews()
        val count = totalRealPages.coerceAtLeast(1)
        val showAddDot = count < 8 && !currentSettings.lockLayout
        for (i in 0 until count) {
            val dot = View(this).apply {
                val size = if (i == selected) dp(8) else dp(6)
                val params = LinearLayout.LayoutParams(size, size).apply {
                    marginStart = dp(4)
                    marginEnd = dp(4)
                }
                layoutParams = params
                setBackgroundResource(
                    if (i == selected) R.drawable.bg_dot_active else R.drawable.bg_dot_inactive
                )
            }
            container.addView(dot)
        }
        if (showAddDot) {
            val plus = TextView(this).apply {
                text = "+"
                textSize = 11f
                includeFontPadding = false
                setTextColor(if (selected >= count) Color.WHITE else Color.parseColor("#99FFFFFF"))
                setPadding(dp(4), 0, dp(4), 0)
            }
            container.addView(plus)
        }
    }

    private fun openDrawer() {
        if (activeFloatingFolderId != null) closeFloatingFolder()
        isDrawerOpen = true
        // Instant toggle (no fade/translate lag on low-RAM phones!)
        binding.desktopTouchOverlay.visibility = View.INVISIBLE
        binding.drawerLayout.root.alpha = 1f
        binding.drawerLayout.root.translationY = 0f
        binding.drawerLayout.root.visibility = View.VISIBLE
        switchDrawerTab("apps")
    }

    private fun closeDrawer() {
        isDrawerOpen = false
        clearDrawerSearchInput()
        hideKeyboard(binding.drawerLayout.drawerSearchInput)
        binding.drawerLayout.root.visibility = View.GONE
        binding.desktopTouchOverlay.alpha = 1f
        binding.desktopTouchOverlay.visibility = View.VISIBLE
    }

    private fun openUnifiedSearch(initialQuery: String = "") {
        isSearchOpen = true
        binding.searchOverlay.root.visibility = View.VISIBLE
        val activeIdx = SearchFilter.entries.indexOf(activeFilter).coerceAtLeast(0)
        val activeChip = binding.searchOverlay.searchFilterChips.getChildAt(activeIdx) as? Chip
        activeChip?.isChecked = true
        styleSearchFilterChips(ThemeManager.getThemeColor(this))
        binding.searchOverlay.searchFilterScroll.post {
            val targetX = if (activeIdx == 0) 0 else ((activeChip?.left ?: 0) - dp(24)).coerceAtLeast(0)
            binding.searchOverlay.searchFilterScroll.scrollTo(targetX, 0)
        }
        isUpdatingSearchInput = true
        binding.searchOverlay.searchInput.setText(initialQuery)
        binding.searchOverlay.searchInput.setSelection(initialQuery.length)
        isUpdatingSearchInput = false
        binding.searchOverlay.searchClearButton.visibility =
            if (initialQuery.isNotEmpty() || activeSearchCommand != null) View.VISIBLE else View.GONE
        binding.searchOverlay.searchInput.requestFocus()
        showKeyboard(binding.searchOverlay.searchInput)
        performUnifiedSearch(initialQuery)
    }

    private fun closeUnifiedSearch() {
        isSearchOpen = false
        searchGeneration++
        searchJob?.cancel()
        setSearchPrefixCommand(null)
        isUpdatingSearchInput = true
        binding.searchOverlay.searchInput.setText("")
        isUpdatingSearchInput = false
        lastCompletedSearchQuery = ""
        lastDispatchedSearchQuery = ""
        lastSearchHasRealResults = false
        binding.searchOverlay.searchClearButton.visibility = View.GONE
        activeFilter = SearchFilter.ALL
        val allChip = binding.searchOverlay.searchFilterChips.getChildAt(0) as? Chip
        allChip?.isChecked = true
        styleSearchFilterChips(ThemeManager.getThemeColor(this))
        binding.searchOverlay.searchFilterScroll.scrollTo(0, 0)
        clearDrawerSearchInput()
        binding.searchOverlay.searchProgressBar.visibility = View.INVISIBLE
        hideKeyboard(binding.searchOverlay.searchInput)
        binding.searchOverlay.hpCalcOverlay.visibility = View.GONE
        binding.searchOverlay.searchFilterScroll.visibility = View.VISIBLE
        binding.searchOverlay.searchResultsRecyclerView.visibility = View.VISIBLE
        binding.searchOverlay.root.visibility = View.GONE
    }

    private fun performUnifiedSearch(rawQuery: String, immediate: Boolean = false) {
        val gen = ++searchGeneration
        searchJob?.cancel()
        val cmd = activeSearchCommand
        binding.searchOverlay.searchProgressBar.visibility = View.VISIBLE
        searchJob = lifecycleScope.launch {
            try {
                // Proper debounce so progress bar reflects real search work instead of flickering
                if (!immediate) {
                    delay(140L)
                }
                if (gen != searchGeneration) return@launch
                val liveText = binding.searchOverlay.searchInput.text?.toString().orEmpty()
                val query = (if (!immediate) liveText else rawQuery).trim()
                val results = mutableListOf<SearchResultItem>()

                // Offer Help Page directly when typing "help" or "bantuan"
                if (cmd == null && (query.contains("help", true) || query.contains("bantuan", true) || query.contains("panduan", true))) {
                    results.add(
                        SearchResultItem.SmartIntent(
                            id = "smart_help",
                            title = "Buka Panduan & Info Harpa Launcher",
                            subtitle = "Panduan fitur, perintah kata kunci, Activity Launcher, dan info varian",
                            targetType = "help",
                            query = query
                        )
                    )
                }

                // Active app command chip (built-in preset, checklist app, or custom URL keyword)
                if (cmd != null) {
                    val effectiveQuery = query
                    if (effectiveQuery.isNotEmpty()) {
                        if (cmd.startsWith("custom:")) {
                            val kw = cmd.removePrefix("custom:")
                            val entry = findCustomOrEnabledKeyword(kw)
                            if (entry != null) {
                                results.add(
                                    SearchResultItem.SmartIntent(
                                        id = "cmd_custom_$kw",
                                        title = "Buka / Cari di ${entry.label}: $effectiveQuery",
                                        subtitle = "Tekan Enter atau ketuk untuk menjalankan",
                                        targetType = cmd,
                                        query = effectiveQuery,
                                        customPackage = entry.packageName,
                                        customUrlTemplate = entry.searchUrlTemplate
                                    )
                                )
                            }
                        } else {
                            val preset = ContactSearchRepository.PRESET_KEYWORDS.find { it.key == cmd }
                            val smartLabel = preset?.let { "Cari di ${it.label}: $effectiveQuery" }
                                ?: "Cari di Google: $effectiveQuery"
                            results.add(
                                SearchResultItem.SmartIntent(
                                    id = "cmd_$cmd",
                                    title = smartLabel,
                                    subtitle = "Tekan Enter atau ketuk untuk membuka",
                                    targetType = cmd,
                                    query = effectiveQuery
                                )
                            )
                        }
                    }
                    if (cmd == "whatsapp") {
                        val waContacts = runCatching {
                            contactRepository.searchContacts(
                                rawQuery = effectiveQuery,
                                limit = 30,
                                whatsAppOnly = true
                            )
                        }.getOrDefault(emptyList())
                        if (gen != searchGeneration) return@launch
                        if (waContacts.isNotEmpty()) {
                            results.add(SearchResultItem.Header("Kontak Terdaftar di WhatsApp", waContacts.size))
                            waContacts.forEach { results.add(SearchResultItem.Contact(it)) }
                        }
                    }
                    if (gen != searchGeneration) return@launch
                    lastSearchHasRealResults = results.any { it !is SearchResultItem.Header && it !is SearchResultItem.WebFallback }
                    lastCompletedSearchQuery = query
                    searchAdapter.submitList(results)
                    return@launch
                }

                val includeAll = activeFilter == SearchFilter.ALL
                val includeApps = includeAll || activeFilter == SearchFilter.APPS
                val includeActivities = activeFilter == SearchFilter.ACTIVITIES || (includeAll && query.length >= 3)
                val includeContacts = activeFilter == SearchFilter.CONTACTS || (includeAll && query.length >= 2)
                val includeSettings = includeAll || activeFilter == SearchFilter.SETTINGS
                val includeFiles = currentSettings.fileSearchEnabled && (
                    includeAll || activeFilter in setOf(
                        SearchFilter.FILES,
                        SearchFilter.IMAGES,
                        SearchFilter.VIDEO,
                        SearchFilter.DOCS,
                        SearchFilter.AUDIO
                    )
                )

                // 0. Direct URL + Quick Calculator + Smart Quick Intents (YouTube, WhatsApp, Gmail)
                if (query.isNotEmpty()) {
                    FuzzySearchHelper.detectDirectUrl(query)?.let { direct ->
                        results.add(
                            SearchResultItem.SmartIntent(
                                id = "smart_direct_url",
                                title = "Buka Website: ${direct.fullUrl}",
                                subtitle = "Tekan Enter atau ketuk untuk membuka di Chrome",
                                targetType = "url",
                                query = direct.fullUrl
                            )
                        )
                    }
                    QuickCalcHelper.evaluate(query)?.let { calc ->
                        results.add(
                            SearchResultItem.SmartIntent(
                                id = "smart_calc",
                                title = "= ${calc.formattedResult}",
                                subtitle = "${calc.expression} · Ketuk untuk salin hasil",
                                targetType = "calc",
                                query = calc.formattedResult
                            )
                        )
                    }
                    QuickConvertHelper.evaluate(query)?.let { conv ->
                        val noteSuffix = conv.note?.let { " · $it" } ?: ""
                        results.add(
                            SearchResultItem.SmartIntent(
                                id = "smart_convert",
                                title = "= ${conv.formattedResult}",
                                subtitle = "${conv.expression}$noteSuffix · Ketuk untuk salin",
                                targetType = "calc",
                                query = conv.formattedResult
                            )
                        )
                    }
                }
                if (query.isNotEmpty() && includeAll) {
                    ContactSearchRepository.parseYouTubeQuery(query)?.let { ytQuery ->
                        results.add(
                            SearchResultItem.SmartIntent(
                                id = "smart_yt",
                                title = "Cari di YouTube: $ytQuery",
                                subtitle = "Tekan Enter untuk langsung membuka YouTube",
                                targetType = "youtube",
                                query = ytQuery
                            )
                        )
                    }
                    ContactSearchRepository.parseWhatsAppQuery(query)?.let { waQuery ->
                        results.add(
                            SearchResultItem.SmartIntent(
                                id = "smart_wa",
                                title = "Chat WhatsApp: $waQuery",
                                subtitle = "Buka percakapan langsung di WhatsApp",
                                targetType = "whatsapp",
                                query = waQuery
                            )
                        )
                    }
                    ContactSearchRepository.parseGmailQuery(query)?.let { gmailQuery ->
                        results.add(
                            SearchResultItem.SmartIntent(
                                id = "smart_gmail",
                                title = "Cari di Gmail: $gmailQuery",
                                subtitle = "Buka email aktif di aplikasi Gmail",
                                targetType = "gmail",
                                query = gmailQuery
                            )
                        )
                    }
                }

                // 1. Quick Actions
                if (includeAll && query.isNotEmpty()) {
                    val actions = runCatching { novaActionManager.search(query) }.getOrDefault(emptyList())
                    if (actions.isNotEmpty()) {
                        results.add(SearchResultItem.Header("Quick Actions", actions.size))
                        actions.forEach { results.add(SearchResultItem.NovaAction(it)) }
                    }
                }

                // 2. Installed Apps
                if (includeApps) {
                    val apps = if (query.isEmpty()) {
                        allInstalledApps.take(8)
                    } else {
                        val q = query.lowercase(Locale.ROOT)
                        allInstalledApps
                            .map { app ->
                                val labelScore = FuzzySearchHelper.fuzzyScore(q, app.label)
                                val pkgMatch = if (app.packageName.lowercase(Locale.ROOT).contains(q)) 60 else 0
                                app to maxOf(labelScore, pkgMatch)
                            }
                            .filter { it.second > 0 }
                            .sortedByDescending { it.second }
                            .map { it.first }
                            .take(20)
                    }
                    if (apps.isNotEmpty()) {
                        results.add(SearchResultItem.Header("Aplikasi Terpasang", apps.size))
                        apps.forEach { results.add(SearchResultItem.App(it)) }
                    }
                }

                // 3. Activity Launcher (POCO / Xiaomi safe per-package lookup)
                if (includeActivities) {
                    val iconMap = allInstalledApps.associateBy({ it.packageName }, { it.icon })
                    val acts = runCatching {
                        activityRepository.searchActivities(
                            rawQuery = query,
                            limit = if (activeFilter == SearchFilter.ACTIVITIES) 25 else 8,
                            iconProvider = { pkg -> iconMap[pkg] }
                        )
                    }.getOrDefault(emptyList())
                    if (gen != searchGeneration) return@launch
                    if (acts.isNotEmpty()) {
                        results.add(SearchResultItem.Header("Activity Launcher", acts.size))
                        acts.forEach { results.add(SearchResultItem.ActivityEntry(it)) }
                    }
                }

                // 4. Contacts, WhatsApp & Email
                if (includeContacts) {
                    val contacts = runCatching {
                        contactRepository.searchContacts(
                            query,
                            limit = if (activeFilter == SearchFilter.CONTACTS) 20 else 8
                        )
                    }.getOrDefault(emptyList())
                    if (gen != searchGeneration) return@launch
                    if (contacts.isNotEmpty()) {
                        results.add(SearchResultItem.Header("Kontak & WhatsApp", contacts.size))
                        contacts.forEach { results.add(SearchResultItem.Contact(it)) }
                    }
                }

                // 5. System Settings
                if (includeSettings) {
                    val settings = if (query.isEmpty()) {
                        SystemSettingMap.allSettings.take(6)
                    } else {
                        runCatching { SystemSettingMap.search(query) }.getOrDefault(emptyList())
                    }
                    if (settings.isNotEmpty()) {
                        results.add(SearchResultItem.Header("Setelan Sistem", settings.size))
                        settings.forEach { results.add(SearchResultItem.Setting(it)) }
                    }
                }

                // 6. Indexed Files (Room + MediaStore)
                if (includeFiles) {
                    val fileCategory = when (activeFilter) {
                        SearchFilter.IMAGES -> FileCategory.IMAGE
                        SearchFilter.VIDEO -> FileCategory.VIDEO
                        SearchFilter.DOCS -> FileCategory.DOCUMENT
                        SearchFilter.AUDIO -> FileCategory.AUDIO
                        else -> null
                    }
                    val files = runCatching {
                        fileIndexer.search(
                            query = query,
                            category = fileCategory,
                            safTreeUris = currentSettings.safStorageTreeUris
                        )
                    }.getOrDefault(emptyList())
                    if (gen != searchGeneration) return@launch
                    if (files.isNotEmpty()) {
                        val fileCap = if (activeFilter == SearchFilter.FILES) 45 else 25
                        results.add(SearchResultItem.Header("File Lokal · SD/OTG", files.size))
                        files.take(fileCap).forEach { results.add(SearchResultItem.FileEntry(it)) }
                    }
                }

                // 7. Web Fallback
                if (gen != searchGeneration) return@launch
                val hasRealResults = results.any { it !is SearchResultItem.Header && it !is SearchResultItem.WebFallback }
                lastSearchHasRealResults = hasRealResults
                lastCompletedSearchQuery = query
                if (!hasRealResults && query.isNotEmpty()) {
                    results.add(SearchResultItem.WebFallback(query))
                }

                searchAdapter.submitList(results)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                if (gen != searchGeneration) return@launch
                lastSearchHasRealResults = false
                lastCompletedSearchQuery = ""
                val latest = binding.searchOverlay.searchInput.text?.toString().orEmpty().trim()
                if (latest.isNotBlank()) {
                    searchAdapter.submitList(listOf(SearchResultItem.WebFallback(latest)))
                } else {
                    searchAdapter.submitList(emptyList())
                }
            } finally {
                if (gen == searchGeneration) {
                    binding.searchOverlay.searchProgressBar.visibility = View.INVISIBLE
                }
            }
        }
    }

    private fun launchApp(app: AppInfo, mode: AppLaunchMode = AppLaunchMode.NORMAL) {
        LauncherNotificationListenerService.markPackageOpened(app.packageName)
        lifecycleScope.launch {
            preferences.incrementLaunchCount(app.packageName)
        }
        if (!appRepository.launchApp(app.packageName, mode)) {
            Toast.makeText(this, "Tidak dapat membuka ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showLaunchModeDialog(app: AppInfo) {
        val options = arrayOf("Normal", "Split Screen")
        AlertDialog.Builder(this)
            .setTitle("Buka ${app.label}")
            .setItems(options) { _, idx ->
                closeUnifiedSearch()
                val mode = if (idx == 1) AppLaunchMode.SPLIT_SCREEN else AppLaunchMode.NORMAL
                launchApp(app, mode)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun notifyLayoutLocked() {
        Toast.makeText(
            this,
            "Layout terkunci. Matikan Kunci Layout di Pengaturan.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun showFolderContextMenu(folder: DesktopFolder, apps: List<AppInfo>) {
        if (currentSettings.lockLayout) {
            AlertDialog.Builder(this)
                .setTitle("${folder.name} (Terkunci)")
                .setItems(arrayOf("Buka Folder")) { _, _ -> showFolderDialog(folder, apps) }
                .setNegativeButton("Tutup", null)
                .show()
            return
        }
        val options = arrayOf(
            "Ubah Nama Folder",
            "Buka Folder",
            "Tambah Aplikasi ke Folder",
            "Bubarkan Folder (kembalikan ke Home)",
            "Hapus Folder"
        )
        AlertDialog.Builder(this)
            .setTitle(folder.name)
            .setItems(options) { _, idx ->
                when (idx) {
                    0 -> {
                        val input = EditText(this).apply { setText(folder.name) }
                        AlertDialog.Builder(this)
                            .setTitle("Ubah Nama Folder")
                            .setView(input)
                            .setPositiveButton("Simpan") { _, _ ->
                                lifecycleScope.launch {
                                    preferences.renameFolder(folder.id, input.text.toString())
                                    Toast.makeText(this@MainActivity, "Nama folder diperbarui.", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .setNegativeButton("Batal", null)
                            .show()
                    }
                    1 -> showFolderDialog(folder, apps)
                    2 -> showAddAppToFolderPicker(folder)
                    3 -> {
                        lifecycleScope.launch {
                            preferences.dissolveFolder(folder.id)
                            Toast.makeText(this@MainActivity, "Folder dibubarkan.", Toast.LENGTH_SHORT).show()
                        }
                    }
                    4 -> {
                        lifecycleScope.launch {
                            preferences.deleteFolder(folder.id)
                            Toast.makeText(this@MainActivity, "Folder dihapus dari Home.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun showAddAppToFolderPicker(folder: DesktopFolder) {
        val candidates = allInstalledApps
            .filterNot { it.packageName in currentSettings.hiddenApps || it.packageName in folder.packageNames }
        if (candidates.isEmpty()) return
        val names = candidates.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Tambah ke ${folder.name}")
            .setItems(names) { _, idx ->
                val chosen = candidates[idx]
                lifecycleScope.launch {
                    preferences.addAppToFolder(folder.id, chosen.packageName)
                    Toast.makeText(this@MainActivity, "${chosen.label} masuk ke ${folder.name}.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun applyFloatingFolderAppearance(
        settings: LauncherSettings = currentSettings,
        themeColorId: String = ThemeManager.getThemeColor(this)
    ) {
        val transparency = settings.folderTransparencyPercent.coerceIn(0, 100)
        val alpha = (((100 - transparency) / 100f) * 255f).toInt().coerceIn(0, 255)
        val outlineInt = ThemeManager.getOutlineColor(themeColorId, 200)
        val cardBg = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(Color.argb(alpha, 15, 23, 42))
            setStroke(dp(1).coerceAtLeast(1), outlineInt)
        }
        binding.floatingFolderCard.background = cardBg
        val scrimAlpha = (((100 - transparency) / 100f) * 52f).toInt().coerceIn(0, 64)
        binding.floatingFolderOverlay.setBackgroundColor(Color.argb(scrimAlpha, 0, 0, 0))
    }

    private fun closeFloatingFolder() {
        activeFloatingFolderId = null
        activeFloatingFolderAdapter = null
        hideKeyboard(binding.floatingFolderNameInput)
        binding.floatingFolderOverlay.visibility = View.GONE
    }

    private fun showFolderDialog(folder: DesktopFolder, apps: List<AppInfo>) {
        activeFloatingFolderId = folder.id
        applyFloatingFolderAppearance(currentSettings)

        val titleInput = binding.floatingFolderNameInput
        val rv = binding.floatingFolderAppsRecyclerView
        titleInput.setText(folder.name)

        binding.floatingFolderOverlay.setOnClickListener { closeFloatingFolder() }
        binding.floatingFolderCard.setOnClickListener { /* Consume tap inside floating card */ }
        binding.btnFloatingFolderClose.setOnClickListener { closeFloatingFolder() }
        binding.btnFloatingFolderAdd.setOnClickListener {
            if (currentSettings.lockLayout) {
                notifyLayoutLocked()
                return@setOnClickListener
            }
            closeFloatingFolder()
            showAddAppToFolderPicker(folder)
        }
        binding.btnFloatingFolderSave.setOnClickListener {
            if (currentSettings.lockLayout) {
                notifyLayoutLocked()
                return@setOnClickListener
            }
            lifecycleScope.launch {
                preferences.renameFolder(folder.id, titleInput.text.toString())
                Toast.makeText(this@MainActivity, "Nama folder disimpan.", Toast.LENGTH_SHORT).show()
                closeFloatingFolder()
            }
        }

        val adapter = AppDrawerAdapter(
            onAppClick = {
                closeFloatingFolder()
                launchApp(it)
            },
            onAppLongClick = { app ->
                if (currentSettings.lockLayout) {
                    notifyLayoutLocked()
                } else {
                    closeFloatingFolder()
                    lifecycleScope.launch {
                        preferences.removeAppFromFolder(folder.id, app.packageName)
                        Toast.makeText(this@MainActivity, "${app.label} dikeluarkan dari folder.", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onArrowClick = { showAppInfoShortcutDialog(it) }
        )
        adapter.updateConfig(
            style = "vertical",
            iconSizePercent = currentSettings.iconSize.coerceIn(80, 115),
            showLabels = true,
            badgesEnabled = currentSettings.notificationBadgesEnabled && !currentSettings.focusMode,
            ultraMinimalMode = currentSettings.ultraMinimalMode,
            monogramGridMode = currentSettings.ultraMinimalMode,
            accentColor = currentSettings.accentColor,
            textModeFontSizeSp = currentSettings.textModeFontSizeSp,
            drawerTextSizeSp = currentSettings.drawerTextSizeSp.coerceIn(8, 22)
        )
        adapter.updateBadges(latestUnreadBadges, currentSettings.notificationBadgesEnabled && !currentSettings.focusMode)
        rv.layoutManager = GridLayoutManager(this, 4)
        rv.adapter = adapter
        activeFloatingFolderAdapter = adapter
        adapter.submitList(apps)

        binding.floatingFolderOverlay.bringToFront()
        binding.floatingFolderOverlay.visibility = View.VISIBLE
    }

    private fun showActivityDetailDialog(entry: ActivityEntryItem) {
        val view = layoutInflater.inflate(R.layout.dialog_activity_detail, null)
        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val iconView = view.findViewById<ImageView>(R.id.activityDetailIcon)
        if (entry.icon != null) iconView.setImageDrawable(entry.icon)
        else iconView.setImageResource(R.drawable.ic_layers)

        view.findViewById<TextView>(R.id.activityDetailTitle).text = entry.displayTitle
        val statusTag = if (entry.exported) "Exported" else "System"
        view.findViewById<TextView>(R.id.activityDetailStatus).text = "$statusTag · ${entry.appLabel}"
        view.findViewById<TextView>(R.id.activityDetailPackage).text = entry.packageName
        view.findViewById<TextView>(R.id.activityDetailClass).text = entry.activityName

        view.findViewById<View>(R.id.btnLaunchActivity).setOnClickListener {
            dialog.dismiss()
            closeUnifiedSearch()
            activityRepository.launchActivity(entry)
        }
        view.findViewById<View>(R.id.btnPinActivityShortcut).setOnClickListener {
            val shortcut = PinnedActivityItem(
                id = "act_${entry.packageName}_${entry.activityName.hashCode()}",
                label = entry.displayTitle,
                packageName = entry.packageName,
                activityName = entry.activityName
            )
            lifecycleScope.launch {
                preferences.addPinnedActivity(shortcut)
                Toast.makeText(
                    this@MainActivity,
                    "Pintasan '${entry.displayTitle}' ditambahkan ke Home.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            dialog.dismiss()
        }
        view.findViewById<View>(R.id.btnCloseActivityDetail).setOnClickListener {
            dialog.dismiss()
        }
        dialog.show()
    }

    private fun showShortcutContextMenu(shortcut: PinnedActivityItem) {
        val options = arrayOf("Luncurkan Aktivitas", "Info (${shortcut.shortClass})", "Hapus dari Home")
        AlertDialog.Builder(this)
            .setTitle(shortcut.label)
            .setItems(options) { _, idx ->
                when (idx) {
                    0 -> activityRepository.launchActivityComponent(
                        shortcut.packageName,
                        shortcut.activityName,
                        shortcut.label
                    )
                    1 -> {
                        val icon = runCatching { packageManager.getApplicationIcon(shortcut.packageName) }.getOrNull()
                        showActivityDetailDialog(
                            ActivityEntryItem(
                                appLabel = shortcut.packageName,
                                activityLabel = shortcut.label,
                                packageName = shortcut.packageName,
                                activityName = shortcut.activityName,
                                exported = true,
                                totalActivitiesInPackage = 1,
                                icon = icon
                            )
                        )
                    }
                    2 -> {
                        if (currentSettings.lockLayout) {
                            notifyLayoutLocked()
                        } else {
                            lifecycleScope.launch {
                                preferences.removePinnedActivity(shortcut.id)
                                Toast.makeText(this@MainActivity, "Pintasan dihapus dari Home.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun showClockResizeDialog(isTime: Boolean) {
        val minVal = if (isTime) 18 else 10
        val maxVal = if (isTime) 64 else 26
        val currentVal = if (isTime) currentSettings.homeClockSizeSp else currentSettings.homeDateSizeSp
        val title = if (isTime) "Ubah Ukuran Jam" else "Ubah Ukuran Tanggal"

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(8))
        }
        val label = TextView(this).apply {
            text = "$currentVal sp"
            textSize = 16f
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        val seek = SeekBar(this).apply {
            max = maxVal - minVal
            progress = (currentVal - minVal).coerceIn(0, max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = minVal + p
                    label.text = "$v sp"
                    if (isTime) binding.homeClockTime.textSize = v.toFloat()
                    else binding.homeClockDate.textSize = v.toFloat()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        container.addView(label)
        container.addView(seek)

        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(container)
            .setPositiveButton("Simpan") { _, _ ->
                val chosen = minVal + seek.progress
                lifecycleScope.launch {
                    if (isTime) preferences.setHomeClockSize(chosen)
                    else preferences.setHomeDateSize(chosen)
                }
            }
            .setNegativeButton("Reset") { _, _ ->
                val def = if (isTime) 28 else 12
                lifecycleScope.launch {
                    if (isTime) preferences.setHomeClockSize(def)
                    else preferences.setHomeDateSize(def)
                }
            }
            .show()
    }

    private fun showMyAppsFloatingPopup() {
        val view = layoutInflater.inflate(R.layout.dialog_my_apps, null)
        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setWindowAnimations(0)
        }

        val rv = view.findViewById<RecyclerView>(R.id.myAppsRecyclerView)
        rv.itemAnimator = null
        rv.overScrollMode = View.OVER_SCROLL_NEVER
        val emptyTv = view.findViewById<TextView>(R.id.myAppsEmptyText)
        val btnPos = view.findViewById<TextView>(R.id.btnMyAppsPos)
        val btnGrid = view.findViewById<TextView>(R.id.btnMyAppsGridSize)
        val btnAdd = view.findViewById<View>(R.id.btnMyAppsAdd)
        val btnClose = view.findViewById<View>(R.id.btnMyAppsClose)
        val btnGames = view.findViewById<View>(R.id.btnMyAppsGames)

        var gridCols = currentSettings.myAppsGridColumns.coerceIn(3, 5)
        var popupPos = currentSettings.myAppsPopupPosition
        val adapter = AppDrawerAdapter(
            onAppClick = {
                dialog.dismiss()
                launchApp(it)
            },
            onAppLongClick = { app ->
                lifecycleScope.launch {
                    preferences.toggleHudQuickApp(app.packageName)
                    Toast.makeText(this@MainActivity, "${app.label} dihapus dari My Apps.", Toast.LENGTH_SHORT).show()
                }
                dialog.dismiss()
            },
            onArrowClick = { showAppInfoShortcutDialog(it) }
        )

        fun applyPosition() {
            val win = dialog.window ?: return
            val params = win.attributes
            when (popupPos) {
                "lower" -> {
                    params.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    params.y = dp(110)
                    btnPos.text = "Agak Bawah"
                }
                "center" -> {
                    params.gravity = Gravity.CENTER
                    params.y = 0
                    btnPos.text = "Tengah"
                }
                else -> {
                    params.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    params.y = dp(24)
                    btnPos.text = "Bawah"
                }
            }
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            win.attributes = params
        }

        fun renderGrid() {
            btnGrid.text = "Grid: $gridCols"
            rv.layoutManager = GridLayoutManager(this, gridCols)
            adapter.updateConfig(
                style = "vertical",
                iconSizePercent = if (gridCols >= 5) 86 else 96,
                showLabels = true,
                badgesEnabled = currentSettings.notificationBadgesEnabled,
                ultraMinimalMode = currentSettings.ultraMinimalMode,
                monogramGridMode = currentSettings.ultraMinimalMode,
                accentColor = currentSettings.accentColor
            )
            adapter.updateBadges(latestUnreadBadges, currentSettings.notificationBadgesEnabled)
            rv.adapter = adapter
            val myApps = currentSettings.hudQuickApps.mapNotNull { pkg ->
                allInstalledApps.find { it.packageName == pkg }
            }
            if (myApps.isEmpty()) {
                emptyTv.visibility = View.VISIBLE
                rv.visibility = View.GONE
            } else {
                emptyTv.visibility = View.GONE
                rv.visibility = View.VISIBLE
                adapter.submitList(myApps)
            }
        }

        btnPos.setOnClickListener {
            popupPos = when (popupPos) {
                "bottom" -> "lower"
                "lower" -> "center"
                else -> "bottom"
            }
            applyPosition()
            lifecycleScope.launch { preferences.setMyAppsPopupPosition(popupPos) }
        }

        btnGrid.setOnClickListener {
            gridCols = when (gridCols) {
                3 -> 4
                4 -> 5
                else -> 3
            }
            lifecycleScope.launch { preferences.setMyAppsGridColumns(gridCols) }
            renderGrid()
        }

        btnAdd.setOnClickListener {
            dialog.dismiss()
            showAddMyAppPicker()
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        btnGames.setOnClickListener {
            dialog.dismiss()
            startActivity(
                Intent(
                    this@MainActivity,
                    com.harissabtulibur.harpalauncher.ui.games.HarpaGamesActivity::class.java
                )
            )
        }

        renderGrid()
        dialog.show()
        applyPosition()
    }

    private fun showAddMyAppPicker() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_hud_apps, null)
        view.findViewById<TextView>(R.id.hudDialogTitle).text = "Tambah ke My Apps"
        view.findViewById<TextView>(R.id.hudDialogSubtitle).text = "Ketuk aplikasi untuk menambah / melepas dari My Apps"
        val rv = view.findViewById<RecyclerView>(R.id.hudAppsRecyclerView)
        val adapter = AppDrawerAdapter(
            onAppClick = { app ->
                lifecycleScope.launch {
                    val already = app.packageName in currentSettings.hudQuickApps
                    preferences.toggleHudQuickApp(app.packageName)
                    Toast.makeText(
                        this@MainActivity,
                        if (already) "${app.label} dihapus dari My Apps." else "${app.label} ditambahkan ke My Apps.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onAppLongClick = { showAppContextMenu(it) },
            onArrowClick = { showAppInfoShortcutDialog(it) }
        )
        adapter.updateConfig("vertical", 95, true)
        rv.layoutManager = GridLayoutManager(this, currentSettings.myAppsGridColumns.coerceIn(3, 5))
        rv.adapter = adapter
        adapter.submitList(allInstalledApps.filterNot { it.packageName in currentSettings.hiddenApps })
        dialog.setContentView(view)
        dialog.show()
    }

    private fun showPinDockAppPicker() {
        if (currentSettings.dockApps.size >= LauncherPreferences.MAX_DOCK_ICONS) {
            Toast.makeText(this, "Dock sudah penuh (maksimal 7 ikon).", Toast.LENGTH_SHORT).show()
            return
        }
        val candidates = allInstalledApps.filterNot {
            it.packageName in currentSettings.hiddenApps || it.packageName in currentSettings.dockApps
        }
        if (candidates.isEmpty()) {
            Toast.makeText(this, "Semua aplikasi sudah ada di Dock.", Toast.LENGTH_SHORT).show()
            return
        }
        val names = candidates.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Pin Aplikasi ke Dock (${currentSettings.dockApps.size}/7)")
            .setItems(names) { _, idx ->
                val chosen = candidates[idx]
                lifecycleScope.launch {
                    val ok = preferences.pinDockApp(chosen.packageName, maxSlots = LauncherPreferences.MAX_DOCK_ICONS)
                    Toast.makeText(
                        this@MainActivity,
                        if (ok) "${chosen.label} di-pin ke Dock." else "Dock sudah penuh (maksimal 7 ikon).",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showContactActionsDialog(contact: ContactSearchItem) {
        val options = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()
        if (contact.isWhatsApp) {
            options.add("Chat WhatsApp")
            actions.add { ContactSearchRepository.openWhatsAppContact(this, contact) }
        }
        if (contact.phoneNumber.isNotBlank()) {
            options.add("Telepon (${contact.phoneNumber})")
            actions.add { ContactSearchRepository.openDialer(this, contact.phoneNumber) }
            if (!contact.isWhatsApp) {
                options.add("Coba Chat WhatsApp")
                actions.add { ContactSearchRepository.openWhatsAppChat(this, contact.phoneNumber) }
            }
        }
        if (contact.email.isNotBlank() && !contact.email.startsWith("Chat:")) {
            options.add("Kirim Email (${contact.email})")
            actions.add { ContactSearchRepository.openGmailAction(this, contact.email) }
        }
        if (options.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle(contact.displayName)
            .setItems(options.toTypedArray()) { _, i ->
                closeUnifiedSearch()
                actions[i].invoke()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun showQuickActionsDialog() {
        val dialog = BottomSheetDialog(this)
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(22))
            setBackgroundColor(Color.parseColor("#111827"))
        }

        val header = TextView(this).apply {
            text = "Edit Cepat & Quick Actions"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(12))
        }
        root.addView(header)

        // Live Brightness Slider
        val currentWinBrightness = window.attributes.screenBrightness
        val initialBrightPct = if (currentWinBrightness in 0.05f..1f) {
            (currentWinBrightness * 100f).toInt()
        } else {
            runCatching {
                (Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) * 100 / 255)
            }.getOrDefault(75)
        }.coerceIn(10, 100)

        val brightLabel = TextView(this).apply {
            text = "Kecerahan Layar: $initialBrightPct%"
            textSize = 12f
            setTextColor(Color.parseColor("#E2E8F0"))
        }
        root.addView(brightLabel)
        val brightSeek = SeekBar(this).apply {
            max = 90
            progress = initialBrightPct - 10
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    val pct = (10 + progress).coerceIn(10, 100)
                    brightLabel.text = "Kecerahan Layar: $pct%"
                    if (fromUser) {
                        val lp = window.attributes
                        lp.screenBrightness = pct / 100f
                        window.attributes = lp
                        if (Settings.System.canWrite(this@MainActivity)) {
                            runCatching {
                                Settings.System.putInt(
                                    contentResolver,
                                    Settings.System.SCREEN_BRIGHTNESS,
                                    (pct * 255 / 100).coerceIn(15, 255)
                                )
                            }
                        }
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        root.addView(brightSeek)

        // Live Media Volume Slider
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
        val volLabel = TextView(this).apply {
            text = "Volume Media: ${(curVol * 100) / maxVol}%"
            textSize = 12f
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(volLabel)
        val volSeek = SeekBar(this).apply {
            max = maxVol
            progress = curVol
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    volLabel.text = "Volume Media: ${(progress * 100) / maxVol}%"
                    if (fromUser) {
                        runCatching {
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
                        }
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        root.addView(volSeek)

        // Quick System Toggles (WiFi, Bluetooth, Lokasi) below Volume slider
        val sysTogglesRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        fun addSysToggle(label: String, isOn: Boolean, type: String) {
            val btn = TextView(this).apply {
                textSize = 11.5f
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(9), dp(8), dp(9))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = if (type == "location") 0 else dp(6)
                }
                styleQuickToggleChip(this, label, isOn)
                setOnClickListener {
                    handleQuickSystemToggle(type)
                    if (PermissionHelper.hasDeviceAdmin(this@MainActivity)) {
                        postDelayed({
                            val updated = when (type) {
                                "wifi" -> isWifiCurrentlyOn()
                                "bluetooth" -> isBluetoothCurrentlyOn()
                                else -> isLocationCurrentlyOn()
                            }
                            styleQuickToggleChip(this, label, updated)
                        }, 350L)
                    }
                }
            }
            sysTogglesRow.addView(btn)
        }
        addSysToggle("WiFi", isWifiCurrentlyOn(), "wifi")
        addSysToggle("BT", isBluetoothCurrentlyOn(), "bluetooth")
        addSysToggle("Lokasi", isLocationCurrentlyOn(), "location")
        root.addView(sysTogglesRow)

        // Quick Toggles Row (Mode Teks, Fokus, Kunci Layout)
        val togglesRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(12))
        }
        fun addToggleChip(label: String, active: Boolean, onTap: () -> Unit) {
            val chip = TextView(this).apply {
                text = label
                textSize = 11f
                setTextColor(if (active) Color.WHITE else Color.parseColor("#CBD5E1"))
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor(if (active) "#2563EB" else "#1E293B"))
                }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener {
                    dialog.dismiss()
                    onTap()
                }
            }
            togglesRow.addView(chip)
        }
        addToggleChip(
            if (currentSettings.ultraMinimalMode) "Teks: ON" else "Mode Teks",
            currentSettings.ultraMinimalMode
        ) {
            lifecycleScope.launch {
                val next = !currentSettings.ultraMinimalMode
                preferences.updateSettings { it.copy(ultraMinimalMode = next) }
                Toast.makeText(
                    this@MainActivity,
                    if (next) "Mode Teks Ultra-Minimalis aktif" else "Mode ikon aktif",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        addToggleChip(
            if (currentSettings.focusMode) "Fokus: ON" else "Mode Fokus",
            currentSettings.focusMode
        ) {
            lifecycleScope.launch {
                val next = !currentSettings.focusMode
                preferences.updateSettings { it.copy(focusMode = next) }
                Toast.makeText(
                    this@MainActivity,
                    if (next) "Mode Fokus aktif" else "Mode Fokus mati",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        addToggleChip(
            if (currentSettings.lockLayout) "Terkunci" else "Kunci Layout",
            currentSettings.lockLayout
        ) {
            lifecycleScope.launch {
                val next = !currentSettings.lockLayout
                preferences.updateSettings { it.copy(lockLayout = next) }
                Toast.makeText(
                    this@MainActivity,
                    if (next) "Tata letak dikunci" else "Tata letak dibuka",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        root.addView(togglesRow)

        val actionsBtn = TextView(this).apply {
            text = "Semua Quick Actions →"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
            setOnClickListener {
                dialog.dismiss()
                val titles = novaActionManager.actions.map { "${it.title} — ${it.subtitle}" }.toTypedArray()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Quick Actions")
                    .setItems(titles) { _, index ->
                        novaActionManager.execute(novaActionManager.actions[index].id)
                    }
                    .setNegativeButton("Tutup", null)
                    .show()
            }
        }
        root.addView(actionsBtn)

        dialog.setContentView(root)
        dialog.show()
    }

    private fun showAppContextMenu(app: AppInfo, fromDock: Boolean = false, fromHome: Boolean = false) {
        // Dismiss soft keyboard so App Action Radial HUD is never obscured when opened from Search
        hideKeyboard(binding.root)
        // Aesthetic Radial HUD menu for app long-press (no ugly popup window!)
        hudActionTargetApp = app
        hudActionTargetFile = null
        hudActionTargetFromDock = fromDock
        hudActionTargetFromHome = fromHome
        val isPinnedDock = fromDock || app.packageName in currentSettings.dockApps
        val actionWedges = mutableListOf(
            RadialHudView.HudWedge("app_open", "Buka", "Mode Normal", Color.parseColor("#34D399")),
            RadialHudView.HudWedge("app_split", "Split", "Split Screen", Color.parseColor("#38BDF8")),
            RadialHudView.HudWedge("app_dock", if (isPinnedDock) "Unpin" else "Dock", if (isPinnedDock) "Lepas Dock" else "Pin Dock", Color.parseColor("#FBBF24"))
        )
        if (!fromHome) {
            actionWedges.add(RadialHudView.HudWedge("app_home", "Home", "Tambah Home", Color.parseColor("#A78BFA")))
        }
        actionWedges.add(RadialHudView.HudWedge("app_info", "Info", "Info Aplikasi", Color.parseColor("#94A3B8")))
        actionWedges.add(RadialHudView.HudWedge("app_hide", if (app.isHidden) "Tampil" else "Sembunyi", if (app.isHidden) "Tampilkan" else "Sembunyikan", Color.parseColor("#FB923C")))
        if (fromHome) {
            actionWedges.add(RadialHudView.HudWedge("app_remove_home", "Hapus", "Hapus dr Home", Color.parseColor("#F87171")))
        } else {
            actionWedges.add(RadialHudView.HudWedge("app_uninstall", "Hapus", "Uninstall", Color.parseColor("#F87171")))
        }
        binding.radialHudView.setHudAppearance(
            currentSettings.hudSizePercent,
            currentSettings.hudColorMode,
            AccentColorHelper.getColorInt(currentSettings.accentColor)
        )
        currentHudLevel = "app"
        binding.radialHudView.enableNestedHold = false
        binding.radialHudView.allowCenterHoldBack = false
        binding.radialHudView.setCustomWedges(actionWedges, app.label, "Tahan & Geser")
        binding.radialHudView.setOpenedByLongPress(true)
        binding.hudSlidersCard.visibility = View.GONE
        isRadialHudOpen = true
        hudPointerLockActive = true

        val loc = IntArray(2)
        binding.radialHudView.getLocationOnScreen(loc)
        if (lastTouchRawX >= 0f && lastTouchRawY >= 0f) {
            binding.radialHudView.setAnchorPoint(lastTouchRawX - loc[0], lastTouchRawY - loc[1])
        } else {
            binding.radialHudView.setAnchorPoint(-1f, -1f)
        }
        binding.radialHudView.bringToFront()
        binding.radialHudView.alpha = 1f
        binding.radialHudView.visibility = View.VISIBLE
    }

    private fun handleAppHudAction(actionId: String, app: AppInfo, fromDock: Boolean, fromHome: Boolean = false) {
        val isPinnedDock = fromDock || app.packageName in currentSettings.dockApps
        when (actionId) {
            "app_open" -> {
                if (isSearchOpen) closeUnifiedSearch()
                launchApp(app, AppLaunchMode.NORMAL)
            }
            "app_split" -> {
                if (isSearchOpen) closeUnifiedSearch()
                launchApp(app, AppLaunchMode.SPLIT_SCREEN)
            }
            "app_dock" -> {
                if (currentSettings.lockLayout) {
                    notifyLayoutLocked()
                    return
                }
                lifecycleScope.launch {
                    if (isPinnedDock) {
                        preferences.unpinDockApp(app.packageName)
                        Toast.makeText(this@MainActivity, "${app.label} di-unpin dari Dock.", Toast.LENGTH_SHORT).show()
                    } else {
                        val ok = preferences.pinDockApp(app.packageName, maxSlots = LauncherPreferences.MAX_DOCK_ICONS)
                        Toast.makeText(
                            this@MainActivity,
                            if (ok) "${app.label} di-pin ke Dock." else "Dock sudah penuh (maksimal 7 ikon).",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            "app_home" -> {
                if (currentSettings.lockLayout) {
                    notifyLayoutLocked()
                    return
                }
                lifecycleScope.launch {
                    preferences.addHomeApp(app.packageName)
                    Toast.makeText(this@MainActivity, "${app.label} ditambahkan ke Home.", Toast.LENGTH_SHORT).show()
                }
            }
            "app_remove_home" -> {
                if (currentSettings.lockLayout) {
                    notifyLayoutLocked()
                    return
                }
                lifecycleScope.launch {
                    preferences.removeHomeApp(app.packageName)
                    Toast.makeText(this@MainActivity, "${app.label} dihapus dari layar utama.", Toast.LENGTH_SHORT).show()
                }
            }
            "app_info" -> showAppInfoShortcutDialog(app)
            "app_hide" -> lifecycleScope.launch {
                preferences.toggleHiddenApp(app.packageName)
                Toast.makeText(
                    this@MainActivity,
                    if (app.isHidden) "${app.label} ditampilkan kembali." else "${app.label} disembunyikan.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            "app_uninstall" -> {
                if (fromHome) {
                    if (currentSettings.lockLayout) {
                        notifyLayoutLocked()
                        return
                    }
                    lifecycleScope.launch {
                        preferences.removeHomeApp(app.packageName)
                        Toast.makeText(this@MainActivity, "${app.label} dihapus dari layar utama.", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    requestUninstallWithResult(app.packageName)
                }
            }
        }
    }

    private fun showAppInfoShortcutDialog(app: AppInfo) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_app_info_shortcut, null)
        val palette = ThemeManager.getPalette(ThemeManager.getThemeColor(this))
        view.findViewById<ImageView>(R.id.infoAppIcon).setImageDrawable(app.icon)
        view.findViewById<TextView>(R.id.infoAppName).text = app.label
        val version = app.versionName.ifBlank {
            runCatching { packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty() }.getOrDefault("")
        }
        view.findViewById<TextView>(R.id.infoAppMeta).text =
            "${app.packageName}${if (version.isNotBlank()) " · v$version" else ""}"

        val storageHeader = view.findViewById<TextView>(R.id.infoStorageHeader)
        val storageTotal = view.findViewById<TextView>(R.id.infoStorageTotal)
        val storageAppSize = view.findViewById<TextView>(R.id.infoStorageAppSize)
        val storageDataSize = view.findViewById<TextView>(R.id.infoStorageDataSize)
        val storageCacheSize = view.findViewById<TextView>(R.id.infoStorageCacheSize)
        val storageExternal = view.findViewById<TextView>(R.id.infoStorageExternal)
        val btnGrantUsage = view.findViewById<TextView>(R.id.btnInfoGrantUsage)
        storageHeader.setTextColor(palette.primary)
        btnGrantUsage.setTextColor(palette.primary)
        btnGrantUsage.setOnClickListener {
            dialog.dismiss()
            runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        }
        loadAppStorageUsage(
            packageName = app.packageName,
            totalTv = storageTotal,
            appTv = storageAppSize,
            dataTv = storageDataSize,
            cacheTv = storageCacheSize,
            externalTv = storageExternal,
            grantBtn = btnGrantUsage
        )

        val shortcutsContainer = view.findViewById<LinearLayout>(R.id.infoShortcutsContainer)
        val shortcuts = appRepository.getAppShortcuts(app.packageName)
        shortcutsContainer.removeAllViews()
        if (shortcuts.isNotEmpty()) {
            shortcuts.forEach { sc ->
                val tv = TextView(this).apply {
                    text = "• ${sc.label}"
                    textSize = 14f
                    setPadding(0, dp(6), 0, dp(6))
                }
                shortcutsContainer.addView(tv)
            }
        } else {
            view.findViewById<View>(R.id.infoShortcutsHeader).visibility = View.GONE
        }

        view.findViewById<View>(R.id.btnInfoOpen).setOnClickListener {
            dialog.dismiss()
            launchApp(app)
        }
        view.findViewById<View>(R.id.btnInfoUninstall).setOnClickListener {
            dialog.dismiss()
            requestUninstallWithResult(app.packageName)
        }
        view.findViewById<View>(R.id.btnInfoForceStop).setOnClickListener {
            dialog.dismiss()
            appRepository.openAppInfo(app.packageName)
        }
        view.findViewById<View>(R.id.btnInfoClearCache).setOnClickListener {
            dialog.dismiss()
            appRepository.openAppInfo(app.packageName)
        }
        dialog.setContentView(view)
        dialog.show()
    }

    private fun loadAppStorageUsage(
        packageName: String,
        totalTv: TextView,
        appTv: TextView,
        dataTv: TextView,
        cacheTv: TextView,
        externalTv: TextView,
        grantBtn: TextView
    ) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val hasUsage = PermissionHelper.hasUsageAccess(this@MainActivity)
                if (hasUsage) {
                    val ssm = getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
                    val stats = runCatching {
                        ssm?.queryStatsForPackage(
                            StorageManager.UUID_DEFAULT,
                            packageName,
                            Process.myUserHandle()
                        )
                    }.getOrNull()
                    if (stats != null) {
                        val appBytes = stats.appBytes
                        val cacheBytes = stats.cacheBytes
                        val dataBytes = (stats.dataBytes - cacheBytes).coerceAtLeast(0L)
                        val externalCache = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            stats.externalCacheBytes
                        } else {
                            0L
                        }
                        val totalBytes = appBytes + stats.dataBytes
                        return@withContext Triple(
                            longArrayOf(totalBytes, appBytes, dataBytes, cacheBytes, externalCache),
                            true,
                            ""
                        )
                    }
                }
                val apkBytes = runCatching {
                    val info = packageManager.getApplicationInfo(packageName, 0)
                    var sum = File(info.sourceDir).takeIf { it.exists() }?.length() ?: 0L
                    info.splitSourceDirs?.forEach { path ->
                        sum += File(path).takeIf { it.exists() }?.length() ?: 0L
                    }
                    sum
                }.getOrDefault(0L)
                Triple(longArrayOf(apkBytes, apkBytes, -1L, -1L, 0L), false, if (hasUsage) "unavailable" else "no_perm")
            }

            val sizes = result.first
            val hasFullStats = result.second
            val reason = result.third
            if (hasFullStats) {
                totalTv.text = "Total ${FileActionsHelper.formatSize(sizes[0])}"
                appTv.text = FileActionsHelper.formatSize(sizes[1])
                dataTv.text = FileActionsHelper.formatSize(sizes[2])
                cacheTv.text = FileActionsHelper.formatSize(sizes[3])
                if (sizes[4] > 0L) {
                    externalTv.text = "Cache eksternal: ${FileActionsHelper.formatSize(sizes[4])}"
                    externalTv.visibility = View.VISIBLE
                } else {
                    externalTv.visibility = View.GONE
                }
                grantBtn.visibility = View.GONE
            } else {
                totalTv.text = "APK ${FileActionsHelper.formatSize(sizes[0])}"
                appTv.text = FileActionsHelper.formatSize(sizes[1])
                dataTv.text = "Perlu izin"
                cacheTv.text = "Perlu izin"
                externalTv.visibility = View.GONE
                grantBtn.visibility = if (reason == "no_perm") View.VISIBLE else View.GONE
            }
        }
    }

    private fun showFileContextMenu(file: IndexedFileItem) {
        hideKeyboard(binding.root)
        if (isRadialHudOpen) closeRadialHud()
        hudActionTargetApp = null
        hudActionTargetFile = file
        hudActionTargetFromDock = false
        hudActionTargetFromHome = false
        isInteractingWithHudSliders = false
        val accent = AccentColorHelper.getColorInt(currentSettings.accentColor)
        val wedges = listOf(
            RadialHudView.HudWedge("file_open", "Buka", "Harpa Viewer", Color.parseColor("#38BDF8")),
            RadialHudView.HudWedge("file_harpa_manager", "HarpaMngr", "Buka Folder", Color.parseColor("#60A5FA")),
            RadialHudView.HudWedge("file_open_with", "Buka dgn", "Pilih Sistem", Color.parseColor("#34D399")),
            RadialHudView.HudWedge("file_detail", "Detail", "Salin Path", Color.parseColor("#2DD4BF")),
            RadialHudView.HudWedge("file_share", "Bagikan", "Kirim File", Color.parseColor("#F472B6")),
            RadialHudView.HudWedge("file_rename", "Rename", "Ganti Nama", Color.parseColor("#A78BFA")),
            RadialHudView.HudWedge("file_delete", "Hapus", "Konfirmasi 2x", Color.parseColor("#F87171"))
        )
        binding.radialHudView.setHudAppearance(
            currentSettings.hudSizePercent.coerceIn(85, 115),
            currentSettings.hudColorMode,
            accent
        )
        binding.radialHudView.setThemeOutlineColor(accent)
        currentHudLevel = "file"
        binding.radialHudView.enableNestedHold = false
        binding.radialHudView.allowCenterHoldBack = false
        binding.radialHudView.setCustomWedges(wedges, "FILE", file.name)
        val loc = IntArray(2)
        binding.radialHudView.getLocationOnScreen(loc)
        val anchorX = if (lastTouchRawX >= 0f) lastTouchRawX - loc[0] else -1f
        val anchorY = if (lastTouchRawY >= 0f) lastTouchRawY - loc[1] else -1f
        binding.radialHudView.setAnchorPoint(anchorX, anchorY)
        binding.radialHudView.setOpenedByLongPress(true)
        isRadialHudOpen = true
        hudPointerLockActive = true
        binding.hudSlidersCard.visibility = View.GONE
        binding.radialHudView.bringToFront()
        binding.radialHudView.alpha = 1f
        binding.radialHudView.visibility = View.VISIBLE
    }

    private fun handleFileHudAction(actionId: String, file: IndexedFileItem) {
        when (actionId) {
            "file_open" -> {
                FileActionsHelper.openFile(
                    this,
                    file,
                    com.harissabtulibur.harpalauncher.player.HarpaVidPlayActivity.SOURCE_SEARCH
                )
            }
            "file_harpa_manager" -> {
                val targetPath = file.path.ifBlank { "/storage/emulated/0" }
                val parentDir = File(targetPath).parentFile?.absolutePath ?: "/storage/emulated/0"
                startActivity(HarpaManagerActivity.createIntent(this, parentDir, highlightPath = targetPath))
            }
            "file_open_with" -> {
                // Langsung buka pemilih aplikasi sistem Android (tanpa floating list custom)
                FileActionsHelper.openExternal(this, file)
            }
            "file_detail" -> {
                val fullPath = file.path.ifBlank { file.contentUri }
                val extLabel = file.extension.ifBlank { file.name.substringAfterLast('.', "-") }.uppercase(Locale.ROOT)
                val detailText = "Nama: ${file.name}\n" +
                    "Ukuran: ${FileActionsHelper.formatSize(file.sizeBytes)}\n" +
                    "Folder: ${file.folderName}\n" +
                    "Ekstensi: $extLabel\n" +
                    "MIME: ${file.mimeType.ifBlank { "-" }}\n" +
                    "Diubah: ${FileActionsHelper.formatDate(file.dateModified)}\n\n" +
                    "Path Lengkap:\n$fullPath"
                val msgView = TextView(this).apply {
                    text = detailText
                    textSize = 13f
                    setPadding(dp(20), dp(14), dp(20), dp(8))
                    setTextIsSelectable(true)
                }
                AlertDialog.Builder(this)
                    .setTitle("Detail File")
                    .setView(msgView)
                    .setPositiveButton("Salin Path") { _, _ ->
                        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cb?.setPrimaryClip(ClipData.newPlainText("File Path", fullPath))
                        Toast.makeText(this, "Path disalin ke clipboard.", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Tutup", null)
                    .show()
            }
            "file_share" -> FileActionsHelper.shareFile(this, file)
            "file_delete" -> {
                // Double-layer confirmation dialog
                AlertDialog.Builder(this)
                    .setTitle("Hapus File (Langkah 1/2)")
                    .setMessage("Anda akan menghapus \"${file.name}\".\nLanjutkan ke konfirmasi akhir?")
                    .setPositiveButton("Lanjutkan") { _, _ ->
                        AlertDialog.Builder(this)
                            .setTitle("Konfirmasi Hapus Permanen (2/2)")
                            .setMessage("Yakin ingin menghapus permanen \"${file.name}\"?\n\nTindakan ini TIDAK DAPAT dibatalkan.")
                            .setPositiveButton("Ya, Hapus Permanen") { _, _ ->
                                if (FileActionsHelper.deleteFile(this, file)) {
                                    lifecycleScope.launch {
                                        fileIndexer.deleteFileRecord(file.path)
                                        performUnifiedSearch(binding.searchOverlay.searchInput.text?.toString().orEmpty(), immediate = true)
                                    }
                                    Toast.makeText(this, "File dihapus.", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(this, "Gagal menghapus file. Pastikan izin All Files / SAF aktif.", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .setNegativeButton("Batal", null)
                            .show()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            "file_rename" -> {
                val input = EditText(this).apply { setText(file.name) }
                AlertDialog.Builder(this)
                    .setTitle("Ganti Nama File")
                    .setView(input)
                    .setPositiveButton("Simpan") { _, _ ->
                        val renamed = FileActionsHelper.renameFile(this, file, input.text.toString())
                        if (renamed != null) {
                            lifecycleScope.launch {
                                fileIndexer.renameFileRecord(file.path, renamed.name, renamed.absolutePath)
                                performUnifiedSearch(binding.searchOverlay.searchInput.text?.toString().orEmpty(), immediate = true)
                            }
                            Toast.makeText(this, "Berhasil diganti menjadi ${renamed.name}", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, "Gagal mengganti nama file.", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
        }
    }

    private fun showOpenFileWithPicker(file: IndexedFileItem) {
        val labels = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()
        val seenPackages = HashSet<String>()

        labels.add("Harpa Viewer (Bawaan Launcher)")
        actions.add {
            if (FileViewerActivity.isSupported(file)) {
                runCatching { startActivity(FileViewerActivity.createIntent(this, file)) }
                    .onFailure { FileActionsHelper.openExternal(this, file) }
            } else {
                FileActionsHelper.openExternal(this, file)
            }
        }

        labels.add("Harpa Manager (Bawaan Launcher)")
        actions.add {
            val targetPath = file.path.ifBlank { "/storage/emulated/0" }
            startActivity(HarpaManagerActivity.createIntent(this, targetPath, targetPath))
        }

        val shareableUri = FileActionsHelper.resolveShareableUri(this, file)
        val mime = file.mimeType.ifBlank { "*/*" }
        val pm = packageManager

        if (shareableUri != null) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(shareableUri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val resolved = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(viewIntent, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(viewIntent, 0)
                }
            }.getOrDefault(emptyList())

            resolved.forEach { ri ->
                val pkg = ri.activityInfo?.packageName.orEmpty()
                if (pkg.isBlank() || pkg == packageName || !seenPackages.add(pkg)) return@forEach
                val appLabel = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                labels.add("$appLabel (Buka file)")
                actions.add {
                    val launch = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(shareableUri, mime)
                        setClassName(pkg, ri.activityInfo.name)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { startActivity(launch) }
                        .onFailure { FileActionsHelper.openExternal(this, file) }
                }
            }
        }

        val installedManagers = FolderOpener.getInstalledFileManagers(this)
        installedManagers.forEach { fm ->
            if (!seenPackages.add(fm.packageName)) return@forEach
            val tag = if (fm.isBuiltIn) "Explorer Bawaan" else "File Manager"
            labels.add("${fm.label} ($tag)")
            actions.add {
                val opened = if (shareableUri != null) {
                    val direct = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(shareableUri, mime)
                        setPackage(fm.packageName)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { startActivity(direct) }.isSuccess
                } else {
                    false
                }
                if (!opened) {
                    val folderPath = file.path.substringBeforeLast('/', "/storage/emulated/0")
                    val docUri = Uri.parse(
                        "content://com.android.externalstorage.documents/document/" +
                            Uri.encode("primary:" + FolderOpener.getRelativePath(folderPath))
                    )
                    val dirIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(docUri, "vnd.android.document/directory")
                        setPackage(fm.packageName)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val okDir = runCatching { startActivity(dirIntent) }.isSuccess
                    if (!okDir) {
                        val fallback = pm.getLaunchIntentForPackage(fm.packageName)
                        if (fallback != null) runCatching { startActivity(fallback) }
                    }
                }
            }
        }

        labels.add("Pilihan Sistem Lainnya...")
        actions.add { FileActionsHelper.openExternal(this, file) }

        AlertDialog.Builder(this)
            .setTitle("Buka ${file.name} dengan")
            .setItems(labels.toTypedArray()) { _, idx ->
                actions[idx].invoke()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun registerSystemSyncReceivers() {
        if (!isTimeReceiverRegistered) {
            val timeFilter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
            }
            runCatching {
                ContextCompat.registerReceiver(
                    this,
                    timeChangeReceiver,
                    timeFilter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                isTimeReceiverRegistered = true
            }
        }
        if (!isStorageReceiverRegistered) {
            val storageFilter = IntentFilter().apply {
                addAction(Intent.ACTION_MEDIA_MOUNTED)
                addAction(Intent.ACTION_MEDIA_UNMOUNTED)
                addAction(Intent.ACTION_MEDIA_REMOVED)
                addDataScheme("file")
            }
            runCatching {
                ContextCompat.registerReceiver(
                    this,
                    storageMountReceiver,
                    storageFilter,
                    ContextCompat.RECEIVER_EXPORTED
                )
                isStorageReceiverRegistered = true
            }
        }
    }

    private fun unregisterSystemSyncReceivers() {
        if (isTimeReceiverRegistered) {
            runCatching { unregisterReceiver(timeChangeReceiver) }
            isTimeReceiverRegistered = false
        }
        if (isStorageReceiverRegistered) {
            runCatching { unregisterReceiver(storageMountReceiver) }
            isStorageReceiverRegistered = false
        }
    }

    private fun scheduleNextClockTick() {
        clockSyncHandler.removeCallbacks(clockSyncRunnable)
        val nowMs = System.currentTimeMillis()
        val delayMs = (60_000L - (nowMs % 60_000L)) + 50L
        clockSyncHandler.postDelayed(clockSyncRunnable, delayMs)
    }

    private fun updateHomeClock() {
        val now = Date()
        val pattern = if (DateFormat.is24HourFormat(this)) "HH:mm" else "hh:mm"
        val formattedTime = SimpleDateFormat(pattern, Locale.getDefault()).format(now)
        binding.homeClockTime.text = formattedTime
        binding.statusBarClock.text = formattedTime
        binding.homeClockDate.text =
            SimpleDateFormat("EEEE, d MMMM", Locale("id", "ID")).format(now)
    }

    private fun getMissingRuntimePermissions(): List<String> {
        val runtimePermissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runtimePermissions.add(Manifest.permission.READ_MEDIA_IMAGES)
            runtimePermissions.add(Manifest.permission.READ_MEDIA_VIDEO)
            runtimePermissions.add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            runtimePermissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        runtimePermissions.add(Manifest.permission.READ_CONTACTS)
        return runtimePermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasMediaPermissionGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        } || PermissionHelper.hasAllFilesAccess()
    }

    private fun requestInitialPermissionsIfNeeded() {
        lifecycleScope.launch {
            if (preferences.isOnboardingPermissionsShown()) {
                startBackgroundFileIndexing()
                return@launch
            }
            val missingRuntime = getMissingRuntimePermissions()
            val missingSpecial = PermissionHelper.buildStatuses(this@MainActivity).filterNot { it.isGranted }
            if (missingRuntime.isEmpty() && missingSpecial.isEmpty()) {
                preferences.markOnboardingPermissionsShown()
                startBackgroundFileIndexing()
                return@launch
            }
            if (loadingDialog?.isShowing == true || pendingColdStartLoading) {
                pendingPermissionsPopup = true
            } else {
                showPermissionsOnboardingDialog()
            }
        }
    }

    private fun showPermissionsOnboardingDialog() {
        if (isFinishing || isDestroyed) return
        if (permissionsOnboardingDialog?.isShowing == true) {
            refreshPermissionsOnboardingRows()
            return
        }
        val palette = ThemeManager.getPalette(ThemeManager.getThemeColor(this))
        val view = layoutInflater.inflate(R.layout.dialog_permissions_onboarding, null)
        val card = view.findViewById<LinearLayout>(R.id.permOnboardingCard)
        card.background = ThemeManager.makeOutlinedDrawable(
            fillColor = Color.argb(246, 15, 23, 42),
            borderColor = ThemeManager.getOutlineColor(ThemeManager.getThemeColor(this), 220),
            cornerDp = 22f,
            strokeDp = 1.5f,
            density = resources.displayMetrics.density
        )
        permissionsOnboardingList = view.findViewById(R.id.permOnboardingList)

        val btnLater = view.findViewById<TextView>(R.id.btnPermSettingLater)
        btnLater.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor("#1E293B"))
            setStroke(dp(1), Color.parseColor("#334155"))
        }

        val btnSetupNow = view.findViewById<TextView>(R.id.btnPermSetupNow)
        btnSetupNow.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(palette.primary)
        }

        val dlg = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(true)
            .create()
        dlg.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setWindowAnimations(0)
        }
        dlg.setOnDismissListener {
            permissionsOnboardingDialog = null
            permissionsOnboardingList = null
        }

        btnLater.setOnClickListener {
            lifecycleScope.launch { preferences.markOnboardingPermissionsShown() }
            dlg.dismiss()
            startBackgroundFileIndexing()
        }

        btnSetupNow.setOnClickListener {
            val missingRuntime = getMissingRuntimePermissions()
            if (missingRuntime.isNotEmpty()) {
                runtimePermissionLauncher.launch(missingRuntime.toTypedArray())
                return@setOnClickListener
            }
            val nextSpecial = PermissionHelper.buildStatuses(this).firstOrNull { !it.isGranted }
            if (nextSpecial != null) {
                runCatching { startActivity(nextSpecial.intent) }
            } else {
                lifecycleScope.launch { preferences.markOnboardingPermissionsShown() }
                dlg.dismiss()
                startBackgroundFileIndexing()
                Toast.makeText(this, "Semua izin sudah aktif!", Toast.LENGTH_SHORT).show()
            }
        }

        permissionsOnboardingDialog = dlg
        refreshPermissionsOnboardingRows()
        runCatching { dlg.show() }
    }

    private fun refreshPermissionsOnboardingRows() {
        val list = permissionsOnboardingList ?: return
        list.removeAllViews()
        val palette = ThemeManager.getPalette(ThemeManager.getThemeColor(this))

        fun addRow(title: String, desc: String, granted: Boolean, onTap: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.parseColor("#1E293B"))
                    setStroke(dp(1), if (granted) Color.parseColor("#10B981") else Color.parseColor("#334155"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener { onTap() }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            }
            textCol.addView(TextView(this).apply {
                text = title
                textSize = 13f
                setTextColor(Color.WHITE)
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            textCol.addView(TextView(this).apply {
                text = desc
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
            })

            val badge = TextView(this).apply {
                text = if (granted) "Aktif" else "Belum"
                textSize = 10.5f
                setTextColor(if (granted) Color.parseColor("#10B981") else palette.iconTint)
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(if (granted) Color.parseColor("#2210B981") else Color.parseColor("#2638BDF8"))
                }
            }

            row.addView(textCol)
            row.addView(badge)
            list.addView(row)
        }

        val mediaGranted = hasMediaPermissionGranted()
        addRow(
            title = "Penyimpanan & Media",
            desc = "Membaca foto, video, musik & dokumen untuk Search serta Harpa Manager.",
            granted = mediaGranted
        ) {
            val missing = getMissingRuntimePermissions().filter { it != Manifest.permission.READ_CONTACTS }
            if (missing.isNotEmpty()) {
                runtimePermissionLauncher.launch(missing.toTypedArray())
            } else {
                val uri = Uri.fromParts("package", packageName, null)
                runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }
            }
        }

        val contactsGranted = contactRepository.hasContactsPermission()
        addRow(
            title = "Kontak",
            desc = "Menampilkan hasil kontak & WhatsApp langsung di Search Bar.",
            granted = contactsGranted
        ) {
            if (!contactsGranted) {
                runtimePermissionLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
            }
        }

        PermissionHelper.buildStatuses(this).forEach { status ->
            addRow(
                title = status.title,
                desc = status.description,
                granted = status.isGranted
            ) {
                runCatching { startActivity(status.intent) }
                    .onFailure {
                        Toast.makeText(this, "Tidak dapat membuka setelan ${status.title}.", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    private fun checkSpecialPermissionsSequentially() {
        showPermissionsOnboardingDialog()
    }

    private fun autoIndexOnFirstPermissionGrant() {
        val hasMedia = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        } || PermissionHelper.hasAllFilesAccess()

        val hasContacts = contactRepository.hasContactsPermission()

        lifecycleScope.launch {
            if (hasMedia && currentSettings.fileSearchEnabled) {
                fileIndexer.registerObserver(currentSettings.indexedFolders, currentSettings.safStorageTreeUris)
                val indexEmpty = withContext(Dispatchers.IO) {
                    runCatching { fileIndexer.getIndexedCount() == 0 }.getOrDefault(true)
                }
                if (!preferences.isAutoIndexedMedia() || indexEmpty) {
                    preferences.markAutoIndexedMedia()
                    startBackgroundFileIndexing(forceImmediate = indexEmpty)
                }
            }
            if (hasContacts && !preferences.isAutoIndexedContacts()) {
                preferences.markAutoIndexedContacts()
                activityRepository.ensureIndexedInBackground()
            }
        }
    }

    private fun startBackgroundFileIndexing(forceImmediate: Boolean = false) {
        if (!currentSettings.fileSearchEnabled) return
        FileIndexWorker.enqueueOneTimeIfNeeded(this, replace = forceImmediate)
        FileIndexWorker.schedulePeriodic(this)
    }

    private fun showKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun beginAddWidget(widget: WidgetInfoItem) {
        val provider = ComponentName(widget.packageName, widget.className)
        val appWidgetId = runCatching { appWidgetHost.allocateAppWidgetId() }.getOrElse {
            Toast.makeText(this, "Gagal mengalokasikan ID widget.", Toast.LENGTH_SHORT).show()
            return
        }
        pendingWidgetId = appWidgetId
        pendingWidgetProvider = provider
        val realCount = desktopAdapter.getRealPageCount().coerceAtLeast(1)
        pendingWidgetPage = binding.desktopViewPager.currentItem.coerceIn(0, realCount - 1)

        val bound = runCatching {
            appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, provider)
        }.getOrDefault(false)

        if (bound) {
            val info = runCatching { appWidgetManager.getAppWidgetInfo(appWidgetId) }.getOrNull()
            if (info != null) {
                continueWithWidgetConfiguration(appWidgetId, info)
            } else {
                finalizePlacedWidget(appWidgetId, provider, null)
            }
        } else {
            val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            }
            runCatching {
                widgetBindLauncher.launch(bindIntent)
            }.onFailure {
                cleanupPendingWidget()
                Toast.makeText(this, "Perangkat menolak izin pemasangan widget ini.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun continueWithWidgetConfiguration(appWidgetId: Int, info: AppWidgetProviderInfo) {
        val provider = info.provider ?: pendingWidgetProvider ?: run {
            cleanupPendingWidget()
            return
        }
        if (info.configure != null) {
            val configIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                component = info.configure
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val launched = runCatching {
                widgetConfigLauncher.launch(configIntent)
            }.isSuccess
            if (!launched) {
                finalizePlacedWidget(appWidgetId, provider, info)
            }
        } else {
            finalizePlacedWidget(appWidgetId, provider, info)
        }
    }

    private fun finalizePlacedWidget(appWidgetId: Int, provider: ComponentName, info: AppWidgetProviderInfo?) {
        val rawMinH = info?.minHeight ?: 0
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val estimatedDp = if (rawMinH > 0) (rawMinH / density).toInt() else 132
        val targetHeightDp = estimatedDp.coerceIn(96, 260)
        val targetPage = pendingWidgetPage

        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        pendingWidgetProvider = null

        val placed = PlacedWidgetItem(
            appWidgetId = appWidgetId,
            providerPackage = provider.packageName,
            providerClass = provider.className,
            pageIndex = targetPage,
            heightDp = targetHeightDp
        )
        lifecycleScope.launch {
            preferences.addPlacedWidget(placed)
            if (isDrawerOpen) closeDrawer()
            binding.desktopViewPager.post {
                binding.desktopViewPager.setCurrentItem(targetPage, false)
            }
            Toast.makeText(this@MainActivity, "Widget dipasang di Halaman ${targetPage + 1}.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cleanupPendingWidget() {
        val id = pendingWidgetId
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        pendingWidgetProvider = null
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            runCatching { appWidgetHost.deleteAppWidgetId(id) }
        }
    }

    private fun getOrCreateWidgetView(item: PlacedWidgetItem): AppWidgetHostView? {
        widgetViewCache[item.appWidgetId]?.let { return it }
        val info = runCatching { appWidgetManager.getAppWidgetInfo(item.appWidgetId) }.getOrNull() ?: return null
        val hostView = runCatching {
            appWidgetHost.createView(this, item.appWidgetId, info)
        }.getOrNull() ?: return null
        hostView.setAppWidget(item.appWidgetId, info)
        widgetViewCache[item.appWidgetId] = hostView
        return hostView
    }

    private fun showWidgetOptionsDialog(item: PlacedWidgetItem) {
        if (currentSettings.lockLayout) {
            notifyLayoutLocked()
            return
        }
        val options = arrayOf(
            "Ubah Tinggi Widget",
            "Pindah ke Halaman Lain",
            "Hapus Widget"
        )
        AlertDialog.Builder(this)
            .setTitle("Opsi Widget")
            .setItems(options) { _, idx ->
                when (idx) {
                    0 -> {
                        val sizeLabels = arrayOf("Pendek (96 dp)", "Sedang (144 dp)", "Besar (200 dp)", "Ekstra Besar (260 dp)")
                        val sizeValues = arrayOf(96, 144, 200, 260)
                        AlertDialog.Builder(this)
                            .setTitle("Tinggi Widget")
                            .setItems(sizeLabels) { _, sIdx ->
                                lifecycleScope.launch {
                                    preferences.updatePlacedWidgetHeight(item.appWidgetId, sizeValues[sIdx])
                                }
                            }
                            .show()
                    }
                    1 -> {
                        val total = desktopAdapter.getRealPageCount().coerceAtLeast(1)
                        val pageLabels = (0 until total).map { "Halaman ${it + 1}" }.toTypedArray()
                        AlertDialog.Builder(this)
                            .setTitle("Pindahkan Widget")
                            .setItems(pageLabels) { _, target ->
                                lifecycleScope.launch {
                                    preferences.movePlacedWidgetToPage(item.appWidgetId, target)
                                    binding.desktopViewPager.setCurrentItem(target, true)
                                }
                            }
                            .show()
                    }
                    2 -> {
                        widgetViewCache.remove(item.appWidgetId)
                        runCatching { appWidgetHost.deleteAppWidgetId(item.appWidgetId) }
                        lifecycleScope.launch {
                            preferences.removePlacedWidget(item.appWidgetId)
                            Toast.makeText(this@MainActivity, "Widget dihapus.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val APPWIDGET_HOST_ID = 2048
    }
}

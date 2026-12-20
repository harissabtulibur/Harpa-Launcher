package com.harissabtulibur.harislauncher

import android.Manifest
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.harissabtulibur.harislauncher.data.AppInfo
import com.harissabtulibur.harislauncher.data.AppRepository
import com.harissabtulibur.harislauncher.data.FileCategory
import com.harissabtulibur.harislauncher.data.IndexedFileItem
import com.harissabtulibur.harislauncher.data.LauncherPreferences
import com.harissabtulibur.harislauncher.data.LauncherSettings
import com.harissabtulibur.harislauncher.data.NovaActionItem
import com.harissabtulibur.harislauncher.data.SearchFilter
import com.harissabtulibur.harislauncher.data.SearchResultItem
import com.harissabtulibur.harislauncher.data.SystemSettingItem
import com.harissabtulibur.harislauncher.data.WidgetInfoItem
import com.harissabtulibur.harislauncher.data.indexer.FileIndexer
import com.harissabtulibur.harislauncher.data.system.SystemSettingMap
import com.harissabtulibur.harislauncher.databinding.ActivityMainBinding
import com.harissabtulibur.harislauncher.system.NovaActionManager
import com.harissabtulibur.harislauncher.system.PackageChangeReceiver
import com.harissabtulibur.harislauncher.system.PermissionHelper
import com.harissabtulibur.harislauncher.ui.desktop.DesktopPagerAdapter
import com.harissabtulibur.harislauncher.ui.desktop.DockAdapter
import com.harissabtulibur.harislauncher.ui.drawer.AppDrawerAdapter
import com.harissabtulibur.harislauncher.ui.drawer.WidgetsAdapter
import com.harissabtulibur.harislauncher.ui.search.SearchAdapter
import com.harissabtulibur.harislauncher.ui.settings.LauncherSettingsActivity
import com.harissabtulibur.harislauncher.util.FileActionsHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var preferences: LauncherPreferences
    private lateinit var appRepository: AppRepository
    private lateinit var fileIndexer: FileIndexer
    private lateinit var novaActionManager: NovaActionManager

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
    private var isDrawerOpen = false
    private var isSearchOpen = false
    private var searchJob: Job? = null

    private lateinit var gestureDetector: GestureDetector
    private lateinit var scaleGestureDetector: ScaleGestureDetector

    private val runtimePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            startBackgroundFileIndexing()
        }
        checkSpecialPermissionsSequentially()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Keep screen on at Home and run clean fullscreen mode
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyImmersiveSystemBars()

        val app = application as HarisLauncherApp
        preferences = app.preferences
        fileIndexer = app.fileIndexer
        appRepository = AppRepository(this)
        novaActionManager = NovaActionManager(
            context = this,
            onOpenDrawer = { openDrawer() },
            onOpenSearch = { openUnifiedSearch() }
        )

        setupAdapters()
        setupSearchBarAndFilters()
        setupDrawerControls()
        setupGestures()
        setupBackNavigation()
        observeSettings()
        observePackageChanges()
        updateHomeClock()

        requestInitialPermissionsIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveSystemBars()
        updateHomeClock()
        if (currentSettings.fileSearchEnabled) {
            fileIndexer.registerObserver(currentSettings.indexedFolders)
        }
    }

    override fun onPause() {
        super.onPause()
        fileIndexer.unregisterObserver()
    }

    private fun applyImmersiveSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars())
                controller.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
        }
    }

    private fun setupAdapters() {
        desktopAdapter = DesktopPagerAdapter(
            onAppClick = { launchApp(it) },
            onAppLongClick = { showAppContextMenu(it) },
            onEmptyLongClick = { showHomeOptionsBottomSheet() }
        )
        binding.desktopViewPager.adapter = desktopAdapter
        binding.desktopViewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                renderPageIndicators(position, desktopAdapter.itemCount)
                if (currentSettings.wallpaperScrolling && desktopAdapter.itemCount > 1) {
                    val offset = position.toFloat() / (desktopAdapter.itemCount - 1).coerceAtLeast(1)
                    runCatching {
                        WallpaperManager.getInstance(this@MainActivity)
                            .setWallpaperOffsets(binding.root.windowToken, offset, 0.5f)
                    }
                }
            }
        })

        dockAdapter = DockAdapter(
            onAppClick = { launchApp(it) },
            onAppLongClick = { showAppContextMenu(it) }
        )
        binding.dockRecyclerView.apply {
            layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
            adapter = dockAdapter
        }

        drawerAdapter = AppDrawerAdapter(
            onAppClick = { launchApp(it) },
            onAppLongClick = { showAppContextMenu(it) },
            onArrowClick = { showAppInfoShortcutDialog(it) }
        )
        binding.drawerLayout.drawerAppsRecyclerView.adapter = drawerAdapter

        widgetsAdapter = WidgetsAdapter(
            onWidgetClick = { widget ->
                Toast.makeText(
                    this,
                    "Widget ${widget.label} (${widget.minWidthDp}x${widget.minHeightDp}dp) siap ditambahkan.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
        binding.drawerLayout.drawerWidgetsRecyclerView.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = widgetsAdapter
        }

        searchAdapter = SearchAdapter(
            onActionClick = { action ->
                closeUnifiedSearch()
                novaActionManager.execute(action.id)
            },
            onAppClick = { app ->
                closeUnifiedSearch()
                launchApp(app)
            },
            onAppArrowClick = { app -> showAppInfoShortcutDialog(app) },
            onAppLongClick = { app -> showAppContextMenu(app) },
            onSettingClick = { setting ->
                closeUnifiedSearch()
                SystemSettingMap.openSetting(this, setting)
            },
            onFileClick = { file ->
                closeUnifiedSearch()
                FileActionsHelper.openFile(this, file)
            },
            onFileLongClick = { file -> showFileContextMenu(file) },
            onWebFallbackClick = { query ->
                val url = "https://www.google.com/search?q=" + Uri.encode(query)
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                closeUnifiedSearch()
            }
        )
        binding.searchOverlay.searchResultsRecyclerView.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = searchAdapter
        }
    }

    private fun setupSearchBarAndFilters() {
        binding.homeSearchBar.setOnClickListener { openUnifiedSearch() }
        binding.homeSearchMic.setOnClickListener {
            openUnifiedSearch()
            Toast.makeText(this, "Ketik nama aplikasi, file, aksi, atau setelan.", Toast.LENGTH_SHORT).show()
        }
        binding.homeSettingsButton.setOnClickListener {
            startActivity(Intent(this, LauncherSettingsActivity::class.java))
        }

        binding.searchOverlay.searchBackButton.setOnClickListener { closeUnifiedSearch() }
        binding.searchOverlay.searchClearButton.setOnClickListener {
            binding.searchOverlay.searchInput.setText("")
        }

        // Build Filter Chips: Semua, Apps, Files, Images, Video, Docs, Audio, Settings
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
                    performUnifiedSearch(binding.searchOverlay.searchInput.text?.toString().orEmpty())
                }
            }
            chipGroup.addView(chip)
        }

        binding.searchOverlay.searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString().orEmpty()
                binding.searchOverlay.searchClearButton.visibility =
                    if (query.isNotEmpty()) View.VISIBLE else View.GONE
                performUnifiedSearch(query)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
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

    private fun switchDrawerTab(tab: String) {
        activeDrawerTab = tab
        val drawer = binding.drawerLayout
        val isApps = tab == "apps"
        drawer.drawerAppsRecyclerView.visibility = if (isApps) View.VISIBLE else View.GONE
        drawer.drawerWidgetsRecyclerView.visibility = if (tab == "widgets") View.VISIBLE else View.GONE

        drawer.tabApps.alpha = if (isApps) 1f else 0.6f
        drawer.tabWidgets.alpha = if (tab == "widgets") 1f else 0.6f
        drawer.tabSearch.alpha = if (tab == "search") 1f else 0.6f

        if (tab == "widgets" && allWidgets.isEmpty()) {
            lifecycleScope.launch {
                allWidgets = appRepository.loadAvailableWidgets()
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
                if (e1 == null || isDrawerOpen || isSearchOpen) return false
                val diffY = e2.y - e1.y
                val diffX = e2.x - e1.x
                if (kotlin.math.abs(diffY) > kotlin.math.abs(diffX) && kotlin.math.abs(diffY) > 120) {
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
                if (!isDrawerOpen && !isSearchOpen) {
                    executeGestureAction(currentSettings.gestureDoubleTap)
                    return true
                }
                return false
            }

            override fun onLongPress(e: MotionEvent) {
                if (!isDrawerOpen && !isSearchOpen) {
                    showHomeOptionsBottomSheet()
                }
            }
        })

        scaleGestureDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScaleEnd(detector: ScaleGestureDetector) {
                    if (detector.scaleFactor < 0.85f && !isDrawerOpen && !isSearchOpen) {
                        executeGestureAction(currentSettings.gesturePinch)
                    }
                }
            }
        )

        binding.desktopTouchOverlay.setOnTouchListener { _, event ->
            scaleGestureDetector.onTouchEvent(event)
            gestureDetector.onTouchEvent(event)
            false
        }
    }

    private fun executeGestureAction(action: String) {
        when (action) {
            "app_drawer" -> openDrawer()
            "search" -> openUnifiedSearch()
            "notifications" -> novaActionManager.execute("expand_notifications")
            "lock_screen" -> novaActionManager.execute("lock_screen")
            "overview" -> showHomeOptionsBottomSheet()
            "nothing" -> Unit
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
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

    private fun observeSettings() {
        lifecycleScope.launch {
            preferences.settingsFlow.collectLatest { settings ->
                currentSettings = settings
                applyThemeMode(settings.darkMode)
                applyLauncherAppearance(settings)
                reloadApps()
                if (settings.fileSearchEnabled) {
                    fileIndexer.registerObserver(settings.indexedFolders)
                }
            }
        }
    }

    private fun observePackageChanges() {
        lifecycleScope.launch {
            PackageChangeReceiver.events.collectLatest { event ->
                if (event.type == PackageChangeReceiver.EventType.ADDED &&
                    currentSettings.addNewAppsToHome
                ) {
                    preferences.addHomeApp(event.packageName)
                } else if (event.type == PackageChangeReceiver.EventType.REMOVED) {
                    preferences.removeHomeApp(event.packageName)
                }
                reloadApps()
            }
        }
    }

    private fun reloadApps() {
        lifecycleScope.launch {
            val loaded = appRepository.loadInstalledApps(
                hiddenPackages = currentSettings.hiddenApps,
                homePackages = currentSettings.homeApps.toSet(),
                iconTheme = currentSettings.iconTheme
            )
            allInstalledApps = loaded

            val visibleApps = loaded.filterNot { it.packageName in currentSettings.hiddenApps }
            val homePackages = currentSettings.homeApps
            val homeApps = if (homePackages.isEmpty()) {
                visibleApps.take(currentSettings.desktopColumns * 3)
            } else {
                homePackages.mapNotNull { pkg -> visibleApps.find { it.packageName == pkg } }
            }

            val pageSize = (currentSettings.desktopColumns * currentSettings.desktopRows).coerceAtLeast(8)
            val pages = homeApps.chunked(pageSize).ifEmpty { listOf(emptyList()) }
            desktopAdapter.updateData(
                pages = pages,
                columns = currentSettings.desktopColumns,
                iconSizePercent = currentSettings.iconSize,
                showLabels = currentSettings.showLabels
            )
            renderPageIndicators(binding.desktopViewPager.currentItem, pages.size)

            val dockApps = if (currentSettings.dockApps.isEmpty()) {
                visibleApps.take(currentSettings.dockIcons * currentSettings.dockPages)
            } else {
                currentSettings.dockApps.mapNotNull { pkg -> visibleApps.find { it.packageName == pkg } }
            }
            dockAdapter.updateData(
                apps = dockApps,
                iconSizePercent = currentSettings.iconSize,
                maxVisible = currentSettings.dockIcons
            )

            filterDrawerApps(binding.drawerLayout.drawerSearchInput.text?.toString().orEmpty())
        }
    }

    private fun filterDrawerApps(query: String) {
        val visible = allInstalledApps.filterNot { it.packageName in currentSettings.hiddenApps }
        val filtered = if (query.isBlank()) {
            visible
        } else {
            val q = query.trim().lowercase(Locale.ROOT)
            visible.filter {
                it.label.lowercase(Locale.ROOT).contains(q) ||
                    it.packageName.lowercase(Locale.ROOT).contains(q)
            }
        }
        drawerAdapter.updateConfig(
            style = currentSettings.drawerStyle,
            iconSizePercent = currentSettings.iconSize,
            showLabels = currentSettings.showLabels
        )
        val layoutManager = when (currentSettings.drawerStyle) {
            "list" -> LinearLayoutManager(this)
            "horizontal" -> GridLayoutManager(this, currentSettings.drawerGrid, GridLayoutManager.HORIZONTAL, false)
            else -> GridLayoutManager(this, currentSettings.drawerGrid)
        }
        binding.drawerLayout.drawerAppsRecyclerView.layoutManager = layoutManager
        drawerAdapter.submitList(filtered)
    }

    private fun applyLauncherAppearance(settings: LauncherSettings) {
        // Search Bar style (Nova vs Pixel)
        val searchBgRes = if (settings.searchBarStyle == "pixel") {
            R.drawable.bg_search_pixel
        } else {
            R.drawable.bg_search_nova
        }
        binding.homeSearchBar.setBackgroundResource(searchBgRes)

        // Dock visibility and background (Rect / Rounded / None)
        binding.dockContainer.visibility = if (settings.dockEnabled) View.VISIBLE else View.GONE
        val dockBgRes = when (settings.dockBackground) {
            "rect" -> R.drawable.bg_dock_rect
            "none" -> android.R.color.transparent
            else -> R.drawable.bg_dock_rounded
        }
        binding.dockContainer.setBackgroundResource(dockBgRes)

        // Drawer Search & Tab Bar visibility
        binding.drawerLayout.drawerSearchContainer.visibility =
            if (settings.drawerSearchBar) View.VISIBLE else View.GONE
        binding.drawerLayout.drawerTabsContainer.visibility =
            if (settings.drawerTabBar) View.VISIBLE else View.GONE

        // Drawer Background (Putih / Hitam / Blur / Transparan)
        val bgColor = when (settings.drawerBackground) {
            "putih" -> Color.parseColor("#F8FAFC")
            "hitam" -> Color.parseColor("#0B0F17")
            "transparan" -> Color.parseColor("#880F172A")
            else -> Color.parseColor("#CC111827")
        }
        binding.drawerLayout.root.setBackgroundColor(bgColor)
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

    private fun renderPageIndicators(selected: Int, total: Int) {
        val container = binding.pageIndicatorContainer
        container.removeAllViews()
        val count = total.coerceAtLeast(1)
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
    }

    private fun openDrawer() {
        isDrawerOpen = true
        binding.drawerLayout.root.visibility = View.VISIBLE
        binding.drawerLayout.root.alpha = 0f
        binding.drawerLayout.root.translationY = dp(64).toFloat()
        binding.drawerLayout.root.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(200)
            .start()
        switchDrawerTab("apps")
    }

    private fun closeDrawer() {
        isDrawerOpen = false
        hideKeyboard(binding.drawerLayout.drawerSearchInput)
        binding.drawerLayout.root.animate()
            .alpha(0f)
            .translationY(dp(64).toFloat())
            .setDuration(180)
            .withEndAction {
                binding.drawerLayout.root.visibility = View.GONE
            }
            .start()
    }

    private fun openUnifiedSearch(initialQuery: String = "") {
        isSearchOpen = true
        binding.searchOverlay.root.visibility = View.VISIBLE
        binding.searchOverlay.searchInput.setText(initialQuery)
        binding.searchOverlay.searchInput.setSelection(initialQuery.length)
        binding.searchOverlay.searchInput.requestFocus()
        showKeyboard(binding.searchOverlay.searchInput)
        performUnifiedSearch(initialQuery)
    }

    private fun closeUnifiedSearch() {
        isSearchOpen = false
        hideKeyboard(binding.searchOverlay.searchInput)
        binding.searchOverlay.root.visibility = View.GONE
    }

    private fun performUnifiedSearch(rawQuery: String) {
        searchJob?.cancel()
        searchJob = lifecycleScope.launch {
            delay(80L)
            val query = rawQuery.trim()
            val results = mutableListOf<SearchResultItem>()

            val includeAll = activeFilter == SearchFilter.ALL
            val includeApps = includeAll || activeFilter == SearchFilter.APPS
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

            // 1. Nova Actions
            if (includeAll && query.isNotEmpty()) {
                val actions = novaActionManager.search(query)
                if (actions.isNotEmpty()) {
                    results.add(SearchResultItem.Header("Nova Actions", actions.size))
                    actions.forEach { results.add(SearchResultItem.NovaAction(it)) }
                }
            }

            // 2. Installed Apps
            if (includeApps) {
                val apps = if (query.isEmpty()) {
                    allInstalledApps.take(8)
                } else {
                    val q = query.lowercase(Locale.ROOT)
                    allInstalledApps.filter {
                        it.label.lowercase(Locale.ROOT).contains(q) ||
                            it.packageName.lowercase(Locale.ROOT).contains(q)
                    }.take(20)
                }
                if (apps.isNotEmpty()) {
                    results.add(SearchResultItem.Header("Aplikasi Terpasang", apps.size))
                    apps.forEach { results.add(SearchResultItem.App(it)) }
                }
            }

            // 3. System Settings (48 keyword-to-Intent mappings)
            if (includeSettings) {
                val settings = if (query.isEmpty()) {
                    SystemSettingMap.allSettings.take(6)
                } else {
                    SystemSettingMap.search(query)
                }
                if (settings.isNotEmpty()) {
                    results.add(SearchResultItem.Header("Setelan Sistem", settings.size))
                    settings.forEach { results.add(SearchResultItem.Setting(it)) }
                }
            }

            // 4. Indexed Files (Room + MediaStore)
            if (includeFiles) {
                val fileCategory = when (activeFilter) {
                    SearchFilter.IMAGES -> FileCategory.IMAGE
                    SearchFilter.VIDEO -> FileCategory.VIDEO
                    SearchFilter.DOCS -> FileCategory.DOCUMENT
                    SearchFilter.AUDIO -> FileCategory.AUDIO
                    else -> null
                }
                val files = fileIndexer.search(query, fileCategory)
                if (files.isNotEmpty()) {
                    results.add(SearchResultItem.Header("File Lokal", files.size))
                    files.take(25).forEach { results.add(SearchResultItem.FileEntry(it)) }
                }
            }

            // 5. Web Fallback when no local result matches
            val hasRealResults = results.any { it !is SearchResultItem.Header }
            if (!hasRealResults && query.isNotEmpty()) {
                results.add(SearchResultItem.WebFallback(query))
            }

            searchAdapter.submitList(results)
        }
    }

    private fun launchApp(app: AppInfo) {
        if (!appRepository.launchApp(app.packageName)) {
            Toast.makeText(this, "Tidak dapat membuka ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showHomeOptionsBottomSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_home_options, null)
        view.findViewById<View>(R.id.optionWallpaper).setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
        }
        view.findViewById<View>(R.id.optionWidgets).setOnClickListener {
            dialog.dismiss()
            openDrawer()
            switchDrawerTab("widgets")
        }
        view.findViewById<View>(R.id.optionSettings).setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, LauncherSettingsActivity::class.java))
        }
        view.findViewById<View>(R.id.optionNovaActions).setOnClickListener {
            dialog.dismiss()
            showNovaActionsDialog()
        }
        dialog.setContentView(view)
        dialog.show()
    }

    private fun showNovaActionsDialog() {
        val titles = novaActionManager.actions.map { "${it.title} — ${it.subtitle}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Nova Actions")
            .setItems(titles) { _, index ->
                novaActionManager.execute(novaActionManager.actions[index].id)
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun showAppContextMenu(app: AppInfo) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_app_actions, null)
        view.findViewById<ImageView>(R.id.actionAppIcon).setImageDrawable(app.icon)
        view.findViewById<TextView>(R.id.actionAppTitle).text = app.label
        view.findViewById<TextView>(R.id.actionAppPackage).text = app.packageName

        view.findViewById<View>(R.id.btnActionOpen).setOnClickListener {
            dialog.dismiss()
            launchApp(app)
        }
        view.findViewById<View>(R.id.btnActionInfo).setOnClickListener {
            dialog.dismiss()
            showAppInfoShortcutDialog(app)
        }
        view.findViewById<View>(R.id.btnActionUninstall).setOnClickListener {
            dialog.dismiss()
            appRepository.requestUninstall(app.packageName)
        }
        view.findViewById<View>(R.id.btnActionAddToHome).setOnClickListener {
            dialog.dismiss()
            lifecycleScope.launch {
                preferences.addHomeApp(app.packageName)
                Toast.makeText(this@MainActivity, "${app.label} ditambahkan ke Home.", Toast.LENGTH_SHORT).show()
            }
        }
        val hideLabel = view.findViewById<TextView>(R.id.labelActionHide)
        hideLabel.text = if (app.isHidden) "Tampilkan" else "Sembunyikan"
        view.findViewById<View>(R.id.btnActionHide).setOnClickListener {
            dialog.dismiss()
            lifecycleScope.launch {
                preferences.toggleHiddenApp(app.packageName)
                Toast.makeText(
                    this@MainActivity,
                    if (app.isHidden) "${app.label} ditampilkan kembali." else "${app.label} disembunyikan.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        dialog.setContentView(view)
        dialog.show()
    }

    private fun showAppInfoShortcutDialog(app: AppInfo) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_app_info_shortcut, null)
        view.findViewById<ImageView>(R.id.infoAppIcon).setImageDrawable(app.icon)
        view.findViewById<TextView>(R.id.infoAppName).text = app.label
        view.findViewById<TextView>(R.id.infoAppMeta).text =
            "${app.packageName}${if (app.versionName.isNotBlank()) " · v${app.versionName}" else ""}"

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
            appRepository.requestUninstall(app.packageName)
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

    private fun showFileContextMenu(file: IndexedFileItem) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_file_actions, null)
        view.findViewById<TextView>(R.id.fileMenuTitle).text = file.name
        view.findViewById<TextView>(R.id.fileMenuMeta).text =
            "${FileActionsHelper.formatSize(file.sizeBytes)} · ${file.folderName}"

        view.findViewById<View>(R.id.btnFileShare).setOnClickListener {
            dialog.dismiss()
            FileActionsHelper.shareFile(this, file)
        }
        view.findViewById<View>(R.id.btnFileDelete).setOnClickListener {
            dialog.dismiss()
            AlertDialog.Builder(this)
                .setTitle("Hapus File")
                .setMessage("Yakin ingin menghapus ${file.name}?")
                .setPositiveButton("Hapus") { _, _ ->
                    if (FileActionsHelper.deleteFile(file)) {
                        lifecycleScope.launch {
                            fileIndexer.deleteFileRecord(file.path)
                            performUnifiedSearch(binding.searchOverlay.searchInput.text?.toString().orEmpty())
                        }
                        Toast.makeText(this, "File dihapus.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Gagal menghapus file. Pastikan izin All Files aktif.", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        view.findViewById<View>(R.id.btnFileRename).setOnClickListener {
            dialog.dismiss()
            val input = EditText(this).apply { setText(file.name) }
            AlertDialog.Builder(this)
                .setTitle("Ganti Nama File")
                .setView(input)
                .setPositiveButton("Simpan") { _, _ ->
                    val renamed = FileActionsHelper.renameFile(file, input.text.toString())
                    if (renamed != null) {
                        lifecycleScope.launch {
                            fileIndexer.renameFileRecord(file.path, renamed.name, renamed.absolutePath)
                            performUnifiedSearch(binding.searchOverlay.searchInput.text?.toString().orEmpty())
                        }
                        Toast.makeText(this, "Berhasil diganti menjadi ${renamed.name}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Gagal mengganti nama file.", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        view.findViewById<View>(R.id.btnFileDetails).setOnClickListener {
            dialog.dismiss()
            AlertDialog.Builder(this)
                .setTitle("Detail File")
                .setMessage(
                    "Nama: ${file.name}\n" +
                        "Ukuran: ${FileActionsHelper.formatSize(file.sizeBytes)}\n" +
                        "Folder: ${file.folderName}\n" +
                        "Path: ${file.path}\n" +
                        "Diubah: ${FileActionsHelper.formatDate(file.dateModified)}"
                )
                .setPositiveButton("Tutup", null)
                .show()
        }
        view.findViewById<View>(R.id.btnFileOpenFolder).setOnClickListener {
            dialog.dismiss()
            FileActionsHelper.openContainingFolder(this, file)
        }
        dialog.setContentView(view)
        dialog.show()
    }

    private fun updateHomeClock() {
        val now = Date()
        binding.homeClockTime.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        binding.homeClockDate.text =
            SimpleDateFormat("EEEE, d MMMM", Locale("id", "ID")).format(now)
    }

    private fun requestInitialPermissionsIfNeeded() {
        lifecycleScope.launch {
            if (preferences.isOnboardingPermissionsShown()) {
                startBackgroundFileIndexing()
                return@launch
            }
            preferences.markOnboardingPermissionsShown()

            val runtimePermissions = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runtimePermissions.add(Manifest.permission.READ_MEDIA_IMAGES)
                runtimePermissions.add(Manifest.permission.READ_MEDIA_VIDEO)
                runtimePermissions.add(Manifest.permission.READ_MEDIA_AUDIO)
            } else {
                runtimePermissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            runtimePermissions.add(Manifest.permission.READ_CONTACTS)

            val missing = runtimePermissions.filter {
                ContextCompat.checkSelfPermission(this@MainActivity, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) {
                runtimePermissionLauncher.launch(missing.toTypedArray())
            } else {
                startBackgroundFileIndexing()
                checkSpecialPermissionsSequentially()
            }
        }
    }

    private fun checkSpecialPermissionsSequentially() {
        val missing = PermissionHelper.buildStatuses(this).filterNot { it.isGranted }
        if (missing.isEmpty()) return
        val first = missing.first()
        AlertDialog.Builder(this)
            .setTitle("Izin Diperlukan: ${first.title}")
            .setMessage(first.description)
            .setPositiveButton("Buka Setelan") { _, _ ->
                runCatching { startActivity(first.intent) }
            }
            .setNegativeButton("Nanti", null)
            .show()
    }

    private fun startBackgroundFileIndexing() {
        if (!currentSettings.fileSearchEnabled) return
        lifecycleScope.launch {
            fileIndexer.registerObserver(currentSettings.indexedFolders)
            fileIndexer.indexAllMedia(currentSettings.indexedFolders)
        }
    }

    private fun showKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

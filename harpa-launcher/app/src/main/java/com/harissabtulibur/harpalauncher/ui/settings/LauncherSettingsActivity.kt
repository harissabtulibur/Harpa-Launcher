package com.harissabtulibur.harpalauncher.ui.settings

import android.app.Dialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harpalauncher.AppConstants
import com.harissabtulibur.harpalauncher.HarpaLauncherApp
import com.harissabtulibur.harpalauncher.MainActivity
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.AppRepository
import com.harissabtulibur.harpalauncher.data.CustomSearchKeyword
import com.harissabtulibur.harpalauncher.data.LauncherPreferences
import com.harissabtulibur.harpalauncher.data.LauncherSettings
import com.harissabtulibur.harpalauncher.data.contacts.ContactSearchRepository
import com.harissabtulibur.harpalauncher.data.indexer.FileIndexer
import com.harissabtulibur.harpalauncher.data.settings.SettingsExportImportManager
import com.harissabtulibur.harpalauncher.databinding.ActivitySettingsBinding
import com.harissabtulibur.harpalauncher.system.PermissionHelper
import com.harissabtulibur.harpalauncher.ui.help.HelpActivity
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import com.harissabtulibur.harpalauncher.util.FolderOpener
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LauncherSettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var preferences: LauncherPreferences
    private lateinit var fileIndexer: FileIndexer
    private lateinit var exportImportManager: SettingsExportImportManager
    private lateinit var appRepository: AppRepository

    private var settings = LauncherSettings()
    private var openReleasesAfterExport = false
    private var activeSection: String? = null
    private var loadingDialog: Dialog? = null

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) {
            openReleasesAfterExport = false
            return@registerForActivityResult
        }
        runWithDelayedLoader(
            title = "Menyimpan Backup",
            message = "Menulis pengaturan & catatan Notesly ke file JSON...",
            work = {
                withContext(Dispatchers.IO) {
                    val app = application as HarpaLauncherApp
                    val notes = runCatching { app.fileDatabase.quickNoteDao().getAllNotes() }.getOrDefault(emptyList())
                    val result = exportImportManager.writeSettingsToUri(uri, settings, notes)
                    notes.size to result
                }
            },
            onComplete = { (noteCount, result) ->
                result.onSuccess {
                    Toast.makeText(
                        this@LauncherSettingsActivity,
                        "Backup berhasil disimpan (${AppConstants.BACKUP_FILE_NAME}, $noteCount catatan)",
                        Toast.LENGTH_LONG
                    ).show()
                    if (openReleasesAfterExport) {
                        openReleasesAfterExport = false
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppConstants.GITHUB_RELEASES_URL)))
                        }
                    }
                }.onFailure { err ->
                    openReleasesAfterExport = false
                    Toast.makeText(this@LauncherSettingsActivity, "Gagal export: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runWithDelayedLoader(
            title = "Mengimpor Backup",
            message = "Membaca file JSON & memulihkan tata letak...",
            work = {
                withContext(Dispatchers.IO) {
                    val result = exportImportManager.readBackupBundleFromUri(uri)
                    result.onSuccess { bundle ->
                        preferences.saveSettings(bundle.settings)
                        if (bundle.hasQuickNotesField) {
                            val app = application as HarpaLauncherApp
                            runCatching {
                                app.fileDatabase.quickNoteDao().replaceAll(bundle.quickNotes)
                            }
                        }
                    }
                    result
                }
            },
            onComplete = { result ->
                result.onSuccess { bundle ->
                    Toast.makeText(
                        this@LauncherSettingsActivity,
                        "Backup layout, pengaturan & ${bundle.quickNotes.size} catatan berhasil di-import!",
                        Toast.LENGTH_LONG
                    ).show()
                    restartLauncher()
                }.onFailure { err ->
                    AlertDialog.Builder(this@LauncherSettingsActivity)
                        .setTitle("Import Gagal")
                        .setMessage("File JSON tidak valid: ${err.message}")
                        .setPositiveButton("Tutup", null)
                        .show()
                }
            }
        )
    }

    private val safTreePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri == null) return@registerForActivityResult
        runCatching {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            contentResolver.takePersistableUriPermission(treeUri, takeFlags)
        }.onFailure {
            runCatching {
                contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val uriStr = treeUri.toString()
        runWithDelayedLoader(
            title = "Memindai SD Card / OTG",
            message = "Mengindeks semua file di folder yang dipilih...",
            work = {
                preferences.addSafTreeUri(uriStr)
                val updated = settings.copy(safStorageTreeUris = settings.safStorageTreeUris + uriStr)
                settings = updated
                fileIndexer.rebuildIndex(updated.indexedFolders, updated.safStorageTreeUris)
            },
            onComplete = { count ->
                binding.valIndexCount.text = "$count file terindeks"
                refreshStorageVolumes()
                Toast.makeText(
                    this@LauncherSettingsActivity,
                    "Folder SD/OTG tersambung! Total: $count file",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val app = application as HarpaLauncherApp
        preferences = app.preferences
        fileIndexer = app.fileIndexer
        exportImportManager = SettingsExportImportManager(this)
        appRepository = AppRepository(this)

        binding.settingsToolbar.setNavigationOnClickListener { handleBackPress() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = handleBackPress()
        })

        lifecycleScope.launch {
            settings = preferences.getSettings()
            val storedTheme = ThemeManager.getThemeColor(this@LauncherSettingsActivity)
            if (settings.themeColor != storedTheme) {
                settings = settings.copy(themeColor = storedTheme)
            }
            bindCategoryTiles()
            bindUI()
            bindHandlers()
            applyThemeToSettingsIcons(settings.themeColor)
            renderPermissions()
            refreshIndexCount()
            refreshStorageVolumes()
            showCategoryGrid()
        }

        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest { colorId ->
                applyThemeToSettingsIcons(colorId)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        renderPermissions()
        refreshStorageVolumes()
    }

    override fun onDestroy() {
        hideLoadingPopup()
        super.onDestroy()
    }

    private fun handleBackPress() {
        if (activeSection != null) {
            showCategoryGrid()
        } else {
            finish()
        }
    }

    private fun bindCategoryTiles() {
        binding.tileDesktop.setOnClickListener { openSection("desktop", "Desktop & Jam") }
        binding.tileDrawer.setOnClickListener { openSection("drawer", "App Drawer") }
        binding.tileDock.setOnClickListener { openSection("dock", "Dock & Tampilan") }
        binding.tileSearch.setOnClickListener { openSection("search", "Search & Ikon") }
        binding.tileFiles.setOnClickListener {
            refreshStorageVolumes()
            refreshIndexCount()
            openSection("files", "File & SD/OTG")
        }
        binding.tilePerformance.setOnClickListener { openSection("performance", "Performa & Loading") }
        binding.tileGesturesPerms.setOnClickListener {
            renderPermissions()
            openSection("gestures", "Gestur & Izin")
        }
        binding.tileBackup.setOnClickListener { openSection("backup", "Backup & Update") }
        binding.tileHelp.setOnClickListener {
            startActivity(Intent(this, HelpActivity::class.java))
        }
        binding.tileAbout.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
    }

    private fun showCategoryGrid() {
        activeSection = null
        binding.settingsToolbar.title = "Pengaturan Harpa Launcher"
        binding.settingsCategoryGrid.visibility = View.VISIBLE
        binding.settingsDetailScroll.visibility = View.GONE
    }

    private fun openSection(key: String, title: String) {
        activeSection = key
        binding.settingsToolbar.title = title
        binding.settingsCategoryGrid.visibility = View.GONE
        binding.settingsDetailScroll.visibility = View.VISIBLE
        binding.settingsDetailScroll.scrollTo(0, 0)

        binding.sectionDesktop.visibility = if (key == "desktop") View.VISIBLE else View.GONE
        binding.sectionDrawer.visibility = if (key == "drawer") View.VISIBLE else View.GONE
        binding.sectionDock.visibility = if (key == "dock") View.VISIBLE else View.GONE
        binding.sectionSearch.visibility = if (key == "search") View.VISIBLE else View.GONE
        binding.sectionFiles.visibility = if (key == "files") View.VISIBLE else View.GONE
        binding.sectionPerformance.visibility = if (key == "performance") View.VISIBLE else View.GONE
        binding.sectionGesturesPerms.visibility = if (key == "gestures") View.VISIBLE else View.GONE
        binding.sectionBackup.visibility = if (key == "backup") View.VISIBLE else View.GONE
    }

    private fun bindUI() {
        binding.valDesktopGrid.text = settings.desktopGrid
        val pageSize = (settings.desktopColumns * settings.desktopRows).coerceAtLeast(16)
        val maxSlot = settings.homePlacements.values.maxOrNull() ?: 0
        val maxWidgetPage = settings.placedWidgets.maxOfOrNull { it.pageIndex } ?: 0
        val effectivePages = maxOf(settings.homePageCount, (maxSlot / pageSize) + 1, maxWidgetPage + 1).coerceIn(1, 8)
        binding.valHomePagesCount.text = "$effectivePages halaman"
        binding.switchSnapToGrid.isChecked = settings.snapToGrid
        binding.switchClockDraggable.isChecked = settings.homeClockDraggable
        binding.valClockPos.text =
            if (settings.homeClockOffsetX == 124 && settings.homeClockOffsetY == 163) "Default (124, 163)"
            else "Custom (${settings.homeClockOffsetX}, ${settings.homeClockOffsetY})"
        binding.seekIconSize.progress = (settings.iconSize - 80).coerceIn(0, 60)
        binding.valIconSize.text = "${settings.iconSize}%"
        binding.switchShowLabels.isChecked = settings.showLabels
        binding.switchNotifBadges.isChecked = settings.notificationBadgesEnabled
        binding.switchWallpaperScrolling.isChecked = settings.wallpaperScrolling
        binding.switchAddNewApps.isChecked = settings.addNewAppsToHome
        binding.switchUltraMinimalMode.isChecked = settings.ultraMinimalMode
        binding.seekTextModeFontSize.progress = (settings.textModeFontSizeSp - 10).coerceIn(0, 90)
        binding.valTextModeFontSize.text = "${settings.textModeFontSizeSp} sp"
        binding.seekDrawerTextSize.progress = (settings.drawerTextSizeSp - 8).coerceIn(0, 92)
        binding.valDrawerTextSize.text = "${settings.drawerTextSizeSp} sp"
        binding.seekDrawerSliderAnimSize.progress = (settings.drawerSliderAnimSizeSp - 10).coerceIn(0, 90)
        binding.valDrawerSliderAnimSize.text = "${settings.drawerSliderAnimSizeSp} sp"
        binding.seekDrawerTransparency.progress = settings.drawerTransparencyPercent.coerceIn(0, 100)
        binding.valDrawerTransparency.text = "${settings.drawerTransparencyPercent}%"
        binding.seekFolderTransparency.progress = settings.folderTransparencyPercent.coerceIn(0, 100)
        binding.valFolderTransparency.text = "${settings.folderTransparencyPercent}%"
        binding.switchAutoOrganizeFolders.isChecked = settings.autoOrganizeFolders
        binding.valAppCategoriesCount.text = if (settings.appCategoryOverrides.isEmpty()) "Auto" else "${settings.appCategoryOverrides.size} diubah"

        binding.valDrawerStyle.text = settings.drawerStyle.replaceFirstChar { it.uppercase() }
        binding.valDrawerGrid.text = "${settings.drawerGrid} kolom"
        binding.switchDrawerSearch.isChecked = settings.drawerSearchBar
        binding.valDrawerSearchPosition.text = if (settings.drawerSearchBarPosition == "bottom") "Bawah" else "Atas"
        binding.switchDrawerTabs.isChecked = settings.drawerTabBar
        binding.valHiddenApps.text = "${settings.hiddenApps.size} tersembunyi"

        binding.switchDockEnabled.isChecked = settings.dockEnabled
        binding.switchDockDraggable.isChecked = settings.dockDraggable
        binding.valDockPages.text = "${settings.dockPages} halaman"
        binding.valDockIcons.text = "${settings.dockIcons} ikon"
        binding.valDockBg.text = settings.dockBackground.replaceFirstChar { it.uppercase() }

        binding.valIconTheme.text = settings.iconTheme.replaceFirstChar { it.uppercase() }
        val accentOpt = AccentColorHelper.getOption(settings.accentColor)
        binding.valAccentColor.text = accentOpt.label
        binding.valAccentColor.setTextColor(ThemeManager.getOutlineColor(settings.accentColor, 255))
        val themeOpt = ThemeManager.getOption(settings.themeColor)
        binding.valThemeColor.text = themeOpt.label
        binding.valThemeColor.setTextColor(ThemeManager.getOutlineColor(settings.themeColor, 255))
        binding.seekHudSize.progress = (settings.hudSizePercent - 70).coerceIn(0, 60)
        binding.valHudSize.text = "${settings.hudSizePercent}%"
        binding.valHudColorMode.text = if (settings.hudColorMode == "accent") "Ikuti Aksen (${accentOpt.label})" else "Random"
        binding.valDarkMode.text = settings.darkMode.replace("_", " ").replaceFirstChar { it.uppercase() }
        binding.valDrawerBg.text = settings.drawerBackground.replaceFirstChar { it.uppercase() }
        binding.valSearchStyle.text = settings.searchBarStyle.replaceFirstChar { it.uppercase() }
        binding.valSearchBarPosition.text = if (settings.searchBarPosition == "bottom") "Bawah" else "Atas"
        binding.switchCustomStatusBar.isChecked = settings.showCustomStatusBar
        binding.valMyAppsGrid.text = "${settings.myAppsGridColumns} kolom"
        binding.valMyAppsPosition.text = when (settings.myAppsPopupPosition) {
            "lower" -> "Agak Bawah"
            "center" -> "Tengah"
            else -> "Bawah"
        }
        binding.valClockSize.text = "${settings.homeClockSizeSp} sp"
        binding.valDateSize.text = "${settings.homeDateSizeSp} sp"
        binding.seekAudioOverlayAlpha.progress = (settings.audioOverlayAlphaPercent - 15).coerceIn(0, 85)
        binding.valAudioOverlayAlpha.text = "${settings.audioOverlayAlphaPercent}%"

        val activePresetCount = ContactSearchRepository.PRESET_KEYWORDS.count { it.key !in settings.disabledBuiltInKeywords }
        val extraCount = settings.enabledKeywordPackages.size
        binding.valKeywordChecklist.text = "$activePresetCount preset · $extraCount app"
        binding.valCustomKeywords.text = "${settings.customSearchKeywords.size} kata"

        binding.valPerformanceMode.text =
            if (settings.performanceMode == "light") "Hemat RAM" else "Normal"
        binding.valLoadingMode.text =
            if (settings.loadingIndicatorMode == "popup") "Popup Floating" else "Loading Bar"

        binding.valSwipeUp.text = settings.gestureSwipeUp.replace("_", " ")
        binding.valSwipeDown.text = settings.gestureSwipeDown.replace("_", " ")
        binding.valDoubleTap.text = settings.gestureDoubleTap.replace("_", " ")
        binding.valPinch.text = settings.gesturePinch.replace("_", " ")

        binding.switchFileSearch.isChecked = settings.fileSearchEnabled
        binding.valIndexedFolders.text = settings.indexedFolders.joinToString(", ")
        binding.valPreferredExplorer.text = FolderOpener.getPreferredFileManagerLabel(this)

        binding.valAboutSummary.text = "${AppConstants.APP_NAME} v${AppConstants.VERSION_NAME} (${AppConstants.VERSION_CODE})"
    }

    private fun bindHandlers() {
        // Desktop & Jam
        binding.rowDesktopGrid.setOnClickListener {
            showChoiceDialog("Desktop Grid", arrayOf("4x4", "4x5", "5x5", "5x6", "6x5", "6x6")) { chosen ->
                save { it.copy(desktopGrid = chosen) }
            }
        }
        binding.rowManageHomePages.setOnClickListener { showManageHomePagesDialog() }
        binding.switchSnapToGrid.setOnCheckedChangeListener { _, checked ->
            save { it.copy(snapToGrid = checked) }
        }
        binding.switchClockDraggable.setOnCheckedChangeListener { _, checked ->
            save { it.copy(homeClockDraggable = checked) }
        }
        binding.rowClockSize.setOnClickListener {
            showChoiceDialog("Ukuran Jam Home", arrayOf("22", "28", "36", "44", "52", "60", "64")) { chosen ->
                save { it.copy(homeClockSizeSp = chosen.toInt()) }
            }
        }
        binding.rowDateSize.setOnClickListener {
            showChoiceDialog("Ukuran Tanggal Home", arrayOf("10", "12", "14", "16", "18", "22")) { chosen ->
                save { it.copy(homeDateSizeSp = chosen.toInt()) }
            }
        }
        binding.rowResetClockPos.setOnClickListener {
            save { it.copy(homeClockOffsetX = 124, homeClockOffsetY = 163) }
            Toast.makeText(this, "Posisi jam & tanggal dikembalikan ke default (124, 163).", Toast.LENGTH_SHORT).show()
        }
        binding.seekIconSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.valIconSize.text = "${80 + progress}%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val value = 80 + (seekBar?.progress ?: 20)
                save { it.copy(iconSize = value) }
            }
        })
        binding.switchShowLabels.setOnCheckedChangeListener { _, checked -> save { it.copy(showLabels = checked) } }
        binding.switchNotifBadges.setOnCheckedChangeListener { _, checked -> save { it.copy(notificationBadgesEnabled = checked) } }
        binding.switchWallpaperScrolling.setOnCheckedChangeListener { _, checked -> save { it.copy(wallpaperScrolling = checked) } }
        binding.switchAddNewApps.setOnCheckedChangeListener { _, checked -> save { it.copy(addNewAppsToHome = checked) } }
        binding.switchUltraMinimalMode.setOnCheckedChangeListener { _, checked -> save { it.copy(ultraMinimalMode = checked) } }
        binding.seekTextModeFontSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.valTextModeFontSize.text = "${10 + progress} sp"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val value = (10 + (seekBar?.progress ?: 7)).coerceIn(10, 100)
                save { it.copy(textModeFontSizeSp = value) }
            }
        })
        binding.seekDrawerTextSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.valDrawerTextSize.text = "${8 + progress} sp"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val value = (8 + (seekBar?.progress ?: 4)).coerceIn(8, 100)
                save { it.copy(drawerTextSizeSp = value) }
            }
        })
        binding.seekDrawerSliderAnimSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.valDrawerSliderAnimSize.text = "${10 + progress} sp"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val value = (10 + (seekBar?.progress ?: 8)).coerceIn(10, 100)
                save { it.copy(drawerSliderAnimSizeSp = value) }
            }
        })
        binding.seekDrawerTransparency.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.valDrawerTransparency.text = "${progress}%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val value = (seekBar?.progress ?: 20).coerceIn(0, 100)
                save { it.copy(drawerTransparencyPercent = value) }
            }
        })
        binding.seekFolderTransparency.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.valFolderTransparency.text = "${progress}%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val value = (seekBar?.progress ?: 15).coerceIn(0, 100)
                save { it.copy(folderTransparencyPercent = value) }
            }
        })
        binding.switchAutoOrganizeFolders.setOnCheckedChangeListener { _, checked -> save { it.copy(autoOrganizeFolders = checked) } }
        binding.rowManageAppCategories.setOnClickListener { showManageAppCategoriesDialog() }

        // App Drawer
        binding.rowDrawerStyle.setOnClickListener {
            showChoiceDialog("Drawer Style", arrayOf("vertical", "horizontal", "list")) { chosen ->
                save { it.copy(drawerStyle = chosen) }
            }
        }
        binding.rowDrawerGrid.setOnClickListener {
            showChoiceDialog("Drawer Grid", arrayOf("4", "5", "6")) { chosen ->
                save { it.copy(drawerGrid = chosen.toInt()) }
            }
        }
        binding.rowDrawerBg.setOnClickListener {
            showChoiceDialog("Drawer Background", arrayOf("putih", "hitam", "blur", "transparan")) { chosen ->
                save { it.copy(drawerBackground = chosen) }
            }
        }
        binding.switchDrawerSearch.setOnCheckedChangeListener { _, checked -> save { it.copy(drawerSearchBar = checked) } }
        binding.rowDrawerSearchPosition.setOnClickListener {
            val labels = arrayOf("Atas", "Bawah (Dekat Jempol)")
            val values = arrayOf("top", "bottom")
            AlertDialog.Builder(this)
                .setTitle("Posisi Search Bar App Drawer")
                .setItems(labels) { _, idx ->
                    save { it.copy(drawerSearchBarPosition = values[idx]) }
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        binding.switchDrawerTabs.setOnCheckedChangeListener { _, checked -> save { it.copy(drawerTabBar = checked) } }
        binding.rowHideApps.setOnClickListener { showHideAppsDialog() }

        // Dock & Tampilan
        binding.switchDockEnabled.setOnCheckedChangeListener { _, checked -> save { it.copy(dockEnabled = checked) } }
        binding.switchDockDraggable.setOnCheckedChangeListener { _, checked -> save { it.copy(dockDraggable = checked) } }
        binding.rowDockPages.setOnClickListener {
            showChoiceDialog("Dock Pages", arrayOf("1", "2", "3")) { chosen ->
                save { it.copy(dockPages = chosen.toInt()) }
            }
        }
        binding.rowDockIcons.setOnClickListener {
            showChoiceDialog("Dock Icons", arrayOf("1", "2", "3", "4", "5", "6", "7")) { chosen ->
                save { it.copy(dockIcons = chosen.toInt()) }
            }
        }
        binding.rowDockBg.setOnClickListener {
            showChoiceDialog("Dock Background", arrayOf("rect", "rounded", "none")) { chosen ->
                save { it.copy(dockBackground = chosen) }
            }
        }
        binding.rowIconTheme.setOnClickListener {
            showChoiceDialog("Icon Theme", arrayOf("system", "rounded", "squircle")) { chosen ->
                save { it.copy(iconTheme = chosen) }
            }
        }
        binding.rowAccentColor.setOnClickListener {
            showColorPickerDialog(
                title = "Pilih Warna Aksen",
                currentColorId = settings.accentColor
            ) { chosenId ->
                save { it.copy(accentColor = chosenId) }
            }
        }
        binding.rowThemeColor.setOnClickListener {
            showColorPickerDialog(
                title = "Pilih Warna Tema",
                currentColorId = settings.themeColor
            ) { chosenId ->
                ThemeManager.applyThemeColor(this, chosenId)
                save { it.copy(themeColor = chosenId) }
                applyThemeToSettingsIcons(chosenId)
            }
        }
        binding.seekHudSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.valHudSize.text = "${70 + progress}%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val value = (70 + (seekBar?.progress ?: 30)).coerceIn(70, 130)
                save { it.copy(hudSizePercent = value) }
            }
        })
        binding.rowHudColorMode.setOnClickListener {
            val labels = arrayOf("Random (Warna-warni)", "Ikuti Warna Aksen (Dock & Tampilan)")
            val values = arrayOf("random", "accent")
            AlertDialog.Builder(this)
                .setTitle("Warna Aksen HUD")
                .setItems(labels) { _, idx ->
                    save { it.copy(hudColorMode = values[idx]) }
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        binding.rowDarkMode.setOnClickListener {
            showChoiceDialog("Dark Mode", arrayOf("auto", "always_dark", "always_light")) { chosen ->
                save { it.copy(darkMode = chosen) }
            }
        }
        binding.switchCustomStatusBar.setOnCheckedChangeListener { _, checked ->
            save { it.copy(showCustomStatusBar = checked) }
        }
        binding.rowMyAppsGrid.setOnClickListener {
            showChoiceDialog("My Apps Grid", arrayOf("3", "4", "5")) { chosen ->
                save { it.copy(myAppsGridColumns = chosen.toInt()) }
            }
        }
        binding.rowMyAppsPosition.setOnClickListener {
            val labels = arrayOf("Bawah (Jangkauan Jempol)", "Agak Bawah", "Tengah")
            val values = arrayOf("bottom", "lower", "center")
            AlertDialog.Builder(this)
                .setTitle("Posisi Popup My Apps")
                .setItems(labels) { _, idx ->
                    val v = values[idx]
                    val off = when (v) {
                        "lower" -> 110
                        "bottom" -> 24
                        else -> 0
                    }
                    save { it.copy(myAppsPopupPosition = v, myAppsBottomOffsetDp = off) }
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        binding.rowWallpaperPicker.setOnClickListener {
            runCatching { startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) }
                .onFailure {
                    Toast.makeText(this, "Tidak dapat membuka pemilih wallpaper.", Toast.LENGTH_SHORT).show()
                }
        }
        binding.seekAudioOverlayAlpha.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                binding.valAudioOverlayAlpha.text = "${15 + progress}%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val pct = (15 + (seekBar?.progress ?: 70)).coerceIn(15, 100)
                save { it.copy(audioOverlayAlphaPercent = pct) }
                com.harissabtulibur.harpalauncher.player.HarpaAudioService.sendAction(
                    this@LauncherSettingsActivity,
                    com.harissabtulibur.harpalauncher.player.HarpaAudioService.ACTION_REFRESH_OVERLAY
                )
            }
        })

        // Search & Keyword -> Icon
        binding.rowSearchStyle.setOnClickListener {
            showChoiceDialog("Search Bar Style", arrayOf("pill", "pixel")) { chosen ->
                save { it.copy(searchBarStyle = chosen) }
            }
        }
        binding.rowSearchBarPosition.setOnClickListener {
            showChoiceDialog("Posisi Search Bar Home", arrayOf("top", "bottom")) { chosen ->
                save { it.copy(searchBarPosition = chosen) }
            }
        }
        binding.rowKeywordChecklist.setOnClickListener { showKeywordChecklistDialog() }
        binding.rowCustomKeywords.setOnClickListener { showCustomKeywordsDialog() }

        // Performance & Loading Mode
        binding.rowPerformanceMode.setOnClickListener {
            val labels = arrayOf(
                "Normal (Tetap di RAM, lebih cepat)",
                "Hemat RAM (Ringan + popup loading saat refresh)"
            )
            val values = arrayOf("normal", "light")
            AlertDialog.Builder(this)
                .setTitle("Mode Performa & Pemulihan RAM")
                .setItems(labels) { _, idx ->
                    save { it.copy(performanceMode = values[idx]) }
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        binding.rowLoadingMode.setOnClickListener {
            val labels = arrayOf(
                "Loading Bar (Garis tipis di bawah bar)",
                "Popup Floating (Jendela loading di tengah)"
            )
            val values = arrayOf("bar", "popup")
            AlertDialog.Builder(this)
                .setTitle("Tampilan Loading Proses")
                .setItems(labels) { _, idx ->
                    save { it.copy(loadingIndicatorMode = values[idx]) }
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        // Gestures
        binding.rowSwipeUp.setOnClickListener {
            showChoiceDialog("Swipe Up", arrayOf("app_drawer", "search", "nothing")) { chosen ->
                save { it.copy(gestureSwipeUp = chosen) }
            }
        }
        binding.rowSwipeDown.setOnClickListener {
            showChoiceDialog("Swipe Down", arrayOf("notifications", "search", "nothing")) { chosen ->
                save { it.copy(gestureSwipeDown = chosen) }
            }
        }
        binding.rowDoubleTap.setOnClickListener {
            showChoiceDialog("Double Tap", arrayOf("lock_screen", "app_drawer", "nothing")) { chosen ->
                save { it.copy(gestureDoubleTap = chosen) }
            }
        }
        binding.rowPinch.setOnClickListener {
            showChoiceDialog("Pinch", arrayOf("overview", "nothing")) { chosen ->
                save { it.copy(gesturePinch = chosen) }
            }
        }

        // File Search & SD/OTG
        binding.switchFileSearch.setOnCheckedChangeListener { _, checked -> save { it.copy(fileSearchEnabled = checked) } }
        binding.rowIndexedFolders.setOnClickListener { showFolderMultiChoiceDialog() }
        binding.rowPreferredExplorer.setOnClickListener { showPreferredExplorerDialog() }
        binding.btnRebuildIndex.setOnClickListener {
            lifecycleScope.launch {
                showLoadingPopup("Memindai Penyimpanan", "Mengindeks memori internal, SD Card & USB OTG...")
                val count = fileIndexer.rebuildIndex(settings.indexedFolders, settings.safStorageTreeUris)
                hideLoadingPopup()
                binding.valIndexCount.text = "$count file terindeks"
                refreshStorageVolumes()
                Toast.makeText(this@LauncherSettingsActivity, "Index dibangun ulang: $count file", Toast.LENGTH_SHORT).show()
            }
        }
        binding.btnClearIndex.setOnClickListener {
            lifecycleScope.launch {
                fileIndexer.clearIndex()
                binding.valIndexCount.text = "0 file terindeks"
                Toast.makeText(this@LauncherSettingsActivity, "Index file dibersihkan.", Toast.LENGTH_SHORT).show()
            }
        }
        binding.btnPickSafStorage.setOnClickListener {
            runCatching {
                safTreePickerLauncher.launch(null)
            }.onFailure {
                Toast.makeText(this, "Tidak dapat membuka pemilih folder di perangkat ini.", Toast.LENGTH_SHORT).show()
            }
        }
        binding.btnClearSafStorage.setOnClickListener {
            lifecycleScope.launch {
                val persisted = runCatching { contentResolver.persistedUriPermissions }.getOrDefault(emptyList())
                persisted.forEach { perm ->
                    runCatching {
                        contentResolver.releasePersistableUriPermission(
                            perm.uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    }
                }
                preferences.clearSafTreeUris()
                settings = settings.copy(safStorageTreeUris = emptySet())
                refreshStorageVolumes()
                Toast.makeText(this@LauncherSettingsActivity, "Izin folder SD/OTG dihapus.", Toast.LENGTH_SHORT).show()
            }
        }

        // Backup, Update & Reset
        binding.btnExportSettings.setOnClickListener {
            openReleasesAfterExport = false
            exportLauncher.launch(AppConstants.BACKUP_FILE_NAME)
        }
        binding.btnImportSettings.setOnClickListener {
            importLauncher.launch("application/json")
        }
        binding.btnCheckUpdateSettings.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Cek Update ${AppConstants.APP_NAME}")
                .setMessage(
                    "Versi saat ini: v${AppConstants.VERSION_NAME} (${AppConstants.VERSION_CODE}).\n\nWajib Export backup pengaturan & layout terlebih dahulu sebelum update / install ulang versi baru agar posisi ikon, folder, dock, jam, dan kata kustom tetap sama."
                )
                .setPositiveButton("Export & Cek Update") { _, _ ->
                    openReleasesAfterExport = true
                    exportLauncher.launch(AppConstants.BACKUP_FILE_NAME)
                }
                .setNeutralButton("Sudah Export, Buka Rilis") { _, _ ->
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppConstants.GITHUB_RELEASES_URL)))
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }
        binding.btnResetDefaults.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Reset ke Default")
                .setMessage("Kembalikan semua pengaturan ${AppConstants.APP_NAME} ke bawaan awal?")
                .setPositiveButton("Reset") { _, _ ->
                    lifecycleScope.launch {
                        preferences.resetToDefaults()
                        ThemeManager.applyThemeColor(this@LauncherSettingsActivity, ThemeManager.DEFAULT_THEME_COLOR)
                        settings = preferences.getSettings()
                        bindUI()
                        applyThemeToSettingsIcons(settings.themeColor)
                        Toast.makeText(this@LauncherSettingsActivity, "Pengaturan direset ke default.", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        binding.rowAbout.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
    }

    private fun showKeywordChecklistDialog() {
        runWithDelayedLoader(
            title = "Memuat Aplikasi",
            message = "Membaca daftar aplikasi terinstall...",
            work = {
                appRepository.loadInstalledApps(
                    iconTheme = settings.iconTheme,
                    loadIcons = false
                )
            },
            onComplete = { installedApps ->

            val installedPkgs = installedApps.map { it.packageName }.toSet()
            val presets = ContactSearchRepository.PRESET_KEYWORDS
            val extraApps = installedApps.filterNot { app ->
                presets.any { it.packageName == app.packageName }
            }

            val labels = mutableListOf<String>()
            val checked = mutableListOf<Boolean>()
            val isPresetRow = mutableListOf<Boolean>()
            val ids = mutableListOf<String>()

            presets.forEach { preset ->
                val installedMark = if (preset.packageName in installedPkgs) "✓ Terinstall" else "Web"
                labels.add("${preset.label} (${preset.aliases.joinToString("/")}) · $installedMark")
                checked.add(preset.key !in settings.disabledBuiltInKeywords)
                isPresetRow.add(true)
                ids.add(preset.key)
            }

            extraApps.forEach { app ->
                val kw = app.label.lowercase().replace(" ", "")
                labels.add("${app.label} (ketik: $kw )")
                checked.add(app.packageName in settings.enabledKeywordPackages)
                isPresetRow.add(false)
                ids.add(app.packageName)
            }

            val checkedArr = checked.toBooleanArray()
            AlertDialog.Builder(this@LauncherSettingsActivity)
                .setTitle("Centang Aplikasi Teks → Ikon")
                .setMultiChoiceItems(labels.toTypedArray(), checkedArr) { _, which, isChecked ->
                    checkedArr[which] = isChecked
                }
                .setPositiveButton("Simpan") { _, _ ->
                    val newDisabled = mutableSetOf<String>()
                    val newEnabledPkgs = mutableSetOf<String>()
                    for (i in ids.indices) {
                        if (isPresetRow[i]) {
                            if (!checkedArr[i]) newDisabled.add(ids[i])
                        } else {
                            if (checkedArr[i]) newEnabledPkgs.add(ids[i])
                        }
                    }
                    save {
                        it.copy(
                            disabledBuiltInKeywords = newDisabled,
                            enabledKeywordPackages = newEnabledPkgs
                        )
                    }
                    Toast.makeText(this@LauncherSettingsActivity, "Checklist kata → ikon disimpan.", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Batal", null)
                .show()
            }
        )
    }

    private fun showCustomKeywordsDialog() {
        runWithDelayedLoader(
            title = "Memuat Aplikasi",
            message = "Membaca daftar aplikasi untuk kata kunci kustom...",
            work = {
                appRepository.loadInstalledApps(
                    iconTheme = settings.iconTheme,
                    loadIcons = false
                )
            },
            onComplete = { installedApps ->
            val view = layoutInflater.inflate(R.layout.dialog_custom_keywords, null)
            val listContainer = view.findViewById<LinearLayout>(R.id.customKeywordsListContainer)
            val inputKw = view.findViewById<EditText>(R.id.inputCustomKeyword)
            val btnPickApp = view.findViewById<TextView>(R.id.btnPickCustomKeywordApp)
            val inputUrl = view.findViewById<EditText>(R.id.inputCustomUrlTemplate)
            val btnAdd = view.findViewById<View>(R.id.btnAddCustomKeyword)
            val btnClose = view.findViewById<View>(R.id.btnCloseCustomKeywords)

            var pickedPkg = ""
            var pickedLabel = ""

            val dialog = AlertDialog.Builder(this@LauncherSettingsActivity)
                .setView(view)
                .create()

            fun renderList() {
                listContainer.removeAllViews()
                if (settings.customSearchKeywords.isEmpty()) {
                    val empty = TextView(this@LauncherSettingsActivity).apply {
                        text = "Belum ada kata kustom. Contoh: ketik 'chatgpt' lalu pilih aplikasi ChatGPT."
                        textSize = 12f
                        setPadding(0, 8, 0, 8)
                    }
                    listContainer.addView(empty)
                    return
                }
                settings.customSearchKeywords.forEach { ck ->
                    val row = LinearLayout(this@LauncherSettingsActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, 10, 0, 10)
                    }
                    val tv = TextView(this@LauncherSettingsActivity).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        text = "${ck.keyword} → ${ck.label} (${ck.packageName})"
                        textSize = 13f
                    }
                    val del = TextView(this@LauncherSettingsActivity).apply {
                        text = "Hapus"
                        textSize = 12f
                        setPadding(16, 4, 4, 4)
                        setTextColor(0xFFDC2626.toInt())
                        setOnClickListener {
                            save { it.copy(customSearchKeywords = it.customSearchKeywords.filterNot { item -> item.keyword == ck.keyword }) }
                            renderList()
                        }
                    }
                    row.addView(tv)
                    row.addView(del)
                    listContainer.addView(row)
                }
            }

            btnPickApp.setOnClickListener {
                val names = installedApps.map { "${it.label} (${it.packageName})" }.toTypedArray()
                AlertDialog.Builder(this@LauncherSettingsActivity)
                    .setTitle("Pilih Aplikasi")
                    .setItems(names) { _, idx ->
                        val chosen = installedApps[idx]
                        pickedPkg = chosen.packageName
                        pickedLabel = chosen.label
                        btnPickApp.text = "Aplikasi: ${chosen.label}"
                        if (inputKw.text.isNullOrBlank()) {
                            inputKw.setText(chosen.label.lowercase().replace(" ", ""))
                        }
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }

            btnAdd.setOnClickListener {
                val kw = inputKw.text?.toString()?.trim()?.lowercase().orEmpty()
                if (kw.isBlank() || pickedPkg.isBlank()) {
                    Toast.makeText(this@LauncherSettingsActivity, "Isi kata pemicu dan pilih aplikasi dulu.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val newEntry = CustomSearchKeyword(
                    keyword = kw,
                    packageName = pickedPkg,
                    label = pickedLabel.ifBlank { kw },
                    searchUrlTemplate = inputUrl.text?.toString()?.trim().orEmpty()
                )
                save { current ->
                    current.copy(
                        customSearchKeywords = current.customSearchKeywords.filterNot { it.keyword == kw } + newEntry
                    )
                }
                inputKw.setText("")
                inputUrl.setText("")
                pickedPkg = ""
                pickedLabel = ""
                btnPickApp.text = "Pilih Aplikasi..."
                renderList()
                Toast.makeText(this@LauncherSettingsActivity, "Kata '$kw ' siap dipakai di Search Bar!", Toast.LENGTH_SHORT).show()
            }

            btnClose.setOnClickListener { dialog.dismiss() }

            renderList()
            dialog.show()
            }
        )
    }

    private fun showManageHomePagesDialog() {
        val pageSize = (settings.desktopColumns * settings.desktopRows).coerceAtLeast(16)
        val maxSlot = settings.homePlacements.values.maxOrNull() ?: 0
        val maxWidgetPage = settings.placedWidgets.maxOfOrNull { it.pageIndex } ?: 0
        val totalPages = maxOf(settings.homePageCount, (maxSlot / pageSize) + 1, maxWidgetPage + 1).coerceIn(1, 8)

        val options = mutableListOf<String>()
        for (p in 0 until totalPages) {
            val iconCount = settings.homePlacements.values.count { (it / pageSize) == p }
            val widgetCount = settings.placedWidgets.count { it.pageIndex == p }
            val suffix = if (totalPages > 1) " — Ketuk untuk hapus" else " (utama)"
            options.add("Halaman ${p + 1} ($iconCount ikon, $widgetCount widget)$suffix")
        }

        val builder = AlertDialog.Builder(this)
            .setTitle("Kelola Halaman Home ($totalPages)")
            .setItems(options.toTypedArray()) { _, idx ->
                if (totalPages <= 1) {
                    Toast.makeText(this, "Minimal harus ada 1 halaman Home.", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                AlertDialog.Builder(this)
                    .setTitle("Hapus Halaman ${idx + 1}?")
                    .setMessage("Ikon dan widget di Halaman ${idx + 1} akan dipindahkan otomatis ke halaman sebelumnya agar tidak hilang.")
                    .setPositiveButton("Hapus") { _, _ ->
                        lifecycleScope.launch {
                            preferences.removeHomePage(idx)
                            settings = preferences.getSettings()
                            bindUI()
                            Toast.makeText(
                                this@LauncherSettingsActivity,
                                "Halaman ${idx + 1} dihapus.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            .setNegativeButton("Tutup", null)

        if (totalPages < 8) {
            builder.setPositiveButton("Tambah Halaman") { _, _ ->
                lifecycleScope.launch {
                    val count = preferences.addHomePage()
                    settings = preferences.getSettings()
                    bindUI()
                    Toast.makeText(
                        this@LauncherSettingsActivity,
                        "Halaman Home ditambahkan (total: $count).",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        builder.show()
    }

    private fun refreshStorageVolumes() {
        val volumes = FileIndexer.getConnectedStorageVolumes(this)
        val lines = if (volumes.isEmpty()) {
            listOf("• Internal Storage")
        } else {
            volumes.map { vol ->
                val kind = if (vol.isRemovable) "SD Card / OTG" else "Internal"
                val status = if (vol.isMounted) "Terhubung" else "Tidak terpasang"
                val pathHint = if (vol.path.isNotBlank()) " [${vol.path}]" else ""
                "• ${vol.label} ($kind) — $status$pathHint"
            }
        }
        val safCount = settings.safStorageTreeUris.size
        val persistedCount = runCatching {
            contentResolver.persistedUriPermissions.count { it.isReadPermission }
        }.getOrDefault(0)
        val totalSaf = maxOf(safCount, persistedCount)
        val safInfo = if (totalSaf > 0) {
            "Izin Folder SAF SD/OTG aktif: $totalSaf folder."
        } else {
            "Folder SD/OTG via SAF: belum dipilih (ketuk 'Pilih Folder SD / OTG' jika belum terbaca)."
        }
        val permHint = if (PermissionHelper.hasAllFilesAccess()) {
            "Izin All Files aktif."
        } else {
            "Izin All Files belum aktif — aktifkan di Gestur & Izin."
        }
        binding.valStorageVolumes.text = (lines + safInfo + permHint).joinToString("\n")
    }

    private fun renderPermissions() {
        val container: LinearLayout = binding.permissionsContainer
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)
        PermissionHelper.buildStatuses(this).forEach { status ->
            val row = inflater.inflate(R.layout.dialog_permission_item, container, false)
            row.findViewById<TextView>(R.id.permTitle).text = status.title
            row.findViewById<TextView>(R.id.permDesc).text = status.description
            val badge = row.findViewById<TextView>(R.id.permStatus)
            badge.text = if (status.isGranted) "Sudah" else "Belum"
            row.setOnClickListener {
                if (!status.isGranted) {
                    AlertDialog.Builder(this)
                        .setTitle(status.title)
                        .setMessage(status.description)
                        .setPositiveButton("Buka Setelan") { _, _ ->
                            runCatching { startActivity(status.intent) }
                        }
                        .setNegativeButton("Tutup", null)
                        .show()
                } else {
                    Toast.makeText(this, "${status.title} sudah aktif.", Toast.LENGTH_SHORT).show()
                }
            }
            container.addView(row)
        }
    }

    private fun showFolderMultiChoiceDialog() {
        val folders = arrayOf("Download", "DCIM", "Documents", "Music", "Movies", "Semua")
        val checked = BooleanArray(folders.size) { settings.indexedFolders.contains(folders[it]) }
        AlertDialog.Builder(this)
            .setTitle("Folder yang di-Index")
            .setMultiChoiceItems(folders, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("Simpan") { _, _ ->
                val selected = folders.filterIndexed { i, _ -> checked[i] }.toSet()
                    .ifEmpty { setOf("Semua") }
                save { it.copy(indexedFolders = selected) }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showHideAppsDialog() {
        runWithDelayedLoader(
            title = "Memuat Aplikasi",
            message = "Menyiapkan daftar Hide Apps...",
            work = {
                appRepository.loadInstalledApps(
                    hiddenPackages = settings.hiddenApps,
                    iconTheme = settings.iconTheme,
                    loadIcons = !settings.ultraMinimalMode
                )
            },
            onComplete = { apps ->
                val rv = RecyclerView(this@LauncherSettingsActivity).apply {
                    layoutManager = LinearLayoutManager(this@LauncherSettingsActivity)
                }
                val selectedHidden = settings.hiddenApps.toMutableSet()
                rv.adapter = HideAppsAdapter(apps, selectedHidden)

                AlertDialog.Builder(this@LauncherSettingsActivity)
                    .setTitle("Hide Apps")
                    .setView(rv)
                    .setPositiveButton("Simpan") { _, _ ->
                        save { it.copy(hiddenApps = selectedHidden.toSet()) }
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
        )
    }

    private fun showChoiceDialog(title: String, options: Array<String>, onSelected: (String) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(options) { _, index -> onSelected(options[index]) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showLoadingPopup(title: String, message: String) {
        if (isFinishing || isDestroyed) return
        hideLoadingPopup()
        val view = layoutInflater.inflate(R.layout.dialog_loading, null)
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
                Toast.makeText(this@LauncherSettingsActivity, "Terjadi kesalahan: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun refreshIndexCount() {
        lifecycleScope.launch {
            val count = fileIndexer.getIndexedCount()
            val removableCount = fileIndexer.getRemovableIndexedCount()
            binding.valIndexCount.text = if (removableCount > 0) {
                "$count file terindeks ($removableCount dari SD/OTG)"
            } else {
                "$count file terindeks"
            }
        }
    }

    private fun save(transform: (LauncherSettings) -> LauncherSettings) {
        settings = transform(settings)
        bindUI()
        lifecycleScope.launch {
            preferences.saveSettings(settings)
        }
    }

    private fun showManageAppCategoriesDialog() {
        runWithDelayedLoader(
            title = "Memuat Aplikasi",
            message = "Membaca daftar aplikasi & kategori...",
            work = {
                appRepository.loadInstalledApps(
                    hiddenPackages = emptySet(),
                    homePackages = emptySet(),
                    iconTheme = settings.iconTheme,
                    loadIcons = false
                ).sortedBy { it.label.lowercase() }
            },
            onComplete = { apps ->
                if (apps.isEmpty()) {
                    Toast.makeText(this@LauncherSettingsActivity, "Tidak ada aplikasi terpasang.", Toast.LENGTH_SHORT).show()
                    return@runWithDelayedLoader
                }
                val labels = apps.map { app ->
                    val cat = com.harissabtulibur.harpalauncher.util.AppCategoryHelper.resolveCategory(
                        app.packageName,
                        app.label,
                        settings.appCategoryOverrides
                    )
                    "${app.label} — [$cat]"
                }.toTypedArray()

                AlertDialog.Builder(this@LauncherSettingsActivity)
                    .setTitle("Edit Kategori Aplikasi")
                    .setItems(labels) { _, which ->
                        val chosenApp = apps[which]
                        val options = (listOf("Auto") + com.harissabtulibur.harpalauncher.util.AppCategoryHelper.ASSIGNABLE_CATEGORIES).toTypedArray()
                        AlertDialog.Builder(this@LauncherSettingsActivity)
                            .setTitle("Kategori untuk ${chosenApp.label}")
                            .setItems(options) { _, catIdx ->
                                val selectedCat = options[catIdx]
                                save { cur ->
                                    val next = cur.appCategoryOverrides.toMutableMap()
                                    if (selectedCat == "Auto") next.remove(chosenApp.packageName)
                                    else next[chosenApp.packageName] = selectedCat
                                    cur.copy(appCategoryOverrides = next)
                                }
                                Toast.makeText(
                                    this@LauncherSettingsActivity,
                                    "${chosenApp.label} → $selectedCat",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .setNegativeButton("Batal", null)
                            .show()
                    }
                    .setNegativeButton("Tutup", null)
                    .show()
            }
        )
    }

    private fun showColorPickerDialog(
        title: String,
        currentColorId: String,
        onColorSelected: (String) -> Unit
    ) {
        val opts = AccentColorHelper.OPTIONS
        val density = resources.displayMetrics.density
        val selectedId = AccentColorHelper.sanitize(currentColorId)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * density).toInt(), (8 * density).toInt(), (20 * density).toInt(), (8 * density).toInt())
        }
        val scroll = android.widget.ScrollView(this).apply {
            addView(container)
        }
        var dlg: AlertDialog? = null
        opts.forEach { opt ->
            val isSelected = selectedId == opt.id
            val optColor = android.graphics.Color.parseColor(opt.hex)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding((10 * density).toInt(), (11 * density).toInt(), (10 * density).toInt(), (11 * density).toInt())
                setBackgroundResource(android.R.color.transparent)
                setOnClickListener {
                    onColorSelected(opt.id)
                    dlg?.dismiss()
                }
            }
            val swatch = View(this).apply {
                val s = (24 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = (14 * density).toInt() }
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 7 * density
                    setColor(optColor)
                    val borderColor = if (opt.id == "white") {
                        android.graphics.Color.parseColor("#94A3B8")
                    } else if (isSelected) {
                        android.graphics.Color.WHITE
                    } else {
                        android.graphics.Color.argb(90, 148, 163, 184)
                    }
                    setStroke((if (isSelected) 2.5f else 1f).let { (it * density).toInt().coerceAtLeast(1) }, borderColor)
                }
            }
            val label = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = if (opt.id == "blue") "${opt.label} (Default)" else opt.label
                textSize = 15f
            }
            val check = TextView(this).apply {
                text = if (isSelected) "✓" else ""
                textSize = 16f
                setTextColor(ThemeManager.getOutlineColor(opt.id, 255))
            }
            row.addView(swatch)
            row.addView(label)
            row.addView(check)
            container.addView(row)
        }
        dlg = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(scroll)
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun applyThemeToSettingsIcons(colorId: String) {
        if (!::binding.isInitialized) return
        val palette = ThemeManager.getPalette(colorId)
        val tintColor = palette.iconTint
        ThemeManager.tintAllImageViews(binding.settingsRoot, tintColor)
        binding.settingsToolbar.navigationIcon?.setTint(tintColor)
        val opt = ThemeManager.getOption(colorId)
        binding.valThemeColor.text = opt.label
        binding.valThemeColor.setTextColor(ThemeManager.getOutlineColor(colorId, 255))
    }

    private fun restartLauncher() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        finish()
    }

    private fun showPreferredExplorerDialog() {
        val installed = FolderOpener.getInstalledFileManagers(this)
        val currentPref = FolderOpener.getPreferredFileManager(this)

        val labels = mutableListOf<String>()
        val values = mutableListOf<String>()

        labels.add("Otomatis (Pilih Explorer terinstall)")
        values.add(FolderOpener.PREF_AUTO)

        installed.forEach { fm ->
            labels.add(if (fm.isBuiltIn) "${fm.label} (Bawaan)" else fm.label)
            values.add(fm.packageName)
        }

        labels.add("Harpa Manager (Bawaan Launcher)")
        values.add(FolderOpener.PREF_IN_APP)

        // Jika preferensi tersimpan sedang tidak terinstall, tetap tampilkan agar pengaturan tidak hilang
        if (currentPref.isNotBlank() && currentPref != FolderOpener.PREF_IN_APP && currentPref !in values) {
            labels.add("$currentPref (tersimpan, belum terinstall)")
            values.add(currentPref)
        }

        val checkedIdx = values.indexOf(currentPref).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Pilih File Explorer")
            .setSingleChoiceItems(labels.toTypedArray(), checkedIdx) { dialog, which ->
                val chosen = values[which]
                FolderOpener.savePreferredFileManager(this, chosen)
                binding.valPreferredExplorer.text = FolderOpener.getPreferredFileManagerLabel(this)
                dialog.dismiss()
                Toast.makeText(
                    this,
                    if (chosen.isBlank()) "File Explorer diatur ke Otomatis."
                    else "Preferensi File Explorer disimpan.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }
}

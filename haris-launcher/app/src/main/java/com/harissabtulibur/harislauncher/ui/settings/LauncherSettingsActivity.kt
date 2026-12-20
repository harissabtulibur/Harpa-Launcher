package com.harissabtulibur.harislauncher.ui.settings

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harislauncher.AppConstants
import com.harissabtulibur.harislauncher.HarisLauncherApp
import com.harissabtulibur.harislauncher.MainActivity
import com.harissabtulibur.harislauncher.R
import com.harissabtulibur.harislauncher.data.AppRepository
import com.harissabtulibur.harislauncher.data.LauncherPreferences
import com.harissabtulibur.harislauncher.data.LauncherSettings
import com.harissabtulibur.harislauncher.data.indexer.FileIndexer
import com.harissabtulibur.harislauncher.data.settings.SettingsExportImportManager
import com.harissabtulibur.harislauncher.databinding.ActivitySettingsBinding
import com.harissabtulibur.harislauncher.system.PermissionHelper
import kotlinx.coroutines.launch

class LauncherSettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var preferences: LauncherPreferences
    private lateinit var fileIndexer: FileIndexer
    private lateinit var exportImportManager: SettingsExportImportManager
    private lateinit var appRepository: AppRepository

    private var settings = LauncherSettings()

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val result = exportImportManager.writeSettingsToUri(uri, settings)
        result.onSuccess {
            Toast.makeText(this, "Settings berhasil di-export ke ${AppConstants.BACKUP_FILE_NAME}", Toast.LENGTH_LONG).show()
        }.onFailure { err ->
            Toast.makeText(this, "Gagal export: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val result = exportImportManager.readSettingsFromUri(uri)
        result.onSuccess { imported ->
            lifecycleScope.launch {
                preferences.saveSettings(imported)
                Toast.makeText(this@LauncherSettingsActivity, "Settings berhasil di-import", Toast.LENGTH_LONG).show()
                restartLauncher()
            }
        }.onFailure { err ->
            AlertDialog.Builder(this)
                .setTitle("Import Gagal")
                .setMessage("File JSON tidak valid: ${err.message}")
                .setPositiveButton("Tutup", null)
                .show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val app = application as HarisLauncherApp
        preferences = app.preferences
        fileIndexer = app.fileIndexer
        exportImportManager = SettingsExportImportManager(this)
        appRepository = AppRepository(this)

        binding.settingsToolbar.setNavigationOnClickListener { finish() }

        lifecycleScope.launch {
            settings = preferences.getSettings()
            bindUI()
            bindHandlers()
            renderPermissions()
            refreshIndexCount()
        }
    }

    override fun onResume() {
        super.onResume()
        renderPermissions()
    }

    private fun bindUI() {
        binding.valDesktopGrid.text = settings.desktopGrid
        binding.switchSnapToGrid.isChecked = settings.snapToGrid
        binding.seekIconSize.progress = (settings.iconSize - 80).coerceIn(0, 60)
        binding.valIconSize.text = "${settings.iconSize}%"
        binding.switchShowLabels.isChecked = settings.showLabels
        binding.switchWallpaperScrolling.isChecked = settings.wallpaperScrolling
        binding.switchAddNewApps.isChecked = settings.addNewAppsToHome

        binding.valDrawerStyle.text = settings.drawerStyle.replaceFirstChar { it.uppercase() }
        binding.valDrawerGrid.text = "${settings.drawerGrid} kolom"
        binding.switchDrawerSearch.isChecked = settings.drawerSearchBar
        binding.switchDrawerTabs.isChecked = settings.drawerTabBar
        binding.valHiddenApps.text = "${settings.hiddenApps.size} tersembunyi"

        binding.switchDockEnabled.isChecked = settings.dockEnabled
        binding.valDockPages.text = "${settings.dockPages} halaman"
        binding.valDockIcons.text = "${settings.dockIcons} ikon"
        binding.valDockBg.text = settings.dockBackground.replaceFirstChar { it.uppercase() }

        binding.valIconTheme.text = settings.iconTheme.replaceFirstChar { it.uppercase() }
        binding.valDarkMode.text = settings.darkMode.replace("_", " ").replaceFirstChar { it.uppercase() }
        binding.valDrawerBg.text = settings.drawerBackground.replaceFirstChar { it.uppercase() }
        binding.valSearchStyle.text = settings.searchBarStyle.replaceFirstChar { it.uppercase() }
        binding.valSearchBarPosition.text = if (settings.searchBarPosition == "bottom") "Bawah" else "Atas"
        binding.switchCustomStatusBar.isChecked = settings.showCustomStatusBar
        binding.valMyAppsGrid.text = "${settings.myAppsGridColumns} kolom"
        binding.valClockSize.text = "${settings.homeClockSizeSp} sp"
        binding.valDateSize.text = "${settings.homeDateSizeSp} sp"

        binding.valSwipeUp.text = settings.gestureSwipeUp.replace("_", " ")
        binding.valSwipeDown.text = settings.gestureSwipeDown.replace("_", " ")
        binding.valDoubleTap.text = settings.gestureDoubleTap.replace("_", " ")
        binding.valPinch.text = settings.gesturePinch.replace("_", " ")

        binding.switchFileSearch.isChecked = settings.fileSearchEnabled
        binding.valIndexedFolders.text = settings.indexedFolders.joinToString(", ")

        binding.valAboutSummary.text = "${AppConstants.APP_NAME} v${AppConstants.VERSION_NAME} (${AppConstants.VERSION_CODE})"
    }

    private fun bindHandlers() {
        // Desktop
        binding.rowDesktopGrid.setOnClickListener {
            showChoiceDialog("Desktop Grid", arrayOf("4x4", "4x5", "5x5", "5x6", "6x5", "6x6")) { chosen ->
                save { it.copy(desktopGrid = chosen) }
            }
        }
        binding.switchSnapToGrid.setOnCheckedChangeListener { _, checked ->
            save { it.copy(snapToGrid = checked) }
        }
        binding.seekIconSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = 80 + progress
                binding.valIconSize.text = "$value%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val value = 80 + (seekBar?.progress ?: 20)
                save { it.copy(iconSize = value) }
            }
        })
        binding.switchShowLabels.setOnCheckedChangeListener { _, checked -> save { it.copy(showLabels = checked) } }
        binding.switchWallpaperScrolling.setOnCheckedChangeListener { _, checked -> save { it.copy(wallpaperScrolling = checked) } }
        binding.switchAddNewApps.setOnCheckedChangeListener { _, checked -> save { it.copy(addNewAppsToHome = checked) } }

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
        binding.switchDrawerSearch.setOnCheckedChangeListener { _, checked -> save { it.copy(drawerSearchBar = checked) } }
        binding.switchDrawerTabs.setOnCheckedChangeListener { _, checked -> save { it.copy(drawerTabBar = checked) } }
        binding.rowHideApps.setOnClickListener { showHideAppsDialog() }

        // Dock
        binding.switchDockEnabled.setOnCheckedChangeListener { _, checked -> save { it.copy(dockEnabled = checked) } }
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

        // Look & Feel
        binding.rowIconTheme.setOnClickListener {
            showChoiceDialog("Icon Theme", arrayOf("system", "rounded", "squircle")) { chosen ->
                save { it.copy(iconTheme = chosen) }
            }
        }
        binding.rowDarkMode.setOnClickListener {
            showChoiceDialog("Dark Mode", arrayOf("auto", "always_dark", "always_light")) { chosen ->
                save { it.copy(darkMode = chosen) }
            }
        }
        binding.rowDrawerBg.setOnClickListener {
            showChoiceDialog("Drawer Background", arrayOf("putih", "hitam", "blur", "transparan")) { chosen ->
                save { it.copy(drawerBackground = chosen) }
            }
        }
        binding.rowSearchStyle.setOnClickListener {
            showChoiceDialog("Search Bar Style", arrayOf("nova", "pixel")) { chosen ->
                save { it.copy(searchBarStyle = chosen) }
            }
        }
        binding.rowSearchBarPosition.setOnClickListener {
            showChoiceDialog("Posisi Search Bar", arrayOf("top", "bottom")) { chosen ->
                save { it.copy(searchBarPosition = chosen) }
            }
        }
        binding.switchCustomStatusBar.setOnCheckedChangeListener { _, checked ->
            save { it.copy(showCustomStatusBar = checked) }
        }
        binding.rowMyAppsGrid.setOnClickListener {
            showChoiceDialog("My Apps Grid (Floating Popup)", arrayOf("3", "4", "5")) { chosen ->
                save { it.copy(myAppsGridColumns = chosen.toInt()) }
            }
        }
        binding.rowClockSize.setOnClickListener {
            showChoiceDialog("Ukuran Jam Home", arrayOf("22", "28", "36", "44", "52", "60")) { chosen ->
                save { it.copy(homeClockSizeSp = chosen.toInt()) }
            }
        }
        binding.rowDateSize.setOnClickListener {
            showChoiceDialog("Ukuran Tanggal Home", arrayOf("10", "12", "14", "16", "18", "22")) { chosen ->
                save { it.copy(homeDateSizeSp = chosen.toInt()) }
            }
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

        // File Search
        binding.switchFileSearch.setOnCheckedChangeListener { _, checked -> save { it.copy(fileSearchEnabled = checked) } }
        binding.rowIndexedFolders.setOnClickListener { showFolderMultiChoiceDialog() }
        binding.btnRebuildIndex.setOnClickListener {
            lifecycleScope.launch {
                val count = fileIndexer.rebuildIndex(settings.indexedFolders)
                binding.valIndexCount.text = "$count file terindeks"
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

        // Export / Import / Reset
        binding.btnExportSettings.setOnClickListener {
            exportLauncher.launch(AppConstants.BACKUP_FILE_NAME)
        }
        binding.btnImportSettings.setOnClickListener {
            importLauncher.launch("application/json")
        }
        binding.btnResetDefaults.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Reset ke Default")
                .setMessage("Kembalikan semua pengaturan Haris Launcher ke bawaan awal?")
                .setPositiveButton("Reset") { _, _ ->
                    lifecycleScope.launch {
                        preferences.resetToDefaults()
                        settings = preferences.getSettings()
                        bindUI()
                        Toast.makeText(this@LauncherSettingsActivity, "Pengaturan direset ke default.", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        // About
        binding.rowAbout.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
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
        lifecycleScope.launch {
            val apps = appRepository.loadInstalledApps(hiddenPackages = settings.hiddenApps)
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
    }

    private fun showChoiceDialog(title: String, options: Array<String>, onSelected: (String) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(options) { _, index -> onSelected(options[index]) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun refreshIndexCount() {
        lifecycleScope.launch {
            val count = fileIndexer.getIndexedCount()
            binding.valIndexCount.text = "$count file terindeks"
        }
    }

    private fun save(transform: (LauncherSettings) -> LauncherSettings) {
        settings = transform(settings)
        bindUI()
        lifecycleScope.launch {
            preferences.saveSettings(settings)
        }
    }

    private fun restartLauncher() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        finish()
    }
}

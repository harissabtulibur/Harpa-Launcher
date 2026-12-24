package com.harissabtulibur.harpalauncher.util

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.widget.Toast
import com.harissabtulibur.harpalauncher.ui.manager.HarpaManagerActivity
import java.io.File

/**
 * Pembuka folder universal 4 lapis untuk semua merk HP (Samsung, Xiaomi, OPPO, Realme,
 * Vivo, iQOO, Transsion/Infinix/Tecno, ASUS, OnePlus, Huawei, Google Pixel, dll).
 *
 * Hanya menampilkan pilihan File Explorer yang benar-benar terinstall di sistem
 * (mengutamakan File Explorer bawaan), dan tetap menyimpan preferensi pengguna
 * meskipun aplikasi belum/tidak lagi terinstall.
 *
 * Tidak menggunakan Uri.parse(file.parent) ataupun wildcard MIME untuk membuka folder.
 */
object FolderOpener {

    const val PREFS_NAME = "harpa_folder_prefs"
    const val KEY_PREFERRED_EXPLORER = "preferred_file_manager"
    const val PREF_AUTO = ""
    const val PREF_IN_APP = "__harpa_in_app__"

    private const val EXTERNAL_STORAGE_ROOT = "/storage/emulated/0/"
    private const val DOCS_AUTHORITY = "com.android.externalstorage.documents"
    private const val DIR_MIME = "vnd.android.document/directory"

    data class InstalledFileManager(
        val packageName: String,
        val label: String,
        val isBuiltIn: Boolean
    )

    /**
     * Paket File Explorer bawaan sistem / OEM (diprioritaskan paling atas).
     */
    val BUILT_IN_EXPLORER_PACKAGES: Set<String> = setOf(
        "com.google.android.documentsui",
        "com.android.documentsui",
        "com.mi.android.globalFileexplorer",
        "com.mi.android.fileexplorer",
        "com.android.fileexplorer",
        "com.sec.android.app.myfiles",
        "com.coloros.filemanager",
        "com.oppo.filemanager",
        "com.vivo.filemanager",
        "com.iqoo.filemanager",
        "com.transsion.filemanager",
        "com.transsion.filemanagerx",
        "com.asus.filemanager",
        "com.oneplus.filemanager",
        "com.huawei.hidisk",
        "com.google.android.apps.nbu.files"
    )

    /**
     * Daftar 22 paket File Manager sesuai urutan prioritas.
     */
    val FILE_MANAGER_PACKAGES: List<String> = listOf(
        "com.google.android.documentsui",
        "pl.solidexplorer2",
        "com.cxinventor.file.explorer",
        "com.mi.android.globalFileexplorer",
        "com.mi.android.fileexplorer",
        "com.sec.android.app.myfiles",
        "com.ghisler.android.TotalCommander",
        "me.zhanghai.android.files",
        "com.alphainventor.filemanager",
        "com.rs.explorer.filemanager",
        "com.amaze.filemanager",
        "com.coloros.filemanager",
        "com.oppo.filemanager",
        "com.vivo.filemanager",
        "com.iqoo.filemanager",
        "nextapp.fx",
        "com.coloros.filemanager",
        "com.transsion.filemanager",
        "com.transsion.filemanagerx",
        "com.asus.filemanager",
        "com.oneplus.filemanager",
        "com.huawei.hidisk"
    )

    fun getPreferredFileManager(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_PREFERRED_EXPLORER)) {
            return PREF_IN_APP
        }
        return prefs.getString(KEY_PREFERRED_EXPLORER, PREF_IN_APP).orEmpty()
    }

    fun savePreferredFileManager(context: Context, packageName: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PREFERRED_EXPLORER, packageName)
            .apply()
    }

    /**
     * Menampilkan label preferensi saat ini. Jika paket tersimpan sedang tidak terinstall,
     * preferensi tetap disimpan tanpa dihapus dan diberi keterangan.
     */
    fun getPreferredFileManagerLabel(context: Context): String {
        val pref = getPreferredFileManager(context)
        if (pref.isBlank()) return "Otomatis (Explorer terinstall)"
        if (pref == PREF_IN_APP) return "Harpa Manager (Bawaan Launcher)"
        val pm = context.packageManager
        val installed = getInstalledFileManagers(context).find { it.packageName == pref }
        if (installed != null) {
            return if (installed.isBuiltIn) "${installed.label} (Bawaan)" else installed.label
        }
        val appLabel = runCatching {
            val appInfo = getApplicationInfoCompat(pm, pref)
            pm.getApplicationLabel(appInfo).toString()
        }.getOrNull()
        return if (!appLabel.isNullOrBlank()) {
            "$appLabel (tersimpan, belum terinstall)"
        } else {
            "$pref (tersimpan, belum terinstall)"
        }
    }

    /**
     * Mengambil hanya File Explorer yang benar-benar terinstall di perangkat,
     * mengutamakan Explorer bawaan sistem/OEM di urutan teratas.
     */
    fun getInstalledFileManagers(context: Context): List<InstalledFileManager> {
        val pm = context.packageManager
        val found = LinkedHashMap<String, InstalledFileManager>()

        fun addIfInstalled(pkg: String, forceBuiltIn: Boolean = false) {
            if (pkg.isBlank() || pkg == context.packageName || found.containsKey(pkg)) return
            if (!isPackageInstalled(pm, pkg)) return
            val appInfo = runCatching { getApplicationInfoCompat(pm, pkg) }.getOrNull() ?: return
            val label = runCatching { pm.getApplicationLabel(appInfo).toString().trim() }
                .getOrDefault("")
                .ifBlank { pkg }
            val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            val isBuiltIn = forceBuiltIn || pkg in BUILT_IN_EXPLORER_PACKAGES || isSystemApp
            found[pkg] = InstalledFileManager(
                packageName = pkg,
                label = label,
                isBuiltIn = isBuiltIn
            )
        }

        // 1. Cek Explorer bawaan / sistem lebih dulu
        for (pkg in BUILT_IN_EXPLORER_PACKAGES) {
            addIfInstalled(pkg, forceBuiltIn = true)
        }

        // 2. Cek aplikasi lain yang mampu menangani intent folder direktori
        val dirIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(buildFolderDocumentUri("/storage/emulated/0"), DIR_MIME)
        }
        val resolved = queryActivitiesCompat(pm, dirIntent)
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName.orEmpty()
            addIfInstalled(pkg)
        }

        // 3. Cek daftar lengkap 22 paket populer
        for (pkg in FILE_MANAGER_PACKAGES) {
            addIfInstalled(pkg)
        }

        // Urutkan: Explorer bawaan selalu paling atas, lalu urut abjad
        return found.values.sortedWith(
            compareByDescending<InstalledFileManager> { it.isBuiltIn }
                .thenBy { it.label.lowercase() }
        )
    }

    /**
     * Mengambil nama folder dari path file atau path direktori.
     */
    fun getFolderName(filePath: String): String {
        val cleaned = filePath.trim().trimEnd('/')
        if (cleaned.isEmpty()) return "Penyimpanan Internal"
        val file = File(cleaned)
        val folderPath = when {
            file.isDirectory -> file.absolutePath
            cleaned.contains('/') && !cleaned.endsWith('/') && file.extension.isNotEmpty() ->
                cleaned.substringBeforeLast('/')
            file.parentFile != null && !file.exists() && file.name.contains('.') ->
                cleaned.substringBeforeLast('/')
            else -> cleaned
        }
        return folderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Penyimpanan Internal" }
    }

    /**
     * Mengambil path relatif terhadap /storage/emulated/0/ (tanpa slash awal/akhir).
     * Contoh: /storage/emulated/0/Download/Dokumen/file.pdf -> Download/Dokumen
     */
    fun getRelativePath(filePath: String): String {
        val raw = filePath.trim()
        if (raw.isEmpty()) return ""
        val file = File(raw)
        val dirPath = when {
            file.isDirectory -> raw
            file.exists() && file.isFile -> file.parent ?: raw
            raw.endsWith('/') -> raw
            raw.substringAfterLast('/').contains('.') -> raw.substringBeforeLast('/', "")
            else -> raw
        }.replace('\\', '/').trimEnd('/')

        val lowerDir = dirPath.lowercase()
        val prefixes = listOf(
            EXTERNAL_STORAGE_ROOT.lowercase(),
            "/sdcard/",
            "/storage/self/primary/"
        )
        for (prefix in prefixes) {
            if (lowerDir == prefix.trimEnd('/')) return ""
            if (lowerDir.startsWith(prefix)) {
                return dirPath.substring(prefix.length).trim('/')
            }
        }

        // Jika path berada di SD card/USB (mis. /storage/XXXX-XXXX/Folder), ambil setelah volume ID
        val sdMatch = Regex("^/storage/([^/]+)(?:/(.*))?$").matchEntire(dirPath)
        if (sdMatch != null && !sdMatch.groupValues[1].equals("emulated", ignoreCase = true)) {
            return sdMatch.groupValues[2].trim('/')
        }

        return dirPath.trim('/')
    }

    private fun resolveTargetFolderPath(filePath: String): String {
        val raw = filePath.trim()
        if (raw.isEmpty()) return "/storage/emulated/0"
        val file = File(raw)
        return when {
            file.isDirectory -> file.absolutePath
            file.exists() && file.isFile -> file.parentFile?.absolutePath ?: "/storage/emulated/0"
            raw.endsWith('/') -> raw.trimEnd('/').ifBlank { "/storage/emulated/0" }
            raw.substringAfterLast('/').contains('.') -> raw.substringBeforeLast('/').ifBlank { "/storage/emulated/0" }
            else -> raw
        }
    }

    private fun buildFolderDocumentUri(filePath: String): Uri {
        val relative = getRelativePath(filePath)
        val docId = if (relative.isEmpty()) "primary:" else "primary:$relative"
        val encoded = Uri.encode(docId)
        return Uri.parse("content://$DOCS_AUTHORITY/document/$encoded")
    }

    private fun getApplicationInfoCompat(pm: PackageManager, pkg: String): ApplicationInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun queryActivitiesCompat(pm: PackageManager, intent: Intent) = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
    }.getOrDefault(emptyList())

    private fun buildDirIntent(folderUri: Uri, packageName: String? = null): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(folderUri, DIR_MIME)
            if (!packageName.isNullOrBlank()) {
                setPackage(packageName)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Membuka folder menggunakan preferensi pengguna (jika terinstall) dan 4 lapis fallback:
     * Lapis 1: Explorer pilihan pengguna (bila terinstall; jika tidak ada, pengaturan tetap disimpan)
     *          lalu Explorer bawaan & File Manager lain yang benar-benar terinstall di sistem.
     * Lapis 2: Intent.createChooser tanpa setPackage ("Buka Folder Dengan").
     * Lapis 3: ACTION_OPEN_DOCUMENT_TREE dengan EXTRA_INITIAL_URI.
     * Lapis 4: Buka FolderViewActivity bawaan Harpa Launcher + Toast.
     */
    fun openFolderUniversal(context: Context, filePath: String, highlightPath: String = "") {
        val pm = context.packageManager
        val folderUri = buildFolderDocumentUri(filePath)
        val targetFolderPath = resolveTargetFolderPath(filePath)

        // Jika pengguna memilih Folder View internal Harpa Launcher secara eksplisit
        val preferred = getPreferredFileManager(context)
        if (preferred == PREF_IN_APP) {
            openInAppFolderViewer(context, targetFolderPath, highlightPath)
            return
        }

        // Jika pengguna punya preferensi File Explorer dan saat ini terinstall, coba langsung.
        // Jika belum/tidak terinstall, JANGAN hapus preferensi — simpan saja pengaturannya.
        if (preferred.isNotBlank() && isPackageInstalled(pm, preferred)) {
            val prefIntent = buildDirIntent(folderUri, preferred)
            if (queryActivitiesCompat(pm, prefIntent).isNotEmpty()) {
                if (runCatching { context.startActivity(prefIntent) }.isSuccess) return
            }
        }

        // LAPIS 1: Kumpulkan hanya Explorer yang benar-benar terinstall di sistem (bawaan lebih dulu)
        val installed = getInstalledFileManagers(context)
        val capableIntents = mutableListOf<Intent>()
        val addedPkgs = HashSet<String>()
        for (fm in installed) {
            if (!addedPkgs.add(fm.packageName)) continue
            val directIntent = buildDirIntent(folderUri, fm.packageName)
            if (queryActivitiesCompat(pm, directIntent).isNotEmpty()) {
                capableIntents.add(directIntent)
            }
        }

        // Jika hanya ada 1 Explorer terinstall yang mendukung, langsung buka
        if (capableIntents.size == 1) {
            if (runCatching { context.startActivity(capableIntents[0]) }.isSuccess) return
        }

        // Jika lebih dari 1 Explorer terinstall, tampilkan chooser dengan Explorer bawaan diprioritaskan
        if (capableIntents.size > 1) {
            val primary = capableIntents.first()
            val extras = capableIntents.drop(1)
            val chooser = Intent.createChooser(primary, "Buka Folder Dengan").apply {
                putExtra(Intent.EXTRA_INITIAL_INTENTS, extras.toTypedArray())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(chooser) }.isSuccess) return
        }

        // Fallback Lapis 1b: coba langsung daftar 22 paket populer bila queryIntentActivities disaring OEM
        val checkedPackages = HashSet<String>()
        for (pkg in FILE_MANAGER_PACKAGES) {
            if (!checkedPackages.add(pkg)) continue
            if (!isPackageInstalled(pm, pkg)) continue
            val directIntent = buildDirIntent(folderUri, pkg)
            if (runCatching { context.startActivity(directIntent) }.isSuccess) return
        }

        // LAPIS 2: Intent ACTION_VIEW tanpa setPackage dibungkus chooser
        val genericIntent = buildDirIntent(folderUri)
        if (queryActivitiesCompat(pm, genericIntent).isNotEmpty()) {
            val chooser = Intent.createChooser(genericIntent, "Buka Folder Dengan").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(chooser) }.isSuccess) return
        }

        // LAPIS 3: ACTION_OPEN_DOCUMENT_TREE dengan EXTRA_INITIAL_URI
        val treeIntent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, folderUri)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (queryActivitiesCompat(pm, treeIntent).isNotEmpty()) {
            if (runCatching { context.startActivity(treeIntent) }.isSuccess) return
        }

        // LAPIS 4: FolderViewActivity internal Harpa Launcher
        Toast.makeText(
            context,
            "Folder tidak dapat dibuka, menampilkan di dalam Launcher",
            Toast.LENGTH_SHORT
        ).show()
        openInAppFolderViewer(context, targetFolderPath)
    }

    /**
     * Membuka folder langsung di dalam Harpa Manager bawaan Harpa Launcher.
     */
    fun openInAppFolderViewer(context: Context, folderPath: String, highlightPath: String = "") {
        val targetFolder = resolveTargetFolderPath(folderPath)
        val intent = HarpaManagerActivity.createIntent(
            context = context,
            initialPath = targetFolder,
            highlightPath = highlightPath
        ).apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(intent) }
    }
}

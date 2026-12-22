package com.harissabtulibur.harpalauncher.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.widget.Toast
import com.harissabtulibur.harpalauncher.ui.viewer.FolderViewActivity
import java.io.File

/**
 * Pembuka folder universal 4 lapis untuk semua merk HP (Samsung, Xiaomi, OPPO, Realme,
 * Vivo, iQOO, Transsion/Infinix/Tecno, ASUS, OnePlus, Huawei, Google Pixel, dll).
 *
 * TIDAK PERNAH menggunakan Uri.parse(file.parent) ataupun type = "*\/*".
 */
object FolderOpener {

    private const val EXTERNAL_STORAGE_ROOT = "/storage/emulated/0/"
    private const val DOCS_AUTHORITY = "com.android.externalstorage.documents"
    private const val DIR_MIME = "vnd.android.document/directory"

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

    /**
     * Membuka folder menggunakan 4 lapis fallback berurutan:
     * Lapis 1: Coba langsung 22 paket file manager yang terinstall.
     * Lapis 2: Intent.createChooser tanpa setPackage ("Buka Folder Dengan").
     * Lapis 3: ACTION_OPEN_DOCUMENT_TREE dengan EXTRA_INITIAL_URI.
     * Lapis 4: Buka FolderViewActivity bawaan Harpa Launcher + Toast.
     */
    fun openFolderUniversal(context: Context, filePath: String) {
        val pm = context.packageManager
        val folderUri = buildFolderDocumentUri(filePath)
        val targetFolderPath = resolveTargetFolderPath(filePath)

        // LAPIS 1: Coba satu per satu 22 file manager yang terinstall sesuai urutan
        val checkedPackages = HashSet<String>()
        for (pkg in FILE_MANAGER_PACKAGES) {
            if (!checkedPackages.add(pkg)) continue
            if (!isPackageInstalled(pm, pkg)) continue
            val directIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(folderUri, DIR_MIME)
                setPackage(pkg)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching {
                context.startActivity(directIntent)
                true
            }.getOrDefault(false)
            if (started) return
        }

        // LAPIS 2: Intent ACTION_VIEW tanpa setPackage dibungkus chooser
        val genericIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(folderUri, DIR_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val genericHandlers = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(genericIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(genericIntent, 0)
            }
        }.getOrDefault(emptyList())
        if (genericHandlers.isNotEmpty()) {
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
        val treeHandlers = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(treeIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(treeIntent, 0)
            }
        }.getOrDefault(emptyList())
        if (treeHandlers.isNotEmpty()) {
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
     * Membuka folder langsung di dalam FolderViewActivity bawaan Harpa Launcher.
     */
    fun openInAppFolderViewer(context: Context, folderPath: String) {
        val intent = FolderViewActivity.createIntent(context, folderPath).apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(intent) }
    }
}

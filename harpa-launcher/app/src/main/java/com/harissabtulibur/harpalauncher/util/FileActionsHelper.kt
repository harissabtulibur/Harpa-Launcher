package com.harissabtulibur.harpalauncher.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import java.io.File
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileActionsHelper {

    fun openFile(context: Context, item: IndexedFileItem) {
        if (com.harissabtulibur.harpalauncher.ui.viewer.FileViewerActivity.isSupported(item)) {
            runCatching {
                context.startActivity(
                    com.harissabtulibur.harpalauncher.ui.viewer.FileViewerActivity.createIntent(context, item)
                )
                return
            }
        }
        openExternal(context, item)
    }

    private const val MI_FILE_MANAGER_PKG = "com.mi.android.globalFileexplorer"
    private const val LEGACY_MI_FILE_MANAGER_PKG = "com.android.fileexplorer"

    fun openExternal(context: Context, item: IndexedFileItem) {
        val uri = resolveShareableUri(context, item) ?: run {
            Toast.makeText(context, "File tidak ditemukan atau izin penyimpanan belum aktif.", Toast.LENGTH_SHORT).show()
            return
        }
        val mime = item.mimeType.ifBlank { "*/*" }
        val baseIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val extraIntents = mutableListOf<Intent>()
        // Explicitly surface Mi File Manager (com.mi.android.globalFileexplorer) for ALL file types
        val pm = context.packageManager
        val fileManagerPkgs = listOf(MI_FILE_MANAGER_PKG, LEGACY_MI_FILE_MANAGER_PKG)
        for (pkg in fileManagerPkgs) {
            if (isPackageInstalled(pm, pkg)) {
                val miViewTyped = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    setPackage(pkg)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val miViewAny = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "*/*")
                    setPackage(pkg)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val matched = runCatching { pm.queryIntentActivities(miViewTyped, 0) }.getOrDefault(emptyList())
                if (matched.isNotEmpty()) {
                    extraIntents.add(miViewTyped)
                } else {
                    val matchedAny = runCatching { pm.queryIntentActivities(miViewAny, 0) }.getOrDefault(emptyList())
                    if (matchedAny.isNotEmpty()) {
                        extraIntents.add(miViewAny)
                    } else {
                        // Fallback: ensure Mi File Manager is still explicitly targetable even if MIME filter omits it
                        pm.getLaunchIntentForPackage(pkg)?.apply {
                            setDataAndType(uri, mime)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            extraIntents.add(this)
                        }
                    }
                }
            }
        }

        val chooser = Intent.createChooser(baseIntent, "Buka ${item.name} dengan...").apply {
            if (extraIntents.isNotEmpty()) {
                putExtra(Intent.EXTRA_INITIAL_INTENTS, extraIntents.toTypedArray())
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Tidak ada aplikasi untuk membuka .${item.extension}", Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, "Izin baca file SD/OTG diperlukan. Pilih ulang folder di Pengaturan → File & SD/OTG.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Gagal membuka ${item.name}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isPackageInstalled(pm: android.content.pm.PackageManager, pkg: String): Boolean {
        return runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
    }

    fun shareFile(context: Context, item: IndexedFileItem) {
        val uri = resolveShareableUri(context, item) ?: run {
            Toast.makeText(context, "File tidak dapat dibagikan.", Toast.LENGTH_SHORT).show()
            return
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "Bagikan ${item.name}"))
        }.onFailure {
            Toast.makeText(context, "Gagal membagikan file.", Toast.LENGTH_SHORT).show()
        }
    }

    fun openContainingFolder(context: Context, item: IndexedFileItem) {
        val pm = context.packageManager
        val parentDir = File(item.path).parentFile
        val folderUri = when {
            parentDir != null && parentDir.exists() -> runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", parentDir)
            }.getOrNull()
            item.contentUri.startsWith("content://") -> runCatching { Uri.parse(item.contentUri) }.getOrNull()
            else -> null
        }

        // Prefer Mi File Manager in chooser when installed
        val candidates = mutableListOf<Intent>()
        if (folderUri != null) {
            for (pkg in listOf(MI_FILE_MANAGER_PKG, LEGACY_MI_FILE_MANAGER_PKG)) {
                if (isPackageInstalled(pm, pkg)) {
                    candidates.add(
                        Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(folderUri, DocumentsContract.Document.MIME_TYPE_DIR)
                            setPackage(pkg)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                    candidates.add(
                        Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(folderUri, "resource/folder")
                            setPackage(pkg)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }
            val genericDir = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(folderUri, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(genericDir, "Buka folder ${item.folderName}").apply {
                if (candidates.isNotEmpty()) {
                    putExtra(Intent.EXTRA_INITIAL_INTENTS, candidates.toTypedArray())
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(chooser) }.isSuccess) return
        }

        for (pkg in listOf(MI_FILE_MANAGER_PKG, LEGACY_MI_FILE_MANAGER_PKG)) {
            val launch = pm.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null && runCatching { context.startActivity(launch) }.isSuccess) return
        }

        val docFallback = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(docFallback)
        }.onFailure {
            val fallback = Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(fallback) }
        }
    }

    fun deleteFile(context: Context? = null, item: IndexedFileItem): Boolean {
        val file = File(item.path)
        if (file.exists() && file.delete()) return true
        if (context != null && item.contentUri.startsWith("content://")) {
            return runCatching {
                DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(item.contentUri))
            }.getOrDefault(false)
        }
        return false
    }

    fun renameFile(context: Context? = null, item: IndexedFileItem, newName: String): File? {
        val sanitized = newName.trim()
        if (sanitized.isEmpty()) return null
        val targetName = if (sanitized.contains('.') || item.extension.isBlank()) sanitized else "$sanitized.${item.extension}"
        val file = File(item.path)
        if (file.exists()) {
            val target = File(file.parentFile, targetName)
            return if (file.renameTo(target)) target else null
        }
        if (context != null && item.contentUri.startsWith("content://")) {
            val renamedUri = runCatching {
                DocumentsContract.renameDocument(context.contentResolver, Uri.parse(item.contentUri), targetName)
            }.getOrNull()
            if (renamedUri != null) return File(item.path.substringBeforeLast("/", "") + "/" + targetName)
        }
        return null
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt().coerceAtMost(3)
        return DecimalFormat("#,##0.#").format(bytes / Math.pow(1024.0, digitGroups.toDouble())) +
            " " + units[digitGroups]
    }

    fun formatDate(timestampMs: Long): String {
        if (timestampMs <= 0L) return "-"
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID"))
        return sdf.format(Date(timestampMs))
    }

    private fun resolveShareableUri(context: Context, item: IndexedFileItem): Uri? {
        // Prefer SAF / MediaStore content:// URIs for SD Card & USB OTG reliability
        if (item.contentUri.startsWith("content://")) {
            return runCatching { Uri.parse(item.contentUri) }.getOrNull()
        }
        val file = File(item.path)
        if (file.exists()) {
            return runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrNull() ?: Uri.parse(item.contentUri)
        }
        return if (item.contentUri.isNotBlank()) Uri.parse(item.contentUri) else null
    }
}

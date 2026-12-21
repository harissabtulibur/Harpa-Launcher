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

    fun openExternal(context: Context, item: IndexedFileItem) {
        val uri = resolveShareableUri(context, item) ?: run {
            Toast.makeText(context, "File tidak ditemukan atau izin penyimpanan belum aktif.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Buka ${item.name} dengan..."))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Tidak ada aplikasi untuk membuka .${item.extension}", Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, "Izin baca file SD/OTG diperlukan. Pilih ulang folder di Pengaturan → File & SD/OTG.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Gagal membuka ${item.name}", Toast.LENGTH_SHORT).show()
        }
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
        if (item.contentUri.startsWith("content://")) {
            val uri = Uri.parse(item.contentUri)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(viewIntent) }.isSuccess) return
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

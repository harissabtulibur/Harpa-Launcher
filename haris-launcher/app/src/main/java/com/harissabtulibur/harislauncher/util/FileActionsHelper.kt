package com.harissabtulibur.harislauncher.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.harissabtulibur.harislauncher.data.IndexedFileItem
import java.io.File
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileActionsHelper {

    fun openFile(context: Context, item: IndexedFileItem) {
        val uri = resolveShareableUri(context, item) ?: run {
            Toast.makeText(context, "File tidak ditemukan di penyimpanan.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Tidak ada aplikasi untuk membuka .${item.extension}", Toast.LENGTH_SHORT).show()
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
        context.startActivity(Intent.createChooser(shareIntent, "Bagikan ${item.name}"))
    }

    fun openContainingFolder(context: Context, item: IndexedFileItem) {
        val folder = File(item.path).parentFile ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.fromFile(folder), "resource/folder")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val fallback = Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(fallback)
        }
    }

    fun deleteFile(item: IndexedFileItem): Boolean {
        val file = File(item.path)
        return file.exists() && file.delete()
    }

    fun renameFile(item: IndexedFileItem, newName: String): File? {
        val file = File(item.path)
        if (!file.exists()) return null
        val sanitized = newName.trim()
        if (sanitized.isEmpty()) return null
        val targetName = if (sanitized.contains('.')) sanitized else "$sanitized.${item.extension}"
        val target = File(file.parentFile, targetName)
        return if (file.renameTo(target)) target else null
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
        val file = File(item.path)
        if (file.exists()) {
            return runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrNull() ?: Uri.parse(item.contentUri)
        }
        return if (item.contentUri.isNotBlank()) Uri.parse(item.contentUri) else null
    }
}

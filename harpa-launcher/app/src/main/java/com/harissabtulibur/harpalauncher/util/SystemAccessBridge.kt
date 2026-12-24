package com.harissabtulibur.harpalauncher.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.lang.reflect.Method

/**
 * Bridge akses Read & Write untuk direktori yang dilindungi sistem Android
 * (Android/data, Android/obb, dan path sistem) menggunakan:
 * 1. Shizuku API 13.1.5 (shell berhak istimewa via refleksi newProcess — aman dari modifier private di Shizuku 13.x).
 * 2. SAF (DocumentsContract persisted tree URI) sebagai jalur alternatif resmi.
 * 3. Panduan & perintah ADB siap salin untuk mengaktifkan Shizuku / izin sistem.
 */
object SystemAccessBridge {

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val REQUEST_CODE_SHIZUKU = 9410
    private const val DOCS_AUTHORITY = "com.android.externalstorage.documents"

    const val ADB_START_SHIZUKU =
        "adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh"
    const val ADB_GRANT_ALL_FILES =
        "adb shell appops set --uid com.harissabtulibur.harpalauncher MANAGE_EXTERNAL_STORAGE allow"
    const val ADB_CHECK_ANDROID_DATA =
        "adb shell ls -la /sdcard/Android/data"

    data class PrivilegedEntry(
        val path: String,
        val name: String,
        val isDirectory: Boolean,
        val sizeBytes: Long,
        val lastModifiedMillis: Long,
        val source: AccessMode
    )

    enum class AccessMode {
        DIRECT,
        SHIZUKU,
        SAF
    }

    data class CommandResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String
    ) {
        val isSuccess: Boolean get() = exitCode == 0
    }

    data class SystemAccessStatus(
        val shizukuInstalled: Boolean,
        val shizukuRunning: Boolean,
        val shizukuAuthorized: Boolean,
        val safAuthorized: Boolean
    ) {
        val hasPrivilegedAccess: Boolean get() = shizukuAuthorized || safAuthorized
    }

    @Volatile
    private var cachedNewProcessMethod: Method? = null

    fun isProtectedPath(rawPath: String): Boolean {
        val normalized = normalizePath(rawPath).lowercase()
        val primary = normalizePath(Environment.getExternalStorageDirectory().absolutePath).lowercase()
        if (normalized == "$primary/android/data" || normalized.startsWith("$primary/android/data/")) return true
        if (normalized == "$primary/android/obb" || normalized.startsWith("$primary/android/obb/")) return true
        if (normalized.contains("/android/data") || normalized.contains("/android/obb")) return true
        val systemPrefixes = listOf("/data", "/system", "/vendor", "/product", "/apex", "/oem", "/odm", "/proc", "/sys")
        return systemPrefixes.any { normalized == it || normalized.startsWith("$it/") }
    }

    fun isAndroidDataOrObb(rawPath: String): Boolean {
        val normalized = normalizePath(rawPath).lowercase()
        return normalized.contains("/android/data") || normalized.contains("/android/obb")
    }

    fun getStatus(context: Context, path: String = ""): SystemAccessStatus {
        val installed = isShizukuInstalled(context)
        val running = isShizukuRunning()
        val authorized = if (running) hasShizukuPermission() else false
        val saf = if (path.isNotBlank()) getPersistedSafTreeUriFor(context, path) != null else false
        return SystemAccessStatus(
            shizukuInstalled = installed,
            shizukuRunning = running,
            shizukuAuthorized = authorized,
            safAuthorized = saf
        )
    }

    fun isShizukuInstalled(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    SHIZUKU_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isShizukuRunning(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
    }

    fun hasShizukuPermission(): Boolean {
        return try {
            if (!Shizuku.pingBinder()) return false
            if (Shizuku.isPreV11()) return false
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    fun requestShizukuPermission(requestCode: Int = REQUEST_CODE_SHIZUKU): Boolean {
        return try {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) return false
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return true
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                Shizuku.requestPermission(requestCode)
                return true
            }
            Shizuku.requestPermission(requestCode)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun addPermissionListener(listener: Shizuku.OnRequestPermissionResultListener) {
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
    }

    fun removePermissionListener(listener: Shizuku.OnRequestPermissionResultListener) {
        runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
    }

    fun addBinderReceivedListener(listener: Shizuku.OnBinderReceivedListener) {
        runCatching { Shizuku.addBinderReceivedListenerSticky(listener) }
    }

    fun removeBinderReceivedListener(listener: Shizuku.OnBinderReceivedListener) {
        runCatching { Shizuku.removeBinderReceivedListener(listener) }
    }

    fun addBinderDeadListener(listener: Shizuku.OnBinderDeadListener) {
        runCatching { Shizuku.addBinderDeadListener(listener) }
    }

    fun removeBinderDeadListener(listener: Shizuku.OnBinderDeadListener) {
        runCatching { Shizuku.removeBinderDeadListener(listener) }
    }

    fun openShizukuApp(context: Context): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(launchIntent) }.isSuccess
        }
        val playIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$SHIZUKU_PACKAGE")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(playIntent) }.isSuccess) return true
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://github.com/RikkaApps/Shizuku/releases")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(webIntent) }.isSuccess
    }

    fun copyAdbGuideToClipboard(context: Context, command: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("Perintah ADB", command))
    }

    /**
     * Eksekusi perintah shell melalui Shizuku (refleksi ke Shizuku.newProcess).
     */
    fun execShizukuShell(shellCommand: String): CommandResult {
        if (!hasShizukuPermission()) {
            return CommandResult(-1, "", "Izin Shizuku belum aktif")
        }
        return try {
            val process = invokeShizukuNewProcess(arrayOf("sh", "-c", shellCommand))
                ?: return CommandResult(-1, "", "Gagal membuat proses Shizuku")

            val stdoutReader = process.javaClass.getMethod("getInputStream").invoke(process) as InputStream
            val stderrReader = process.javaClass.getMethod("getErrorStream").invoke(process) as InputStream

            val outSb = StringBuilder()
            val errSb = StringBuilder()

            val errThread = Thread {
                runCatching {
                    BufferedReader(InputStreamReader(stderrReader)).use { reader ->
                        var line = reader.readLine()
                        while (line != null) {
                            if (errSb.isNotEmpty()) errSb.append('\n')
                            errSb.append(line)
                            line = reader.readLine()
                        }
                    }
                }
            }
            errThread.start()

            BufferedReader(InputStreamReader(stdoutReader)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    if (outSb.isNotEmpty()) outSb.append('\n')
                    outSb.append(line)
                    line = reader.readLine()
                }
            }

            errThread.join(3000L)
            val exitCode = (process.javaClass.getMethod("waitFor").invoke(process) as? Int) ?: -1
            runCatching { process.javaClass.getMethod("destroy").invoke(process) }
            CommandResult(exitCode, outSb.toString(), errSb.toString())
        } catch (t: Throwable) {
            CommandResult(-1, "", t.message ?: "Gagal menjalankan perintah Shizuku")
        }
    }

    private fun invokeShizukuNewProcess(cmd: Array<String>): Any? {
        val method = cachedNewProcessMethod ?: run {
            val clazz = Class.forName("rikka.shizuku.Shizuku")
            val m = clazz.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            m.isAccessible = true
            cachedNewProcessMethod = m
            m
        }
        return method.invoke(null, cmd, null, null)
    }

    fun listDirectoryViaShizuku(dirPath: String, showHidden: Boolean): List<PrivilegedEntry>? {
        if (!hasShizukuPermission()) return null
        val target = normalizePath(dirPath)
        val esc = shEscape(target)
        val script = if (showHidden) {
            "if [ ! -d $esc ]; then exit 2; fi; " +
                "stat -c '%F|%s|%Y|%n' $esc/* $esc/.[!.]* $esc/..?* 2>/dev/null; exit 0"
        } else {
            "if [ ! -d $esc ]; then exit 2; fi; " +
                "stat -c '%F|%s|%Y|%n' $esc/* 2>/dev/null; exit 0"
        }
        val res = execShizukuShell(script)
        if (!res.isSuccess && res.exitCode == 2) return null
        if (res.exitCode == -1) return null

        val result = ArrayList<PrivilegedEntry>()
        val seen = HashSet<String>()
        for (line in res.stdout.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val p1 = trimmed.indexOf('|')
            if (p1 <= 0) continue
            val p2 = trimmed.indexOf('|', p1 + 1)
            if (p2 <= 0) continue
            val p3 = trimmed.indexOf('|', p2 + 1)
            if (p3 <= 0) continue

            val fileType = trimmed.substring(0, p1).lowercase()
            val sizeBytes = trimmed.substring(p1 + 1, p2).toLongOrNull() ?: 0L
            val mtimeSec = trimmed.substring(p2 + 1, p3).toLongOrNull() ?: 0L
            val fullPath = trimmed.substring(p3 + 1)
            val name = fullPath.trimEnd('/').substringAfterLast('/')
            if (name.isEmpty() || name == "." || name == "..") continue
            if (!showHidden && name.startsWith(".")) continue
            if (!seen.add(fullPath)) continue
            val isDir = fileType.contains("directory")
            result.add(
                PrivilegedEntry(
                    path = fullPath,
                    name = name,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else sizeBytes,
                    lastModifiedMillis = mtimeSec * 1000L,
                    source = AccessMode.SHIZUKU
                )
            )
        }
        return result
    }

    fun mkdirViaShizuku(dirPath: String): CommandResult {
        return execShizukuShell("mkdir -p ${shEscape(normalizePath(dirPath))}")
    }

    fun createFileViaShizuku(filePath: String): CommandResult {
        return execShizukuShell("touch ${shEscape(normalizePath(filePath))}")
    }

    fun renameViaShizuku(oldPath: String, newPath: String): CommandResult {
        return execShizukuShell("mv ${shEscape(normalizePath(oldPath))} ${shEscape(normalizePath(newPath))}")
    }

    fun copyViaShizuku(srcPath: String, destPath: String): CommandResult {
        return execShizukuShell("cp -rf ${shEscape(normalizePath(srcPath))} ${shEscape(normalizePath(destPath))}")
    }

    fun moveViaShizuku(srcPath: String, destPath: String): CommandResult {
        return execShizukuShell("mv -f ${shEscape(normalizePath(srcPath))} ${shEscape(normalizePath(destPath))}")
    }

    fun deleteViaShizuku(path: String): CommandResult {
        val target = normalizePath(path)
        if (target == "/" || target.length < 4) {
            return CommandResult(-1, "", "Path sistem akar tidak diizinkan untuk dihapus")
        }
        return execShizukuShell("rm -rf ${shEscape(target)}")
    }

    fun copyToTempFileViaShizuku(context: Context, remotePath: String): File? {
        if (!hasShizukuPermission()) return null
        val normalized = normalizePath(remotePath)
        val name = normalized.substringAfterLast('/').ifBlank { "file_temp" }
        val tmpDir = File(context.cacheDir, "harpa_privileged_cache").apply { mkdirs() }
        val outFile = File(tmpDir, name)
        return try {
            val process = invokeShizukuNewProcess(arrayOf("sh", "-c", "cat ${shEscape(normalized)}"))
                ?: return null
            val input = process.javaClass.getMethod("getInputStream").invoke(process) as InputStream
            FileOutputStream(outFile).use { fos ->
                input.use { ins -> ins.copyTo(fos) }
            }
            val exitCode = (process.javaClass.getMethod("waitFor").invoke(process) as? Int) ?: -1
            runCatching { process.javaClass.getMethod("destroy").invoke(process) }
            if (exitCode == 0 && outFile.exists()) outFile else null
        } catch (_: Throwable) {
            null
        }
    }

    fun writeLocalFileViaShizuku(localFile: File, remoteDestPath: String): CommandResult {
        if (!localFile.exists()) return CommandResult(-1, "", "File sumber lokal tidak ditemukan")
        return execShizukuShell(
            "cp -f ${shEscape(localFile.absolutePath)} ${shEscape(normalizePath(remoteDestPath))}"
        )
    }

    // -----------------------------------------------------------------------
    // SAF (DocumentsContract) Fallback untuk Android/data & Android/obb
    // -----------------------------------------------------------------------

    fun buildInitialSafUriFor(rawPath: String): Uri {
        val relative = FolderOpener.getRelativePath(rawPath).ifBlank { "Android/data" }
        val docId = "primary:$relative"
        return Uri.parse("content://$DOCS_AUTHORITY/document/${Uri.encode(docId)}")
    }

    fun getPersistedSafTreeUriFor(context: Context, rawPath: String): Uri? {
        val targetRel = FolderOpener.getRelativePath(rawPath).trim('/').lowercase()
        val permissions = context.contentResolver.persistedUriPermissions
        for (perm in permissions) {
            if (!perm.isReadPermission) continue
            val uri = perm.uri
            if (uri.authority != DOCS_AUTHORITY) continue
            val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: continue
            val prefix = treeDocId.substringAfter(':', "").trim('/').lowercase()
            if (prefix.isEmpty() || targetRel == prefix || targetRel.startsWith("$prefix/")) {
                return uri
            }
        }
        return null
    }

    fun listDirectoryViaSaf(context: Context, rawPath: String, showHidden: Boolean): List<PrivilegedEntry>? {
        val treeUri = getPersistedSafTreeUriFor(context, rawPath) ?: return null
        val targetRel = FolderOpener.getRelativePath(rawPath).trim('/')
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val volumePrefix = rootDocId.substringBefore(':', "primary")
        val targetDocId = if (targetRel.isEmpty()) "$volumePrefix:" else "$volumePrefix:$targetRel"
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, targetDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val result = ArrayList<PrivilegedEntry>()
        return try {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idxName = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val idxMime = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val idxSize = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val idxMod = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val normBase = normalizePath(rawPath).trimEnd('/')
                while (cursor.moveToNext()) {
                    val name = if (idxName >= 0) cursor.getString(idxName).orEmpty() else continue
                    if (name.isEmpty()) continue
                    if (!showHidden && name.startsWith(".")) continue
                    val mime = if (idxMime >= 0) cursor.getString(idxMime).orEmpty() else ""
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val size = if (!isDir && idxSize >= 0) cursor.getLong(idxSize) else 0L
                    val mod = if (idxMod >= 0) cursor.getLong(idxMod) else 0L
                    result.add(
                        PrivilegedEntry(
                            path = "$normBase/$name",
                            name = name,
                            isDirectory = isDir,
                            sizeBytes = size,
                            lastModifiedMillis = mod,
                            source = AccessMode.SAF
                        )
                    )
                }
            }
            result
        } catch (_: Throwable) {
            null
        }
    }

    fun normalizePath(path: String): String {
        val cleaned = path.replace('\\', '/').trim()
        if (cleaned.isEmpty()) return Environment.getExternalStorageDirectory().absolutePath
        return if (cleaned == "/") "/" else cleaned.trimEnd('/')
    }

    fun shEscape(value: String): String {
        return "'" + value.replace("'", "'\\''") + "'"
    }
}

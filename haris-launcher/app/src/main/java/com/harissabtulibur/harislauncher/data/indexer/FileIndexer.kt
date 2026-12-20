package com.harissabtulibur.harislauncher.data.indexer

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.harissabtulibur.harislauncher.AppConstants
import com.harissabtulibur.harislauncher.data.FileCategory
import com.harissabtulibur.harislauncher.data.IndexedFileItem
import com.harissabtulibur.harislauncher.data.db.FileDao
import com.harissabtulibur.harislauncher.data.db.IndexedFileEntity
import com.harissabtulibur.harislauncher.system.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class StorageVolumeSummary(
    val label: String,
    val path: String,
    val isRemovable: Boolean,
    val isMounted: Boolean
)

class FileIndexer(
    private val context: Context,
    private val fileDao: FileDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var debounceJob: Job? = null
    private var observerRegistered = false
    private var lastFolders: Set<String> = setOf("Semua")
    private var lastSafTreeUris: Set<String> = emptySet()

    private val mediaObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(1800L)
                indexAllMedia(lastFolders, lastSafTreeUris)
            }
        }
    }

    fun registerObserver(allowedFolders: Set<String>, safTreeUris: Set<String> = emptySet()) {
        lastFolders = allowedFolders
        lastSafTreeUris = safTreeUris
        if (observerRegistered) return
        val resolver: ContentResolver = context.contentResolver
        val uris = buildList {
            add(MediaStore.Files.getContentUri("external"))
            add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    MediaStore.getExternalVolumeNames(context).forEach { vol ->
                        add(MediaStore.Files.getContentUri(vol))
                    }
                }
            }
        }.distinct()
        uris.forEach { uri ->
            runCatching {
                resolver.registerContentObserver(uri, true, mediaObserver)
            }
        }
        observerRegistered = true
    }

    fun unregisterObserver() {
        if (!observerRegistered) return
        runCatching {
            context.contentResolver.unregisterContentObserver(mediaObserver)
        }
        observerRegistered = false
    }

    suspend fun indexAllMedia(
        allowedFolders: Set<String> = setOf("Semua"),
        safTreeUris: Set<String> = emptySet()
    ): Int = withContext(Dispatchers.IO) {
        lastFolders = allowedFolders
        lastSafTreeUris = safTreeUris
        val collected = ArrayList<IndexedFileEntity>(256)
        val seenPaths = HashSet<String>(512)
        val filterAll = allowedFolders.isEmpty() || allowedFolders.contains("Semua")
        val normalizedFolders = allowedFolders.map { it.lowercase(Locale.ROOT) }.toSet()

        // 1. Scan all mounted MediaStore volumes (Internal, SD Card, USB OTG)
        val volumeNames: Set<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { MediaStore.getExternalVolumeNames(context) }
                .getOrDefault(setOf("external"))
                .ifEmpty { setOf("external") }
        } else {
            setOf("external")
        }

        val projection = buildList {
            add(MediaStore.Files.FileColumns._ID)
            add(MediaStore.Files.FileColumns.DISPLAY_NAME)
            add(MediaStore.Files.FileColumns.DATA)
            add(MediaStore.Files.FileColumns.MIME_TYPE)
            add(MediaStore.Files.FileColumns.SIZE)
            add(MediaStore.Files.FileColumns.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Files.FileColumns.RELATIVE_PATH)
            }
        }.toTypedArray()
        val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

        for (volName in volumeNames) {
            val collectionUri: Uri = runCatching {
                MediaStore.Files.getContentUri(volName)
            }.getOrNull() ?: continue

            val isRemovableVol = !volName.equals("external_primary", true) && !volName.equals("external", true)

            runCatching {
                context.contentResolver.query(
                    collectionUri,
                    projection,
                    null,
                    null,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                    val nameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                    val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    val mimeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                    val dateCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)
                    val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                    } else -1
                    if (idCol < 0) return@use

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val rawDataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                        val relPath = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                        val rawName = if (nameCol >= 0) cursor.getString(nameCol) else null

                        val syntheticPath = when {
                            !rawDataPath.isNullOrBlank() -> rawDataPath
                            !rawName.isNullOrBlank() -> "/storage/$volName/$relPath$rawName".replace("//", "/")
                            else -> continue
                        }
                        val lowerPath = syntheticPath.lowercase(Locale.ROOT)
                        if (lowerPath.contains("/android/data/") || lowerPath.contains("/android/obb/")) {
                            continue
                        }
                        if (!seenPaths.add(syntheticPath)) continue

                        val displayName = rawName?.takeIf { it.isNotBlank() } ?: File(syntheticPath).name
                        val extension = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        if (extension !in AppConstants.SUPPORTED_FILE_EXTENSIONS) continue

                        if (!filterAll && !isRemovableVol && !matchesAllowedFolder(lowerPath, normalizedFolders)) {
                            continue
                        }

                        val mimeType = if (mimeCol >= 0) {
                            cursor.getString(mimeCol)?.takeIf { it.isNotBlank() } ?: guessMimeType(extension)
                        } else guessMimeType(extension)
                        val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                        val dateModified = if (dateCol >= 0) cursor.getLong(dateCol) * 1000L else 0L
                        val rawFolder = File(syntheticPath).parentFile?.name
                            ?.takeIf { it.isNotBlank() }
                            ?: relPath.trimEnd('/').substringAfterLast('/').ifBlank { "Storage" }
                        val folderName = if (isRemovableVol) "SD/OTG · $rawFolder" else rawFolder
                        val contentUri = ContentUris.withAppendedId(collectionUri, id).toString()

                        collected.add(
                            IndexedFileEntity(
                                name = displayName,
                                path = syntheticPath,
                                mimeType = mimeType,
                                extension = extension,
                                category = resolveCategory(extension).name,
                                sizeBytes = size,
                                dateModified = dateModified,
                                folderName = folderName,
                                contentUri = contentUri
                            )
                        )

                        if (collected.size >= 500) {
                            fileDao.insertAll(collected.toList())
                            collected.clear()
                        }
                    }
                }
            }
        }

        // 2. Direct bounded filesystem scan for Internal, SD Card & USB OTG
        val volumes = getConnectedStorageVolumes(context)
        for (vol in volumes) {
            if (!vol.isMounted || vol.path.isBlank()) continue
            val rootDir = File(vol.path)
            if (!rootDir.exists()) continue
            // Always try removable SD/OTG roots; skip internal direct walk if All Files is denied
            if (!vol.isRemovable && !PermissionHelper.hasAllFilesAccess()) continue
            val maxDepth = if (vol.isRemovable) 6 else 3
            runCatching {
                scanDirectorySafely(
                    root = rootDir,
                    depth = 0,
                    maxDepth = maxDepth,
                    volumePrefix = if (vol.isRemovable) vol.label else null,
                    filterAll = filterAll,
                    normalizedFolders = normalizedFolders,
                    seenPaths = seenPaths,
                    collected = collected
                )
            }
            if (collected.size >= 500) {
                fileDao.insertAll(collected.toList())
                collected.clear()
            }
        }

        // 3. SAF Document Tree scan (100% reliable on Android 10-14, Xiaomi/Poco/Samsung SD Card & USB OTG)
        val effectiveSafUris = buildSet {
            addAll(safTreeUris)
            runCatching {
                context.contentResolver.persistedUriPermissions
                    .filter { it.isReadPermission }
                    .forEach { add(it.uri.toString()) }
            }
        }
        for (uriStr in effectiveSafUris) {
            val treeUri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: continue
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
            val label = resolveSafVolumeLabel(rootDocId)
            runCatching {
                scanSafTreeSafely(
                    treeUri = treeUri,
                    parentDocId = rootDocId,
                    folderLabel = label,
                    depth = 0,
                    maxDepth = 6,
                    seenPaths = seenPaths,
                    collected = collected
                )
            }
            if (collected.size >= 500) {
                fileDao.insertAll(collected.toList())
                collected.clear()
            }
        }

        if (collected.isNotEmpty()) {
            fileDao.insertAll(collected)
        }

        fileDao.countFiles()
    }

    private suspend fun scanDirectorySafely(
        root: File,
        depth: Int,
        maxDepth: Int,
        volumePrefix: String?,
        filterAll: Boolean,
        normalizedFolders: Set<String>,
        seenPaths: MutableSet<String>,
        collected: MutableList<IndexedFileEntity>
    ) {
        if (depth > maxDepth) return
        val children = runCatching { root.listFiles() }.getOrNull() ?: return
        for (child in children) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            val path = child.absolutePath
            val lowerPath = path.lowercase(Locale.ROOT)
            if (lowerPath.contains("/android/data") || lowerPath.contains("/android/obb")) continue

            if (child.isDirectory) {
                scanDirectorySafely(
                    root = child,
                    depth = depth + 1,
                    maxDepth = maxDepth,
                    volumePrefix = volumePrefix,
                    filterAll = filterAll,
                    normalizedFolders = normalizedFolders,
                    seenPaths = seenPaths,
                    collected = collected
                )
            } else if (child.isFile) {
                val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (extension !in AppConstants.SUPPORTED_FILE_EXTENSIONS) continue
                if (!filterAll && volumePrefix == null && !matchesAllowedFolder(lowerPath, normalizedFolders)) {
                    continue
                }
                if (!seenPaths.add(path)) continue
                val parentName = child.parentFile?.name ?: "Storage"
                val folderName = if (volumePrefix != null) "$volumePrefix · $parentName" else parentName
                collected.add(
                    IndexedFileEntity(
                        name = name,
                        path = path,
                        mimeType = guessMimeType(extension),
                        extension = extension,
                        category = resolveCategory(extension).name,
                        sizeBytes = child.length(),
                        dateModified = child.lastModified(),
                        folderName = folderName,
                        contentUri = Uri.fromFile(child).toString()
                    )
                )
                if (collected.size >= 500) {
                    fileDao.insertAll(collected.toList())
                    collected.clear()
                }
            }
        }
    }

    private suspend fun scanSafTreeSafely(
        treeUri: Uri,
        parentDocId: String,
        folderLabel: String,
        depth: Int,
        maxDepth: Int,
        seenPaths: MutableSet<String>,
        collected: MutableList<IndexedFileEntity>
    ) {
        if (depth > maxDepth) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            if (idIdx < 0 || nameIdx < 0) return@use

            while (cursor.moveToNext()) {
                val docId = cursor.getString(idIdx) ?: continue
                val name = cursor.getString(nameIdx) ?: continue
                if (name.startsWith(".")) continue
                val lowerDoc = docId.lowercase(Locale.ROOT)
                if (lowerDoc.contains("/android/data") || lowerDoc.contains("/android/obb")) continue

                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    scanSafTreeSafely(
                        treeUri = treeUri,
                        parentDocId = docId,
                        folderLabel = "$folderLabel · $name".take(42),
                        depth = depth + 1,
                        maxDepth = maxDepth,
                        seenPaths = seenPaths,
                        collected = collected
                    )
                } else {
                    val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (extension !in AppConstants.SUPPORTED_FILE_EXTENSIONS) continue
                    val virtualPath = "saf://$docId"
                    if (!seenPaths.add(virtualPath)) continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                    val lastMod = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                    collected.add(
                        IndexedFileEntity(
                            name = name,
                            path = docId.replace(":", "/"),
                            mimeType = mime.ifBlank { guessMimeType(extension) },
                            extension = extension,
                            category = resolveCategory(extension).name,
                            sizeBytes = size,
                            dateModified = lastMod,
                            folderName = folderLabel,
                            contentUri = docUri.toString()
                        )
                    )
                    if (collected.size >= 500) {
                        fileDao.insertAll(collected.toList())
                        collected.clear()
                    }
                }
            }
        }
    }

    private fun resolveSafVolumeLabel(rootDocId: String): String {
        val volId = rootDocId.substringBefore(":", rootDocId)
        return when {
            volId.equals("primary", true) -> "Internal"
            volId.lowercase(Locale.ROOT).contains("usb") || volId.lowercase(Locale.ROOT).contains("otg") -> "USB OTG"
            else -> "SD/OTG ($volId)"
        }
    }

    suspend fun rebuildIndex(
        allowedFolders: Set<String>,
        safTreeUris: Set<String> = emptySet()
    ): Int = withContext(Dispatchers.IO) {
        fileDao.clearAll()
        indexAllMedia(allowedFolders, safTreeUris)
    }

    suspend fun clearIndex() = withContext(Dispatchers.IO) {
        fileDao.clearAll()
    }

    suspend fun getIndexedCount(): Int = withContext(Dispatchers.IO) {
        fileDao.countFiles()
    }

    suspend fun search(query: String, category: FileCategory? = null): List<IndexedFileItem> =
        withContext(Dispatchers.IO) {
            val entities = runCatching {
                when {
                    query.isBlank() -> fileDao.getRecentFiles(40)
                    category != null -> fileDao.searchFilesByCategory(query.trim(), category.name, 60)
                    else -> fileDao.searchFiles(query.trim(), 60)
                }
            }.getOrDefault(emptyList())
            entities.map { entity ->
                IndexedFileItem(
                    id = entity.id,
                    name = entity.name,
                    path = entity.path,
                    mimeType = entity.mimeType,
                    extension = entity.extension,
                    category = runCatching { FileCategory.valueOf(entity.category) }
                        .getOrDefault(FileCategory.OTHER),
                    sizeBytes = entity.sizeBytes,
                    dateModified = entity.dateModified,
                    folderName = entity.folderName,
                    contentUri = entity.contentUri
                )
            }
        }

    suspend fun deleteFileRecord(path: String) = withContext(Dispatchers.IO) {
        fileDao.deleteByPath(path)
    }

    suspend fun renameFileRecord(oldPath: String, newName: String, newPath: String) =
        withContext(Dispatchers.IO) {
            fileDao.renameByPath(oldPath, newName, newPath)
        }

    private fun matchesAllowedFolder(lowerPath: String, allowedFolders: Set<String>): Boolean {
        return allowedFolders.any { folder ->
            lowerPath.contains("/$folder/")
        }
    }

    private fun resolveCategory(extension: String): FileCategory {
        return when (extension) {
            in AppConstants.IMAGE_EXTENSIONS -> FileCategory.IMAGE
            in AppConstants.VIDEO_EXTENSIONS -> FileCategory.VIDEO
            in AppConstants.AUDIO_EXTENSIONS -> FileCategory.AUDIO
            in AppConstants.DOC_EXTENSIONS -> FileCategory.DOCUMENT
            "apk" -> FileCategory.APK
            "zip", "rar", "7z" -> FileCategory.ARCHIVE
            else -> FileCategory.OTHER
        }
    }

    private fun guessMimeType(extension: String): String {
        return when (extension) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "avi" -> "video/x-msvideo"
            "3gp" -> "video/3gpp"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "ogg" -> "audio/ogg"
            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "txt" -> "text/plain"
            "csv" -> "text/csv"
            "apk" -> "application/vnd.android.package-archive"
            "zip" -> "application/zip"
            "rar" -> "application/vnd.rar"
            "7z" -> "application/x-7z-compressed"
            else -> "*/*"
        }
    }

    companion object {
        fun getConnectedStorageVolumes(context: Context): List<StorageVolumeSummary> {
            val result = mutableListOf<StorageVolumeSummary>()
            val seenPaths = mutableSetOf<String>()

            // Source 1: StorageManager.storageVolumes
            val storageManager = runCatching {
                context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            }.getOrNull()
            val volumes = runCatching { storageManager?.storageVolumes }.getOrNull().orEmpty()
            for (volume in volumes) {
                val isMounted = volume.state == "mounted" || volume.state == "mounted_ro"
                val isRemovable = volume.isRemovable
                val rawDesc = runCatching { volume.getDescription(context) }.getOrNull().orEmpty()
                val path = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        volume.directory?.absolutePath.orEmpty()
                    } else {
                        val method = volume.javaClass.getMethod("getPath")
                        method.invoke(volume) as? String ?: ""
                    }
                }.getOrDefault("")

                if (path.isNotBlank()) seenPaths.add(path)
                val label = when {
                    rawDesc.isNotBlank() -> rawDesc
                    !isRemovable -> "Internal Storage"
                    path.lowercase(Locale.ROOT).contains("usb") || path.lowercase(Locale.ROOT).contains("otg") -> "USB OTG"
                    else -> "SD Card / OTG"
                }

                result.add(
                    StorageVolumeSummary(
                        label = label,
                        path = path,
                        isRemovable = isRemovable,
                        isMounted = isMounted
                    )
                )
            }

            // Source 2: Fallback via getExternalFilesDirs(null) for OEM ROMs that hide removable volume paths
            runCatching {
                context.getExternalFilesDirs(null).filterNotNull().forEach { appDir ->
                    val rootPath = appDir.absolutePath.substringBefore("/Android/")
                    if (rootPath.isNotBlank() && seenPaths.add(rootPath)) {
                        val isPrimary = rootPath.contains("/emulated/")
                        result.add(
                            StorageVolumeSummary(
                                label = if (isPrimary) "Internal Storage" else "SD Card / OTG (${File(rootPath).name})",
                                path = rootPath,
                                isRemovable = !isPrimary,
                                isMounted = File(rootPath).exists()
                            )
                        )
                    }
                }
            }

            // Source 3: Direct /storage/* probe for mounted USB OTG / SD Cards
            runCatching {
                File("/storage").listFiles()?.forEach { dir ->
                    val name = dir.name ?: return@forEach
                    if (name == "emulated" || name == "self") return@forEach
                    val p = dir.absolutePath
                    if (dir.isDirectory && seenPaths.add(p)) {
                        result.add(
                            StorageVolumeSummary(
                                label = "SD / USB OTG ($name)",
                                path = p,
                                isRemovable = true,
                                isMounted = true
                            )
                        )
                    }
                }
            }

            return result
        }
    }
}

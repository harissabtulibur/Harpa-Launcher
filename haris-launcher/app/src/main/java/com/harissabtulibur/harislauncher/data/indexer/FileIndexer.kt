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

    private val mediaObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(1800L)
                indexAllMedia(lastFolders)
            }
        }
    }

    fun registerObserver(allowedFolders: Set<String>) {
        lastFolders = allowedFolders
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

    suspend fun indexAllMedia(allowedFolders: Set<String> = setOf("Semua")): Int =
        withContext(Dispatchers.IO) {
            lastFolders = allowedFolders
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

            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED
            )
            val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

            for (volName in volumeNames) {
                val collectionUri: Uri = runCatching {
                    MediaStore.Files.getContentUri(volName)
                }.getOrNull() ?: continue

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
                        if (idCol < 0 || dataCol < 0) return@use

                        while (cursor.moveToNext()) {
                            val path = cursor.getString(dataCol) ?: continue
                            val lowerPath = path.lowercase(Locale.ROOT)

                            if (lowerPath.contains("/android/data/") || lowerPath.contains("/android/obb/")) {
                                continue
                            }
                            if (!seenPaths.add(path)) continue

                            val displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: File(path).name else File(path).name
                            val extension = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            if (extension !in AppConstants.SUPPORTED_FILE_EXTENSIONS) continue

                            if (!filterAll && !matchesAllowedFolder(lowerPath, normalizedFolders)) {
                                continue
                            }

                            val id = cursor.getLong(idCol)
                            val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: guessMimeType(extension) else guessMimeType(extension)
                            val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                            val dateModified = if (dateCol >= 0) cursor.getLong(dateCol) * 1000L else 0L
                            val volumeTag = when {
                                volName.equals("external_primary", true) || volName.equals("external", true) -> null
                                else -> "SD/OTG"
                            }
                            val rawFolder = File(path).parentFile?.name ?: "Internal"
                            val folderName = if (volumeTag != null) "$volumeTag · $rawFolder" else rawFolder
                            val contentUri = ContentUris.withAppendedId(collectionUri, id).toString()

                            collected.add(
                                IndexedFileEntity(
                                    name = displayName,
                                    path = path,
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

            // 2. Direct bounded directory scan for SD Card / USB OTG (captures APK/ZIP/docs not yet in MediaStore)
            if (PermissionHelper.hasAllFilesAccess()) {
                val volumes = getConnectedStorageVolumes(context)
                for (vol in volumes) {
                    if (!vol.isMounted || vol.path.isBlank()) continue
                    val rootDir = File(vol.path)
                    if (!rootDir.exists() || !rootDir.canRead()) continue
                    // Always walk removable volumes (SD Card / OTG) and catch root non-media files on internal
                    val maxDepth = if (vol.isRemovable) 5 else 3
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
                    if (collected.size >= 500) {
                        fileDao.insertAll(collected.toList())
                        collected.clear()
                    }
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
            val name = child.name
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

    suspend fun rebuildIndex(allowedFolders: Set<String>): Int = withContext(Dispatchers.IO) {
        fileDao.clearAll()
        indexAllMedia(allowedFolders)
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
            "zip" -> FileCategory.ARCHIVE
            else -> FileCategory.OTHER
        }
    }

    private fun guessMimeType(extension: String): String {
        return when (extension) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "apk" -> "application/vnd.android.package-archive"
            "zip" -> "application/zip"
            else -> "*/*"
        }
    }

    companion object {
        fun getConnectedStorageVolumes(context: Context): List<StorageVolumeSummary> {
            val result = mutableListOf<StorageVolumeSummary>()
            val storageManager = runCatching {
                context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            }.getOrNull() ?: return result

            val volumes = runCatching { storageManager.storageVolumes }.getOrDefault(emptyList())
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

                val label = when {
                    rawDesc.isNotBlank() -> rawDesc
                    !isRemovable -> "Internal Storage"
                    path.lowercase(Locale.ROOT).contains("usb") || path.lowercase(Locale.ROOT).contains("otg") -> "USB OTG"
                    else -> "SD Card"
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
            return result
        }
    }
}

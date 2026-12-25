package com.harissabtulibur.harpalauncher.data.indexer

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.harissabtulibur.harpalauncher.AppConstants
import com.harissabtulibur.harpalauncher.data.FileCategory
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import com.harissabtulibur.harpalauncher.data.db.FileDao
import com.harissabtulibur.harpalauncher.data.db.IndexedFileEntity
import com.harissabtulibur.harpalauncher.system.PermissionHelper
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
        val volumeNames: Set<String> = buildSet {
            add("external")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { addAll(MediaStore.getExternalVolumeNames(context)) }
            }
        }

        val fullProjection = buildList {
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

        val safeProjection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED
        )

        val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

        for (volName in volumeNames) {
            val collectionUri: Uri = runCatching {
                MediaStore.Files.getContentUri(volName)
            }.getOrNull() ?: continue

            val isRemovableVol = !volName.equals("external_primary", true) && !volName.equals("external", true)

            val queried = runCatching {
                queryMediaStoreCollection(
                    collectionUri = collectionUri,
                    volName = volName,
                    isRemovableVol = isRemovableVol,
                    projection = fullProjection,
                    sortOrder = sortOrder,
                    filterAll = filterAll,
                    normalizedFolders = normalizedFolders,
                    seenPaths = seenPaths,
                    collected = collected
                )
            }
            if (queried.isFailure) {
                // Retry with minimal safe projection on OEM ROMs rejecting DATA/RELATIVE_PATH
                runCatching {
                    queryMediaStoreCollection(
                        collectionUri = collectionUri,
                        volName = volName,
                        isRemovableVol = isRemovableVol,
                        projection = safeProjection,
                        sortOrder = sortOrder,
                        filterAll = filterAll,
                        normalizedFolders = normalizedFolders,
                        seenPaths = seenPaths,
                        collected = collected
                    )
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
            val maxDepth = if (vol.isRemovable) 8 else 3
            val counter = IntArray(1)
            runCatching {
                scanDirectorySafely(
                    root = rootDir,
                    depth = 0,
                    maxDepth = maxDepth,
                    volumePrefix = if (vol.isRemovable) vol.label else null,
                    isRemovable = vol.isRemovable,
                    filterAll = filterAll,
                    normalizedFolders = normalizedFolders,
                    seenPaths = seenPaths,
                    collected = collected,
                    visitedCounter = counter,
                    maxVisited = if (vol.isRemovable) 8000 else 5000
                )
            }
            if (collected.size >= 400) {
                fileDao.insertAll(collected.toList())
                collected.clear()
            }
        }

        // 3. SAF Document Tree scan (most reliable on Android 10-14, Xiaomi/Poco/Samsung SD Card & USB OTG)
        val effectiveSafUris = getEffectiveSafTreeUris(safTreeUris)
        for (uriStr in effectiveSafUris) {
            val treeUri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: continue
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
            val label = resolveSafVolumeLabel(rootDocId)
            val counter = IntArray(1)
            runCatching {
                scanSafTreeSafely(
                    treeUri = treeUri,
                    parentDocId = rootDocId,
                    volumeLabel = label,
                    subPath = "",
                    depth = 0,
                    maxDepth = 8,
                    seenPaths = seenPaths,
                    collected = collected,
                    visitedCounter = counter,
                    maxVisited = 10000
                )
            }
            if (collected.size >= 400) {
                fileDao.insertAll(collected.toList())
                collected.clear()
            }
        }

        if (collected.isNotEmpty()) {
            fileDao.insertAll(collected)
        }

        fileDao.countFiles()
    }

    private suspend fun queryMediaStoreCollection(
        collectionUri: Uri,
        volName: String,
        isRemovableVol: Boolean,
        projection: Array<String>,
        sortOrder: String,
        filterAll: Boolean,
        normalizedFolders: Set<String>,
        seenPaths: MutableSet<String>,
        collected: MutableList<IndexedFileEntity>
    ) {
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
                val displayName = rawName?.takeIf { it.isNotBlank() } ?: File(syntheticPath).name
                if (displayName.startsWith(".")) continue

                val mimeTypeRaw = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                if (mimeTypeRaw == DocumentsContract.Document.MIME_TYPE_DIR) continue

                val isSdOrOtgPath = isRemovableVol ||
                    (!lowerPath.contains("/emulated/") && lowerPath.startsWith("/storage/")) ||
                    lowerPath.contains("/mnt/media_rw/") ||
                    lowerPath.contains("/usb")

                val extension = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (!isSdOrOtgPath && extension !in AppConstants.SUPPORTED_FILE_EXTENSIONS) continue

                if (!filterAll && !isSdOrOtgPath && !matchesAllowedFolder(lowerPath, normalizedFolders)) {
                    continue
                }
                if (!seenPaths.add(syntheticPath)) continue

                val mimeType = mimeTypeRaw.ifBlank { guessMimeType(extension) }
                val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                val dateModified = if (dateCol >= 0) cursor.getLong(dateCol) * 1000L else 0L
                val rawFolder = File(syntheticPath).parentFile?.name
                    ?.takeIf { it.isNotBlank() }
                    ?: relPath.trimEnd('/').substringAfterLast('/').ifBlank { "Storage" }
                val folderName = when {
                    lowerPath.contains("usb") || lowerPath.contains("otg") -> "USB OTG · $rawFolder"
                    isSdOrOtgPath -> "SD Card · $rawFolder"
                    else -> rawFolder
                }
                val contentUri = ContentUris.withAppendedId(collectionUri, id).toString()

                collected.add(
                    IndexedFileEntity(
                        name = displayName,
                        path = syntheticPath,
                        mimeType = mimeType,
                        extension = extension,
                        category = resolveCategory(extension, mimeType).name,
                        sizeBytes = size,
                        dateModified = dateModified,
                        folderName = folderName,
                        contentUri = contentUri
                    )
                )

                if (collected.size >= 400) {
                    fileDao.insertAll(collected.toList())
                    collected.clear()
                }
            }
        }
    }

    private suspend fun scanDirectorySafely(
        root: File,
        depth: Int,
        maxDepth: Int,
        volumePrefix: String?,
        isRemovable: Boolean,
        filterAll: Boolean,
        normalizedFolders: Set<String>,
        seenPaths: MutableSet<String>,
        collected: MutableList<IndexedFileEntity>,
        visitedCounter: IntArray,
        maxVisited: Int
    ) {
        if (depth > maxDepth || visitedCounter[0] >= maxVisited) return
        val children = runCatching { root.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (visitedCounter[0] >= maxVisited) return
            visitedCounter[0]++
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            val path = child.absolutePath
            val lowerPath = path.lowercase(Locale.ROOT)
            if (lowerPath.contains("/android/data") || lowerPath.contains("/android/obb")) continue

            val isDir = runCatching { child.isDirectory }.getOrDefault(false)
            if (isDir) {
                scanDirectorySafely(
                    root = child,
                    depth = depth + 1,
                    maxDepth = maxDepth,
                    volumePrefix = volumePrefix,
                    isRemovable = isRemovable,
                    filterAll = filterAll,
                    normalizedFolders = normalizedFolders,
                    seenPaths = seenPaths,
                    collected = collected,
                    visitedCounter = visitedCounter,
                    maxVisited = maxVisited
                )
            } else if (runCatching { child.isFile }.getOrDefault(false)) {
                val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                // On SD Card / USB OTG index ALL visible files regardless of extension
                if (!isRemovable && extension !in AppConstants.SUPPORTED_FILE_EXTENSIONS) continue
                if (!filterAll && !isRemovable && !matchesAllowedFolder(lowerPath, normalizedFolders)) {
                    continue
                }
                if (!seenPaths.add(path)) continue
                val parentName = child.parentFile?.name ?: "Storage"
                val folderName = if (volumePrefix != null) "$volumePrefix · $parentName" else parentName
                val mime = guessMimeType(extension)
                collected.add(
                    IndexedFileEntity(
                        name = name,
                        path = path,
                        mimeType = mime,
                        extension = extension,
                        category = resolveCategory(extension, mime).name,
                        sizeBytes = runCatching { child.length() }.getOrDefault(0L),
                        dateModified = runCatching { child.lastModified() }.getOrDefault(0L),
                        folderName = folderName,
                        contentUri = Uri.fromFile(child).toString()
                    )
                )
                if (collected.size >= 400) {
                    fileDao.insertAll(collected.toList())
                    collected.clear()
                }
            }
        }
    }

    private suspend fun scanSafTreeSafely(
        treeUri: Uri,
        parentDocId: String,
        volumeLabel: String,
        subPath: String,
        depth: Int,
        maxDepth: Int,
        seenPaths: MutableSet<String>,
        collected: MutableList<IndexedFileEntity>,
        visitedCounter: IntArray,
        maxVisited: Int
    ) {
        if (depth > maxDepth || visitedCounter[0] >= maxVisited) return
        val childrenUri = runCatching {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        }.getOrNull() ?: return

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                if (idIdx < 0 || nameIdx < 0) return@use

                while (cursor.moveToNext()) {
                    if (visitedCounter[0] >= maxVisited) return@use
                    visitedCounter[0]++
                    val docId = runCatching { cursor.getString(idIdx) }.getOrNull() ?: continue
                    val name = runCatching { cursor.getString(nameIdx) }.getOrNull() ?: continue
                    if (name.startsWith(".")) continue
                    val lowerDoc = docId.lowercase(Locale.ROOT)
                    if (lowerDoc.contains("/android/data") || lowerDoc.contains("/android/obb")) continue

                    val mime = if (mimeIdx >= 0) runCatching { cursor.getString(mimeIdx) }.getOrNull().orEmpty() else ""
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR ||
                        mime.equals("vnd.android.document/directory", true)
                    if (isDir) {
                        val nextSub = if (subPath.isBlank()) name else "$subPath/$name"
                        scanSafTreeSafely(
                            treeUri = treeUri,
                            parentDocId = docId,
                            volumeLabel = volumeLabel,
                            subPath = nextSub,
                            depth = depth + 1,
                            maxDepth = maxDepth,
                            seenPaths = seenPaths,
                            collected = collected,
                            visitedCounter = visitedCounter,
                            maxVisited = maxVisited
                        )
                    } else {
                        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val docPath = docId.replace(":", "/")
                        val virtualPath = "saf://$docId"
                        if (!seenPaths.add(virtualPath)) continue
                        val docUri = runCatching {
                            DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        }.getOrNull() ?: continue
                        val size = if (sizeIdx >= 0) runCatching { cursor.getLong(sizeIdx) }.getOrDefault(0L) else 0L
                        val lastMod = if (modIdx >= 0) runCatching { cursor.getLong(modIdx) }.getOrDefault(0L) else 0L
                        val folderName = if (subPath.isBlank()) volumeLabel else "$volumeLabel · ${subPath.substringAfterLast('/')}"
                        val resolvedMime = mime.ifBlank { guessMimeType(extension) }
                        collected.add(
                            IndexedFileEntity(
                                name = name,
                                path = docPath,
                                mimeType = resolvedMime,
                                extension = extension,
                                category = resolveCategory(extension, resolvedMime).name,
                                sizeBytes = size,
                                dateModified = lastMod,
                                folderName = folderName,
                                contentUri = docUri.toString()
                            )
                        )
                        if (collected.size >= 400) {
                            fileDao.insertAll(collected.toList())
                            collected.clear()
                        }
                    }
                }
            }
        }
    }

    private fun getEffectiveSafTreeUris(safTreeUris: Set<String>): Set<String> = buildSet {
        addAll(safTreeUris)
        addAll(lastSafTreeUris)
        runCatching {
            context.contentResolver.persistedUriPermissions
                .filter { it.isReadPermission }
                .forEach { add(it.uri.toString()) }
        }
    }

    private fun resolveSafVolumeLabel(rootDocId: String): String {
        val volId = rootDocId.substringBefore(":", rootDocId)
        val lower = volId.lowercase(Locale.ROOT)
        return when {
            lower == "primary" -> "Internal"
            lower.contains("usb") || lower.contains("otg") -> "USB OTG ($volId)"
            else -> "SD Card / OTG ($volId)"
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

    suspend fun getRemovableIndexedCount(): Int = withContext(Dispatchers.IO) {
        fileDao.countRemovableFiles()
    }

    suspend fun search(
        query: String,
        category: FileCategory? = null,
        safTreeUris: Set<String> = emptySet()
    ): List<IndexedFileItem> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        val entities = runCatching {
            when {
                trimmed.isBlank() -> fileDao.getRecentFiles(50)
                category != null -> fileDao.searchFilesByCategory(trimmed, category.name, 80)
                else -> fileDao.searchFiles(trimmed, 80)
            }
        }.getOrDefault(emptyList()).toMutableList()

        val queryLower = trimmed.lowercase(Locale.ROOT)
        val existingPaths = entities.map { it.path }.toMutableSet()

        // Live MediaStore fallback for INTERNAL storage (fast SQL query; works even if Room DB is empty or MANAGE_EXTERNAL_STORAGE is off)
        if (entities.size < 25) {
            val mediaHits = liveSearchMediaStore(
                queryLower = queryLower,
                category = category,
                existingPaths = existingPaths,
                maxFound = 50
            )
            if (mediaHits.isNotEmpty()) {
                runCatching { fileDao.insertAll(mediaHits) }
                entities.addAll(mediaHits)
            }
        }

        // Live bounded filesystem fallback for INTERNAL storage (when All Files Access is granted)
        if (trimmed.length >= 2 && entities.size < 20 && PermissionHelper.hasAllFilesAccess()) {
            val internalHits = liveSearchInternalStorage(
                queryLower = queryLower,
                category = category,
                existingPaths = existingPaths,
                maxFound = 40
            )
            if (internalHits.isNotEmpty()) {
                runCatching { fileDao.insertAll(internalHits) }
                entities.addAll(internalHits)
            }
        }

        // Live fallback search on SD Card / USB OTG (direct + persisted SAF) whenever query is specific
        if (trimmed.length >= 2 && entities.size < 20) {
            val liveMatches = liveSearchRemovable(
                queryLower = queryLower,
                category = category,
                safTreeUris = safTreeUris,
                existingPaths = existingPaths
            )
            if (liveMatches.isNotEmpty()) {
                runCatching { fileDao.insertAll(liveMatches) }
                entities.addAll(liveMatches)
            }
        }

        entities
            .distinctBy { it.path }
            .take(80)
            .map { entity ->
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

    @Suppress("DEPRECATION")
    private fun liveSearchMediaStore(
        queryLower: String,
        category: FileCategory?,
        existingPaths: MutableSet<String>,
        maxFound: Int
    ): List<IndexedFileEntity> {
        val found = ArrayList<IndexedFileEntity>(32)
        val collectionUri = MediaStore.Files.getContentUri("external")
        val fullProjection = buildList {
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

        val hasQuery = queryLower.isNotEmpty()
        val likeArg = "%$queryLower%"
        val selection = if (hasQuery) {
            "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? OR ${MediaStore.Files.FileColumns.DATA} LIKE ?"
        } else null
        val selectionArgs = if (hasQuery) arrayOf(likeArg, likeArg) else null

        val queryAttempt = runCatching {
            queryMediaStoreSearch(
                collectionUri = collectionUri,
                projection = fullProjection,
                selection = selection,
                selectionArgs = selectionArgs,
                category = category,
                existingPaths = existingPaths,
                out = found,
                maxFound = maxFound
            )
        }
        if (queryAttempt.isFailure && hasQuery) {
            // Fallback for OEM ROMs rejecting DATA in selection/projection
            val safeProjection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED
            )
            runCatching {
                queryMediaStoreSearch(
                    collectionUri = collectionUri,
                    projection = safeProjection,
                    selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?",
                    selectionArgs = arrayOf(likeArg),
                    category = category,
                    existingPaths = existingPaths,
                    out = found,
                    maxFound = maxFound
                )
            }
        }
        return found
    }

    private fun queryMediaStoreSearch(
        collectionUri: Uri,
        projection: Array<String>,
        selection: String?,
        selectionArgs: Array<String>?,
        category: FileCategory?,
        existingPaths: MutableSet<String>,
        out: MutableList<IndexedFileEntity>,
        maxFound: Int
    ) {
        val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
        context.contentResolver.query(collectionUri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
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

            while (cursor.moveToNext() && out.size < maxFound) {
                val id = cursor.getLong(idCol)
                val rawData = if (dataCol >= 0) cursor.getString(dataCol) else null
                val relPath = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                val rawName = if (nameCol >= 0) cursor.getString(nameCol) else null
                val path = when {
                    !rawData.isNullOrBlank() -> rawData
                    !rawName.isNullOrBlank() -> "/storage/emulated/0/$relPath$rawName".replace("//", "/")
                    else -> continue
                }
                val lowerPath = path.lowercase(Locale.ROOT)
                if (lowerPath.contains("/android/data/") || lowerPath.contains("/android/obb/")) continue
                val mimeRaw = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                if (mimeRaw == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val displayName = rawName?.takeIf { it.isNotBlank() } ?: File(path).name
                if (displayName.startsWith(".")) continue
                val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val mime = mimeRaw.ifBlank { guessMimeType(ext) }
                val resolvedCat = resolveCategory(ext, mime)
                if (category != null && resolvedCat != category) continue
                if (!existingPaths.add(path)) continue
                val folderName = File(path).parentFile?.name?.takeIf { it.isNotBlank() }
                    ?: relPath.trimEnd('/').substringAfterLast('/').ifBlank { "Internal" }
                val contentUri = ContentUris.withAppendedId(collectionUri, id).toString()
                out.add(
                    IndexedFileEntity(
                        name = displayName,
                        path = path,
                        mimeType = mime,
                        extension = ext,
                        category = resolvedCat.name,
                        sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                        dateModified = if (dateCol >= 0) cursor.getLong(dateCol) * 1000L else 0L,
                        folderName = folderName,
                        contentUri = contentUri
                    )
                )
            }
        }
    }

    private fun liveSearchInternalStorage(
        queryLower: String,
        category: FileCategory?,
        existingPaths: MutableSet<String>,
        maxFound: Int
    ): List<IndexedFileEntity> {
        val found = ArrayList<IndexedFileEntity>(32)
        val internalRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
            ?: File("/storage/emulated/0")
        if (!internalRoot.exists() || !internalRoot.canRead()) return found

        val priorityDirs = listOf(
            File(internalRoot, "Download"),
            File(internalRoot, "Documents"),
            File(internalRoot, "DCIM"),
            File(internalRoot, "Pictures"),
            File(internalRoot, "Music"),
            File(internalRoot, "Movies"),
            internalRoot
        ).filter { it.exists() && it.isDirectory && it.canRead() }.distinctBy { it.absolutePath }

        val visited = IntArray(1)
        for (dir in priorityDirs) {
            if (found.size >= maxFound || visited[0] >= 3500) break
            liveWalkFile(
                dir = dir,
                volumeLabel = "Internal",
                queryLower = queryLower,
                wantAllRemovable = false,
                category = category,
                depth = 0,
                maxDepth = if (dir == internalRoot) 2 else 5,
                visited = visited,
                maxVisited = 3500,
                existingPaths = existingPaths,
                out = found,
                maxFound = maxFound
            )
        }
        return found
    }

    private fun liveSearchRemovable(
        queryLower: String,
        category: FileCategory?,
        safTreeUris: Set<String>,
        existingPaths: MutableSet<String>
    ): List<IndexedFileEntity> {
        val found = ArrayList<IndexedFileEntity>(32)
        val wantSdOrOtgKeyword = queryLower == "sd" || queryLower == "otg" || queryLower == "usb" || queryLower == "sdcard"
        val maxFound = 40

        // 1. Live walk on removable /storage and /mnt/media_rw volumes
        val removableVolumes = getConnectedStorageVolumes(context).filter { it.isRemovable && it.isMounted }
        for (vol in removableVolumes) {
            if (found.size >= maxFound) break
            val root = File(vol.path)
            if (!root.exists()) continue
            val visited = IntArray(1)
            liveWalkFile(
                dir = root,
                volumeLabel = vol.label,
                queryLower = queryLower,
                wantAllRemovable = wantSdOrOtgKeyword,
                category = category,
                depth = 0,
                maxDepth = 7,
                visited = visited,
                maxVisited = 2500,
                existingPaths = existingPaths,
                out = found,
                maxFound = maxFound
            )
        }

        // 2. Live walk on persisted SAF Document Trees
        val effectiveSafUris = getEffectiveSafTreeUris(safTreeUris)
        for (uriStr in effectiveSafUris) {
            if (found.size >= maxFound) break
            val treeUri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: continue
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
            val volLabel = resolveSafVolumeLabel(rootDocId)
            val visited = IntArray(1)
            liveWalkSaf(
                treeUri = treeUri,
                parentDocId = rootDocId,
                volumeLabel = volLabel,
                subPath = "",
                queryLower = queryLower,
                wantAllRemovable = wantSdOrOtgKeyword,
                category = category,
                depth = 0,
                maxDepth = 7,
                visited = visited,
                maxVisited = 2500,
                existingPaths = existingPaths,
                out = found,
                maxFound = maxFound
            )
        }

        return found
    }

    private fun liveWalkFile(
        dir: File,
        volumeLabel: String,
        queryLower: String,
        wantAllRemovable: Boolean,
        category: FileCategory?,
        depth: Int,
        maxDepth: Int,
        visited: IntArray,
        maxVisited: Int,
        existingPaths: MutableSet<String>,
        out: MutableList<IndexedFileEntity>,
        maxFound: Int
    ) {
        if (depth > maxDepth || visited[0] >= maxVisited || out.size >= maxFound) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (visited[0] >= maxVisited || out.size >= maxFound) return
            visited[0]++
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            val path = child.absolutePath
            val lowerPath = path.lowercase(Locale.ROOT)
            if (lowerPath.contains("/android/data") || lowerPath.contains("/android/obb")) continue

            if (runCatching { child.isDirectory }.getOrDefault(false)) {
                liveWalkFile(
                    dir = child,
                    volumeLabel = volumeLabel,
                    queryLower = queryLower,
                    wantAllRemovable = wantAllRemovable,
                    category = category,
                    depth = depth + 1,
                    maxDepth = maxDepth,
                    visited = visited,
                    maxVisited = maxVisited,
                    existingPaths = existingPaths,
                    out = out,
                    maxFound = maxFound
                )
            } else if (runCatching { child.isFile }.getOrDefault(false)) {
                val lowerName = name.lowercase(Locale.ROOT)
                val matches = wantAllRemovable || lowerName.contains(queryLower) || lowerPath.contains(queryLower)
                if (!matches) continue
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val mime = guessMimeType(ext)
                val resolvedCat = resolveCategory(ext, mime)
                if (category != null && resolvedCat != category) continue
                if (!existingPaths.add(path)) continue
                val parentName = child.parentFile?.name ?: "Storage"
                out.add(
                    IndexedFileEntity(
                        name = name,
                        path = path,
                        mimeType = mime,
                        extension = ext,
                        category = resolvedCat.name,
                        sizeBytes = runCatching { child.length() }.getOrDefault(0L),
                        dateModified = runCatching { child.lastModified() }.getOrDefault(0L),
                        folderName = "$volumeLabel · $parentName",
                        contentUri = Uri.fromFile(child).toString()
                    )
                )
            }
        }
    }

    private fun liveWalkSaf(
        treeUri: Uri,
        parentDocId: String,
        volumeLabel: String,
        subPath: String,
        queryLower: String,
        wantAllRemovable: Boolean,
        category: FileCategory?,
        depth: Int,
        maxDepth: Int,
        visited: IntArray,
        maxVisited: Int,
        existingPaths: MutableSet<String>,
        out: MutableList<IndexedFileEntity>,
        maxFound: Int
    ) {
        if (depth > maxDepth || visited[0] >= maxVisited || out.size >= maxFound) return
        val childrenUri = runCatching {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        }.getOrNull() ?: return
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                if (idIdx < 0 || nameIdx < 0) return@use
                while (cursor.moveToNext()) {
                    if (visited[0] >= maxVisited || out.size >= maxFound) return@use
                    visited[0]++
                    val docId = runCatching { cursor.getString(idIdx) }.getOrNull() ?: continue
                    val name = runCatching { cursor.getString(nameIdx) }.getOrNull() ?: continue
                    if (name.startsWith(".")) continue
                    val lowerDoc = docId.lowercase(Locale.ROOT)
                    if (lowerDoc.contains("/android/data") || lowerDoc.contains("/android/obb")) continue

                    val mime = if (mimeIdx >= 0) runCatching { cursor.getString(mimeIdx) }.getOrNull().orEmpty() else ""
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR ||
                        mime.equals("vnd.android.document/directory", true)
                    if (isDir) {
                        val nextSub = if (subPath.isBlank()) name else "$subPath/$name"
                        liveWalkSaf(
                            treeUri = treeUri,
                            parentDocId = docId,
                            volumeLabel = volumeLabel,
                            subPath = nextSub,
                            queryLower = queryLower,
                            wantAllRemovable = wantAllRemovable,
                            category = category,
                            depth = depth + 1,
                            maxDepth = maxDepth,
                            visited = visited,
                            maxVisited = maxVisited,
                            existingPaths = existingPaths,
                            out = out,
                            maxFound = maxFound
                        )
                    } else {
                        val lowerName = name.lowercase(Locale.ROOT)
                        val lowerSub = subPath.lowercase(Locale.ROOT)
                        val matches = wantAllRemovable || lowerName.contains(queryLower) ||
                            lowerSub.contains(queryLower) || lowerDoc.contains(queryLower)
                        if (!matches) continue
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val resolvedMime = mime.ifBlank { guessMimeType(ext) }
                        val resolvedCat = resolveCategory(ext, resolvedMime)
                        if (category != null && resolvedCat != category) continue
                        val docPath = docId.replace(":", "/")
                        if (!existingPaths.add(docPath)) continue
                        val docUri = runCatching {
                            DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        }.getOrNull() ?: continue
                        val folderName = if (subPath.isBlank()) volumeLabel else "$volumeLabel · ${subPath.substringAfterLast('/')}"
                        out.add(
                            IndexedFileEntity(
                                name = name,
                                path = docPath,
                                mimeType = resolvedMime,
                                extension = ext,
                                category = resolvedCat.name,
                                sizeBytes = if (sizeIdx >= 0) runCatching { cursor.getLong(sizeIdx) }.getOrDefault(0L) else 0L,
                                dateModified = if (modIdx >= 0) runCatching { cursor.getLong(modIdx) }.getOrDefault(0L) else 0L,
                                folderName = folderName,
                                contentUri = docUri.toString()
                            )
                        )
                    }
                }
            }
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

    private fun resolveCategory(extension: String, mimeType: String = ""): FileCategory {
        return when {
            extension in AppConstants.IMAGE_EXTENSIONS || mimeType.startsWith("image/") -> FileCategory.IMAGE
            extension in AppConstants.VIDEO_EXTENSIONS || mimeType.startsWith("video/") -> FileCategory.VIDEO
            extension in AppConstants.AUDIO_EXTENSIONS || mimeType.startsWith("audio/") -> FileCategory.AUDIO
            extension in AppConstants.DOC_EXTENSIONS || mimeType.startsWith("text/") || mimeType == "application/pdf" -> FileCategory.DOCUMENT
            extension == "apk" -> FileCategory.APK
            extension in setOf("zip", "rar", "7z", "tar", "gz", "iso") -> FileCategory.ARCHIVE
            else -> FileCategory.OTHER
        }
    }

    private fun guessMimeType(extension: String): String {
        return when (extension) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic" -> "image/heic"
            "bmp" -> "image/bmp"
            "svg" -> "image/svg+xml"
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "avi" -> "video/x-msvideo"
            "3gp" -> "video/3gpp"
            "mov" -> "video/quicktime"
            "m4v" -> "video/x-m4v"
            "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "ogg", "opus" -> "audio/ogg"
            "aac" -> "audio/aac"
            "wma" -> "audio/x-ms-wma"
            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "txt", "md", "log" -> "text/plain"
            "csv" -> "text/csv"
            "html" -> "text/html"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "vcf" -> "text/vcard"
            "epub" -> "application/epub+zip"
            "apk" -> "application/vnd.android.package-archive"
            "zip" -> "application/zip"
            "rar" -> "application/vnd.rar"
            "7z" -> "application/x-7z-compressed"
            "tar" -> "application/x-tar"
            "gz" -> "application/gzip"
            "iso" -> "application/octet-stream"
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
                    rawDesc.isNotBlank() && isRemovable -> {
                        if (rawDesc.lowercase(Locale.ROOT).contains("usb") || rawDesc.lowercase(Locale.ROOT).contains("otg")) {
                            "USB OTG ($rawDesc)"
                        } else {
                            "SD Card ($rawDesc)"
                        }
                    }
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

            // Source 3: Direct /storage/* and /mnt/media_rw/* probe for mounted USB OTG / SD Cards
            listOf("/storage", "/mnt/media_rw", "/mnt").forEach { base ->
                runCatching {
                    File(base).listFiles()?.forEach { dir ->
                        val name = dir.name ?: return@forEach
                        val lower = name.lowercase(Locale.ROOT)
                        if (base == "/storage" && (lower == "emulated" || lower == "self")) return@forEach
                        if (base == "/mnt" && !lower.contains("usb") && !lower.contains("otg") && !lower.contains("sd")) return@forEach
                        val p = dir.absolutePath
                        if (dir.isDirectory && seenPaths.add(p)) {
                            val label = if (lower.contains("usb") || lower.contains("otg")) {
                                "USB OTG ($name)"
                            } else {
                                "SD Card / OTG ($name)"
                            }
                            result.add(
                                StorageVolumeSummary(
                                    label = label,
                                    path = p,
                                    isRemovable = true,
                                    isMounted = true
                                )
                            )
                        }
                    }
                }
            }

            return result
        }
    }
}

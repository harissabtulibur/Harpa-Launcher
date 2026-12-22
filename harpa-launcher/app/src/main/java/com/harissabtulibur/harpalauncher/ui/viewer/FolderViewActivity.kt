package com.harissabtulibur.harpalauncher.ui.viewer

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harpalauncher.HarpaLauncherApp
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.FileCategory
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import com.harissabtulibur.harpalauncher.databinding.ActivityFolderViewBinding
import com.harissabtulibur.harpalauncher.util.FileActionsHelper
import com.harissabtulibur.harpalauncher.util.FolderOpener
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Penampil folder internal Harpa Launcher (Lapis 4 dari FolderOpener).
 * Menerima extra "folderPath", menampilkan subfolder & file, tap untuk buka,
 * tekan lama untuk Bagikan / Ganti Nama / Hapus, serta mengikuti Warna Tema secara live.
 */
class FolderViewActivity : AppCompatActivity() {

    private data class FolderEntry(
        val name: String,
        val path: String,
        val isDirectory: Boolean,
        val sizeBytes: Long,
        val dateModified: Long,
        val fileItem: IndexedFileItem? = null
    )

    private lateinit var binding: ActivityFolderViewBinding
    private lateinit var adapter: FolderEntryAdapter
    private val folderStack = ArrayDeque<String>()
    private var currentFolderPath: String = "/storage/emulated/0"
    private var currentPalette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFolderViewBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val initialRaw = intent.getStringExtra(EXTRA_FOLDER_PATH).orEmpty()
        currentFolderPath = normalizeFolderPath(initialRaw)

        adapter = FolderEntryAdapter(
            onClick = { entry ->
                if (entry.isDirectory) {
                    folderStack.addLast(currentFolderPath)
                    loadFolder(entry.path)
                } else {
                    val item = entry.fileItem ?: buildIndexedItem(entry)
                    FileActionsHelper.openFile(this, item)
                }
            },
            onLongClick = { entry ->
                showEntryContextMenu(entry)
            }
        )

        binding.folderFilesRecycler.layoutManager = LinearLayoutManager(this)
        binding.folderFilesRecycler.adapter = adapter

        binding.btnFolderBack.setOnClickListener { navigateBack() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                navigateBack()
            }
        })

        // Terapkan Warna Tema saat ini & observe perubahan real-time
        applyTheme(ThemeManager.getThemeColor(this))
        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest { colorId ->
                applyTheme(colorId)
            }
        }

        loadFolder(currentFolderPath)
    }

    private fun navigateBack() {
        if (folderStack.isNotEmpty()) {
            loadFolder(folderStack.removeLast())
        } else {
            finish()
        }
    }

    private fun applyTheme(colorId: String) {
        val p = ThemeManager.getPalette(colorId)
        currentPalette = p
        binding.folderViewRoot.setBackgroundColor(p.background)
        binding.folderToolbar.setBackgroundColor(p.surface)
        binding.folderToolbarDivider.setBackgroundColor(p.border)
        binding.btnFolderBack.imageTintList = ColorStateList.valueOf(p.iconTint)
        binding.folderHeaderIcon.imageTintList = ColorStateList.valueOf(p.iconTint)
        binding.folderTitleText.setTextColor(p.textPrimary)
        binding.folderPathText.setTextColor(p.textSecondary)
        binding.folderCountBadge.setTextColor(p.textSecondary)
        binding.folderEmptyText.setTextColor(p.textSecondary)
        binding.folderLoading.indeterminateTintList = ColorStateList.valueOf(p.primary)
        window.statusBarColor = p.surface
        adapter.updatePalette(p)
    }

    private fun normalizeFolderPath(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return "/storage/emulated/0"
        val file = File(trimmed)
        return when {
            file.isDirectory -> file.absolutePath
            file.exists() && file.isFile -> file.parentFile?.absolutePath ?: "/storage/emulated/0"
            trimmed.substringAfterLast('/').contains('.') ->
                trimmed.substringBeforeLast('/').ifBlank { "/storage/emulated/0" }
            else -> trimmed
        }
    }

    private fun loadFolder(folderPath: String) {
        currentFolderPath = normalizeFolderPath(folderPath)
        val displayTitle = FolderOpener.getFolderName(currentFolderPath)
        binding.folderTitleText.text = displayTitle
        binding.folderPathText.text = currentFolderPath
        binding.folderLoading.visibility = View.VISIBLE
        binding.folderEmptyText.visibility = View.GONE

        lifecycleScope.launch {
            val entries = withContext(Dispatchers.IO) {
                readFolderEntries(currentFolderPath)
            }
            binding.folderLoading.visibility = View.GONE
            binding.folderCountBadge.text = "${entries.size} item"
            adapter.submitList(entries)
            if (entries.isEmpty()) {
                binding.folderEmptyText.visibility = View.VISIBLE
                binding.folderFilesRecycler.visibility = View.GONE
            } else {
                binding.folderEmptyText.visibility = View.GONE
                binding.folderFilesRecycler.visibility = View.VISIBLE
            }
        }
    }

    private suspend fun readFolderEntries(dirPath: String): List<FolderEntry> {
        val dir = File(dirPath)
        val directList = runCatching { dir.listFiles()?.toList() }.getOrNull()
        if (!directList.isNullOrEmpty()) {
            val dirs = directList
                .filter { it.isDirectory && !it.name.startsWith(".") }
                .sortedBy { it.name.lowercase(Locale.ROOT) }
                .map {
                    FolderEntry(
                        name = it.name,
                        path = it.absolutePath,
                        isDirectory = true,
                        sizeBytes = 0L,
                        dateModified = it.lastModified()
                    )
                }
            val files = directList
                .filter { it.isFile && !it.name.startsWith(".") }
                .sortedBy { it.name.lowercase(Locale.ROOT) }
                .map {
                    val item = buildIndexedItemFromFile(it)
                    FolderEntry(
                        name = it.name,
                        path = it.absolutePath,
                        isDirectory = false,
                        sizeBytes = it.length(),
                        dateModified = it.lastModified(),
                        fileItem = item
                    )
                }
            return dirs + files
        }

        // Fallback 1: Room database file index (bekerja pada Android 11+ scoped storage)
        val normalizedPrefix = dirPath.trimEnd('/') + "/"
        val dbEntities = runCatching {
            (application as HarpaLauncherApp).fileDatabase.fileDao().getFilesInFolder(normalizedPrefix, 500)
        }.getOrDefault(emptyList())

        val seenSubDirs = LinkedHashSet<String>()
        val fallbackDirs = mutableListOf<FolderEntry>()
        val fallbackFiles = mutableListOf<FolderEntry>()

        for (entity in dbEntities) {
            if (!entity.path.startsWith(normalizedPrefix)) continue
            val remainder = entity.path.substring(normalizedPrefix.length)
            if (remainder.contains('/')) {
                val subName = remainder.substringBefore('/')
                if (subName.isNotBlank() && seenSubDirs.add(subName)) {
                    fallbackDirs.add(
                        FolderEntry(
                            name = subName,
                            path = normalizedPrefix + subName,
                            isDirectory = true,
                            sizeBytes = 0L,
                            dateModified = entity.dateModified
                        )
                    )
                }
            } else {
                val item = IndexedFileItem(
                    id = entity.id,
                    name = entity.name,
                    path = entity.path,
                    mimeType = entity.mimeType,
                    extension = entity.extension,
                    category = runCatching { FileCategory.valueOf(entity.category) }.getOrDefault(FileCategory.OTHER),
                    sizeBytes = entity.sizeBytes,
                    dateModified = entity.dateModified,
                    folderName = entity.folderName,
                    contentUri = entity.contentUri
                )
                fallbackFiles.add(
                    FolderEntry(
                        name = entity.name,
                        path = entity.path,
                        isDirectory = false,
                        sizeBytes = entity.sizeBytes,
                        dateModified = entity.dateModified,
                        fileItem = item
                    )
                )
            }
        }

        if (fallbackDirs.isNotEmpty() || fallbackFiles.isNotEmpty()) {
            return fallbackDirs.sortedBy { it.name.lowercase(Locale.ROOT) } +
                fallbackFiles.sortedBy { it.name.lowercase(Locale.ROOT) }
        }

        // Fallback 2: MediaStore query untuk file media/dokumen di dalam folder
        return queryMediaStoreFallback(normalizedPrefix)
    }

    @Suppress("DEPRECATION")
    private fun queryMediaStoreFallback(normalizedPrefix: String): List<FolderEntry> {
        val resultDirs = LinkedHashMap<String, FolderEntry>()
        val resultFiles = mutableListOf<FolderEntry>()
        runCatching {
            val uri = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED
            )
            val selection = "${MediaStore.Files.FileColumns.DATA} LIKE ?"
            val args = arrayOf("$normalizedPrefix%")
            contentResolver.query(uri, projection, selection, args, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val dataPath = cursor.getString(dataCol).orEmpty()
                    if (!dataPath.startsWith(normalizedPrefix)) continue
                    val remainder = dataPath.substring(normalizedPrefix.length)
                    val modifiedMs = cursor.getLong(dateCol) * 1000L
                    if (remainder.contains('/')) {
                        val subName = remainder.substringBefore('/')
                        if (subName.isNotBlank() && !resultDirs.containsKey(subName)) {
                            resultDirs[subName] = FolderEntry(
                                name = subName,
                                path = normalizedPrefix + subName,
                                isDirectory = true,
                                sizeBytes = 0L,
                                dateModified = modifiedMs
                            )
                        }
                    } else {
                        val fileId = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol).orEmpty().ifBlank { remainder }
                        val mime = cursor.getString(mimeCol).orEmpty()
                        val size = cursor.getLong(sizeCol)
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val contentUri = android.content.ContentUris.withAppendedId(uri, fileId).toString()
                        val item = IndexedFileItem(
                            id = fileId,
                            name = name,
                            path = dataPath,
                            mimeType = mime,
                            extension = ext,
                            category = classifyCategory(ext, mime),
                            sizeBytes = size,
                            dateModified = modifiedMs,
                            folderName = FolderOpener.getFolderName(normalizedPrefix),
                            contentUri = contentUri
                        )
                        resultFiles.add(
                            FolderEntry(
                                name = name,
                                path = dataPath,
                                isDirectory = false,
                                sizeBytes = size,
                                dateModified = modifiedMs,
                                fileItem = item
                            )
                        )
                    }
                }
            }
        }
        return resultDirs.values.sortedBy { it.name.lowercase(Locale.ROOT) } +
            resultFiles.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    private fun showEntryContextMenu(entry: FolderEntry) {
        if (entry.isDirectory) {
            val options = arrayOf("Buka di Launcher", "Buka dengan File Manager", "Hapus Folder Kosong")
            AlertDialog.Builder(this)
                .setTitle(entry.name)
                .setItems(options) { _, which ->
                    when (which) {
                        0 -> {
                            folderStack.addLast(currentFolderPath)
                            loadFolder(entry.path)
                        }
                        1 -> FolderOpener.openFolderUniversal(this, entry.path)
                        2 -> confirmDeleteFolder(entry)
                    }
                }
                .show()
            return
        }

        val item = entry.fileItem ?: buildIndexedItem(entry)
        val options = arrayOf("Buka", "Buka dengan App Lain", "Bagikan", "Ganti Nama", "Hapus")
        AlertDialog.Builder(this)
            .setTitle(entry.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> FileActionsHelper.openFile(this, item)
                    1 -> FileActionsHelper.openExternal(this, item)
                    2 -> FileActionsHelper.shareFile(this, item)
                    3 -> showRenameDialog(item)
                    4 -> confirmDeleteFile(item)
                }
            }
            .show()
    }

    private fun showRenameDialog(item: IndexedFileItem) {
        val input = EditText(this).apply {
            setText(item.name)
            setSelection(item.name.length)
        }
        AlertDialog.Builder(this)
            .setTitle("Ganti Nama File")
            .setView(input)
            .setPositiveButton("Simpan") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isEmpty()) return@setPositiveButton
                val renamed = FileActionsHelper.renameFile(this, item, newName)
                if (renamed != null) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        runCatching {
                            (application as HarpaLauncherApp).fileDatabase.fileDao()
                                .renameByPath(item.path, renamed.name, renamed.absolutePath)
                        }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@FolderViewActivity, "Berhasil diganti nama.", Toast.LENGTH_SHORT).show()
                            loadFolder(currentFolderPath)
                        }
                    }
                } else {
                    Toast.makeText(this, "Gagal mengganti nama file.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmDeleteFile(item: IndexedFileItem) {
        AlertDialog.Builder(this)
            .setTitle("Hapus File")
            .setMessage("Hapus permanen \"${item.name}\"?")
            .setPositiveButton("Hapus") { _, _ ->
                val deleted = FileActionsHelper.deleteFile(this, item)
                if (deleted) {
                    lifecycleScope.launch(Dispatchers.IO) {
                        runCatching {
                            (application as HarpaLauncherApp).fileDatabase.fileDao().deleteByPath(item.path)
                        }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@FolderViewActivity, "File dihapus.", Toast.LENGTH_SHORT).show()
                            loadFolder(currentFolderPath)
                        }
                    }
                } else {
                    Toast.makeText(this, "Gagal menghapus file (izin terbatas).", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmDeleteFolder(entry: FolderEntry) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Folder")
            .setMessage("Hapus folder kosong \"${entry.name}\"?")
            .setPositiveButton("Hapus") { _, _ ->
                val ok = runCatching { File(entry.path).delete() }.getOrDefault(false)
                if (ok) {
                    Toast.makeText(this, "Folder dihapus.", Toast.LENGTH_SHORT).show()
                    loadFolder(currentFolderPath)
                } else {
                    Toast.makeText(this, "Folder tidak kosong atau tidak dapat dihapus.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun buildIndexedItem(entry: FolderEntry): IndexedFileItem {
        val f = File(entry.path)
        return buildIndexedItemFromFile(f)
    }

    private fun buildIndexedItemFromFile(file: File): IndexedFileItem {
        val ext = file.extension.lowercase(Locale.ROOT)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext).orEmpty()
        return IndexedFileItem(
            id = file.absolutePath.hashCode().toLong(),
            name = file.name,
            path = file.absolutePath,
            mimeType = mime,
            extension = ext,
            category = classifyCategory(ext, mime),
            sizeBytes = file.length(),
            dateModified = file.lastModified(),
            folderName = file.parentFile?.name.orEmpty().ifBlank { "Penyimpanan Internal" },
            contentUri = ""
        )
    }

    private fun classifyCategory(ext: String, mime: String): FileCategory {
        return when {
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") -> FileCategory.IMAGE
            mime.startsWith("video/") || ext in setOf("mp4", "mkv", "avi", "mov", "webm") -> FileCategory.VIDEO
            mime.startsWith("audio/") || ext in setOf("mp3", "wav", "m4a", "flac", "ogg") -> FileCategory.AUDIO
            ext == "apk" -> FileCategory.APK
            ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "txt", "md", "json", "xml") -> FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }

    private class FolderEntryAdapter(
        private val onClick: (FolderEntry) -> Unit,
        private val onLongClick: (FolderEntry) -> Unit
    ) : RecyclerView.Adapter<FolderEntryAdapter.EntryViewHolder>() {

        private val items = mutableListOf<FolderEntry>()
        private var palette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")

        fun submitList(list: List<FolderEntry>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        fun updatePalette(next: ThemeManager.ThemePalette) {
            palette = next
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EntryViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_folder_file, parent, false)
            return EntryViewHolder(view)
        }

        override fun onBindViewHolder(holder: EntryViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        inner class EntryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val card: View = itemView.findViewById(R.id.folderItemCard)
            private val icon: ImageView = itemView.findViewById(R.id.folderItemIcon)
            private val name: TextView = itemView.findViewById(R.id.folderItemName)
            private val meta: TextView = itemView.findViewById(R.id.folderItemMeta)
            private val arrow: ImageView = itemView.findViewById(R.id.folderItemArrow)

            fun bind(entry: FolderEntry) {
                val density = itemView.resources.displayMetrics.density
                card.background = ThemeManager.makeOutlinedDrawable(
                    fillColor = palette.cardBg,
                    borderColor = ThemeManager.getOutlineColor(palette.id, if (palette.isLight) 160 else 100),
                    cornerDp = 12f,
                    strokeDp = 1f,
                    density = density
                )
                name.text = entry.name
                name.setTextColor(palette.textPrimary)
                meta.setTextColor(palette.textSecondary)
                arrow.imageTintList = ColorStateList.valueOf(palette.textSecondary)

                if (entry.isDirectory) {
                    icon.setImageResource(R.drawable.ic_folder)
                    icon.imageTintList = ColorStateList.valueOf(palette.iconTint)
                    val dateStr = if (entry.dateModified > 0) FileActionsHelper.formatDate(entry.dateModified) else ""
                    meta.text = if (dateStr.isNotBlank()) "Folder · $dateStr" else "Folder"
                    arrow.visibility = View.VISIBLE
                } else {
                    val cat = entry.fileItem?.category ?: FileCategory.OTHER
                    icon.setImageResource(
                        when (cat) {
                            FileCategory.IMAGE -> R.drawable.ic_file_image
                            FileCategory.VIDEO -> R.drawable.ic_file_video
                            FileCategory.AUDIO -> R.drawable.ic_file_audio
                            FileCategory.DOCUMENT -> R.drawable.ic_file_doc
                            FileCategory.APK -> R.drawable.ic_file_apk
                            else -> R.drawable.ic_file_generic
                        }
                    )
                    icon.imageTintList = ColorStateList.valueOf(palette.iconTint)
                    val ext = entry.fileItem?.extension?.uppercase(Locale.ROOT).orEmpty()
                    val sizeStr = FileActionsHelper.formatSize(entry.sizeBytes)
                    val dateStr = FileActionsHelper.formatDate(entry.dateModified)
                    meta.text = listOfNotNull(
                        sizeStr.takeIf { it.isNotBlank() },
                        ext.takeIf { it.isNotBlank() },
                        dateStr.takeIf { it != "-" }
                    ).joinToString(" · ")
                    arrow.visibility = View.GONE
                }

                itemView.setOnClickListener { onClick(entry) }
                itemView.setOnLongClickListener {
                    onLongClick(entry)
                    true
                }
            }
        }
    }

    companion object {
        const val EXTRA_FOLDER_PATH = "folderPath"

        fun createIntent(context: Context, folderPath: String): Intent {
            return Intent(context, FolderViewActivity::class.java).apply {
                putExtra(EXTRA_FOLDER_PATH, folderPath)
            }
        }
    }
}

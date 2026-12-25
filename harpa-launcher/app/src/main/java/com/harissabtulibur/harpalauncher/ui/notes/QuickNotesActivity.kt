package com.harissabtulibur.harpalauncher.ui.notes

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harpalauncher.HarpaLauncherApp
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.ui.manager.HarpaManagerActivity
import com.harissabtulibur.harpalauncher.data.db.QuickNoteDao
import com.harissabtulibur.harpalauncher.data.db.QuickNoteEntity
import com.harissabtulibur.harpalauncher.databinding.ActivityQuickNotesBinding
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QuickNotesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityQuickNotesBinding
    private lateinit var noteDao: QuickNoteDao
    private lateinit var adapter: NotesGridAdapter
    private lateinit var app: HarpaLauncherApp

    private val saveMutex = Mutex()
    private val autoSaveHandler = Handler(Looper.getMainLooper())
    private val autoSaveRunnable = Runnable {
        if (inEditorMode && isDirty) {
            saveCurrentNoteIfNeeded(silent = true, allowWhenStopping = true)
        }
    }

    private var editingNoteId: Long = 0L
    private var inEditorMode: Boolean = false
    private var isDirty: Boolean = false
    private var suppressWatcher: Boolean = false
    private var currentPalette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")
    private var currentAccentColor: Int = android.graphics.Color.parseColor("#3B82F6")

    private val saveToDeviceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val savedPath = result.data?.getStringExtra(HarpaManagerActivity.EXTRA_SAVED_FILE_PATH).orEmpty()
            val msg = if (savedPath.isNotBlank()) {
                "Catatan tersimpan ke: $savedPath"
            } else {
                "Catatan berhasil disimpan ke device."
            }
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            if (inEditorMode) {
                showGridPanel()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQuickNotesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        app = application as HarpaLauncherApp
        noteDao = app.fileDatabase.quickNoteDao()

        adapter = NotesGridAdapter(
            onNoteClick = { note -> openEditor(note) },
            onNoteLongClick = { note -> showNoteActionHud(note) },
            onDeleteClick = { note -> confirmDelete(note) }
        )
        binding.notesGridRecycler.layoutManager = GridLayoutManager(this, 2)
        binding.notesGridRecycler.adapter = adapter

        binding.btnNotesBack.setOnClickListener {
            saveCurrentNoteIfNeeded(silent = true, allowWhenStopping = true)
            finish()
        }
        binding.btnNewNote.setOnClickListener { openEditor(null) }
        binding.btnEditorList.setOnClickListener {
            saveCurrentNoteIfNeeded(silent = true, allowWhenStopping = true)
            showGridPanel()
        }
        binding.btnEditorNew.setOnClickListener {
            saveCurrentNoteIfNeeded(silent = true, allowWhenStopping = true)
            openEditor(null)
        }
        binding.btnEditorSave.setOnClickListener {
            saveCurrentNoteIfNeeded(silent = false, allowWhenStopping = false)
        }
        binding.notesTabChip.setOnLongClickListener {
            if (inEditorMode && editingNoteId > 0L) {
                val curTitle = binding.editorTitleInput.text?.toString().orEmpty().ifBlank { "Catatan" }
                val curContent = binding.editorContentInput.text?.toString().orEmpty()
                showNoteActionHud(
                    QuickNoteEntity(
                        id = editingNoteId,
                        title = curTitle,
                        content = curContent,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                true
            } else {
                false
            }
        }
        binding.btnEditorDelete.setOnClickListener {
            if (editingNoteId > 0L) {
                AlertDialog.Builder(this)
                    .setTitle("Hapus Catatan")
                    .setMessage("Yakin ingin menghapus catatan ini?")
                    .setPositiveButton("Hapus") { _, _ ->
                        val idToDelete = editingNoteId
                        autoSaveHandler.removeCallbacks(autoSaveRunnable)
                        isDirty = false
                        editingNoteId = 0L
                        app.applicationScope.launch {
                            saveMutex.withLock {
                                noteDao.deleteById(idToDelete)
                            }
                            withContext(Dispatchers.Main) {
                                Toast.makeText(this@QuickNotesActivity, "Catatan dihapus.", Toast.LENGTH_SHORT).show()
                                showGridPanel()
                            }
                        }
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            } else {
                autoSaveHandler.removeCallbacks(autoSaveRunnable)
                isDirty = false
                showGridPanel()
            }
        }

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (suppressWatcher) return
                isDirty = true
                updateEditorMeta()
                scheduleAutoSave()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        }
        binding.editorTitleInput.addTextChangedListener(watcher)
        binding.editorContentInput.addTextChangedListener(watcher)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (inEditorMode) {
                    saveCurrentNoteIfNeeded(silent = true, allowWhenStopping = true)
                    showGridPanel()
                } else {
                    finish()
                }
            }
        })

        // Terapkan Warna Tema saat ini & observe perubahan real-time
        applyTheme(ThemeManager.getThemeColor(this))
        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest { colorId ->
                applyTheme(colorId)
            }
        }
        lifecycleScope.launch {
            runCatching {
                app.preferences.settingsFlow.collectLatest { st ->
                    currentAccentColor = com.harissabtulibur.harpalauncher.util.AccentColorHelper.getColorInt(st.accentColor)
                    applyNewNoteAccentStyle()
                }
            }
        }

        lifecycleScope.launch {
            noteDao.observeAllNotes().collectLatest { notes ->
                adapter.submitList(notes)
                binding.notesEmptyHint.visibility = if (notes.isEmpty()) View.VISIBLE else View.GONE
                binding.notesGridRecycler.visibility = if (notes.isEmpty()) View.GONE else View.VISIBLE
            }
        }
    }

    override fun onPause() {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        if (inEditorMode && isDirty) {
            saveCurrentNoteIfNeeded(silent = true, allowWhenStopping = true)
        }
        super.onPause()
    }

    override fun onStop() {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        if (inEditorMode && isDirty) {
            saveCurrentNoteIfNeeded(silent = true, allowWhenStopping = true)
        }
        super.onStop()
    }

    override fun onDestroy() {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        super.onDestroy()
    }

    private fun scheduleAutoSave() {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        autoSaveHandler.postDelayed(autoSaveRunnable, AUTO_SAVE_DELAY_MS)
    }

    private fun applyTheme(colorId: String) {
        val p = ThemeManager.getPalette(colorId)
        currentPalette = p
        val density = resources.displayMetrics.density

        binding.notesRoot.setBackgroundColor(p.background)
        binding.notesGridPanel.setBackgroundColor(p.background)
        binding.notesEditorPanel.setBackgroundColor(p.background)
        binding.notesGridToolbar.setBackgroundColor(p.surface)
        binding.notesEditorToolbar.setBackgroundColor(p.surface)
        binding.notesTabStrip.setBackgroundColor(p.subtleBg)
        binding.notesTabChip.setBackgroundColor(p.surface)
        binding.notesBodyScroll.setBackgroundColor(p.background)
        binding.notesStatusBar.setBackgroundColor(p.surface)
        binding.notesTitleDivider.setBackgroundColor(ThemeManager.getOutlineColor(p.id, 130))
        binding.notesGutterDivider.setBackgroundColor(ThemeManager.getOutlineColor(p.id, 110))

        binding.btnNotesBack.imageTintList = ColorStateList.valueOf(p.iconTint)
        binding.notesGridTitle.setTextColor(p.textPrimary)
        binding.notesEmptyHint.setTextColor(p.textSecondary)

        applyNewNoteAccentStyle()

        binding.btnEditorList.setTextColor(p.textPrimary)
        binding.btnEditorNew.setTextColor(if (p.isLight) p.iconTint else p.primary)
        binding.editorTabLabel.setTextColor(if (p.isLight) p.iconTint else p.primary)

        binding.editorTitleInput.setBackgroundColor(p.cardBg)
        binding.editorTitleInput.setTextColor(p.textPrimary)
        binding.editorTitleInput.setHintTextColor(p.textSecondary)

        binding.editorLineNumbers.setBackgroundColor(p.subtleBg)
        binding.editorLineNumbers.setTextColor(p.textSecondary)

        binding.editorContentInput.setTextColor(p.textPrimary)
        binding.editorContentInput.setHintTextColor(p.textSecondary)

        binding.editorStatusText.setTextColor(p.textSecondary)
        binding.editorEncodingLabel.setTextColor(p.textSecondary)

        binding.notesTabChip.background = ThemeManager.makeOutlinedDrawable(
            fillColor = p.surface,
            borderColor = ThemeManager.getOutlineColor(p.id, 150),
            cornerDp = 6f,
            strokeDp = 1f,
            density = density
        )

        window.statusBarColor = p.surface
        adapter.updatePalette(p)
    }

    private fun applyNewNoteAccentStyle() {
        val accent = currentAccentColor
        binding.btnNewNote.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(accent)
        }
        binding.btnNewNote.imageTintList = ColorStateList.valueOf(
            ThemeManager.getContrastTextColor(accent)
        )
    }

    private fun showGridPanel() {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        inEditorMode = false
        binding.notesGridPanel.visibility = View.VISIBLE
        binding.notesEditorPanel.visibility = View.GONE
    }

    private fun openEditor(note: QuickNoteEntity?) {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        inEditorMode = true
        editingNoteId = note?.id ?: 0L
        suppressWatcher = true
        binding.editorTitleInput.setText(note?.title.orEmpty())
        binding.editorContentInput.setText(note?.content.orEmpty())
        suppressWatcher = false
        isDirty = false
        binding.btnEditorDelete.visibility = if (editingNoteId > 0L) View.VISIBLE else View.GONE
        binding.notesGridPanel.visibility = View.GONE
        binding.notesEditorPanel.visibility = View.VISIBLE
        updateEditorMeta()
    }

    /**
     * Jika user belum mengetik judul, otomatis gunakan KATA PERTAMA dari isi catatan.
     */
    private fun deriveFirstWordTitle(rawTitle: String, content: String): String {
        val trimmedTitle = rawTitle.trim()
        if (trimmedTitle.isNotEmpty()) return trimmedTitle
        val firstWord = content
            .trim()
            .split(Regex("\\s+"))
            .firstOrNull { it.isNotBlank() }
            ?.replace(Regex("[^\\p{L}\\p{N}_-]+"), "")
            ?.take(32)
            .orEmpty()
        return firstWord.ifBlank { "Catatan" }
    }

    private fun formatNoteFileName(rawTitle: String): String {
        val clean = rawTitle.trim().ifBlank { "Catatan" }
        return if (HAS_EXT_REGEX.matches(clean)) clean else "$clean.txt"
    }

    private fun updateEditorMeta() {
        val rawTitle = binding.editorTitleInput.text?.toString().orEmpty()
        val content = binding.editorContentInput.text?.toString().orEmpty()
        val displayTitle = if (rawTitle.isNotBlank() || content.isNotBlank()) {
            deriveFirstWordTitle(rawTitle, content)
        } else {
            "Catatan"
        }
        val safeTab = formatNoteFileName(displayTitle)
        binding.editorTabLabel.text = if (isDirty) "$safeTab *" else safeTab

        val lineCount = content.count { it == '\n' } + 1
        binding.editorLineNumbers.text = (1..lineCount).joinToString("\n")

        val words = if (content.isBlank()) 0 else content.trim().split(Regex("\\s+")).size
        binding.editorStatusText.text = "Baris: $lineCount  |  Kata: $words  |  Karakter: ${content.length}"
    }

    private fun saveCurrentNoteIfNeeded(silent: Boolean, allowWhenStopping: Boolean) {
        autoSaveHandler.removeCallbacks(autoSaveRunnable)
        val rawTitle = binding.editorTitleInput.text?.toString().orEmpty()
        val content = binding.editorContentInput.text?.toString().orEmpty()
        if (rawTitle.isBlank() && content.isBlank()) {
            if (!silent) Toast.makeText(this, "Catatan masih kosong.", Toast.LENGTH_SHORT).show()
            isDirty = false
            return
        }

        val finalTitle = deriveFirstWordTitle(rawTitle, content)
        val targetId = editingNoteId
        val timestamp = System.currentTimeMillis()
        val scope = if (allowWhenStopping) app.applicationScope else lifecycleScope

        scope.launch {
            val savedId = saveMutex.withLock {
                val idToUse = if (editingNoteId > 0L) editingNoteId else targetId
                val entity = QuickNoteEntity(
                    id = idToUse,
                    title = finalTitle,
                    content = content,
                    updatedAt = timestamp
                )
                val insertedId = noteDao.upsert(entity)
                val resolvedId = if (idToUse > 0L) idToUse else insertedId
                editingNoteId = resolvedId
                resolvedId
            }

            if (!isFinishing && !isDestroyed) {
                withContext(Dispatchers.Main) {
                    editingNoteId = savedId
                    // Sinkronkan judul kata pertama hanya jika user memang belum mengisi judul
                    if (binding.editorTitleInput.text?.toString()?.trim().isNullOrEmpty() && !silent) {
                        suppressWatcher = true
                        binding.editorTitleInput.setText(finalTitle)
                        suppressWatcher = false
                    }
                    isDirty = false
                    binding.btnEditorDelete.visibility = View.VISIBLE
                    updateEditorMeta()
                    if (!silent) {
                        Toast.makeText(
                            this@QuickNotesActivity,
                            "Tersimpan sebagai ${formatNoteFileName(finalTitle)}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else {
                isDirty = false
            }
        }
    }

    private fun showNoteActionHud(note: QuickNoteEntity) {
        val fileName = formatNoteFileName(note.title)
        val p = currentPalette
        val accent = currentAccentColor
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val dialog = android.app.Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(if (p.isLight) Color.parseColor("#F8FFFFFF") else Color.parseColor("#EE0F172A"))
                setStroke(dp(2), accent)
            }
        }

        val header = TextView(this).apply {
            text = fileName
            textSize = 15.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(p.textPrimary)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        }
        val subtitle = TextView(this).apply {
            text = "Pilih aksi HUD untuk catatan ini"
            textSize = 11.5f
            setTextColor(p.textSecondary)
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(14))
        }
        card.addView(header)
        card.addView(subtitle)

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        fun makeHudOption(
            label: String,
            glyph: String,
            tintHex: Int,
            onClick: () -> Unit
        ): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(14), dp(10), dp(12))
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(Color.argb(36, Color.red(tintHex), Color.green(tintHex), Color.blue(tintHex)))
                    setStroke(dp(1), Color.argb(150, Color.red(tintHex), Color.green(tintHex), Color.blue(tintHex)))
                }
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    marginStart = dp(4)
                    marginEnd = dp(4)
                }
                isClickable = true
                isFocusable = true
                val iconTv = TextView(context).apply {
                    text = glyph
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setTextColor(tintHex)
                }
                val textTv = TextView(context).apply {
                    text = label
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(p.textPrimary)
                    setPadding(0, dp(6), 0, 0)
                }
                addView(iconTv)
                addView(textTv)
                setOnClickListener {
                    dialog.dismiss()
                    onClick()
                }
            }
        }

        actionsRow.addView(
            makeHudOption("Hapus", "✕", Color.parseColor("#EF4444")) {
                confirmDelete(note)
            }
        )
        actionsRow.addView(
            makeHudOption("Rename", "✎", accent) {
                showRenameNoteDialog(note)
            }
        )
        actionsRow.addView(
            makeHudOption("Simpan ke Device", "↓", Color.parseColor("#10B981")) {
                launchSaveNoteToDevice(note)
            }
        )
        card.addView(actionsRow)

        val cancelBtn = TextView(this).apply {
            text = "Tutup"
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTextColor(p.textSecondary)
            setPadding(dp(12), dp(12), dp(12), dp(4))
            setOnClickListener { dialog.dismiss() }
        }
        card.addView(cancelBtn)

        val wrapper = FrameLayout(this).apply {
            setPadding(dp(20), dp(12), dp(20), dp(12))
            addView(
                card,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )
        }
        dialog.setContentView(wrapper)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dialog.show()
    }

    private fun launchSaveNoteToDevice(note: QuickNoteEntity) {
        val fileName = formatNoteFileName(note.title)
        val intent = HarpaManagerActivity.createSaveNoteIntent(
            context = this,
            fileName = fileName,
            content = note.content
        )
        saveToDeviceLauncher.launch(intent)
    }

    private fun showRenameNoteDialog(note: QuickNoteEntity) {
        val currentFileName = formatNoteFileName(note.title)
        val density = resources.displayMetrics.density
        val padH = (20 * density).toInt()
        val padV = (12 * density).toInt()

        val container = FrameLayout(this).apply {
            setPadding(padH, padV, padH, (4 * density).toInt())
        }
        val input = EditText(this).apply {
            setText(currentFileName)
            hint = "Contoh: catatan.txt, tugas.md, data.json"
            isSingleLine = true
            setSelection(0, currentFileName.lastIndexOf('.').takeIf { it > 0 } ?: currentFileName.length)
        }
        container.addView(
            input,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        AlertDialog.Builder(this)
            .setTitle("Rename File")
            .setMessage("Ubah nama file beserta ekstensinya secara manual (contoh: .txt → .md, .log, .json, dll).")
            .setView(container)
            .setPositiveButton("Simpan") { _, _ ->
                val newName = input.text?.toString()?.trim().orEmpty()
                if (newName.isEmpty()) {
                    Toast.makeText(this, "Nama file tidak boleh kosong.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (newName.contains('/') || newName.contains('\\') || newName == "." || newName == "..") {
                    Toast.makeText(this, "Nama file mengandung karakter tidak valid.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val updatedNote = note.copy(
                    title = newName,
                    updatedAt = System.currentTimeMillis()
                )
                app.applicationScope.launch {
                    saveMutex.withLock {
                        noteDao.upsert(updatedNote)
                    }
                    withContext(Dispatchers.Main) {
                        if (editingNoteId == note.id) {
                            suppressWatcher = true
                            binding.editorTitleInput.setText(newName)
                            suppressWatcher = false
                            updateEditorMeta()
                        }
                        Toast.makeText(
                            this@QuickNotesActivity,
                            "Berhasil diubah ke $newName",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmDelete(note: QuickNoteEntity) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Catatan")
            .setMessage("Hapus '${formatNoteFileName(note.title)}'?")
            .setPositiveButton("Hapus") { _, _ ->
                app.applicationScope.launch {
                    saveMutex.withLock {
                        noteDao.deleteById(note.id)
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@QuickNotesActivity, "Catatan dihapus.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private class NotesGridAdapter(
        private val onNoteClick: (QuickNoteEntity) -> Unit,
        private val onNoteLongClick: (QuickNoteEntity) -> Unit,
        private val onDeleteClick: (QuickNoteEntity) -> Unit
    ) : RecyclerView.Adapter<NotesGridAdapter.NoteVH>() {

        private val items = mutableListOf<QuickNoteEntity>()
        private val dateFmt = SimpleDateFormat("dd MMM · HH:mm", Locale("id", "ID"))
        private var palette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")

        fun submitList(newItems: List<QuickNoteEntity>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        fun updatePalette(next: ThemeManager.ThemePalette) {
            palette = next
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NoteVH {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_quick_note_card, parent, false)
            return NoteVH(view)
        }

        override fun onBindViewHolder(holder: NoteVH, position: Int) {
            val note = items[position]
            val density = holder.itemView.resources.displayMetrics.density
            holder.card.background = ThemeManager.makeOutlinedDrawable(
                fillColor = palette.cardBg,
                borderColor = ThemeManager.getOutlineColor(palette.id, if (palette.isLight) 170 else 120),
                cornerDp = 12f,
                strokeDp = 1f,
                density = density
            )
            val displayTitle = note.title.trim().ifBlank { "Catatan" }
            holder.title.text = if (HAS_EXT_REGEX.matches(displayTitle)) displayTitle else "$displayTitle.txt"
            holder.title.setTextColor(if (palette.isLight) palette.iconTint else palette.primary)
            val words = note.content.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            holder.preview.text = when {
                words.isEmpty() -> "(Kosong)"
                words.size <= 5 -> words.joinToString(" ")
                else -> words.take(5).joinToString(" ") + "…"
            }
            holder.preview.setTextColor(palette.textPrimary)
            holder.date.text = dateFmt.format(Date(note.updatedAt))
            holder.date.setTextColor(palette.textSecondary)
            holder.itemView.setOnClickListener { onNoteClick(note) }
            holder.itemView.setOnLongClickListener {
                onNoteLongClick(note)
                true
            }
            holder.deleteBtn.setOnClickListener { onDeleteClick(note) }
        }

        override fun getItemCount(): Int = items.size

        class NoteVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val card: View = itemView.findViewById(R.id.noteCardContainer)
            val title: TextView = itemView.findViewById(R.id.noteCardTitle)
            val preview: TextView = itemView.findViewById(R.id.noteCardPreview)
            val date: TextView = itemView.findViewById(R.id.noteCardDate)
            val deleteBtn: ImageButton = itemView.findViewById(R.id.btnNoteCardDelete)
        }
    }

    companion object {
        private const val AUTO_SAVE_DELAY_MS = 600L
        private val HAS_EXT_REGEX = Regex("^.+\\.[A-Za-z0-9]{1,10}$")
    }
}

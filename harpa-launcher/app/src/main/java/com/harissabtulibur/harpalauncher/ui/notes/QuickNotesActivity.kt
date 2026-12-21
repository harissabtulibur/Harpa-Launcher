package com.harissabtulibur.harpalauncher.ui.notes

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harpalauncher.HarisLauncherApp
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.db.QuickNoteDao
import com.harissabtulibur.harpalauncher.data.db.QuickNoteEntity
import com.harissabtulibur.harpalauncher.databinding.ActivityQuickNotesBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QuickNotesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityQuickNotesBinding
    private lateinit var noteDao: QuickNoteDao
    private lateinit var adapter: NotesGridAdapter

    private var editingNoteId: Long = 0L
    private var inEditorMode: Boolean = false
    private var isDirty: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQuickNotesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        noteDao = (application as HarisLauncherApp).fileDatabase.quickNoteDao()

        adapter = NotesGridAdapter(
            onNoteClick = { note -> openEditor(note) },
            onDeleteClick = { note -> confirmDelete(note) }
        )
        binding.notesGridRecycler.layoutManager = GridLayoutManager(this, 2)
        binding.notesGridRecycler.adapter = adapter

        binding.btnNotesBack.setOnClickListener { finish() }
        binding.btnNewNote.setOnClickListener { openEditor(null) }
        binding.btnEditorList.setOnClickListener {
            saveCurrentNoteIfNeeded(silent = true)
            showGridPanel()
        }
        binding.btnEditorNew.setOnClickListener {
            saveCurrentNoteIfNeeded(silent = true)
            openEditor(null)
        }
        binding.btnEditorSave.setOnClickListener {
            saveCurrentNoteIfNeeded(silent = false)
        }
        binding.btnEditorDelete.setOnClickListener {
            if (editingNoteId > 0L) {
                AlertDialog.Builder(this)
                    .setTitle("Hapus Catatan")
                    .setMessage("Yakin ingin menghapus catatan ini?")
                    .setPositiveButton("Hapus") { _, _ ->
                        val idToDelete = editingNoteId
                        lifecycleScope.launch {
                            noteDao.deleteById(idToDelete)
                            Toast.makeText(this@QuickNotesActivity, "Catatan dihapus.", Toast.LENGTH_SHORT).show()
                            showGridPanel()
                        }
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            } else {
                showGridPanel()
            }
        }

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                isDirty = true
                updateEditorMeta()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        }
        binding.editorTitleInput.addTextChangedListener(watcher)
        binding.editorContentInput.addTextChangedListener(watcher)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (inEditorMode) {
                    saveCurrentNoteIfNeeded(silent = true)
                    showGridPanel()
                } else {
                    finish()
                }
            }
        })

        lifecycleScope.launch {
            noteDao.observeAllNotes().collectLatest { notes ->
                adapter.submitList(notes)
                binding.notesEmptyHint.visibility = if (notes.isEmpty()) View.VISIBLE else View.GONE
                binding.notesGridRecycler.visibility = if (notes.isEmpty()) View.GONE else View.VISIBLE
            }
        }
    }

    private fun showGridPanel() {
        inEditorMode = false
        binding.notesGridPanel.visibility = View.VISIBLE
        binding.notesEditorPanel.visibility = View.GONE
    }

    private fun openEditor(note: QuickNoteEntity?) {
        inEditorMode = true
        editingNoteId = note?.id ?: 0L
        binding.editorTitleInput.setText(note?.title.orEmpty())
        binding.editorContentInput.setText(note?.content.orEmpty())
        isDirty = false
        binding.btnEditorDelete.visibility = if (editingNoteId > 0L) View.VISIBLE else View.GONE
        binding.notesGridPanel.visibility = View.GONE
        binding.notesEditorPanel.visibility = View.VISIBLE
        updateEditorMeta()
    }

    private fun updateEditorMeta() {
        val rawTitle = binding.editorTitleInput.text?.toString()?.trim().orEmpty()
        val displayTitle = rawTitle.ifBlank { "catatan_baru" }
        val safeTab = if (displayTitle.endsWith(".txt", true)) displayTitle else "$displayTitle.txt"
        binding.editorTabLabel.text = if (isDirty) "$safeTab *" else safeTab

        val content = binding.editorContentInput.text?.toString().orEmpty()
        val lineCount = content.count { it == '\n' } + 1
        binding.editorLineNumbers.text = (1..lineCount).joinToString("\n")

        val words = if (content.isBlank()) 0 else content.trim().split(Regex("\\s+")).size
        binding.editorStatusText.text = "Baris: $lineCount  |  Kata: $words  |  Karakter: ${content.length}"
    }

    private fun saveCurrentNoteIfNeeded(silent: Boolean) {
        val rawTitle = binding.editorTitleInput.text?.toString()?.trim().orEmpty()
        val content = binding.editorContentInput.text?.toString().orEmpty()
        if (rawTitle.isBlank() && content.isBlank()) {
            if (!silent) Toast.makeText(this, "Catatan masih kosong.", Toast.LENGTH_SHORT).show()
            return
        }
        val finalTitle = rawTitle.ifBlank {
            content.trim().split(Regex("\\s+")).take(3).joinToString(" ").ifBlank { "Catatan" }
        }
        lifecycleScope.launch {
            val savedId = noteDao.upsert(
                QuickNoteEntity(
                    id = editingNoteId,
                    title = finalTitle,
                    content = content,
                    updatedAt = System.currentTimeMillis()
                )
            )
            editingNoteId = savedId
            isDirty = false
            binding.btnEditorDelete.visibility = View.VISIBLE
            updateEditorMeta()
            if (!silent) {
                Toast.makeText(this@QuickNotesActivity, "Catatan disimpan.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun confirmDelete(note: QuickNoteEntity) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Catatan")
            .setMessage("Hapus '${note.title}'?")
            .setPositiveButton("Hapus") { _, _ ->
                lifecycleScope.launch {
                    noteDao.deleteById(note.id)
                    Toast.makeText(this@QuickNotesActivity, "Catatan dihapus.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private class NotesGridAdapter(
        private val onNoteClick: (QuickNoteEntity) -> Unit,
        private val onDeleteClick: (QuickNoteEntity) -> Unit
    ) : RecyclerView.Adapter<NotesGridAdapter.NoteVH>() {

        private val items = mutableListOf<QuickNoteEntity>()
        private val dateFmt = SimpleDateFormat("dd MMM · HH:mm", Locale("id", "ID"))

        fun submitList(newItems: List<QuickNoteEntity>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NoteVH {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_quick_note_card, parent, false)
            return NoteVH(view)
        }

        override fun onBindViewHolder(holder: NoteVH, position: Int) {
            val note = items[position]
            holder.title.text = note.title
            // Preview strictly first 3–5 words of note content
            val words = note.content.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            holder.preview.text = when {
                words.isEmpty() -> "(Kosong)"
                words.size <= 5 -> words.joinToString(" ")
                else -> words.take(5).joinToString(" ") + "…"
            }
            holder.date.text = dateFmt.format(Date(note.updatedAt))
            holder.itemView.setOnClickListener { onNoteClick(note) }
            holder.deleteBtn.setOnClickListener { onDeleteClick(note) }
        }

        override fun getItemCount(): Int = items.size

        class NoteVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val title: TextView = itemView.findViewById(R.id.noteCardTitle)
            val preview: TextView = itemView.findViewById(R.id.noteCardPreview)
            val date: TextView = itemView.findViewById(R.id.noteCardDate)
            val deleteBtn: ImageButton = itemView.findViewById(R.id.btnNoteCardDelete)
        }
    }
}

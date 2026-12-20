package com.harissabtulibur.harislauncher.ui.desktop

import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.view.DragEvent
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harislauncher.R
import com.harissabtulibur.harislauncher.data.AppInfo
import com.harissabtulibur.harislauncher.data.DesktopFolder
import com.harissabtulibur.harislauncher.data.DesktopItem
import com.harissabtulibur.harislauncher.data.PinnedActivityItem

class DesktopPagerAdapter(
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit,
    private val onShortcutClick: (PinnedActivityItem) -> Unit,
    private val onShortcutLongClick: (PinnedActivityItem) -> Unit,
    private val onFolderClick: (DesktopFolder, List<AppInfo>) -> Unit,
    private val onFolderLongClick: (DesktopFolder, List<AppInfo>) -> Unit,
    private val onMergeIntoFolder: (sourcePkg: String, targetPkg: String) -> Unit,
    private val onMoveToSlot: (itemKey: String, targetSlot: Int) -> Unit,
    private val onEmptyLongClick: (rawX: Float, rawY: Float) -> Unit
) : RecyclerView.Adapter<DesktopPagerAdapter.PageViewHolder>() {

    private var pages: List<List<DesktopItem>> = listOf(emptyList())
    private var columns: Int = 5
    private var rows: Int = 5
    private var iconSizePercent: Int = 100
    private var showLabels: Boolean = true
    private var snapToGrid: Boolean = true

    fun updateData(
        pages: List<List<DesktopItem>>,
        columns: Int,
        rows: Int = 5,
        iconSizePercent: Int,
        showLabels: Boolean,
        snapToGrid: Boolean = true
    ) {
        this.pages = pages
        this.columns = columns.coerceIn(4, 6)
        this.rows = rows.coerceIn(4, 6)
        this.iconSizePercent = iconSizePercent.coerceIn(80, 140)
        this.showLabels = showLabels
        this.snapToGrid = snapToGrid
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.page_desktop_grid, parent, false)
        return PageViewHolder(view)
    }

    override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
        holder.bind(pages[position], position)
    }

    override fun getItemCount(): Int = pages.size

    inner class PageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val recyclerView: RecyclerView = itemView.findViewById(R.id.desktopGridRecyclerView)
        private var lastTouchRawX = -1f
        private var lastTouchRawY = -1f

        private val emptyLongPressDetector = GestureDetector(
            itemView.context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onLongPress(e: MotionEvent) {
                    val child = recyclerView.findChildViewUnder(e.x, e.y)
                    if (child == null) {
                        itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onEmptyLongClick(e.rawX, e.rawY)
                    }
                }
            }
        )

        private val touchListener = object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                lastTouchRawX = e.rawX
                lastTouchRawY = e.rawY
                emptyLongPressDetector.onTouchEvent(e)
                return false
            }
        }

        init {
            recyclerView.setHasFixedSize(true)
            recyclerView.addOnItemTouchListener(touchListener)
            itemView.setOnLongClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onEmptyLongClick(lastTouchRawX, lastTouchRawY)
                true
            }
        }

        fun bind(items: List<DesktopItem>, pageIndex: Int) {
            recyclerView.layoutManager = GridLayoutManager(itemView.context, columns)
            val adapter = DesktopGridAdapter(items, pageIndex)
            recyclerView.adapter = adapter
            recyclerView.post {
                val h = recyclerView.height - recyclerView.paddingTop - recyclerView.paddingBottom
                if (h > 0) {
                    adapter.updateRowHeight((h / rows).coerceIn(dp(64), dp(116)))
                }
            }
        }

        private fun dp(v: Int): Int = (v * itemView.resources.displayMetrics.density).toInt()
    }

    private inner class DesktopGridAdapter(
        private val items: List<DesktopItem>,
        private val pageIndex: Int
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private var rowHeightPx: Int = 0

        fun updateRowHeight(px: Int) {
            if (px > 0 && px != rowHeightPx) {
                rowHeightPx = px
                notifyDataSetChanged()
            }
        }

        override fun getItemViewType(position: Int): Int = when (items[position]) {
            is DesktopItem.EmptySlot -> TYPE_EMPTY
            is DesktopItem.SingleApp -> TYPE_APP
            is DesktopItem.ActivityShortcut -> TYPE_SHORTCUT
            is DesktopItem.Folder -> TYPE_FOLDER
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            val view = when (viewType) {
                TYPE_EMPTY -> inflater.inflate(R.layout.item_empty_slot, parent, false)
                TYPE_FOLDER -> inflater.inflate(R.layout.item_folder_icon, parent, false)
                else -> inflater.inflate(R.layout.item_app_icon, parent, false)
            }
            return when (viewType) {
                TYPE_EMPTY -> EmptySlotViewHolder(view)
                TYPE_FOLDER -> FolderViewHolder(view)
                TYPE_SHORTCUT -> ShortcutViewHolder(view)
                else -> AppViewHolder(view)
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (rowHeightPx > 0) {
                holder.itemView.layoutParams = holder.itemView.layoutParams?.apply {
                    height = rowHeightPx
                }
            }
            when (val entry = items[position]) {
                is DesktopItem.EmptySlot -> (holder as EmptySlotViewHolder).bind(entry.slotIndex)
                is DesktopItem.SingleApp -> (holder as AppViewHolder).bind(entry.app)
                is DesktopItem.ActivityShortcut -> (holder as ShortcutViewHolder).bind(entry.shortcut, entry.icon)
                is DesktopItem.Folder -> (holder as FolderViewHolder).bind(entry.folder, entry.apps)
            }
        }

        override fun getItemCount(): Int = items.size
    }

    private inner class EmptySlotViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val highlight: View = itemView.findViewById(R.id.emptySlotHighlight)
        private var touchRawX = -1f
        private var touchRawY = -1f

        init {
            itemView.setOnTouchListener { _, ev ->
                touchRawX = ev.rawX
                touchRawY = ev.rawY
                false
            }
        }

        fun bind(slotIndex: Int) {
            highlight.visibility = View.INVISIBLE

            // Long-press on empty grid cell opens GTA 5 Radial HUD right at the touch point!
            itemView.setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onEmptyLongClick(touchRawX, touchRawY)
                true
            }

            itemView.setOnDragListener { _, event ->
                when (event.action) {
                    DragEvent.ACTION_DRAG_STARTED ->
                        event.clipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true

                    DragEvent.ACTION_DRAG_ENTERED -> {
                        if (snapToGrid) highlight.visibility = View.VISIBLE
                        true
                    }

                    DragEvent.ACTION_DRAG_EXITED -> {
                        highlight.visibility = View.INVISIBLE
                        true
                    }

                    DragEvent.ACTION_DROP -> {
                        highlight.visibility = View.INVISIBLE
                        val key = event.clipData?.getItemAt(0)?.text?.toString()
                        if (!key.isNullOrBlank() && snapToGrid) {
                            onMoveToSlot(key, slotIndex)
                        }
                        true
                    }

                    DragEvent.ACTION_DRAG_ENDED -> {
                        highlight.visibility = View.INVISIBLE
                        true
                    }

                    else -> true
                }
            }
        }
    }

    private inner class AppViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.appIcon)
        private val labelView: TextView = itemView.findViewById(R.id.appLabel)

        fun bind(app: AppInfo) {
            val basePx = (48 * itemView.resources.displayMetrics.density).toInt()
            val scaled = (basePx * (iconSizePercent / 100f)).toInt()
            iconView.layoutParams = iconView.layoutParams.apply {
                width = scaled
                height = scaled
            }
            iconView.setImageDrawable(app.icon)
            labelView.text = app.label
            labelView.visibility = if (showLabels) View.VISIBLE else View.GONE

            itemView.setOnClickListener { onAppClick(app) }
            itemView.setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                val clip = ClipData(
                    "haris_app",
                    arrayOf(ClipDescription.MIMETYPE_TEXT_PLAIN),
                    ClipData.Item(app.packageName)
                )
                val shadow = View.DragShadowBuilder(iconView)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    view.startDragAndDrop(clip, shadow, app.packageName, 0)
                } else {
                    @Suppress("DEPRECATION")
                    view.startDrag(clip, shadow, app.packageName, 0)
                }
                true
            }

            itemView.setOnDragListener { v, event ->
                when (event.action) {
                    DragEvent.ACTION_DRAG_STARTED ->
                        event.clipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true

                    DragEvent.ACTION_DRAG_ENTERED -> {
                        v.animate().scaleX(1.16f).scaleY(1.16f).setDuration(110).start()
                        true
                    }

                    DragEvent.ACTION_DRAG_EXITED -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                        true
                    }

                    DragEvent.ACTION_DROP -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                        val sourcePkg = event.clipData?.getItemAt(0)?.text?.toString()
                        if (!sourcePkg.isNullOrBlank() && sourcePkg != app.packageName && !sourcePkg.startsWith("folder_")) {
                            onMergeIntoFolder(sourcePkg, app.packageName)
                        } else if (sourcePkg == app.packageName) {
                            onAppLongClick(app)
                        }
                        true
                    }

                    DragEvent.ACTION_DRAG_ENDED -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                        true
                    }

                    else -> true
                }
            }
        }
    }

    private inner class ShortcutViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.appIcon)
        private val labelView: TextView = itemView.findViewById(R.id.appLabel)

        fun bind(shortcut: PinnedActivityItem, icon: android.graphics.drawable.Drawable?) {
            val basePx = (48 * itemView.resources.displayMetrics.density).toInt()
            val scaled = (basePx * (iconSizePercent / 100f)).toInt()
            iconView.layoutParams = iconView.layoutParams.apply {
                width = scaled
                height = scaled
            }
            if (icon != null) {
                iconView.setImageDrawable(icon)
            } else {
                iconView.setImageResource(R.drawable.ic_layers)
            }
            labelView.text = shortcut.label
            labelView.visibility = if (showLabels) View.VISIBLE else View.GONE

            itemView.setOnClickListener { onShortcutClick(shortcut) }
            itemView.setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onShortcutLongClick(shortcut)
                true
            }
        }
    }

    private inner class FolderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val previewGrid: View = itemView.findViewById(R.id.folderPreviewGrid)
        private val miniIcons = listOf<ImageView>(
            itemView.findViewById(R.id.folderMini1),
            itemView.findViewById(R.id.folderMini2),
            itemView.findViewById(R.id.folderMini3),
            itemView.findViewById(R.id.folderMini4)
        )
        private val labelView: TextView = itemView.findViewById(R.id.folderLabel)

        fun bind(folder: DesktopFolder, apps: List<AppInfo>) {
            val basePx = (48 * itemView.resources.displayMetrics.density).toInt()
            val scaled = (basePx * (iconSizePercent / 100f)).toInt()
            previewGrid.layoutParams = previewGrid.layoutParams.apply {
                width = scaled
                height = scaled
            }
            miniIcons.forEachIndexed { idx, img ->
                val app = apps.getOrNull(idx)
                if (app != null) {
                    img.visibility = View.VISIBLE
                    img.setImageDrawable(app.icon)
                } else {
                    img.visibility = View.INVISIBLE
                }
            }
            labelView.text = folder.name
            labelView.visibility = if (showLabels) View.VISIBLE else View.GONE

            itemView.setOnClickListener { onFolderClick(folder, apps) }
            itemView.setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                val clip = ClipData(
                    "haris_folder",
                    arrayOf(ClipDescription.MIMETYPE_TEXT_PLAIN),
                    ClipData.Item(folder.id)
                )
                val shadow = View.DragShadowBuilder(previewGrid)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    view.startDragAndDrop(clip, shadow, folder.id, 0)
                } else {
                    @Suppress("DEPRECATION")
                    view.startDrag(clip, shadow, folder.id, 0)
                }
                true
            }

            itemView.setOnDragListener { v, event ->
                when (event.action) {
                    DragEvent.ACTION_DRAG_STARTED ->
                        event.clipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true

                    DragEvent.ACTION_DRAG_ENTERED -> {
                        v.animate().scaleX(1.16f).scaleY(1.16f).setDuration(110).start()
                        true
                    }

                    DragEvent.ACTION_DRAG_EXITED -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                        true
                    }

                    DragEvent.ACTION_DROP -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                        val sourceKey = event.clipData?.getItemAt(0)?.text?.toString()
                        val targetPkg = folder.packageNames.firstOrNull()
                        if (sourceKey == folder.id) {
                            // Long-press released in place opens Folder Edit menu (rename, manage, dissolve, delete)!
                            onFolderLongClick(folder, apps)
                        } else if (!sourceKey.isNullOrBlank() &&
                            !targetPkg.isNullOrBlank() &&
                            !sourceKey.startsWith("folder_") &&
                            sourceKey !in folder.packageNames
                        ) {
                            onMergeIntoFolder(sourceKey, targetPkg)
                        }
                        true
                    }

                    DragEvent.ACTION_DRAG_ENDED -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                        true
                    }

                    else -> true
                }
            }
        }
    }

    companion object {
        private const val TYPE_EMPTY = 0
        private const val TYPE_APP = 1
        private const val TYPE_FOLDER = 2
        private const val TYPE_SHORTCUT = 3
    }
}

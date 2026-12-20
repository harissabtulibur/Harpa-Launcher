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

class DesktopPagerAdapter(
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit,
    private val onFolderClick: (DesktopFolder, List<AppInfo>) -> Unit,
    private val onMergeIntoFolder: (sourcePkg: String, targetPkg: String) -> Unit,
    private val onMoveToSlot: (itemKey: String, targetSlot: Int) -> Unit,
    private val onEmptyLongClick: () -> Unit
) : RecyclerView.Adapter<DesktopPagerAdapter.PageViewHolder>() {

    private var pages: List<List<DesktopItem>> = listOf(emptyList())
    private var columns: Int = 5
    private var iconSizePercent: Int = 100
    private var showLabels: Boolean = true
    private var snapToGrid: Boolean = true

    fun updateData(
        pages: List<List<DesktopItem>>,
        columns: Int,
        iconSizePercent: Int,
        showLabels: Boolean,
        snapToGrid: Boolean = true
    ) {
        this.pages = pages
        this.columns = columns.coerceIn(4, 6)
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

        private val emptyLongPressDetector = GestureDetector(
            itemView.context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onLongPress(e: MotionEvent) {
                    val child = recyclerView.findChildViewUnder(e.x, e.y)
                    if (child == null) {
                        itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onEmptyLongClick()
                    }
                }
            }
        )

        private val touchListener = object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                emptyLongPressDetector.onTouchEvent(e)
                return false
            }
        }

        init {
            recyclerView.addOnItemTouchListener(touchListener)
            itemView.setOnLongClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onEmptyLongClick()
                true
            }
        }

        fun bind(items: List<DesktopItem>, pageIndex: Int) {
            recyclerView.layoutManager = GridLayoutManager(itemView.context, columns)
            recyclerView.adapter = DesktopGridAdapter(items, pageIndex)
        }
    }

    private inner class DesktopGridAdapter(
        private val items: List<DesktopItem>,
        private val pageIndex: Int
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemViewType(position: Int): Int = when (items[position]) {
            is DesktopItem.EmptySlot -> TYPE_EMPTY
            is DesktopItem.SingleApp -> TYPE_APP
            is DesktopItem.Folder -> TYPE_FOLDER
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return when (viewType) {
                TYPE_EMPTY -> EmptySlotViewHolder(inflater.inflate(R.layout.item_empty_slot, parent, false))
                TYPE_FOLDER -> FolderViewHolder(inflater.inflate(R.layout.item_folder_icon, parent, false))
                else -> AppViewHolder(inflater.inflate(R.layout.item_app_icon, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val entry = items[position]) {
                is DesktopItem.EmptySlot -> (holder as EmptySlotViewHolder).bind(entry.slotIndex)
                is DesktopItem.SingleApp -> (holder as AppViewHolder).bind(entry.app, position)
                is DesktopItem.Folder -> (holder as FolderViewHolder).bind(entry.folder, entry.apps, position)
            }
        }

        override fun getItemCount(): Int = items.size
    }

    private inner class EmptySlotViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val highlight: View = itemView.findViewById(R.id.emptySlotHighlight)

        fun bind(slotIndex: Int) {
            highlight.visibility = View.INVISIBLE

            // Long-press on empty grid cell always triggers GTA 5 Radial HUD!
            itemView.setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onEmptyLongClick()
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

        fun bind(app: AppInfo, position: Int) {
            val basePx = (50 * itemView.resources.displayMetrics.density).toInt()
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
                        v.animate().scaleX(1.16f).scaleY(1.16f).setDuration(120).start()
                        true
                    }

                    DragEvent.ACTION_DRAG_EXITED -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                        true
                    }

                    DragEvent.ACTION_DROP -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                        val sourcePkg = event.clipData?.getItemAt(0)?.text?.toString()
                        if (!sourcePkg.isNullOrBlank() && sourcePkg != app.packageName) {
                            onMergeIntoFolder(sourcePkg, app.packageName)
                        } else if (sourcePkg == app.packageName) {
                            onAppLongClick(app)
                        }
                        true
                    }

                    DragEvent.ACTION_DRAG_ENDED -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                        true
                    }

                    else -> true
                }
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

        fun bind(folder: DesktopFolder, apps: List<AppInfo>, position: Int) {
            val basePx = (50 * itemView.resources.displayMetrics.density).toInt()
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
                        v.animate().scaleX(1.16f).scaleY(1.16f).setDuration(120).start()
                        true
                    }

                    DragEvent.ACTION_DRAG_EXITED -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                        true
                    }

                    DragEvent.ACTION_DROP -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                        val sourcePkg = event.clipData?.getItemAt(0)?.text?.toString()
                        val targetPkg = folder.packageNames.firstOrNull()
                        if (!sourcePkg.isNullOrBlank() &&
                            !targetPkg.isNullOrBlank() &&
                            !sourcePkg.startsWith("folder_") &&
                            sourcePkg !in folder.packageNames
                        ) {
                            onMergeIntoFolder(sourcePkg, targetPkg)
                        }
                        true
                    }

                    DragEvent.ACTION_DRAG_ENDED -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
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
    }
}

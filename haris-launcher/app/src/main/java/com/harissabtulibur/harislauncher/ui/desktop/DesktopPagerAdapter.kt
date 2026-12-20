package com.harissabtulibur.harislauncher.ui.desktop

import android.content.ClipData
import android.content.ClipDescription
import android.graphics.drawable.Drawable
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
import android.appwidget.AppWidgetHostView
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.harissabtulibur.harislauncher.data.PinnedActivityItem
import com.harissabtulibur.harislauncher.data.PlacedWidgetItem

class DesktopPagerAdapter(
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit,
    private val onShortcutClick: (PinnedActivityItem) -> Unit,
    private val onShortcutLongClick: (PinnedActivityItem) -> Unit,
    private val onFolderClick: (DesktopFolder, List<AppInfo>) -> Unit,
    private val onFolderLongClick: (DesktopFolder, List<AppInfo>) -> Unit,
    private val onMergeIntoFolder: (sourcePkg: String, targetPkg: String) -> Unit,
    private val onMoveToSlot: (itemKey: String, targetSlot: Int) -> Unit,
    private val onEmptyLongClick: (rawX: Float, rawY: Float) -> Unit,
    private val onAddHomePage: () -> Unit = {},
    private val widgetViewProvider: (PlacedWidgetItem) -> AppWidgetHostView? = { null },
    private val onWidgetOptionsClick: (PlacedWidgetItem) -> Unit = {}
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var pages: List<List<DesktopItem>> = listOf(emptyList())
    private var widgetsByPage: Map<Int, List<PlacedWidgetItem>> = emptyMap()
    private var showAddPage: Boolean = true
    private var columns: Int = 5
    private var rows: Int = 5
    private var iconSizePercent: Int = 100
    private var showLabels: Boolean = true
    private var snapToGrid: Boolean = true
    private var badgesEnabled: Boolean = true
    private var badgeCounts: Map<String, Int> = emptyMap()

    fun updateData(
        pages: List<List<DesktopItem>>,
        columns: Int,
        rows: Int = 5,
        iconSizePercent: Int,
        showLabels: Boolean,
        snapToGrid: Boolean = true,
        widgetsByPage: Map<Int, List<PlacedWidgetItem>> = emptyMap(),
        showAddPage: Boolean = true
    ) {
        this.pages = pages
        this.columns = columns.coerceIn(4, 6)
        this.rows = rows.coerceIn(4, 6)
        this.iconSizePercent = iconSizePercent.coerceIn(80, 140)
        this.showLabels = showLabels
        this.snapToGrid = snapToGrid
        this.widgetsByPage = widgetsByPage
        this.showAddPage = showAddPage
        notifyDataSetChanged()
    }

    fun getRealPageCount(): Int = pages.size

    fun updateBadges(counts: Map<String, Int>, enabled: Boolean) {
        if (this.badgeCounts == counts && this.badgesEnabled == enabled) return
        this.badgeCounts = counts
        this.badgesEnabled = enabled
        notifyItemRangeChanged(0, pages.size, PAYLOAD_BADGE)
    }

    override fun getItemViewType(position: Int): Int {
        return if (showAddPage && position == pages.size) VIEW_TYPE_ADD_PAGE else VIEW_TYPE_DESKTOP_PAGE
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_ADD_PAGE) {
            val view = inflater.inflate(R.layout.page_add_home, parent, false)
            AddPageViewHolder(view)
        } else {
            val view = inflater.inflate(R.layout.page_desktop_grid, parent, false)
            PageViewHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is AddPageViewHolder) {
            holder.bind()
        } else if (holder is PageViewHolder) {
            holder.bind(pages[position], widgetsByPage[position].orEmpty())
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: MutableList<Any>) {
        if (holder is PageViewHolder && payloads.isNotEmpty() && payloads.all { it == PAYLOAD_BADGE }) {
            holder.refreshBadges()
            return
        }
        onBindViewHolder(holder, position)
    }

    override fun getItemCount(): Int = pages.size + if (showAddPage) 1 else 0

    inner class AddPageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val addButton: View = itemView.findViewById(R.id.addHomePageButton)
        fun bind() {
            addButton.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onAddHomePage()
            }
        }
    }

    inner class PageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val widgetsContainer: LinearLayout = itemView.findViewById(R.id.pageWidgetsContainer)
        private val recyclerView: RecyclerView = itemView.findViewById(R.id.desktopGridRecyclerView)
        private val gridAdapter = DesktopGridAdapter()
        private var currentCols = -1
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
            recyclerView.itemAnimator = null
            recyclerView.overScrollMode = View.OVER_SCROLL_NEVER
            recyclerView.adapter = gridAdapter
            recyclerView.addOnItemTouchListener(touchListener)
            itemView.setOnLongClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onEmptyLongClick(lastTouchRawX, lastTouchRawY)
                true
            }
        }

        fun bind(items: List<DesktopItem>, pageWidgets: List<PlacedWidgetItem>) {
            // Render placed Android widgets cleanly above app grid on this page
            widgetsContainer.removeAllViews()
            if (pageWidgets.isEmpty()) {
                widgetsContainer.visibility = View.GONE
            } else {
                widgetsContainer.visibility = View.VISIBLE
                pageWidgets.forEach { widgetItem ->
                    val hostView = widgetViewProvider(widgetItem) ?: return@forEach
                    (hostView.parent as? ViewGroup)?.removeView(hostView)

                    val card = FrameLayout(itemView.context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            dp(widgetItem.heightDp.coerceIn(72, 340))
                        ).apply {
                            bottomMargin = dp(8)
                        }
                        background = GradientDrawable().apply {
                            cornerRadius = dp(14).toFloat()
                            setColor(Color.parseColor("#18000000"))
                        }
                        clipToOutline = true
                        setOnLongClickListener {
                            it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            onWidgetOptionsClick(widgetItem)
                            true
                        }
                    }

                    hostView.layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    card.addView(hostView)

                    val menuBtn = TextView(itemView.context).apply {
                        text = "•••"
                        textSize = 11f
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                        setPadding(dp(8), dp(2), dp(8), dp(2))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(10).toFloat()
                            setColor(Color.parseColor("#66000000"))
                        }
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP or Gravity.END
                        ).apply {
                            topMargin = dp(4)
                            marginEnd = dp(4)
                        }
                        setOnClickListener { onWidgetOptionsClick(widgetItem) }
                    }
                    card.addView(menuBtn)
                    widgetsContainer.addView(card)
                }
            }

            // Reuse LayoutManager & Adapter to eliminate scroll jank and GC churn!
            if (currentCols != columns || recyclerView.layoutManager == null) {
                currentCols = columns
                recyclerView.layoutManager = GridLayoutManager(itemView.context, columns)
            }
            gridAdapter.submitItems(items)
            val h = recyclerView.height - recyclerView.paddingTop - recyclerView.paddingBottom
            if (h > 0) {
                gridAdapter.updateRowHeight((h / rows).coerceIn(dp(64), dp(116)))
            } else {
                recyclerView.post {
                    val measuredH = recyclerView.height - recyclerView.paddingTop - recyclerView.paddingBottom
                    if (measuredH > 0) {
                        gridAdapter.updateRowHeight((measuredH / rows).coerceIn(dp(64), dp(116)))
                    }
                }
            }
        }

        fun refreshBadges() {
            gridAdapter.refreshVisibleBadges()
        }

        private fun dp(v: Int): Int = (v * itemView.resources.displayMetrics.density).toInt()
    }

    private inner class DesktopGridAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private var items: List<DesktopItem> = emptyList()
        private var rowHeightPx: Int = 0

        fun submitItems(newItems: List<DesktopItem>) {
            this.items = newItems
            notifyDataSetChanged()
        }

        fun refreshVisibleBadges() {
            for (i in items.indices) {
                when (items[i]) {
                    is DesktopItem.SingleApp, is DesktopItem.Folder -> notifyItemChanged(i, PAYLOAD_BADGE)
                    else -> Unit
                }
            }
        }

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
                val lp = holder.itemView.layoutParams
                if (lp != null && lp.height != rowHeightPx) {
                    lp.height = rowHeightPx
                    holder.itemView.layoutParams = lp
                }
            }
            when (val entry = items[position]) {
                is DesktopItem.EmptySlot -> (holder as EmptySlotViewHolder).bind(entry.slotIndex)
                is DesktopItem.SingleApp -> (holder as AppViewHolder).bind(entry.app)
                is DesktopItem.ActivityShortcut -> (holder as ShortcutViewHolder).bind(entry.shortcut, entry.icon)
                is DesktopItem.Folder -> (holder as FolderViewHolder).bind(entry.folder, entry.apps)
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: MutableList<Any>) {
            if (payloads.isNotEmpty() && payloads.all { it == PAYLOAD_BADGE }) {
                when (val entry = items[position]) {
                    is DesktopItem.SingleApp -> (holder as AppViewHolder).bindBadge(entry.app.packageName)
                    is DesktopItem.Folder -> (holder as FolderViewHolder).bindBadge(entry.apps)
                    else -> Unit
                }
                return
            }
            onBindViewHolder(holder, position)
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
        private val badgeView: TextView = itemView.findViewById(R.id.notifBadge)
        private var lastScaledPx: Int = -1

        fun bind(app: AppInfo) {
            val basePx = (48 * itemView.resources.displayMetrics.density).toInt()
            val scaled = (basePx * (iconSizePercent / 100f)).toInt()
            if (scaled != lastScaledPx) {
                lastScaledPx = scaled
                val lp = iconView.layoutParams
                lp.width = scaled
                lp.height = scaled
                iconView.layoutParams = lp
            }
            iconView.setImageDrawable(app.icon)
            labelView.text = app.label
            val vis = if (showLabels) View.VISIBLE else View.GONE
            if (labelView.visibility != vis) labelView.visibility = vis
            bindBadge(app.packageName)

            itemView.setOnClickListener { onAppClick(app) }
            itemView.setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                val clip = ClipData(
                    "harpa_app",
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
                        v.alpha = 0.72f
                        true
                    }
                    DragEvent.ACTION_DRAG_EXITED -> {
                        v.alpha = 1f
                        true
                    }
                    DragEvent.ACTION_DROP -> {
                        v.alpha = 1f
                        val sourcePkg = event.clipData?.getItemAt(0)?.text?.toString()
                        if (!sourcePkg.isNullOrBlank() && sourcePkg != app.packageName && !sourcePkg.startsWith("folder_")) {
                            onMergeIntoFolder(sourcePkg, app.packageName)
                        } else if (sourcePkg == app.packageName) {
                            onAppLongClick(app)
                        }
                        true
                    }
                    DragEvent.ACTION_DRAG_ENDED -> {
                        v.alpha = 1f
                        true
                    }
                    else -> true
                }
            }
        }

        fun bindBadge(packageName: String) {
            val count = if (badgesEnabled) badgeCounts[packageName] ?: 0 else 0
            if (count > 0) {
                badgeView.text = if (count > 99) "99+" else count.toString()
                if (badgeView.visibility != View.VISIBLE) badgeView.visibility = View.VISIBLE
            } else if (badgeView.visibility != View.GONE) {
                badgeView.visibility = View.GONE
            }
        }
    }

    private inner class ShortcutViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.appIcon)
        private val labelView: TextView = itemView.findViewById(R.id.appLabel)
        private val badgeView: TextView = itemView.findViewById(R.id.notifBadge)
        private var lastScaledPx: Int = -1

        fun bind(shortcut: PinnedActivityItem, icon: Drawable?) {
            val basePx = (48 * itemView.resources.displayMetrics.density).toInt()
            val scaled = (basePx * (iconSizePercent / 100f)).toInt()
            if (scaled != lastScaledPx) {
                lastScaledPx = scaled
                val lp = iconView.layoutParams
                lp.width = scaled
                lp.height = scaled
                iconView.layoutParams = lp
            }
            if (icon != null) iconView.setImageDrawable(icon)
            else iconView.setImageResource(R.drawable.ic_layers)
            labelView.text = shortcut.label
            labelView.visibility = if (showLabels) View.VISIBLE else View.GONE
            badgeView.visibility = View.GONE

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
        private val badgeView: TextView = itemView.findViewById(R.id.folderNotifBadge)
        private var lastScaledPx: Int = -1

        fun bind(folder: DesktopFolder, apps: List<AppInfo>) {
            val basePx = (48 * itemView.resources.displayMetrics.density).toInt()
            val scaled = (basePx * (iconSizePercent / 100f)).toInt()
            if (scaled != lastScaledPx) {
                lastScaledPx = scaled
                val lp = previewGrid.layoutParams
                lp.width = scaled
                lp.height = scaled
                previewGrid.layoutParams = lp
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
            bindBadge(apps)

            itemView.setOnClickListener { onFolderClick(folder, apps) }
            itemView.setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                val clip = ClipData(
                    "harpa_folder",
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
                        v.alpha = 0.72f
                        true
                    }
                    DragEvent.ACTION_DRAG_EXITED -> {
                        v.alpha = 1f
                        true
                    }
                    DragEvent.ACTION_DROP -> {
                        v.alpha = 1f
                        val sourceKey = event.clipData?.getItemAt(0)?.text?.toString()
                        val targetPkg = folder.packageNames.firstOrNull()
                        if (sourceKey == folder.id) {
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
                        v.alpha = 1f
                        true
                    }
                    else -> true
                }
            }
        }

        fun bindBadge(apps: List<AppInfo>) {
            val total = if (badgesEnabled) apps.sumOf { badgeCounts[it.packageName] ?: 0 } else 0
            if (total > 0) {
                badgeView.text = if (total > 99) "99+" else total.toString()
                if (badgeView.visibility != View.VISIBLE) badgeView.visibility = View.VISIBLE
            } else if (badgeView.visibility != View.GONE) {
                badgeView.visibility = View.GONE
            }
        }
    }

    companion object {
        private const val VIEW_TYPE_DESKTOP_PAGE = 0
        private const val VIEW_TYPE_ADD_PAGE = 1
        private const val TYPE_EMPTY = 0
        private const val TYPE_APP = 1
        private const val TYPE_FOLDER = 2
        private const val TYPE_SHORTCUT = 3
        private const val PAYLOAD_BADGE = "badge"
    }
}

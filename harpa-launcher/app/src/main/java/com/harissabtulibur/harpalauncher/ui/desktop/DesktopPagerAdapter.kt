package com.harissabtulibur.harpalauncher.ui.desktop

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
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.AppInfo
import com.harissabtulibur.harpalauncher.data.DesktopFolder
import com.harissabtulibur.harpalauncher.data.DesktopItem
import android.appwidget.AppWidgetHostView
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.harissabtulibur.harpalauncher.data.PinnedActivityItem
import com.harissabtulibur.harpalauncher.data.PlacedWidgetItem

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
    private val onWidgetOptionsClick: (PlacedWidgetItem) -> Unit = {},
    private val onWidgetBoundsChanged: (PlacedWidgetItem, xDp: Int, yDp: Int, widthDp: Int, heightDp: Int) -> Unit = { _, _, _, _, _ -> }
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var pages: List<List<DesktopItem>> = listOf(emptyList())
    private var widgetsByPage: Map<Int, List<PlacedWidgetItem>> = emptyMap()
    private var showAddPage: Boolean = true
    private var columns: Int = 5
    private var rows: Int = 5
    private var iconSizePercent: Int = 100
    private var showLabels: Boolean = true
    private var snapToGrid: Boolean = true
    private var lockLayout: Boolean = false
    private var ultraMinimalMode: Boolean = false
    private var accentColor: String = "blue"
    private var themeColor: String = "blue"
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
        showAddPage: Boolean = true,
        lockLayout: Boolean = false,
        ultraMinimalMode: Boolean = false,
        accentColor: String = "blue",
        themeColor: String = this.themeColor
    ) {
        this.pages = pages
        this.columns = columns.coerceIn(4, 6)
        this.rows = rows.coerceIn(4, 6)
        this.iconSizePercent = iconSizePercent.coerceIn(80, 140)
        this.showLabels = showLabels
        this.snapToGrid = snapToGrid
        this.widgetsByPage = widgetsByPage
        this.showAddPage = showAddPage
        this.lockLayout = lockLayout
        this.ultraMinimalMode = ultraMinimalMode
        this.accentColor = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(accentColor)
        this.themeColor = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(themeColor)
        notifyDataSetChanged()
    }

    fun updateThemeColor(colorId: String) {
        val clean = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(colorId)
        if (this.themeColor != clean) {
            this.themeColor = clean
            notifyDataSetChanged()
        }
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
        private val widgetsContainer: FrameLayout = itemView.findViewById(R.id.pageWidgetsContainer)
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
            // Render placed Android widgets freely positioned (draggable & resizable) over Home page
            widgetsContainer.removeAllViews()
            if (pageWidgets.isEmpty()) {
                widgetsContainer.visibility = View.GONE
            } else {
                widgetsContainer.visibility = View.VISIBLE
                val density = itemView.resources.displayMetrics.density
                pageWidgets.forEachIndexed { idx, widgetItem ->
                    val hostView = widgetViewProvider(widgetItem) ?: return@forEachIndexed
                    (hostView.parent as? ViewGroup)?.removeView(hostView)

                    val defaultYDp = if (widgetItem.yDp > 0) widgetItem.yDp else 8 + idx * 148
                    val defaultXDp = if (widgetItem.xDp > 0) widgetItem.xDp else 12
                    val widthPx = if (widgetItem.widthDp > 0) {
                        dp(widgetItem.widthDp.coerceAtLeast(110))
                    } else {
                        ViewGroup.LayoutParams.MATCH_PARENT
                    }
                    val heightPx = dp(widgetItem.heightDp.coerceIn(64, 420))

                    val card = FrameLayout(itemView.context).apply {
                        val lp = FrameLayout.LayoutParams(widthPx, heightPx).apply {
                            leftMargin = dp(defaultXDp)
                            topMargin = dp(defaultYDp)
                            if (widgetItem.widthDp <= 0) {
                                rightMargin = dp(12)
                            }
                        }
                        layoutParams = lp
                        background = GradientDrawable().apply {
                            cornerRadius = dp(14).toFloat()
                            setColor(Color.parseColor("#24000000"))
                            setStroke(
                                dp(1).coerceAtLeast(1),
                                com.harissabtulibur.harpalauncher.util.ThemeManager.getOutlineColor(themeColor, 200)
                            )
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

                    // Top drag handle bar (drag to move widget anywhere)
                    if (!lockLayout) {
                        val dragHandle = TextView(itemView.context).apply {
                            text = "≡ Geser"
                            textSize = 9f
                            setTextColor(Color.parseColor("#EEFFFFFF"))
                            gravity = Gravity.CENTER
                            setPadding(dp(10), dp(2), dp(10), dp(2))
                            background = GradientDrawable().apply {
                                cornerRadius = dp(10).toFloat()
                                setColor(Color.parseColor("#88000000"))
                            }
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                Gravity.TOP or Gravity.START
                            ).apply {
                                topMargin = dp(4)
                                marginStart = dp(6)
                            }
                            var startRawX = 0f
                            var startRawY = 0f
                            var startLeft = 0
                            var startTop = 0
                            setOnTouchListener { v, event ->
                                val cardLp = card.layoutParams as FrameLayout.LayoutParams
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        v.parent?.requestDisallowInterceptTouchEvent(true)
                                        widgetsContainer.parent?.requestDisallowInterceptTouchEvent(true)
                                        startRawX = event.rawX
                                        startRawY = event.rawY
                                        startLeft = cardLp.leftMargin
                                        startTop = cardLp.topMargin
                                        card.bringToFront()
                                        true
                                    }
                                    MotionEvent.ACTION_MOVE -> {
                                        val dx = (event.rawX - startRawX).toInt()
                                        val dy = (event.rawY - startRawY).toInt()
                                        val maxLeft = (widgetsContainer.width - card.width).coerceAtLeast(0)
                                        val maxTop = (widgetsContainer.height - card.height).coerceAtLeast(0)
                                        cardLp.leftMargin = (startLeft + dx).coerceIn(0, maxLeft)
                                        cardLp.topMargin = (startTop + dy).coerceIn(0, maxTop)
                                        cardLp.rightMargin = 0
                                        if (card.width > 0 && cardLp.width == ViewGroup.LayoutParams.MATCH_PARENT) {
                                            cardLp.width = card.width
                                        }
                                        card.layoutParams = cardLp
                                        true
                                    }
                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                        v.parent?.requestDisallowInterceptTouchEvent(false)
                                        widgetsContainer.parent?.requestDisallowInterceptTouchEvent(false)
                                        val finalW = if (cardLp.width > 0) (cardLp.width / density).toInt() else (card.width / density).toInt()
                                        val finalH = (cardLp.height / density).toInt()
                                        onWidgetBoundsChanged(
                                            widgetItem,
                                            (cardLp.leftMargin / density).toInt(),
                                            (cardLp.topMargin / density).toInt(),
                                            finalW.coerceAtLeast(110),
                                            finalH.coerceIn(64, 420)
                                        )
                                        true
                                    }
                                    else -> false
                                }
                            }
                        }
                        card.addView(dragHandle)

                        // Bottom-right corner drag handle to resize width & height
                        val resizeHandle = TextView(itemView.context).apply {
                            text = "◢"
                            textSize = 12f
                            setTextColor(Color.WHITE)
                            gravity = Gravity.CENTER
                            background = GradientDrawable().apply {
                                cornerRadius = dp(10).toFloat()
                                setColor(Color.parseColor("#88000000"))
                            }
                            layoutParams = FrameLayout.LayoutParams(
                                dp(28),
                                dp(28),
                                Gravity.BOTTOM or Gravity.END
                            ).apply {
                                bottomMargin = dp(2)
                                marginEnd = dp(2)
                            }
                            var startRawX = 0f
                            var startRawY = 0f
                            var startW = 0
                            var startH = 0
                            setOnTouchListener { v, event ->
                                val cardLp = card.layoutParams as FrameLayout.LayoutParams
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        v.parent?.requestDisallowInterceptTouchEvent(true)
                                        widgetsContainer.parent?.requestDisallowInterceptTouchEvent(true)
                                        startRawX = event.rawX
                                        startRawY = event.rawY
                                        startW = card.width
                                        startH = card.height
                                        card.bringToFront()
                                        true
                                    }
                                    MotionEvent.ACTION_MOVE -> {
                                        val dx = (event.rawX - startRawX).toInt()
                                        val dy = (event.rawY - startRawY).toInt()
                                        val maxW = (widgetsContainer.width - cardLp.leftMargin).coerceAtLeast(dp(110))
                                        val maxH = (widgetsContainer.height - cardLp.topMargin).coerceAtLeast(dp(64)).coerceAtMost(dp(420))
                                        cardLp.width = (startW + dx).coerceIn(dp(110), maxW)
                                        cardLp.height = (startH + dy).coerceIn(dp(64), maxH)
                                        cardLp.rightMargin = 0
                                        card.layoutParams = cardLp
                                        true
                                    }
                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                        v.parent?.requestDisallowInterceptTouchEvent(false)
                                        widgetsContainer.parent?.requestDisallowInterceptTouchEvent(false)
                                        onWidgetBoundsChanged(
                                            widgetItem,
                                            (cardLp.leftMargin / density).toInt(),
                                            (cardLp.topMargin / density).toInt(),
                                            (cardLp.width / density).toInt().coerceAtLeast(110),
                                            (cardLp.height / density).toInt().coerceIn(64, 420)
                                        )
                                        true
                                    }
                                    else -> false
                                }
                            }
                        }
                        card.addView(resizeHandle)
                    }

                    val menuBtn = TextView(itemView.context).apply {
                        text = "•••"
                        textSize = 11f
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                        setPadding(dp(8), dp(2), dp(8), dp(2))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(10).toFloat()
                            setColor(Color.parseColor("#88000000"))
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
                        !lockLayout && event.clipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true
                    DragEvent.ACTION_DRAG_ENTERED -> {
                        if (snapToGrid && !lockLayout) highlight.visibility = View.VISIBLE
                        true
                    }
                    DragEvent.ACTION_DRAG_EXITED -> {
                        highlight.visibility = View.INVISIBLE
                        true
                    }
                    DragEvent.ACTION_DROP -> {
                        highlight.visibility = View.INVISIBLE
                        val key = event.clipData?.getItemAt(0)?.text?.toString()
                        if (!lockLayout && !key.isNullOrBlank() && snapToGrid) {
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
            if (ultraMinimalMode) {
                iconView.visibility = View.VISIBLE
                iconView.setImageDrawable(
                    com.harissabtulibur.harpalauncher.util.AccentColorHelper.makeMonogramDrawable(
                        itemView.context, app.label, accentColor, scaled, isFolder = false
                    )
                )
            } else {
                iconView.visibility = View.VISIBLE
                iconView.setImageDrawable(app.icon)
            }
            labelView.text = app.label
            labelView.textSize = 11f
            labelView.setPadding(
                (2 * itemView.resources.displayMetrics.density).toInt(), 0,
                (2 * itemView.resources.displayMetrics.density).toInt(), 0
            )
            labelView.background = null
            val vis = if (showLabels) View.VISIBLE else View.GONE
            if (labelView.visibility != vis) labelView.visibility = vis
            bindBadge(app.packageName)

            itemView.setOnClickListener { onAppClick(app) }
            itemView.setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                if (lockLayout) {
                    // Saat Kunci Layout aktif, jangan mulai drag; langsung tampilkan HUD aksi
                    onAppLongClick(app)
                    return@setOnLongClickListener true
                }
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
                        !lockLayout && event.clipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true
                    DragEvent.ACTION_DRAG_ENTERED -> {
                        if (!lockLayout) v.alpha = 0.72f
                        true
                    }
                    DragEvent.ACTION_DRAG_EXITED -> {
                        v.alpha = 1f
                        true
                    }
                    DragEvent.ACTION_DROP -> {
                        v.alpha = 1f
                        if (lockLayout) return@setOnDragListener true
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
            if (ultraMinimalMode) {
                iconView.setImageDrawable(
                    com.harissabtulibur.harpalauncher.util.AccentColorHelper.makeMonogramDrawable(
                        itemView.context, shortcut.label, accentColor, scaled, isFolder = false
                    )
                )
            } else if (icon != null) {
                iconView.setImageDrawable(icon)
            } else {
                iconView.setImageResource(R.drawable.ic_layers)
            }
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
        private val folderMonogram: ImageView = itemView.findViewById(R.id.folderMonogram)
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
                val mlp = folderMonogram.layoutParams
                mlp.width = scaled
                mlp.height = scaled
                folderMonogram.layoutParams = mlp
            }
            if (ultraMinimalMode) {
                previewGrid.visibility = View.GONE
                folderMonogram.visibility = View.VISIBLE
                folderMonogram.setImageDrawable(
                    com.harissabtulibur.harpalauncher.util.AccentColorHelper.makeMonogramDrawable(
                        itemView.context, folder.name, accentColor, scaled, isFolder = true
                    )
                )
            } else {
                folderMonogram.visibility = View.GONE
                previewGrid.visibility = View.VISIBLE
                miniIcons.forEachIndexed { idx, img ->
                    val app = apps.getOrNull(idx)
                    if (app != null) {
                        img.visibility = View.VISIBLE
                        img.setImageDrawable(app.icon)
                    } else {
                        img.visibility = View.INVISIBLE
                    }
                }
            }
            labelView.text = folder.name
            labelView.textSize = 11f
            labelView.setPadding(
                (2 * itemView.resources.displayMetrics.density).toInt(), 0,
                (2 * itemView.resources.displayMetrics.density).toInt(), 0
            )
            labelView.background = null
            labelView.visibility = if (showLabels) View.VISIBLE else View.GONE
            bindBadge(apps)

            itemView.setOnClickListener { onFolderClick(folder, apps) }
            itemView.setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                if (lockLayout) {
                    // Saat Kunci Layout aktif, jangan mulai drag folder; langsung buka opsi terkunci
                    onFolderLongClick(folder, apps)
                    return@setOnLongClickListener true
                }
                val clip = ClipData(
                    "harpa_folder",
                    arrayOf(ClipDescription.MIMETYPE_TEXT_PLAIN),
                    ClipData.Item(folder.id)
                )
                val shadow = View.DragShadowBuilder(if (ultraMinimalMode) folderMonogram else previewGrid)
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
                        !lockLayout && event.clipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true
                    DragEvent.ACTION_DRAG_ENTERED -> {
                        if (!lockLayout) v.alpha = 0.72f
                        true
                    }
                    DragEvent.ACTION_DRAG_EXITED -> {
                        v.alpha = 1f
                        true
                    }
                    DragEvent.ACTION_DROP -> {
                        v.alpha = 1f
                        if (lockLayout) return@setOnDragListener true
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

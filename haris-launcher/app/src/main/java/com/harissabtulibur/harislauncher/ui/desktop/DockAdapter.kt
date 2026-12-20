package com.harissabtulibur.harislauncher.ui.desktop

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harislauncher.R
import com.harissabtulibur.harislauncher.data.AppInfo

class DockAdapter(
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit,
    private val onAddSlotClick: () -> Unit = {}
) : RecyclerView.Adapter<DockAdapter.DockViewHolder>() {

    private var apps: List<AppInfo> = emptyList()
    private var iconSizePercent: Int = 100
    private var maxVisible: Int = 5
    private var showAddSlot: Boolean = true

    fun updateData(apps: List<AppInfo>, iconSizePercent: Int, maxVisible: Int, showAddSlot: Boolean = true) {
        val cappedApps = apps.take(MAX_DOCK_ICONS)
        this.apps = cappedApps
        this.iconSizePercent = iconSizePercent.coerceIn(80, 140)
        val effectiveCap = maxVisible.coerceIn(1, MAX_DOCK_ICONS)
        this.maxVisible = effectiveCap
        this.showAddSlot = showAddSlot && cappedApps.size < MAX_DOCK_ICONS
        notifyDataSetChanged()
    }

    private fun computeAutoBaseDp(totalSlots: Int): Float = when {
        totalSlots <= 3 -> 54f
        totalSlots <= 5 -> 46f
        totalSlots == 6 -> 40f
        else -> 34f
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DockViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_dock_icon, parent, false)
        return DockViewHolder(view)
    }

    override fun onBindViewHolder(holder: DockViewHolder, position: Int) {
        val parentWidth = (holder.itemView.parent as? View)?.width ?: 0
        val slotCount = itemCount.coerceIn(1, MAX_DOCK_ICONS)
        if (parentWidth > 0) {
            holder.itemView.layoutParams = holder.itemView.layoutParams.apply {
                width = (parentWidth / slotCount).coerceAtLeast(1)
            }
        }
        val baseDp = computeAutoBaseDp(slotCount)
        if (position < apps.size) {
            holder.bindApp(apps[position], baseDp)
        } else {
            holder.bindAddSlot(baseDp)
        }
    }

    override fun getItemCount(): Int = apps.size + if (showAddSlot) 1 else 0

    inner class DockViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.dockIcon)

        fun bindApp(app: AppInfo, autoBaseDp: Float) {
            iconView.alpha = 1f
            iconView.setImageDrawable(app.icon)
            iconView.clearColorFilter()
            val scaledPx = ((autoBaseDp * iconSizePercent / 100f) * itemView.resources.displayMetrics.density)
                .toInt()
                .coerceIn((28 * itemView.resources.displayMetrics.density).toInt(), (58 * itemView.resources.displayMetrics.density).toInt())
            iconView.layoutParams = iconView.layoutParams.apply {
                width = scaledPx
                height = scaledPx
            }
            itemView.contentDescription = app.label
            itemView.setOnClickListener { onAppClick(app) }
            itemView.setOnLongClickListener {
                onAppLongClick(app)
                true
            }
        }

        fun bindAddSlot(autoBaseDp: Float) {
            val sizePx = ((autoBaseDp * 0.62f).coerceIn(24f, 34f) * itemView.resources.displayMetrics.density).toInt()
            iconView.layoutParams = iconView.layoutParams.apply {
                width = sizePx
                height = sizePx
            }
            iconView.setImageResource(R.drawable.ic_add)
            iconView.alpha = 0.7f
            itemView.contentDescription = "Pin aplikasi ke Dock"
            itemView.setOnClickListener { onAddSlotClick() }
            itemView.setOnLongClickListener {
                onAddSlotClick()
                true
            }
        }
    }

    companion object {
        const val MAX_DOCK_ICONS = 7
    }
}

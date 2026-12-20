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
        this.apps = apps
        this.iconSizePercent = iconSizePercent.coerceIn(80, 140)
        this.maxVisible = maxVisible.coerceIn(1, 7)
        this.showAddSlot = showAddSlot && apps.size < this.maxVisible
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DockViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_dock_icon, parent, false)
        return DockViewHolder(view)
    }

    override fun onBindViewHolder(holder: DockViewHolder, position: Int) {
        val parentWidth = (holder.itemView.parent as? View)?.width ?: 0
        if (parentWidth > 0) {
            holder.itemView.layoutParams = holder.itemView.layoutParams.apply {
                width = (parentWidth / maxVisible).coerceAtLeast(1)
            }
        }
        if (position < apps.size) {
            holder.bindApp(apps[position])
        } else {
            holder.bindAddSlot()
        }
    }

    override fun getItemCount(): Int = apps.size + if (showAddSlot) 1 else 0

    inner class DockViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.dockIcon)

        fun bindApp(app: AppInfo) {
            iconView.alpha = 1f
            iconView.setImageDrawable(app.icon)
            iconView.clearColorFilter()
            val scaledPx = ((44 * iconSizePercent / 100f) * itemView.resources.displayMetrics.density).toInt()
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

        fun bindAddSlot() {
            val sizePx = (28 * itemView.resources.displayMetrics.density).toInt()
            iconView.layoutParams = iconView.layoutParams.apply {
                width = sizePx
                height = sizePx
            }
            iconView.setImageResource(R.drawable.ic_add)
            iconView.alpha = 0.65f
            itemView.contentDescription = "Pin aplikasi ke Dock"
            itemView.setOnClickListener { onAddSlotClick() }
            itemView.setOnLongClickListener {
                onAddSlotClick()
                true
            }
        }
    }
}

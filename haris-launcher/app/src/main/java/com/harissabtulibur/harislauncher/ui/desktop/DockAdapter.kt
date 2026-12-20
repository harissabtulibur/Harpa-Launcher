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
    private val onAppLongClick: (AppInfo) -> Unit
) : RecyclerView.Adapter<DockAdapter.DockViewHolder>() {

    private var apps: List<AppInfo> = emptyList()
    private var iconSizePercent: Int = 100
    private var maxVisible: Int = 5

    fun updateData(apps: List<AppInfo>, iconSizePercent: Int, maxVisible: Int) {
        this.apps = apps
        this.iconSizePercent = iconSizePercent.coerceIn(80, 140)
        this.maxVisible = maxVisible.coerceIn(1, 7)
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
        holder.bind(apps[position])
    }

    override fun getItemCount(): Int = apps.size

    inner class DockViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.dockIcon)

        fun bind(app: AppInfo) {
            iconView.setImageDrawable(app.icon)
            val scaledPx = ((46 * iconSizePercent / 100f) * itemView.resources.displayMetrics.density).toInt()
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
    }
}

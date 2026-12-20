package com.harissabtulibur.harislauncher.ui.drawer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harislauncher.R
import com.harissabtulibur.harislauncher.data.AppInfo

class AppDrawerAdapter(
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit,
    private val onArrowClick: (AppInfo) -> Unit
) : ListAdapter<AppInfo, AppDrawerAdapter.AppViewHolder>(DiffCallback) {

    private var drawerStyle: String = "vertical"
    private var iconSizePercent: Int = 100
    private var showLabels: Boolean = true

    fun updateConfig(style: String, iconSizePercent: Int, showLabels: Boolean) {
        this.drawerStyle = style
        this.iconSizePercent = iconSizePercent.coerceIn(80, 140)
        this.showLabels = showLabels
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return if (drawerStyle == "list") VIEW_TYPE_LIST else VIEW_TYPE_GRID
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val layout = if (viewType == VIEW_TYPE_LIST) R.layout.item_app_list else R.layout.item_app_icon
        val view = LayoutInflater.from(parent.context).inflate(layout, parent, false)
        return AppViewHolder(view)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class AppViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.appIcon)
        private val labelView: TextView = itemView.findViewById(R.id.appLabel)
        private val packageView: TextView? = itemView.findViewById(R.id.appPackage)
        private val arrowView: ImageView? = itemView.findViewById(R.id.appInfoArrow)

        fun bind(app: AppInfo) {
            iconView.setImageDrawable(app.icon)
            val baseDp = if (drawerStyle == "list") 40 else 50
            val scaledPx = ((baseDp * iconSizePercent / 100f) * itemView.resources.displayMetrics.density).toInt()
            iconView.layoutParams = iconView.layoutParams.apply {
                width = scaledPx
                height = scaledPx
            }

            labelView.text = app.label
            labelView.visibility = if (showLabels || drawerStyle == "list") View.VISIBLE else View.GONE
            packageView?.text = app.packageName

            itemView.setOnClickListener { onAppClick(app) }
            itemView.setOnLongClickListener {
                onAppLongClick(app)
                true
            }
            arrowView?.setOnClickListener { onArrowClick(app) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<AppInfo>() {
        override fun areItemsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean =
            oldItem.packageName == newItem.packageName && oldItem.activityName == newItem.activityName

        override fun areContentsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean =
            oldItem == newItem
    }

    companion object {
        private const val VIEW_TYPE_GRID = 0
        private const val VIEW_TYPE_LIST = 1
    }
}

package com.harissabtulibur.harislauncher.ui.desktop

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harislauncher.R
import com.harissabtulibur.harislauncher.data.AppInfo
import com.harissabtulibur.harislauncher.ui.drawer.AppDrawerAdapter

class DesktopPagerAdapter(
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit,
    private val onEmptyLongClick: () -> Unit
) : RecyclerView.Adapter<DesktopPagerAdapter.PageViewHolder>() {

    private var pages: List<List<AppInfo>> = listOf(emptyList())
    private var columns: Int = 5
    private var iconSizePercent: Int = 100
    private var showLabels: Boolean = true

    fun updateData(
        pages: List<List<AppInfo>>,
        columns: Int,
        iconSizePercent: Int,
        showLabels: Boolean
    ) {
        this.pages = pages
        this.columns = columns.coerceIn(4, 6)
        this.iconSizePercent = iconSizePercent.coerceIn(80, 140)
        this.showLabels = showLabels
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.page_desktop_grid, parent, false)
        return PageViewHolder(view)
    }

    override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
        holder.bind(pages[position])
    }

    override fun getItemCount(): Int = pages.size

    inner class PageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val recyclerView: RecyclerView = itemView.findViewById(R.id.desktopGridRecyclerView)

        fun bind(apps: List<AppInfo>) {
            val adapter = AppDrawerAdapter(
                onAppClick = onAppClick,
                onAppLongClick = onAppLongClick,
                onArrowClick = onAppLongClick
            )
            adapter.updateConfig("vertical", iconSizePercent, showLabels)
            recyclerView.layoutManager = GridLayoutManager(itemView.context, columns)
            recyclerView.adapter = adapter
            adapter.submitList(apps)

            itemView.setOnLongClickListener {
                onEmptyLongClick()
                true
            }
        }
    }
}

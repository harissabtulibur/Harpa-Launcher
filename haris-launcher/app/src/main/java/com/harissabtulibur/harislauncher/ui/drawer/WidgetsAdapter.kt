package com.harissabtulibur.harislauncher.ui.drawer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harislauncher.R
import com.harissabtulibur.harislauncher.data.WidgetInfoItem

class WidgetsAdapter(
    private val onWidgetClick: (WidgetInfoItem) -> Unit
) : RecyclerView.Adapter<WidgetsAdapter.WidgetViewHolder>() {

    private val items = mutableListOf<WidgetInfoItem>()

    fun submitList(list: List<WidgetInfoItem>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WidgetViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_widget_card, parent, false)
        return WidgetViewHolder(view)
    }

    override fun onBindViewHolder(holder: WidgetViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class WidgetViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val preview: ImageView = itemView.findViewById(R.id.widgetPreview)
        private val title: TextView = itemView.findViewById(R.id.widgetTitle)
        private val subtitle: TextView = itemView.findViewById(R.id.widgetSubtitle)

        fun bind(item: WidgetInfoItem) {
            title.text = item.label
            subtitle.text = "${item.minWidthDp} × ${item.minHeightDp} dp · ${item.packageName}"
            if (item.preview != null) {
                preview.setImageDrawable(item.preview)
            } else {
                preview.setImageResource(R.drawable.ic_widgets)
            }
            itemView.setOnClickListener { onWidgetClick(item) }
        }
    }
}

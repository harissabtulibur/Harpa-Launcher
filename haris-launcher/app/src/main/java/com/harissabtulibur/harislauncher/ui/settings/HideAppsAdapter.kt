package com.harissabtulibur.harislauncher.ui.settings

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harislauncher.R
import com.harissabtulibur.harislauncher.data.AppInfo

class HideAppsAdapter(
    private val apps: List<AppInfo>,
    private val selectedHidden: MutableSet<String>
) : RecyclerView.Adapter<HideAppsAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_hide_app, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(apps[position])
    }

    override fun getItemCount(): Int = apps.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val icon: ImageView = itemView.findViewById(R.id.hideAppIcon)
        private val label: TextView = itemView.findViewById(R.id.hideAppLabel)
        private val checkBox: CheckBox = itemView.findViewById(R.id.hideAppCheck)

        fun bind(app: AppInfo) {
            icon.setImageDrawable(app.icon)
            label.text = app.label
            checkBox.isChecked = app.packageName in selectedHidden

            itemView.setOnClickListener {
                val next = !checkBox.isChecked
                checkBox.isChecked = next
                if (next) selectedHidden.add(app.packageName) else selectedHidden.remove(app.packageName)
            }
        }
    }
}

package com.harissabtulibur.harpalauncher.ui.drawer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.AppInfo
import java.util.Locale

class AppDrawerAdapter(
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit,
    private val onArrowClick: (AppInfo) -> Unit
) : RecyclerView.Adapter<AppDrawerAdapter.AppViewHolder>() {

    private val items = mutableListOf<AppInfo>()

    private var drawerStyle: String = "vertical"
    private var iconSizePercent: Int = 100
    private var showLabels: Boolean = true
    private var badgesEnabled: Boolean = true
    private var ultraMinimalMode: Boolean = false
    private var monogramGridMode: Boolean = false
    private var accentColor: String = "blue"
    private var textModeFontSizeSp: Int = 17
    private var drawerTextSizeSp: Int = 12
    private var badgeCounts: Map<String, Int> = emptyMap()

    val currentList: List<AppInfo>
        get() = items.toList()

    fun submitList(newList: List<AppInfo>) {
        items.clear()
        items.addAll(newList)
        notifyDataSetChanged()
    }

    /**
     * Menghapus aplikasi berdasarkan packageName langsung dari list App Drawer
     * dan memanggil notifyItemRemoved agar animasi & refresh instan tanpa restart.
     */
    fun removeAppByPackage(packageName: String): Boolean {
        var removedAny = false
        var idx = items.indexOfFirst { it.packageName == packageName }
        while (idx >= 0) {
            items.removeAt(idx)
            notifyItemRemoved(idx)
            removedAny = true
            idx = items.indexOfFirst { it.packageName == packageName }
        }
        return removedAny
    }

    /**
     * Menambahkan aplikasi baru secara terurut abjad dengan anti-duplikat (cek packageName)
     * dan memanggil notifyItemInserted tanpa crash meski App Drawer sedang terbuka.
     */
    fun insertAppSorted(app: AppInfo): Boolean {
        if (items.any { it.packageName == app.packageName }) return false
        val targetKey = app.label.lowercase(Locale.ROOT)
        val insertIdx = items.indexOfFirst { it.label.lowercase(Locale.ROOT) > targetKey }
            .let { if (it < 0) items.size else it }
        items.add(insertIdx, app)
        notifyItemInserted(insertIdx)
        return true
    }

    private fun getItem(position: Int): AppInfo = items[position]

    override fun getItemCount(): Int = items.size

    fun updateConfig(
        style: String,
        iconSizePercent: Int,
        showLabels: Boolean,
        badgesEnabled: Boolean = this.badgesEnabled,
        ultraMinimalMode: Boolean = this.ultraMinimalMode,
        monogramGridMode: Boolean = false,
        accentColor: String = this.accentColor,
        textModeFontSizeSp: Int = this.textModeFontSizeSp,
        drawerTextSizeSp: Int = this.drawerTextSizeSp
    ) {
        val clamped = iconSizePercent.coerceIn(80, 140)
        val clampedTextSp = textModeFontSizeSp.coerceIn(10, 100)
        val clampedDrawerSp = drawerTextSizeSp.coerceIn(8, 100)
        val cleanAccent = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(accentColor)
        val changed = this.drawerStyle != style ||
            this.iconSizePercent != clamped ||
            this.showLabels != showLabels ||
            this.badgesEnabled != badgesEnabled ||
            this.ultraMinimalMode != ultraMinimalMode ||
            this.monogramGridMode != monogramGridMode ||
            this.accentColor != cleanAccent ||
            this.textModeFontSizeSp != clampedTextSp ||
            this.drawerTextSizeSp != clampedDrawerSp
        this.drawerStyle = style
        this.iconSizePercent = clamped
        this.showLabels = showLabels
        this.badgesEnabled = badgesEnabled
        this.ultraMinimalMode = ultraMinimalMode
        this.monogramGridMode = monogramGridMode
        this.accentColor = cleanAccent
        this.textModeFontSizeSp = clampedTextSp
        this.drawerTextSizeSp = clampedDrawerSp
        if (changed) notifyDataSetChanged()
    }

    fun updateBadges(counts: Map<String, Int>, enabled: Boolean) {
        if (this.badgeCounts == counts && this.badgesEnabled == enabled) return
        val oldCounts = this.badgeCounts
        val toggled = this.badgesEnabled != enabled
        this.badgeCounts = counts
        this.badgesEnabled = enabled
        if (toggled) {
            notifyItemRangeChanged(0, itemCount, PAYLOAD_BADGE)
            return
        }
        for (i in 0 until itemCount) {
            val pkg = getItem(i).packageName
            if ((oldCounts[pkg] ?: 0) != (counts[pkg] ?: 0)) {
                notifyItemChanged(i, PAYLOAD_BADGE)
            }
        }
    }

    override fun getItemViewType(position: Int): Int =
        if (ultraMinimalMode || drawerStyle == "list") VIEW_TYPE_LIST else VIEW_TYPE_GRID

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val layout = if (viewType == VIEW_TYPE_LIST) R.layout.item_app_list else R.layout.item_app_icon
        val view = LayoutInflater.from(parent.context).inflate(layout, parent, false)
        return AppViewHolder(view)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty() && payloads.all { it == PAYLOAD_BADGE }) {
            holder.bindBadge(getItem(position).packageName)
            return
        }
        holder.bind(getItem(position))
    }

    inner class AppViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.appIcon)
        private val labelView: TextView = itemView.findViewById(R.id.appLabel)
        private val badgeView: TextView? = itemView.findViewById(R.id.notifBadge)
        private val packageView: TextView? = itemView.findViewById(R.id.appPackage)
        private val arrowView: ImageView? = itemView.findViewById(R.id.appInfoArrow)
        private var lastIconPx: Int = -1

        fun bind(app: AppInfo) {
            val isListLayout = ultraMinimalMode || drawerStyle == "list"
            val baseDp = if (isListLayout) 40 else 48
            val scaledPx = ((baseDp * iconSizePercent / 100f) * itemView.resources.displayMetrics.density).toInt()
            if (scaledPx != lastIconPx) {
                lastIconPx = scaledPx
                val lp = iconView.layoutParams
                lp.width = scaledPx
                lp.height = scaledPx
                iconView.layoutParams = lp
            }
            if (monogramGridMode && ultraMinimalMode) {
                iconView.visibility = View.VISIBLE
                iconView.setImageDrawable(
                    com.harissabtulibur.harpalauncher.util.AccentColorHelper.makeMonogramDrawable(
                        itemView.context, app.label, accentColor, scaledPx, isFolder = false
                    )
                )
            } else if (ultraMinimalMode) {
                iconView.setImageDrawable(null)
                iconView.visibility = View.GONE
            } else {
                iconView.visibility = View.VISIBLE
                iconView.setImageDrawable(app.icon)
            }

            labelView.text = app.label
            val density = itemView.resources.displayMetrics.density
            if (ultraMinimalMode && !monogramGridMode) {
                labelView.textSize = textModeFontSizeSp.toFloat()
                labelView.setPadding(0, (2 * density).toInt(), 0, (2 * density).toInt())
                itemView.setPadding((16 * density).toInt(), (10 * density).toInt(), (36 * density).toInt(), (10 * density).toInt())
                itemView.layoutParams = itemView.layoutParams?.apply {
                    height = ViewGroup.LayoutParams.WRAP_CONTENT
                }
            } else if (monogramGridMode) {
                labelView.textSize = drawerTextSizeSp.coerceIn(8, 100).toFloat()
                labelView.setPadding((2 * density).toInt(), 0, (2 * density).toInt(), 0)
                itemView.setPadding(0, (8 * density).toInt(), 0, (8 * density).toInt())
                itemView.layoutParams = itemView.layoutParams?.apply {
                    height = ViewGroup.LayoutParams.WRAP_CONTENT
                }
            } else {
                labelView.textSize = drawerTextSizeSp.toFloat()
                if (drawerStyle == "list") {
                    labelView.setPadding(0, 0, 0, 0)
                    itemView.setPadding((12 * density).toInt(), (6 * density).toInt(), (12 * density).toInt(), (6 * density).toInt())
                    itemView.layoutParams = itemView.layoutParams?.apply {
                        height = if (drawerTextSizeSp > 24) ViewGroup.LayoutParams.WRAP_CONTENT else (64 * density).toInt()
                    }
                } else {
                    labelView.setPadding((2 * density).toInt(), 0, (2 * density).toInt(), 0)
                    itemView.setPadding(0, (8 * density).toInt(), 0, (8 * density).toInt())
                    itemView.layoutParams = itemView.layoutParams?.apply {
                        height = ViewGroup.LayoutParams.WRAP_CONTENT
                    }
                }
            }
            val labelVis = if (ultraMinimalMode || showLabels || drawerStyle == "list") View.VISIBLE else View.GONE
            if (labelView.visibility != labelVis) labelView.visibility = labelVis
            packageView?.text = app.packageName
            packageView?.visibility = if (ultraMinimalMode || monogramGridMode) View.GONE else View.VISIBLE
            arrowView?.visibility = if (ultraMinimalMode || monogramGridMode) View.GONE else View.VISIBLE
            if (ultraMinimalMode) {
                badgeView?.visibility = View.GONE
            } else {
                bindBadge(app.packageName)
            }

            itemView.setOnClickListener { onAppClick(app) }
            itemView.setOnLongClickListener {
                onAppLongClick(app)
                true
            }
            arrowView?.setOnClickListener { onArrowClick(app) }
        }

        fun bindBadge(packageName: String) {
            val tv = badgeView ?: return
            val count = if (badgesEnabled) badgeCounts[packageName] ?: 0 else 0
            if (count > 0) {
                tv.text = if (count > 99) "99+" else count.toString()
                if (tv.visibility != View.VISIBLE) tv.visibility = View.VISIBLE
            } else if (tv.visibility != View.GONE) {
                tv.visibility = View.GONE
            }
        }
    }

    companion object {
        private const val VIEW_TYPE_GRID = 0
        private const val VIEW_TYPE_LIST = 1
        private const val PAYLOAD_BADGE = "badge"
    }
}

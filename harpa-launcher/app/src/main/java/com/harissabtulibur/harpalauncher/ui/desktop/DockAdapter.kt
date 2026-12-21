package com.harissabtulibur.harpalauncher.ui.desktop

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.AppInfo
import java.util.Collections

class DockAdapter(
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit,
    private val onAddSlotClick: () -> Unit = {}
) : RecyclerView.Adapter<DockAdapter.DockViewHolder>() {

    private var apps: MutableList<AppInfo> = mutableListOf()
    private var iconSizePercent: Int = 100
    private var maxVisible: Int = 5
    private var showAddSlot: Boolean = true
    private var badgesEnabled: Boolean = true
    private var ultraMinimalMode: Boolean = false
    private var textModeFontSizeSp: Int = 17
    private var accentColor: String = "blue"
    private var badgeCounts: Map<String, Int> = emptyMap()

    fun updateData(
        apps: List<AppInfo>,
        iconSizePercent: Int,
        maxVisible: Int,
        showAddSlot: Boolean = true,
        ultraMinimalMode: Boolean = false,
        accentColor: String = "blue",
        textModeFontSizeSp: Int = 17
    ) {
        val cappedApps = apps.take(MAX_DOCK_ICONS)
        val clampedSize = iconSizePercent.coerceIn(80, 140)
        val clampedTextSp = textModeFontSizeSp.coerceIn(10, 100)
        val effectiveCap = maxVisible.coerceIn(1, MAX_DOCK_ICONS)
        val nextShowAdd = showAddSlot && cappedApps.size < MAX_DOCK_ICONS
        val cleanAccent = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(accentColor)
        val samePkgs = this.apps.map { it.packageName } == cappedApps.map { it.packageName }
        val sameCfg = this.iconSizePercent == clampedSize &&
            this.maxVisible == effectiveCap &&
            this.showAddSlot == nextShowAdd &&
            this.ultraMinimalMode == ultraMinimalMode &&
            this.textModeFontSizeSp == clampedTextSp &&
            this.accentColor == cleanAccent
        this.apps = cappedApps.toMutableList()
        this.iconSizePercent = clampedSize
        this.maxVisible = effectiveCap
        this.showAddSlot = nextShowAdd
        this.ultraMinimalMode = ultraMinimalMode
        this.textModeFontSizeSp = clampedTextSp
        this.accentColor = cleanAccent
        if (!samePkgs || !sameCfg) notifyDataSetChanged()
    }

    fun updateBadges(counts: Map<String, Int>, enabled: Boolean) {
        if (this.badgeCounts == counts && this.badgesEnabled == enabled) return
        val oldCounts = this.badgeCounts
        val toggled = this.badgesEnabled != enabled
        this.badgeCounts = counts
        this.badgesEnabled = enabled
        for (i in apps.indices) {
            val pkg = apps[i].packageName
            if (toggled || (oldCounts[pkg] ?: 0) != (counts[pkg] ?: 0)) {
                notifyItemChanged(i, PAYLOAD_BADGE)
            }
        }
    }

    fun isAppPosition(position: Int): Boolean = position in apps.indices

    fun moveItem(fromPos: Int, toPos: Int): Boolean {
        if (fromPos !in apps.indices || toPos !in apps.indices || fromPos == toPos) return false
        Collections.swap(apps, fromPos, toPos)
        notifyItemMoved(fromPos, toPos)
        return true
    }

    fun getCurrentPackages(): List<String> = apps.map { it.packageName }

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
            val targetW = (parentWidth / slotCount).coerceAtLeast(1)
            val lp = holder.itemView.layoutParams
            if (lp.width != targetW) {
                lp.width = targetW
                holder.itemView.layoutParams = lp
            }
        }
        val baseDp = computeAutoBaseDp(slotCount)
        if (position < apps.size) {
            holder.bindApp(apps[position], baseDp)
        } else {
            holder.bindAddSlot(baseDp)
        }
    }

    override fun onBindViewHolder(holder: DockViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isNotEmpty() && payloads.all { it == PAYLOAD_BADGE } && position < apps.size) {
            holder.bindBadge(apps[position].packageName)
            return
        }
        onBindViewHolder(holder, position)
    }

    override fun getItemCount(): Int = apps.size + if (showAddSlot) 1 else 0

    inner class DockViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: ImageView = itemView.findViewById(R.id.dockIcon)
        private val textLabelView: TextView = itemView.findViewById(R.id.dockTextLabel)
        private val badgeView: TextView = itemView.findViewById(R.id.dockNotifBadge)
        private var lastIconPx: Int = -1

        fun bindApp(app: AppInfo, autoBaseDp: Float) {
            val density = itemView.resources.displayMetrics.density
            val effectiveBase = if (ultraMinimalMode) (autoBaseDp * 0.86f).coerceAtLeast(28f) else autoBaseDp
            val scaledPx = ((effectiveBase * iconSizePercent / 100f) * density)
                .toInt()
                .coerceIn((28 * density).toInt(), ((if (ultraMinimalMode) 48 else 58) * density).toInt())
            if (scaledPx != lastIconPx) {
                lastIconPx = scaledPx
                val lp = iconView.layoutParams
                lp.width = scaledPx
                lp.height = scaledPx
                iconView.layoutParams = lp
            }
            iconView.visibility = View.VISIBLE
            iconView.alpha = 1f
            iconView.clearColorFilter()
            if (ultraMinimalMode) {
                iconView.setImageDrawable(
                    com.harissabtulibur.harpalauncher.util.AccentColorHelper.makeMonogramDrawable(
                        itemView.context, app.label, accentColor, scaledPx, isFolder = false
                    )
                )
                val dockLabelSp = (textModeFontSizeSp * 0.62f).coerceIn(8.5f, 13f)
                textLabelView.text = app.label
                textLabelView.textSize = dockLabelSp
                textLabelView.alpha = 1f
                textLabelView.visibility = View.VISIBLE
            } else {
                iconView.setImageDrawable(app.icon)
                textLabelView.visibility = View.GONE
            }
            bindBadge(app.packageName)
            itemView.contentDescription = app.label
            itemView.setOnClickListener { onAppClick(app) }
            itemView.setOnLongClickListener {
                onAppLongClick(app)
                true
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

        fun bindAddSlot(autoBaseDp: Float) {
            val density = itemView.resources.displayMetrics.density
            val sizePx = ((autoBaseDp * 0.62f).coerceIn(24f, 34f) * density).toInt()
            if (sizePx != lastIconPx) {
                lastIconPx = sizePx
                val lp = iconView.layoutParams
                lp.width = sizePx
                lp.height = sizePx
                iconView.layoutParams = lp
            }
            if (ultraMinimalMode) {
                val dockLabelSp = (textModeFontSizeSp * 0.62f).coerceIn(8.5f, 13f)
                textLabelView.text = "Tambah"
                textLabelView.textSize = dockLabelSp
                textLabelView.alpha = 0.7f
                textLabelView.visibility = View.VISIBLE
            } else {
                textLabelView.visibility = View.GONE
            }
            iconView.visibility = View.VISIBLE
            iconView.setImageResource(R.drawable.ic_add)
            iconView.alpha = 0.7f
            badgeView.visibility = View.GONE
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
        private const val PAYLOAD_BADGE = "badge"
    }
}

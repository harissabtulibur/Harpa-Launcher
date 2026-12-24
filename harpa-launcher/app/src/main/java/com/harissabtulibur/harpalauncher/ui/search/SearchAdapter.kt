package com.harissabtulibur.harpalauncher.ui.search

import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.ActivityEntryItem
import com.harissabtulibur.harpalauncher.data.AppInfo
import com.harissabtulibur.harpalauncher.data.ContactSearchItem
import com.harissabtulibur.harpalauncher.data.FileCategory
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import com.harissabtulibur.harpalauncher.data.NovaActionItem
import com.harissabtulibur.harpalauncher.data.SearchResultItem
import com.harissabtulibur.harpalauncher.data.SystemSettingItem
import com.harissabtulibur.harpalauncher.util.FileActionsHelper
import com.harissabtulibur.harpalauncher.util.FolderOpener
import android.content.Context

class SearchAdapter(
    private val onActionClick: (NovaActionItem) -> Unit,
    private val onSmartIntentClick: (SearchResultItem.SmartIntent) -> Unit,
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppArrowClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit,
    private val onActivityClick: (ActivityEntryItem) -> Unit,
    private val onContactClick: (ContactSearchItem) -> Unit,
    private val onSettingClick: (SystemSettingItem) -> Unit,
    private val onFileClick: (IndexedFileItem) -> Unit,
    private val onFileLongClick: (IndexedFileItem) -> Unit,
    private val onWebFallbackClick: (String) -> Unit,
    private val customIconProvider: (String) -> Drawable? = { null }
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val items = mutableListOf<SearchResultItem>()
    private var ultraMinimalMode: Boolean = false
    private var accentColor: String = "blue"
    private var themeColor: String = "blue"

    fun updateConfig(ultraMinimalMode: Boolean, accentColor: String) {
        val cleanAccent = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(accentColor)
        if (this.ultraMinimalMode != ultraMinimalMode || this.accentColor != cleanAccent) {
            this.ultraMinimalMode = ultraMinimalMode
            this.accentColor = cleanAccent
            notifyDataSetChanged()
        }
    }

    fun updateThemeColor(colorId: String) {
        val clean = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(colorId)
        if (this.themeColor != clean) {
            this.themeColor = clean
            notifyDataSetChanged()
        }
    }

    fun submitList(newItems: List<SearchResultItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    fun removePackage(packageName: String): Boolean {
        val before = items.size
        items.removeAll { item ->
            (item is SearchResultItem.App && item.app.packageName == packageName) ||
                (item is SearchResultItem.ActivityEntry && item.entry.packageName == packageName)
        }
        val changed = items.size != before
        if (changed) {
            notifyDataSetChanged()
        }
        return changed
    }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is SearchResultItem.Header -> TYPE_HEADER
        else -> TYPE_ROW
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderViewHolder(inflater.inflate(R.layout.item_search_header, parent, false))
        } else {
            RowViewHolder(inflater.inflate(R.layout.item_search_result, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is SearchResultItem.Header -> (holder as HeaderViewHolder).bind(item)
            else -> (holder as RowViewHolder).bind(item)
        }
    }

    override fun getItemCount(): Int = items.size

    class HeaderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val title: TextView = itemView.findViewById(R.id.searchHeaderTitle)
        private val count: TextView = itemView.findViewById(R.id.searchHeaderCount)
        fun bind(header: SearchResultItem.Header) {
            title.text = header.title
            count.text = header.count.toString()
        }
    }

    inner class RowViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val icon: ImageView = itemView.findViewById(R.id.searchItemIcon)
        private val title: TextView = itemView.findViewById(R.id.searchItemTitle)
        private val subtitle: TextView = itemView.findViewById(R.id.searchItemSubtitle)
        private val arrow: ImageView = itemView.findViewById(R.id.searchItemArrow)

        private fun bindMonogram(label: String, isFolder: Boolean = false) {
            icon.imageTintList = null
            val sizePx = (40 * itemView.resources.displayMetrics.density).toInt()
            icon.setImageDrawable(
                com.harissabtulibur.harpalauncher.util.AccentColorHelper.makeMonogramDrawable(
                    itemView.context, label, accentColor, sizePx, isFolder = isFolder
                )
            )
        }

        fun bind(item: SearchResultItem) {
            val palette = com.harissabtulibur.harpalauncher.util.ThemeManager.getPalette(themeColor)
            val themeTint = android.content.res.ColorStateList.valueOf(palette.iconTint)
            arrow.visibility = View.VISIBLE
            arrow.imageTintList = themeTint
            itemView.setOnLongClickListener(null)

            when (item) {
                is SearchResultItem.NovaAction -> {
                    if (ultraMinimalMode) {
                        bindMonogram(item.action.title)
                    } else {
                        icon.setImageResource(item.action.iconRes)
                        icon.imageTintList = themeTint
                    }
                    title.text = item.action.title
                    subtitle.text = item.action.subtitle
                    itemView.setOnClickListener { onActionClick(item.action) }
                    arrow.setOnClickListener { onActionClick(item.action) }
                }

                is SearchResultItem.SmartIntent -> {
                    if (ultraMinimalMode) {
                        bindMonogram(item.title)
                    } else if (item.targetType.startsWith("custom:") && item.customPackage.isNotBlank()) {
                        val customDrawable = customIconProvider(item.customPackage)
                        if (customDrawable != null) {
                            icon.imageTintList = null
                            icon.setImageDrawable(customDrawable)
                        } else {
                            icon.setImageResource(R.drawable.ic_search)
                            icon.imageTintList = themeTint
                        }
                    } else {
                        val isBrandIcon = item.targetType in setOf("youtube", "chrome", "whatsapp", "google", "shopee", "tokopedia")
                        icon.setImageResource(
                            when (item.targetType) {
                                "youtube" -> R.drawable.ic_youtube
                                "chrome" -> R.drawable.ic_chrome
                                "whatsapp" -> R.drawable.ic_whatsapp
                                "google" -> R.drawable.ic_google
                                "shopee" -> R.drawable.ic_shopee
                                "tokopedia" -> R.drawable.ic_tokopedia
                                "gmail" -> R.drawable.ic_mail
                                "maps" -> R.drawable.ic_layers
                                "spotify" -> R.drawable.ic_file_audio
                                "playstore" -> R.drawable.ic_apps
                                else -> R.drawable.ic_search
                            }
                        )
                        icon.imageTintList = if (isBrandIcon) null else themeTint
                    }
                    title.text = item.title
                    subtitle.text = item.subtitle
                    itemView.setOnClickListener { onSmartIntentClick(item) }
                    arrow.setOnClickListener { onSmartIntentClick(item) }
                }

                is SearchResultItem.App -> {
                    if (ultraMinimalMode) {
                        bindMonogram(item.app.label)
                    } else {
                        icon.imageTintList = null
                        icon.setImageDrawable(item.app.icon)
                    }
                    title.text = item.app.label
                    subtitle.text = "${item.app.packageName} · Ketuk: Buka · Tahan: Menu HUD"
                    itemView.setOnClickListener { onAppClick(item.app) }
                    arrow.setOnClickListener { onAppArrowClick(item.app) }
                    itemView.setOnLongClickListener {
                        onAppLongClick(item.app)
                        true
                    }
                }

                is SearchResultItem.ActivityEntry -> {
                    val entry = item.entry
                    if (ultraMinimalMode) {
                        bindMonogram(entry.displayTitle)
                    } else if (entry.icon != null) {
                        icon.imageTintList = null
                        icon.setImageDrawable(entry.icon)
                    } else {
                        icon.setImageResource(R.drawable.ic_layers)
                        icon.imageTintList = themeTint
                    }
                    title.text = entry.displayTitle
                    val statusTag = if (entry.exported) "Exported" else "System"
                    subtitle.text = "${entry.shortClassName} · ${entry.packageName} ($statusTag)"
                    itemView.setOnClickListener { onActivityClick(entry) }
                    arrow.setOnClickListener { onActivityClick(entry) }
                }

                is SearchResultItem.Contact -> {
                    val c = item.contact
                    if (ultraMinimalMode) {
                        bindMonogram(c.displayName)
                    } else {
                        icon.setImageResource(if (c.isWhatsApp) R.drawable.ic_whatsapp else R.drawable.ic_person)
                        icon.imageTintList = if (c.isWhatsApp) null else themeTint
                    }
                    title.text = c.displayName
                    val parts = buildList {
                        if (c.phoneNumber.isNotBlank()) add(c.phoneNumber)
                        if (c.isWhatsApp) add("WhatsApp")
                        if (c.email.isNotBlank()) add(c.email)
                    }
                    subtitle.text = parts.joinToString(" · ")
                    itemView.setOnClickListener { onContactClick(c) }
                    arrow.setOnClickListener { onContactClick(c) }
                }

                is SearchResultItem.Setting -> {
                    if (ultraMinimalMode) {
                        bindMonogram(item.setting.title)
                    } else {
                        icon.setImageResource(R.drawable.ic_settings_gear)
                        icon.imageTintList = themeTint
                    }
                    title.text = item.setting.title
                    subtitle.text = "${item.setting.category} · ${item.setting.subtitle}"
                    itemView.setOnClickListener { onSettingClick(item.setting) }
                    arrow.setOnClickListener { onSettingClick(item.setting) }
                }

                is SearchResultItem.FileEntry -> {
                    val file = item.file
                    if (ultraMinimalMode) {
                        bindMonogram(file.extension.ifBlank { file.name }, isFolder = false)
                    } else {
                        icon.setImageResource(resolveFileIcon(file.category))
                        icon.imageTintList = themeTint
                    }
                    title.text = file.name
                    subtitle.text = "${FileActionsHelper.formatSize(file.sizeBytes)} · ${file.folderName} · .${file.extension}"
                    itemView.setOnClickListener { onFileClick(file) }
                    arrow.setOnClickListener { onFileLongClick(file) }
                    itemView.setOnLongClickListener {
                        onFileLongClick(file)
                        true
                    }
                }

                is SearchResultItem.WebFallback -> {
                    if (ultraMinimalMode) {
                        bindMonogram("G")
                    } else {
                        icon.setImageResource(R.drawable.ic_search)
                        icon.imageTintList = themeTint
                    }
                    title.text = "Cari di Google: ${item.query}"
                    subtitle.text = "Tidak ada hasil lokal yang cocok"
                    itemView.setOnClickListener { onWebFallbackClick(item.query) }
                    arrow.setOnClickListener { onWebFallbackClick(item.query) }
                }

                is SearchResultItem.Header -> Unit
            }
        }

        private fun resolveFileIcon(category: FileCategory): Int = when (category) {
            FileCategory.IMAGE -> R.drawable.ic_file_image
            FileCategory.VIDEO -> R.drawable.ic_file_video
            FileCategory.AUDIO -> R.drawable.ic_file_audio
            FileCategory.DOCUMENT -> R.drawable.ic_file_doc
            FileCategory.APK -> R.drawable.ic_file_apk
            else -> R.drawable.ic_file_generic
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ROW = 1

        fun openFolder(context: Context, file: IndexedFileItem) {
            FolderOpener.openFolderUniversal(context, file.path.ifBlank { file.folderName })
        }
    }
}

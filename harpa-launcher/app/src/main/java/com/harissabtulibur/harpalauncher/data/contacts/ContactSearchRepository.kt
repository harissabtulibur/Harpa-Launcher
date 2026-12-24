package com.harissabtulibur.harpalauncher.data.contacts

import android.Manifest
import android.app.SearchManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.harissabtulibur.harpalauncher.data.ContactSearchItem
import com.harissabtulibur.harpalauncher.data.db.WhatsAppChatDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class ContactSearchRepository(
    private val context: Context,
    private val whatsAppChatDao: WhatsAppChatDao? = null
) {

    fun hasContactsPermission(): Boolean {
        return runCatching {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    /**
     * Exact-first WhatsApp & Contact search!
     * Fixes the bug where searching "whatsapp ibu" missed the contact "Ibu" due to
     * early cursor truncation before relevance ranking.
     */
    suspend fun searchContacts(
        rawQuery: String,
        limit: Int = 25,
        whatsAppOnly: Boolean = false
    ): List<ContactSearchItem> = withContext(Dispatchers.IO) {
        val trimmed = rawQuery.trim()
        val waPrefixQuery = parseWhatsAppQuery(trimmed)
        val filterWaOnly = whatsAppOnly || waPrefixQuery != null
        val query = (waPrefixQuery ?: trimmed).lowercase(Locale.ROOT)

        data class ScoredContact(val score: Int, val nameLen: Int, val item: ContactSearchItem)

        val candidates = mutableListOf<ScoredContact>()
        val seenKeys = mutableSetOf<String>()

        fun scoreMatch(displayName: String, phone: String, email: String, isWa: Boolean): Int? {
            if (filterWaOnly && !isWa) return null
            if (query.isEmpty() || query == "wa" || query == "whatsapp") {
                return if (isWa) 1 else 3
            }
            val nLower = displayName.lowercase(Locale.ROOT)
            val normPhone = normalizePhone(phone)
            val rawDigits = phone.filter { it.isDigit() }
            val emailLower = email.lowercase(Locale.ROOT)
            val words = nLower.split(" ", "-", "_", ".").filter { it.isNotBlank() }

            return when {
                nLower == query -> 0
                nLower.startsWith(query) -> 1
                words.any { it == query || it.startsWith(query) } -> 2
                nLower.contains(query) -> 3
                normPhone.contains(query) || rawDigits.contains(query) -> 4
                emailLower.contains(query) -> 5
                else -> null
            }
        }

        // 1. Load WhatsApp MIME profiles from ContactsContract.Data (includes direct waDataId!)
        val waProfiles = if (hasContactsPermission()) loadWhatsAppProfiles() else emptyList()
        val waByContactId = waProfiles.associateBy { it.contactId }
        val waByPhoneTail = waProfiles
            .filter { it.phoneTail.length >= 7 }
            .associateBy { it.phoneTail }

        // 2. Directly add ALL registered WhatsApp contact rows matching query (even if missing in Phone table!)
        for (wa in waProfiles) {
            val score = scoreMatch(wa.displayName, wa.phoneDigits, "", true) ?: continue
            val key = "${wa.displayName.lowercase(Locale.ROOT)}:${wa.phoneTail}"
            if (seenKeys.add(key)) {
                candidates.add(
                    ScoredContact(
                        score = score,
                        nameLen = wa.displayName.length,
                        item = ContactSearchItem(
                            id = wa.contactId,
                            displayName = wa.displayName,
                            phoneNumber = wa.phoneDigits,
                            isWhatsApp = true,
                            email = "",
                            waDataId = wa.dataId
                        )
                    )
                )
            }
        }

        // 3. Search device Phone table completely (NO early stop before scoring!)
        val phoneBookByLowerName = mutableMapOf<String, String>()
        if (hasContactsPermission()) {
            val emailByContactId = loadEmailsByContactId()
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            try {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    if (idIdx < 0 || nameIdx < 0 || numIdx < 0) return@use

                    while (cursor.moveToNext()) {
                        val id = cursor.getString(idIdx).orEmpty()
                        val name = cursor.getString(nameIdx).orEmpty().trim()
                        val phone = cursor.getString(numIdx).orEmpty().trim()
                        if (name.isBlank()) continue

                        val lowerName = name.lowercase(Locale.ROOT)
                        if (phone.isNotBlank() && !phoneBookByLowerName.containsKey(lowerName)) {
                            phoneBookByLowerName[lowerName] = phone
                        }

                        val tail = normalizePhone(phone).takeLast(9)
                        val waProfile = waByContactId[id] ?: if (tail.length >= 7) waByPhoneTail[tail] else null
                        val isWa = waProfile != null
                        val email = emailByContactId[id].orEmpty()

                        val score = scoreMatch(name, phone, email, isWa) ?: continue
                        val key = "$lowerName:$tail"
                        if (seenKeys.add(key)) {
                            candidates.add(
                                ScoredContact(
                                    score = score,
                                    nameLen = name.length,
                                    item = ContactSearchItem(
                                        id = id,
                                        displayName = name,
                                        phoneNumber = phone,
                                        isWhatsApp = isWa,
                                        email = email,
                                        waDataId = waProfile?.dataId.orEmpty()
                                    )
                                )
                            )
                        }
                    }
                }
            } catch (_: Throwable) {
                // Safe fallback on restricted ROM permissions
            }
        }

        // 4. Add indexed WhatsApp notification chats (exact/name matches ranked properly, never burying contacts!)
        val indexedChats = runCatching {
            val dao = whatsAppChatDao ?: return@runCatching emptyList()
            if (query.isEmpty() || query == "wa" || query == "whatsapp") {
                dao.getRecentChats(15)
            } else {
                dao.searchChats(query, 15)
            }
        }.getOrDefault(emptyList())

        for (chat in indexedChats) {
            val display = if (chat.conversationTitle.isNotBlank() && chat.conversationTitle != chat.senderName) {
                "${chat.conversationTitle} (${chat.senderName})"
            } else {
                chat.senderName
            }
            val resolvedPhone = chat.phoneDigits.ifBlank {
                phoneBookByLowerName[chat.senderLower].orEmpty()
            }
            val baseScore = scoreMatch(display, resolvedPhone, chat.lastMessage, true) ?: continue
            // Exact/prefix chat name stays high; message-only match drops below real contacts
            val adjustedScore = if (baseScore >= 5) 6 else baseScore
            val tail = normalizePhone(resolvedPhone).takeLast(9)
            val key = "${display.lowercase(Locale.ROOT)}:$tail"
            if (seenKeys.add(key)) {
                candidates.add(
                    ScoredContact(
                        score = adjustedScore,
                        nameLen = display.length,
                        item = ContactSearchItem(
                            id = "wa_chat_${chat.chatKey}",
                            displayName = display,
                            phoneNumber = resolvedPhone,
                            isWhatsApp = true,
                            email = if (chat.lastMessage.isNotBlank()) "Chat: ${chat.lastMessage}" else "Riwayat WhatsApp",
                            waDataId = waByPhoneTail[tail]?.dataId.orEmpty()
                        )
                    )
                )
            }
        }

        // Sort strictly: score ASC -> WhatsApp registered first -> shorter name first -> alphabetical
        candidates
            .sortedWith(
                compareBy<ScoredContact> { it.score }
                    .thenByDescending { it.item.isWhatsApp }
                    .thenBy { it.nameLen }
                    .thenBy { it.item.displayName.lowercase(Locale.ROOT) }
            )
            .map { it.item }
            .take(limit)
    }

    private data class WhatsAppProfileRow(
        val dataId: String,
        val contactId: String,
        val displayName: String,
        val phoneDigits: String,
        val phoneTail: String
    )

    private fun loadWhatsAppProfiles(): List<WhatsAppProfileRow> {
        val list = mutableListOf<WhatsAppProfileRow>()
        val projection = arrayOf(
            ContactsContract.Data._ID,
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.DISPLAY_NAME,
            ContactsContract.Data.DATA1,
            ContactsContract.Data.MIMETYPE
        )
        val selection = "${ContactsContract.Data.MIMETYPE} IN (?, ?, ?, ?)"
        val selectionArgs = arrayOf(
            "vnd.android.cursor.item/vnd.com.whatsapp.profile",
            "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile",
            "vnd.android.cursor.item/vnd.com.whatsapp.voip.call",
            "vnd.android.cursor.item/vnd.com.whatsapp.video.call"
        )
        val seen = mutableSetOf<String>()

        try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val dataIdIdx = cursor.getColumnIndex(ContactsContract.Data._ID)
                val contactIdIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Data.DISPLAY_NAME)
                val data1Idx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)

                while (cursor.moveToNext()) {
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    val dataId = if (dataIdIdx >= 0) cursor.getString(dataIdIdx).orEmpty() else ""
                    val contactId = if (contactIdIdx >= 0) cursor.getString(contactIdIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val raw = if (data1Idx >= 0) cursor.getString(data1Idx).orEmpty() else ""
                    val digits = raw.substringBefore("@").filter { it.isDigit() }
                    val tail = if (digits.length >= 7) digits.takeLast(9) else ""

                    if (name.isBlank() && digits.isBlank()) continue
                    val key = "$contactId:$tail"
                    // Prefer chat profile MIME over voip/video call row
                    val isPrimaryProfile = mime.endsWith(".profile")
                    if (key in seen && !isPrimaryProfile) continue
                    seen.add(key)

                    list.add(
                        WhatsAppProfileRow(
                            dataId = if (isPrimaryProfile) dataId else "",
                            contactId = contactId,
                            displayName = name.ifBlank { digits },
                            phoneDigits = digits,
                            phoneTail = tail
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            // Safe fallback on MIUI/HyperOS
        }
        return list
    }

    private fun loadEmailsByContactId(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Email.CONTACT_ID,
            ContactsContract.CommonDataKinds.Email.ADDRESS
        )
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.CONTACT_ID)
                val mailIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                if (idIdx < 0 || mailIdx < 0) return@use
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx).orEmpty()
                    val mail = cursor.getString(mailIdx).orEmpty()
                    if (id.isNotBlank() && mail.isNotBlank() && !map.containsKey(id)) {
                        map[id] = mail
                    }
                }
            }
        } catch (_: Throwable) {
            // Safe fallback
        }
        return map
    }

    companion object {
        fun normalizePhone(phone: String): String {
            val digits = phone.filter { it.isDigit() }
            return when {
                digits.startsWith("0") && digits.length >= 9 -> "62" + digits.drop(1)
                else -> digits
            }
        }

        val PRESET_KEYWORDS: List<com.harissabtulibur.harpalauncher.data.KeywordPresetInfo> = listOf(
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("youtube", listOf("youtube", "yt"), "YouTube", "com.google.android.youtube", "youtube deddy corbuzier", "Buka & cari video langsung di YouTube"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("gmail", listOf("gmail", "email", "mail"), "Gmail", "com.google.android.gm", "gmail tagihan", "Cari email aktif atau kirim email di Gmail"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("chatgpt", listOf("chatgpt", "gpt"), "ChatGPT", "com.openai.chatgpt", "chatgpt resep rendang", "Buka ChatGPT & kirim prompt langsung"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("whatsapp", listOf("whatsapp", "wa"), "WhatsApp", "com.whatsapp", "wa ibu", "Cari kontak terdaftar & riwayat chat WhatsApp"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("chrome", listOf("chrome"), "Chrome", "com.android.chrome", "chrome berita hari ini", "Buka URL atau pencarian di Chrome"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("google", listOf("google"), "Google", "com.google.android.googlequicksearchbox", "google cuaca jakarta", "Cari informasi langsung di Google"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("shopee", listOf("shopee"), "Shopee", "com.shopee.id", "shopee keyboard mechanical", "Cari produk langsung di Shopee"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("tokopedia", listOf("tokopedia", "tokped"), "Tokopedia", "com.tokopedia.tkpd", "tokped ssd nvme", "Cari produk langsung di Tokopedia"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("maps", listOf("maps"), "Google Maps", "com.google.android.apps.maps", "maps spbu terdekat", "Cari lokasi & rute di Maps"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("spotify", listOf("spotify"), "Spotify", "com.spotify.music", "spotify tulus", "Cari lagu & artis di Spotify"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("playstore", listOf("playstore"), "Play Store", "com.android.vending", "playstore kalkulator", "Cari aplikasi di Google Play Store"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("tiktok", listOf("tiktok", "tt"), "TikTok", "com.ss.android.ugc.trill", "tiktok resep kopi", "Cari video langsung di TikTok"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("instagram", listOf("instagram", "ig"), "Instagram", "com.instagram.android", "ig nasa", "Cari akun/pencarian di Instagram"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("telegram", listOf("telegram", "tg"), "Telegram", "org.telegram.messenger", "telegram android dev", "Buka pencarian/profil di Telegram"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("github", listOf("github", "gh"), "GitHub", "com.github.android", "github harpa-launcher", "Cari repositori di GitHub"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("lazada", listOf("lazada"), "Lazada", "com.lazada.android", "lazada headset", "Cari produk di Lazada"),
            com.harissabtulibur.harpalauncher.data.KeywordPresetInfo("blibli", listOf("blibli"), "Blibli", "blibli.mobile.commerce", "blibli laptop", "Cari produk di Blibli")
        )

        fun parseCommandPrefix(
            rawText: String,
            customKeywords: List<com.harissabtulibur.harpalauncher.data.CustomSearchKeyword> = emptyList(),
            disabledBuiltIn: Set<String> = emptySet(),
            extraAppKeywords: List<com.harissabtulibur.harpalauncher.data.CustomSearchKeyword> = emptyList()
        ): Pair<String, String>? {
            val lower = rawText.lowercase(Locale.ROOT)
            // Custom user-defined keywords take highest priority
            for (ck in customKeywords) {
                val kw = ck.keyword.trim().lowercase(Locale.ROOT)
                if (kw.isNotBlank() && lower.startsWith("$kw ")) {
                    return "custom:$kw" to rawText.substring(kw.length + 1)
                }
            }
            // Built-in preset keywords (filtered by disabledBuiltIn)
            for (preset in PRESET_KEYWORDS) {
                if (preset.key in disabledBuiltIn) continue
                for (alias in preset.aliases) {
                    val p = "$alias "
                    if (lower.startsWith(p)) {
                        return preset.key to rawText.substring(p.length)
                    }
                }
            }
            // Installed apps checked in Settings keyword checklist
            for (appKw in extraAppKeywords) {
                val kw = appKw.keyword.trim().lowercase(Locale.ROOT)
                if (kw.isNotBlank() && lower.startsWith("$kw ")) {
                    return "custom:$kw" to rawText.substring(kw.length + 1)
                }
            }
            return null
        }

        fun openCustomKeywordAction(
            context: Context,
            keyword: com.harissabtulibur.harpalauncher.data.CustomSearchKeyword,
            query: String
        ) {
            val trimmed = query.trim()
            val tpl = keyword.searchUrlTemplate.trim()
            if (tpl.isNotEmpty() && trimmed.isNotEmpty()) {
                val url = if (tpl.contains("{q}")) {
                    tpl.replace("{q}", Uri.encode(trimmed))
                } else {
                    tpl + Uri.encode(trimmed)
                }
                val appUriIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    setPackage(keyword.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(appUriIntent) }.isSuccess) return
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(webIntent) }.isSuccess) return
            }
            if (trimmed.isNotEmpty()) {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage(keyword.packageName)
                    putExtra(Intent.EXTRA_TEXT, trimmed)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(sendIntent) }.isSuccess) return
            }
            val launch = context.packageManager.getLaunchIntentForPackage(keyword.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(launch) }
            } else {
                Toast.makeText(context, "Aplikasi ${keyword.label} tidak ditemukan", Toast.LENGTH_SHORT).show()
            }
        }

        fun parseYouTubeQuery(rawQuery: String): String? {
            val trimmed = rawQuery.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            return when {
                lower.startsWith("youtube ") -> trimmed.substringAfter(" ").trim().takeIf { it.isNotEmpty() }
                lower.startsWith("yt ") -> trimmed.substringAfter(" ").trim().takeIf { it.isNotEmpty() }
                else -> null
            }
        }

        fun parseWhatsAppQuery(rawQuery: String): String? {
            val trimmed = rawQuery.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            return when {
                lower.startsWith("whatsapp ") -> trimmed.substringAfter(" ").trim().takeIf { it.isNotEmpty() }
                lower.startsWith("wa ") -> trimmed.substringAfter(" ").trim().takeIf { it.isNotEmpty() }
                else -> null
            }
        }

        fun parseGmailQuery(rawQuery: String): String? {
            val trimmed = rawQuery.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            return when {
                lower.startsWith("gmail ") -> trimmed.substringAfter(" ").trim().takeIf { it.isNotEmpty() }
                lower.startsWith("email ") -> trimmed.substringAfter(" ").trim().takeIf { it.isNotEmpty() }
                lower.startsWith("mail ") -> trimmed.substringAfter(" ").trim().takeIf { it.isNotEmpty() }
                else -> null
            }
        }

        fun openWhatsAppContact(context: Context, contact: ContactSearchItem) {
            // 1. Direct WhatsApp conversation via ContactsContract data row ID (most accurate!)
            val dataIdLong = contact.waDataId.toLongOrNull()
            if (dataIdLong != null && dataIdLong > 0) {
                val uri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, dataIdLong)
                val directWa = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "vnd.android.cursor.item/vnd.com.whatsapp.profile")
                    setPackage("com.whatsapp")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(directWa) }.isSuccess) return
                directWa.setPackage("com.whatsapp.w4b")
                if (runCatching { context.startActivity(directWa) }.isSuccess) return
            }
            // 2. Fallback to api.whatsapp.com/send
            openWhatsAppChat(context, contact.phoneNumber.ifBlank { contact.displayName })
        }

        fun openYouTubeSearch(context: Context, query: String) {
            val appIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(appIntent) }.isFailure) {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(webIntent) }.onFailure {
                    Toast.makeText(context, "Tidak dapat membuka YouTube", Toast.LENGTH_SHORT).show()
                }
            }
        }

        fun openChromeSearch(context: Context, query: String) {
            val url = if (query.startsWith("http://") || query.startsWith("https://") ||
                (query.contains(".") && !query.contains(" "))
            ) {
                if (query.startsWith("http")) query else "https://$query"
            } else {
                "https://www.google.com/search?q=" + Uri.encode(query)
            }
            val chromeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage("com.android.chrome")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(chromeIntent) }.isFailure) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }

        fun openGoogleSearch(context: Context, query: String) {
            val url = "https://www.google.com/search?q=" + Uri.encode(query)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openShopeeSearch(context: Context, query: String) {
            val encoded = Uri.encode(query.trim())
            val uris = listOf(
                "shopeeid://search?keyword=$encoded",
                "https://shopee.co.id/search?keyword=$encoded"
            )
            val packages = listOf("com.shopee.id", "com.shopee.lite")
            if (!openDeepLinksOrWeb(context, packages, uris)) {
                Toast.makeText(context, "Tidak dapat membuka Shopee", Toast.LENGTH_SHORT).show()
            }
        }

        fun openTokopediaSearch(context: Context, query: String) {
            val deepLink = "tokopedia://search?q=" + Uri.encode(query)
            val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).apply {
                setPackage("com.tokopedia.tkpd")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(appIntent) }.isFailure) {
                val webUrl = "https://www.tokopedia.com/search?st=product&q=" + Uri.encode(query)
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }

        fun openMapsSearch(context: Context, query: String) {
            val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(geo) }.isFailure) {
                val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=" + Uri.encode(query)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(web) }
            }
        }

        fun openSpotifySearch(context: Context, query: String) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(query)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isFailure) {
                val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com/search/" + Uri.encode(query)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(web) }
            }
        }

        fun openPlayStoreSearch(context: Context, query: String) {
            val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(query)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(market) }.isFailure) {
                val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=" + Uri.encode(query)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(web) }
            }
        }

        fun openWhatsAppChat(context: Context, phoneOrQuery: String) {
            val digits = normalizePhone(phoneOrQuery)
            val uri = if (digits.length >= 8) {
                Uri.parse("https://api.whatsapp.com/send?phone=$digits")
            } else {
                Uri.parse("https://api.whatsapp.com/send?text=" + Uri.encode(phoneOrQuery))
            }
            val packages = listOf("com.whatsapp", "com.whatsapp.w4b")
            for (pkg in packages) {
                val waIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(waIntent) }.isSuccess) return
            }
            val fallback = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(fallback) }.onFailure {
                val launch = context.packageManager.getLaunchIntentForPackage("com.whatsapp")
                    ?: context.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(launch) }
                } else {
                    Toast.makeText(context, "WhatsApp tidak tersedia di perangkat", Toast.LENGTH_SHORT).show()
                }
            }
        }

        fun openDialer(context: Context, phone: String) {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openGmailAction(context: Context, queryOrEmail: String) {
            val intent = if (queryOrEmail.contains("@")) {
                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$queryOrEmail"))
            } else {
                Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.gm")
                    putExtra(SearchManager.QUERY, queryOrEmail)
                }
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val started = runCatching { context.startActivity(intent) }.isSuccess
            if (!started) {
                val launchGmail = context.packageManager.getLaunchIntentForPackage("com.google.android.gm")
                if (launchGmail != null) {
                    launchGmail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(launchGmail) }
                } else {
                    Toast.makeText(context, "Aplikasi Gmail tidak ditemukan", Toast.LENGTH_SHORT).show()
                }
            }
        }

        private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
            return runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }

        private fun openDeepLinksOrWeb(
            context: Context,
            packageNames: List<String>,
            uris: List<String>,
            fallbackLaunchPackages: List<String> = packageNames
        ): Boolean {
            val pm = context.packageManager
            val installedPkgs = packageNames.filter { isPackageInstalled(pm, it) }

            // 1. Try targeted app deep links first (installed package variants)
            for (pkg in installedPkgs) {
                for (rawUri in uris) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUri)).apply {
                        setPackage(pkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (runCatching { context.startActivity(intent) }.isSuccess) return true
                }
            }

            // 2. Try untargeted custom-scheme deep links (non-http)
            for (rawUri in uris) {
                if (!rawUri.startsWith("http://") && !rawUri.startsWith("https://")) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUri)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (runCatching { context.startActivity(intent) }.isSuccess) return true
                }
            }

            // 3. Fallback to web URL in browser
            val webUri = uris.lastOrNull { it.startsWith("http://") || it.startsWith("https://") }
            if (webUri != null) {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUri)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(webIntent) }.isSuccess) return true
            }

            // 4. Last resort: launch installed app directly
            for (pkg in fallbackLaunchPackages) {
                val launch = pm.getLaunchIntentForPackage(pkg)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (runCatching { context.startActivity(launch) }.isSuccess) return true
                }
            }
            return false
        }

        private fun openAppOrWebUrl(context: Context, packageName: String, url: String) {
            openDeepLinksOrWeb(context, listOf(packageName), listOf(url))
        }

        fun openChatGptSearch(context: Context, query: String) {
            val trimmed = query.trim()
            if (trimmed.isNotEmpty()) {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage("com.openai.chatgpt")
                    putExtra(Intent.EXTRA_TEXT, trimmed)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { context.startActivity(sendIntent) }.isSuccess) return
                openAppOrWebUrl(context, "com.openai.chatgpt", "https://chatgpt.com/?q=" + Uri.encode(trimmed))
            } else {
                val launch = context.packageManager.getLaunchIntentForPackage("com.openai.chatgpt")
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(launch) }
                } else {
                    openAppOrWebUrl(context, "com.openai.chatgpt", "https://chatgpt.com/")
                }
            }
        }

        fun openTikTokSearch(context: Context, query: String) {
            val trimmed = query.trim()
            val encoded = Uri.encode(trimmed)
            val tikTokPkgs = listOf(
                "com.ss.android.ugc.trill",      // TikTok Asia / Indonesia
                "com.zhiliaoapp.musically",      // TikTok Global
                "com.ss.android.ugc.aweme",      // TikTok Alt
                "com.zhiliaoapp.musically.go"    // TikTok Lite
            )
            if (trimmed.isNotEmpty()) {
                // First try ACTION_SEARCH directly on installed TikTok variant
                for (pkg in tikTokPkgs) {
                    if (!isPackageInstalled(context.packageManager, pkg)) continue
                    val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                        setPackage(pkg)
                        putExtra(SearchManager.QUERY, trimmed)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (runCatching { context.startActivity(searchIntent) }.isSuccess) return
                }
                // Next try TikTok native search deep links (snssdk1233/1180/tiktok://)
                val uris = listOf(
                    "snssdk1233://search?keyword=$encoded",
                    "snssdk1180://search?keyword=$encoded",
                    "tiktok://search?keyword=$encoded",
                    "https://www.tiktok.com/search?q=$encoded"
                )
                if (openDeepLinksOrWeb(context, tikTokPkgs, uris)) return
            } else {
                if (openDeepLinksOrWeb(context, tikTokPkgs, listOf("https://www.tiktok.com/"))) return
            }
            Toast.makeText(context, "Tidak dapat membuka TikTok", Toast.LENGTH_SHORT).show()
        }

        fun openInstagramSearch(context: Context, query: String) {
            val clean = query.trim().removePrefix("@").removePrefix("#").trim()
            val encoded = Uri.encode(clean)
            val igPkgs = listOf("com.instagram.android", "com.instagram.lite")
            val uris = if (clean.isEmpty()) {
                listOf("https://www.instagram.com/")
            } else if (!clean.contains(" ")) {
                // Tanpa '#' hashtag di depan: buka profil/pencarian langsung di Instagram
                listOf(
                    "instagram://user?username=$encoded",
                    "https://www.instagram.com/$encoded/",
                    "https://www.instagram.com/explore/search/keyword/?q=$encoded"
                )
            } else {
                listOf(
                    "https://www.instagram.com/explore/search/keyword/?q=$encoded"
                )
            }
            if (!openDeepLinksOrWeb(context, igPkgs, uris)) {
                Toast.makeText(context, "Tidak dapat membuka Instagram", Toast.LENGTH_SHORT).show()
            }
        }

        fun openTelegramSearch(context: Context, query: String) {
            val trimmed = query.trim()
            val tgPkgs = listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")
            if (trimmed.isNotEmpty()) {
                val handle = trimmed.removePrefix("@").trim()
                if (!handle.contains(" ") && handle.matches(Regex("[A-Za-z0-9_]{3,}"))) {
                    val resolveUris = listOf(
                        "tg://resolve?domain=$handle",
                        "https://t.me/$handle"
                    )
                    if (openDeepLinksOrWeb(context, tgPkgs, resolveUris)) return
                }
                for (pkg in tgPkgs) {
                    if (!isPackageInstalled(context.packageManager, pkg)) continue
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        setPackage(pkg)
                        putExtra(Intent.EXTRA_TEXT, trimmed)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (runCatching { context.startActivity(send) }.isSuccess) return
                }
            }
            if (!openDeepLinksOrWeb(context, tgPkgs, listOf("https://web.telegram.org/"))) {
                Toast.makeText(context, "Aplikasi Telegram tidak ditemukan", Toast.LENGTH_SHORT).show()
            }
        }

        fun openGitHubSearch(context: Context, query: String) {
            val encoded = Uri.encode(query.trim())
            val uris = if (query.isBlank()) listOf("https://github.com/")
            else listOf("https://github.com/search?q=$encoded")
            openDeepLinksOrWeb(context, listOf("com.github.android"), uris)
        }

        fun openLazadaSearch(context: Context, query: String) {
            val encoded = Uri.encode(query.trim())
            val uris = listOf(
                "lazada://id/search?q=$encoded",
                "https://www.lazada.co.id/catalog/?q=$encoded"
            )
            openDeepLinksOrWeb(context, listOf("com.lazada.android"), uris)
        }

        fun openBlibliSearch(context: Context, query: String) {
            val encoded = Uri.encode(query.trim())
            val uris = listOf(
                "blibli://search?searchTerm=$encoded",
                "https://www.blibli.com/cari/$encoded"
            )
            openDeepLinksOrWeb(context, listOf("blibli.mobile.commerce"), uris)
        }

        fun openPresetKeywordAction(context: Context, targetKey: String, query: String) {
            when (targetKey) {
                "youtube" -> openYouTubeSearch(context, query)
                "gmail" -> openGmailAction(context, query)
                "chatgpt" -> openChatGptSearch(context, query)
                "whatsapp" -> openWhatsAppChat(context, query)
                "chrome" -> openChromeSearch(context, query)
                "google" -> openGoogleSearch(context, query)
                "shopee" -> openShopeeSearch(context, query)
                "tokopedia" -> openTokopediaSearch(context, query)
                "maps" -> openMapsSearch(context, query)
                "spotify" -> openSpotifySearch(context, query)
                "playstore" -> openPlayStoreSearch(context, query)
                "tiktok" -> openTikTokSearch(context, query)
                "instagram" -> openInstagramSearch(context, query)
                "telegram" -> openTelegramSearch(context, query)
                "github" -> openGitHubSearch(context, query)
                "lazada" -> openLazadaSearch(context, query)
                "blibli" -> openBlibliSearch(context, query)
                else -> openGoogleSearch(context, query)
            }
        }
    }
}

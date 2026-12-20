package com.harissabtulibur.harislauncher.data.contacts

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.harissabtulibur.harislauncher.data.ContactSearchItem
import com.harissabtulibur.harislauncher.data.db.WhatsAppChatDao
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

    suspend fun searchContacts(rawQuery: String, limit: Int = 20): List<ContactSearchItem> =
        withContext(Dispatchers.IO) {
            val trimmed = rawQuery.trim()
            val waPrefixQuery = parseWhatsAppQuery(trimmed)
            val query = (waPrefixQuery ?: trimmed).lowercase(Locale.ROOT)
            val results = mutableListOf<ContactSearchItem>()
            val seenNames = mutableSetOf<String>()
            val seenPhones = mutableSetOf<String>()

            // 1. Always search indexed WhatsApp chats first (works even without READ_CONTACTS!)
            val indexedChats = runCatching {
                val dao = whatsAppChatDao ?: return@runCatching emptyList()
                if (query.isEmpty() || query == "wa" || query == "whatsapp") {
                    dao.getRecentChats(10)
                } else {
                    dao.searchChats(query, 12)
                }
            }.getOrDefault(emptyList())

            val phoneBookMap = if (hasContactsPermission()) loadPhoneNumbersByLowerName() else emptyMap()

            for (chat in indexedChats) {
                if (results.size >= limit) break
                val display = if (chat.conversationTitle.isNotBlank() && chat.conversationTitle != chat.senderName) {
                    "${chat.conversationTitle} (${chat.senderName})"
                } else {
                    chat.senderName
                }
                val resolvedPhone = chat.phoneDigits.ifBlank {
                    phoneBookMap[chat.senderLower].orEmpty()
                }
                val dedupeKey = display.lowercase(Locale.ROOT)
                if (dedupeKey in seenNames) continue
                seenNames.add(dedupeKey)
                if (resolvedPhone.isNotBlank()) seenPhones.add(normalizePhone(resolvedPhone).takeLast(9))
                results.add(
                    ContactSearchItem(
                        id = "wa_chat_${chat.chatKey}",
                        displayName = display,
                        phoneNumber = resolvedPhone,
                        isWhatsApp = true,
                        email = if (chat.lastMessage.isNotBlank()) "Chat: ${chat.lastMessage}" else "Riwayat WhatsApp"
                    )
                )
            }

            // 2. Search device ContactsContract + cross-match WhatsApp profiles/MIMETYPEs
            if (!hasContactsPermission()) return@withContext results

            val whatsappInfo = loadWhatsAppProfileIndex()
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
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    if (idIdx < 0 || nameIdx < 0 || numIdx < 0) return@use

                    while (cursor.moveToNext() && results.size < limit) {
                        val id = cursor.getString(idIdx).orEmpty()
                        val name = cursor.getString(nameIdx).orEmpty().trim()
                        val phone = cursor.getString(numIdx).orEmpty().trim()
                        if (name.isBlank()) continue

                        val normalizedPhone = normalizePhone(phone)
                        val tail = normalizedPhone.takeLast(9)
                        if (tail.isNotBlank() && tail in seenPhones && name.lowercase(Locale.ROOT) in seenNames) {
                            continue
                        }

                        val email = emailByContactId[id].orEmpty()
                        val isWa = id in whatsappInfo.contactIds ||
                            (tail.length >= 7 && whatsappInfo.phoneTails.contains(tail))

                        val matches = query.isEmpty() ||
                            name.lowercase(Locale.ROOT).contains(query) ||
                            normalizedPhone.contains(query) ||
                            phone.filter { it.isDigit() }.contains(query) ||
                            email.lowercase(Locale.ROOT).contains(query) ||
                            (query == "wa" && isWa) ||
                            (query == "whatsapp" && isWa)

                        if (matches) {
                            if (tail.isNotBlank()) seenPhones.add(tail)
                            seenNames.add(name.lowercase(Locale.ROOT))
                            results.add(
                                ContactSearchItem(
                                    id = id,
                                    displayName = name,
                                    phoneNumber = phone,
                                    isWhatsApp = isWa,
                                    email = email
                                )
                            )
                        }
                    }
                }
            } catch (_: Throwable) {
                return@withContext results
            }

            // Sort WhatsApp chat & WhatsApp contacts first when user searches WhatsApp
            val prioritizeWa = waPrefixQuery != null || query == "wa" || query == "whatsapp"
            if (prioritizeWa) {
                results.sortedByDescending { it.isWhatsApp }
            } else {
                results
            }
        }

    private data class WhatsAppProfileIndex(
        val contactIds: Set<String>,
        val phoneTails: Set<String>
    )

    private fun loadWhatsAppProfileIndex(): WhatsAppProfileIndex {
        val ids = mutableSetOf<String>()
        val tails = mutableSetOf<String>()
        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.DATA1,
            ContactsContract.Data.MIMETYPE
        )
        val selection = "${ContactsContract.Data.MIMETYPE} IN (?, ?, ?)"
        val selectionArgs = arrayOf(
            "vnd.android.cursor.item/vnd.com.whatsapp.profile",
            "vnd.android.cursor.item/vnd.com.whatsapp.voip.call",
            "vnd.android.cursor.item/vnd.com.whatsapp.video.call"
        )

        try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val dataIdx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                while (cursor.moveToNext()) {
                    if (idIdx >= 0) {
                        val cid = cursor.getString(idIdx).orEmpty()
                        if (cid.isNotBlank()) ids.add(cid)
                    }
                    if (dataIdx >= 0) {
                        val raw = cursor.getString(dataIdx).orEmpty()
                        val digits = raw.substringBefore("@").filter { it.isDigit() }
                        if (digits.length >= 7) tails.add(digits.takeLast(9))
                    }
                }
            }
        } catch (_: Throwable) {
            // Safe fallback on restricted MIUI/HyperOS contact permissions
        }
        return WhatsAppProfileIndex(ids, tails)
    }

    private fun loadPhoneNumbersByLowerName(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val projection = arrayOf(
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
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (nameIdx < 0 || numIdx < 0) return@use
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx).orEmpty().trim().lowercase(Locale.ROOT)
                    val num = cursor.getString(numIdx).orEmpty().trim()
                    if (name.isNotBlank() && num.isNotBlank() && !map.containsKey(name)) {
                        map[name] = num
                    }
                }
            }
        } catch (_: Throwable) {
            // Safe fallback
        }
        return map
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

        fun parseCommandPrefix(rawText: String): Pair<String, String>? {
            val lower = rawText.lowercase(Locale.ROOT)
            val prefixes = listOf(
                "youtube " to "youtube",
                "yt " to "youtube",
                "whatsapp " to "whatsapp",
                "wa " to "whatsapp",
                "gmail " to "gmail",
                "email " to "gmail",
                "mail " to "gmail",
                "google " to "google",
                "maps " to "maps",
                "spotify " to "spotify",
                "playstore " to "playstore"
            )
            for ((prefix, target) in prefixes) {
                if (lower.startsWith(prefix)) {
                    return target to rawText.substring(prefix.length)
                }
            }
            return null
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

        fun openYouTubeSearch(context: Context, query: String) {
            val appIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(appIntent) }.isSuccess
            if (!started) {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(webIntent) }.onFailure {
                    Toast.makeText(context, "Tidak dapat membuka YouTube", Toast.LENGTH_SHORT).show()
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
    }
}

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class ContactSearchRepository(private val context: Context) {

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
            if (!hasContactsPermission()) return@withContext emptyList()
            val query = rawQuery.trim().lowercase(Locale.ROOT)
            val whatsappNumbers = loadWhatsAppRawNumbers()
            val emailByContactId = loadEmailsByContactId()
            val results = mutableListOf<ContactSearchItem>()
            val seen = mutableSetOf<String>()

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
                        val name = cursor.getString(nameIdx).orEmpty()
                        val phone = cursor.getString(numIdx).orEmpty()
                        val normalizedPhone = normalizePhone(phone)
                        val dedupeKey = "$id:$normalizedPhone"
                        if (dedupeKey in seen || name.isBlank()) continue

                        val email = emailByContactId[id].orEmpty()
                        val isWa = normalizedPhone.isNotBlank() &&
                            whatsappNumbers.any { it.endsWith(normalizedPhone.takeLast(9)) }

                        if (query.isEmpty() ||
                            name.lowercase(Locale.ROOT).contains(query) ||
                            normalizedPhone.contains(query) ||
                            email.lowercase(Locale.ROOT).contains(query) ||
                            (query == "wa" && isWa) ||
                            (query == "whatsapp" && isWa)
                        ) {
                            seen.add(dedupeKey)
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
                return@withContext emptyList()
            }
            results
        }

    private fun loadWhatsAppRawNumbers(): Set<String> {
        val numbers = mutableSetOf<String>()
        val projection = arrayOf(ContactsContract.Data.DATA1, ContactsContract.Data.MIMETYPE)
        val selection = "${ContactsContract.Data.MIMETYPE} = ?"
        val selectionArgs = arrayOf("vnd.android.cursor.item/vnd.com.whatsapp.profile")

        try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val dataIdx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                if (dataIdx < 0) return@use
                while (cursor.moveToNext()) {
                    val raw = cursor.getString(dataIdx).orEmpty()
                    val digits = raw.substringBefore("@").filter { it.isDigit() }
                    if (digits.length >= 7) numbers.add(digits)
                }
            }
        } catch (_: Throwable) {
            // Safe fallback on restricted MIUI/HyperOS contact permissions
        }
        return numbers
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

        fun openWhatsAppChat(context: Context, phoneOrQuery: String) {
            val digits = normalizePhone(phoneOrQuery)
            val uri = if (digits.length >= 8) {
                Uri.parse("https://wa.me/$digits")
            } else {
                Uri.parse("https://api.whatsapp.com/send?text=" + Uri.encode(phoneOrQuery))
            }
            val waIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(waIntent) }.isSuccess
            if (!started) {
                val fallback = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(fallback) }.onFailure {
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

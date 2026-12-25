package com.harissabtulibur.harpalauncher.ui.viewer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import com.harissabtulibur.harpalauncher.BuildConfig
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.max

/**
 * Pure Android SDK OOXML renderer (zero external dependencies) that produces
 * read-only Android Office Viewer-style HTML layouts for DOCX, XLSX (multi-sheet),
 * and PPTX, including shapes, textboxes, page breaks, tables, merges, styling,
 * number/date formatting, and many embedded images.
 */
object OfficeDocumentRenderer {

    data class ExcelSheet(
        val name: String,
        val html: String
    )

    private const val MAX_TOTAL_BYTES = 36 * 1024 * 1024L
    private const val MAX_ENTRY_BYTES = 14 * 1024 * 1024
    private val maxImageDim: Int
        get() = BuildConfig.MAX_OFFICE_IMAGE_DIM.coerceIn(640, 1280)
    private val maxImagesPerDoc: Int
        get() = if (BuildConfig.IS_LITE) 48 else 90
    private const val MAX_XLSX_ROWS = 450
    private const val MAX_XLSX_COLS = 64

    fun readZipEntries(stream: InputStream): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        var imageBytes = 0L
        ZipInputStream(stream).use { zis ->
            val buf = ByteArray(8192)
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) continue
                val key = entry.name.replace('\\', '/').trimStart('/')
                val lower = key.lowercase(Locale.ROOT)
                val isXmlOrRels = lower.endsWith(".xml") || lower.endsWith(".rels")
                val isImage = lower.endsWith(".png") ||
                    lower.endsWith(".jpg") ||
                    lower.endsWith(".jpeg") ||
                    lower.endsWith(".webp") ||
                    lower.endsWith(".gif") ||
                    lower.endsWith(".bmp")
                if (!isXmlOrRels && !isImage) continue
                // Never abort reading XML/RELS just because embedded images hit the memory cap
                if (isImage && imageBytes >= MAX_TOTAL_BYTES) continue

                val cap = if (isXmlOrRels) MAX_ENTRY_BYTES else (MAX_ENTRY_BYTES.coerceAtMost(8 * 1024 * 1024))
                val out = ByteArrayOutputStream()
                var entrySize = 0
                var overflow = false
                while (true) {
                    val r = zis.read(buf)
                    if (r <= 0) break
                    entrySize += r
                    if (entrySize > cap || (isImage && imageBytes + entrySize > MAX_TOTAL_BYTES)) {
                        overflow = true
                        break
                    }
                    out.write(buf, 0, r)
                }
                if (!overflow) {
                    val bytes = out.toByteArray()
                    map[key] = bytes
                    if (isImage) imageBytes += bytes.size
                }
            }
        }
        return map
    }

    private fun findEntry(entries: Map<String, ByteArray>, path: String): ByteArray? {
        val clean = path.replace('\\', '/').trimStart('/')
        entries[clean]?.let { return it }
        return entries.entries.firstOrNull { it.key.equals(clean, ignoreCase = true) }?.value
    }

    private fun normalizeZipTarget(baseDir: String, target: String): String {
        val raw = target.replace('\\', '/')
        if (raw.startsWith("/")) return raw.trimStart('/')
        val combined = if (baseDir.isBlank()) raw else "$baseDir/$raw"
        val parts = ArrayDeque<String>()
        for (seg in combined.split('/')) {
            when {
                seg.isEmpty() || seg == "." -> Unit
                seg == ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(seg)
            }
        }
        return parts.joinToString("/")
    }

    private fun parseRels(xmlBytes: ByteArray?, baseDir: String): Map<String, String> {
        if (xmlBytes == null) return emptyMap()
        val rels = HashMap<String, String>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && localName(parser.name) == "Relationship") {
                    val id = attrIgnoreNs(parser, "Id")
                    val target = attrIgnoreNs(parser, "Target")
                    val mode = attrIgnoreNs(parser, "TargetMode")
                    if (id.isNotBlank() && target.isNotBlank() && !mode.equals("External", true)) {
                        rels[id] = normalizeZipTarget(baseDir, target)
                    }
                }
                event = parser.next()
            }
        }
        return rels
    }

    private fun localName(tag: String?): String {
        if (tag == null) return ""
        val idx = tag.indexOf(':')
        return if (idx >= 0) tag.substring(idx + 1) else tag
    }

    private fun attrIgnoreNs(parser: XmlPullParser, name: String): String {
        for (i in 0 until parser.attributeCount) {
            val aName = parser.getAttributeName(i)
            if (aName.equals(name, ignoreCase = true) ||
                localName(aName).equals(name, ignoreCase = true)
            ) {
                return parser.getAttributeValue(i).orEmpty()
            }
        }
        return ""
    }

    private fun esc(s: String): String {
        val sb = StringBuilder(s.length + 16)
        for (ch in s) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun sanitizeHexColor(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.trim().removePrefix("#").uppercase(Locale.ROOT)
        if (clean == "AUTO" || clean == "NONE") return null
        val hex6 = when (clean.length) {
            6 -> clean
            8 -> clean.substring(2) // strip ARGB alpha from Excel colors
            else -> return null
        }
        return if (hex6.all { it in '0'..'9' || it in 'A'..'F' }) "#$hex6" else null
    }

    private fun buildImageDataUri(entries: Map<String, ByteArray>, zipPath: String, cache: MutableMap<String, String?>): String? {
        if (cache.containsKey(zipPath)) return cache[zipPath]
        if (cache.size >= maxImagesPerDoc) return null
        val raw = findEntry(entries, zipPath) ?: run {
            cache[zipPath] = null
            return null
        }
        val ext = zipPath.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val uri = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val dimCap = maxImageDim
            val maxSide = max(bounds.outWidth, bounds.outHeight)
            val alreadySmall = raw.size <= 320_000 && maxSide <= dimCap
            val (mime, bytes) = if (alreadySmall) {
                val m = when (ext) {
                    "png" -> "image/png"
                    "gif" -> "image/gif"
                    "webp" -> "image/webp"
                    "bmp" -> "image/bmp"
                    else -> "image/jpeg"
                }
                m to raw
            } else {
                var sample = 1
                while (maxSide / sample > dimCap) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, opts) ?: return@runCatching null
                val baos = ByteArrayOutputStream()
                val fmt = if (ext == "png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                val q = if (ext == "png") 88 else 80
                bmp.compress(fmt, q, baos)
                bmp.recycle()
                (if (ext == "png") "image/png" else "image/jpeg") to baos.toByteArray()
            }
            "data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
        }.getOrNull()
        cache[zipPath] = uri
        return uri
    }

    // =========================================================================
    // WORD (.DOCX) RENDERER
    // =========================================================================

    private fun resolveMainDocPath(entries: Map<String, ByteArray>): String? {
        if (entries.keys.any { it.equals("word/document.xml", ignoreCase = true) }) {
            return entries.keys.first { it.equals("word/document.xml", ignoreCase = true) }
        }
        val rootRelsBytes = findEntry(entries, "_rels/.rels")
        if (rootRelsBytes != null) {
            runCatching {
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(ByteArrayInputStream(rootRelsBytes), "UTF-8")
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && localName(parser.name) == "Relationship") {
                        val type = attrIgnoreNs(parser, "Type")
                        val target = attrIgnoreNs(parser, "Target")
                        if (type.contains("officeDocument", ignoreCase = true) && target.isNotBlank()) {
                            val norm = normalizeZipTarget("", target)
                            val hit = entries.keys.firstOrNull { it.equals(norm, ignoreCase = true) }
                            if (hit != null) return hit
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return entries.keys.firstOrNull {
            val l = it.lowercase(Locale.ROOT)
            l.startsWith("word/document") && l.endsWith(".xml")
        }
    }

    fun renderDocx(entries: Map<String, ByteArray>, fileName: String): String? {
        val docPath = resolveMainDocPath(entries) ?: return null
        val docBytes = findEntry(entries, docPath) ?: return null
        val docDir = docPath.substringBeforeLast('/', "word")
        val docFile = docPath.substringAfterLast('/')
        val rels = parseRels(findEntry(entries, "$docDir/_rels/$docFile.rels"), docDir)
        val imgCache = HashMap<String, String?>()

        val bodyHtml = StringBuilder()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(docBytes), "UTF-8")

            var inBody = false
            var inTable = false
            var inRow = false
            var inCell = false
            var inPara = false
            var inRun = false
            var inPPr = false
            var inRPr = false
            var inTcPr = false
            var inText = false
            var inShapeBoxDepth = 0
            var shapeFillColor = ""
            val seenDocImages = HashSet<String>()

            var paraAlign = ""
            var paraStyle = ""
            var paraIsList = false
            var paraBottomBorder = false
            var paraShd = ""
            var paraLeftIndentPx = 0
            val paraBuf = StringBuilder()

            var rBold = false
            var rItalic = false
            var rUnderline = false
            var rStrike = false
            var rCaps = false
            var rVertAlign = ""
            var rColor = ""
            var rHighlight = ""
            var rSizePt = 0f
            val runText = StringBuilder()
            val runExtras = StringBuilder()

            var tcColSpan = 1
            var tcBg = ""
            val cellBuf = StringBuilder()
            val rowBuf = StringBuilder()

            fun flushRun() {
                if (runText.isEmpty() && runExtras.isEmpty()) return
                val styles = mutableListOf<String>()
                if (rBold) styles.add("font-weight:700")
                if (rItalic) styles.add("font-style:italic")
                if (rCaps) styles.add("text-transform:uppercase")
                val decos = mutableListOf<String>()
                if (rUnderline) decos.add("underline")
                if (rStrike) decos.add("line-through")
                if (decos.isNotEmpty()) styles.add("text-decoration:${decos.joinToString(" ")}")
                if (rColor.isNotBlank()) styles.add("color:$rColor")
                if (rHighlight.isNotBlank()) styles.add("background:$rHighlight;padding:0 2px;border-radius:2px")
                if (rSizePt > 0f) styles.add("font-size:${String.format(Locale.US, "%.1f", rSizePt)}pt")

                if (runText.isNotEmpty()) {
                    val escaped = esc(runText.toString())
                    val styled = if (styles.isNotEmpty()) {
                        "<span style=\"${styles.joinToString(";")}\">$escaped</span>"
                    } else {
                        escaped
                    }
                    when (rVertAlign.lowercase(Locale.ROOT)) {
                        "superscript" -> paraBuf.append("<sup>$styled</sup>")
                        "subscript" -> paraBuf.append("<sub>$styled</sub>")
                        else -> paraBuf.append(styled)
                    }
                }
                if (runExtras.isNotEmpty()) {
                    paraBuf.append(runExtras)
                }
                runText.setLength(0)
                runExtras.setLength(0)
            }

            fun flushPara() {
                val content = paraBuf.toString()
                val isHeading = paraStyle.contains("heading", true) ||
                    paraStyle.equals("title", true) ||
                    paraStyle.equals("subtitle", true)
                val tag = when {
                    paraStyle.equals("title", true) -> "h1"
                    paraStyle.contains("heading1", true) -> "h1"
                    paraStyle.contains("heading2", true) -> "h2"
                    paraStyle.contains("heading3", true) -> "h3"
                    isHeading -> "h4"
                    else -> "p"
                }
                val css = mutableListOf<String>()
                when (paraAlign.lowercase(Locale.ROOT)) {
                    "center" -> css.add("text-align:center")
                    "right", "end" -> css.add("text-align:right")
                    "both", "justify" -> css.add("text-align:justify")
                }
                if (paraShd.isNotBlank()) css.add("background:$paraShd;padding:6px 8px;border-radius:4px")
                if (paraBottomBorder) css.add("border-bottom:1.5px solid #cbd5e1;padding-bottom:6px")
                if (paraIsList) {
                    val listPad = (20 + paraLeftIndentPx.coerceAtMost(48))
                    css.add("padding-left:${listPad}px;position:relative")
                } else if (paraLeftIndentPx > 4) {
                    css.add("padding-left:${paraLeftIndentPx.coerceAtMost(64)}px")
                }

                val htmlChunk = if (content.isBlank() && !paraBottomBorder) {
                    "<p class=\"empty-p\">&nbsp;</p>"
                } else {
                    val prefix = if (paraIsList) "<span class=\"bullet\">•</span> " else ""
                    val styleAttr = if (css.isNotEmpty()) " style=\"${css.joinToString(";")}\"" else ""
                    "<$tag$styleAttr>$prefix$content</$tag>"
                }
                if (inCell) cellBuf.append(htmlChunk) else bodyHtml.append(htmlChunk)
                paraBuf.setLength(0)
            }

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                val name = localName(parser.name)
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (name) {
                            "body" -> inBody = true
                            "tbl" -> if (inBody) {
                                inTable = true
                                bodyHtml.append("<div class=\"tbl-wrap\"><table>")
                            }
                            "tr" -> if (inTable) {
                                inRow = true
                                rowBuf.setLength(0)
                            }
                            "tc" -> if (inRow) {
                                inCell = true
                                tcColSpan = 1
                                tcBg = ""
                                cellBuf.setLength(0)
                            }
                            "tcPr" -> if (inCell) inTcPr = true
                            "gridSpan" -> if (inTcPr) {
                                tcColSpan = attrIgnoreNs(parser, "val").toIntOrNull()?.coerceAtLeast(1) ?: 1
                            }
                            "shd" -> {
                                val fill = sanitizeHexColor(attrIgnoreNs(parser, "fill"))
                                if (fill != null) {
                                    if (inTcPr) tcBg = fill
                                    else if (inPPr) paraShd = fill
                                }
                            }
                            "p" -> if (inBody) {
                                inPara = true
                                paraAlign = ""
                                paraStyle = ""
                                paraIsList = false
                                paraBottomBorder = false
                                paraShd = ""
                                paraLeftIndentPx = 0
                                paraBuf.setLength(0)
                            }
                            "pPr" -> if (inPara) inPPr = true
                            "pStyle" -> if (inPPr) paraStyle = attrIgnoreNs(parser, "val")
                            "jc" -> if (inPPr) paraAlign = attrIgnoreNs(parser, "val")
                            "ind" -> if (inPPr) {
                                val twips = attrIgnoreNs(parser, "left").ifBlank { attrIgnoreNs(parser, "start") }.toIntOrNull() ?: 0
                                if (twips > 0) paraLeftIndentPx = (twips / 20).coerceIn(0, 64)
                            }
                            "numPr" -> if (inPPr) paraIsList = true
                            "bottom" -> if (inPPr) {
                                val v = attrIgnoreNs(parser, "val")
                                if (v.isNotBlank() && !v.equals("none", true) && !v.equals("nil", true)) {
                                    paraBottomBorder = true
                                }
                            }
                            "r" -> if (inPara) {
                                inRun = true
                                rBold = false; rItalic = false; rUnderline = false; rStrike = false
                                rCaps = false; rVertAlign = ""
                                rColor = ""; rHighlight = ""; rSizePt = 0f
                                runText.setLength(0); runExtras.setLength(0)
                            }
                            "rPr" -> if (inRun) inRPr = true
                            "b" -> if (inRPr) {
                                val v = attrIgnoreNs(parser, "val")
                                rBold = !v.equals("false", true) && v != "0"
                            }
                            "i" -> if (inRPr) {
                                val v = attrIgnoreNs(parser, "val")
                                rItalic = !v.equals("false", true) && v != "0"
                            }
                            "u" -> if (inRPr) {
                                val v = attrIgnoreNs(parser, "val")
                                rUnderline = !v.equals("none", true) && v != "0"
                            }
                            "strike" -> if (inRPr) {
                                val v = attrIgnoreNs(parser, "val")
                                rStrike = !v.equals("false", true) && v != "0"
                            }
                            "caps" -> if (inRPr) {
                                val v = attrIgnoreNs(parser, "val")
                                rCaps = !v.equals("false", true) && v != "0"
                            }
                            "vertAlign" -> if (inRPr) {
                                rVertAlign = attrIgnoreNs(parser, "val")
                            }
                            "color" -> if (inRPr) {
                                sanitizeHexColor(attrIgnoreNs(parser, "val"))?.let { rColor = it }
                            }
                            "highlight" -> if (inRPr) {
                                val hl = attrIgnoreNs(parser, "val").lowercase(Locale.ROOT)
                                rHighlight = when (hl) {
                                    "yellow" -> "#FEF08A"
                                    "green" -> "#BBF7D0"
                                    "cyan" -> "#A5F3FC"
                                    "magenta" -> "#FBCFE8"
                                    "blue" -> "#BFDBFE"
                                    "red" -> "#FECACA"
                                    "lightgray", "lightGray" -> "#E2E8F0"
                                    else -> ""
                                }
                            }
                            "sz" -> if (inRPr) {
                                val halfPts = attrIgnoreNs(parser, "val").toFloatOrNull()
                                if (halfPts != null && halfPts > 0f) rSizePt = (halfPts / 2f).coerceIn(7f, 44f)
                            }
                            "t" -> if (inRun) inText = true
                            "tab" -> if (inRun) runText.append("\t")
                            "txbxContent", "textbox" -> if (inBody) {
                                inShapeBoxDepth++
                                val borderCol = if (shapeFillColor.isNotBlank()) shapeFillColor else "#94A3B8"
                                val bgCol = if (shapeFillColor.isNotBlank()) "${shapeFillColor}18" else "#F8FAFC"
                                val target = if (inCell) cellBuf else bodyHtml
                                target.append("<div class=\"doc-shape\" style=\"border-color:$borderCol;background:$bgCol\">")
                            }
                            "srgbClr" -> if (inBody) {
                                sanitizeHexColor(attrIgnoreNs(parser, "val"))?.let {
                                    if (inShapeBoxDepth == 0) shapeFillColor = it
                                }
                            }
                            "lastRenderedPageBreak" -> if (inBody && !inTable) {
                                bodyHtml.append("<div class=\"page-break\"><span>Halaman Baru</span></div>")
                            }
                            "br" -> if (inRun) {
                                val brType = attrIgnoreNs(parser, "type")
                                if (brType.equals("page", true)) {
                                    runExtras.append("<div class=\"page-break\"><span>Halaman Baru</span></div>")
                                } else {
                                    runExtras.append("<br/>")
                                }
                            }
                            "blip" -> if (inBody) {
                                val rId = attrIgnoreNs(parser, "embed").ifBlank { attrIgnoreNs(parser, "link") }
                                val imgPath = rels[rId]
                                if (imgPath != null) {
                                    val dataUri = buildImageDataUri(entries, imgPath, imgCache)
                                    if (dataUri != null) {
                                        seenDocImages.add(imgPath)
                                        val htmlImg = "<div class=\"doc-img\"><img src=\"$dataUri\" alt=\"gambar\"/></div>"
                                        if (inRun) runExtras.append(htmlImg)
                                        else if (inPara) paraBuf.append(htmlImg)
                                        else if (inCell) cellBuf.append(htmlImg)
                                        else bodyHtml.append(htmlImg)
                                    }
                                }
                            }
                            "imagedata" -> if (inBody) {
                                val rId = attrIgnoreNs(parser, "id").ifBlank { attrIgnoreNs(parser, "href") }
                                val imgPath = rels[rId]
                                if (imgPath != null) {
                                    val dataUri = buildImageDataUri(entries, imgPath, imgCache)
                                    if (dataUri != null) {
                                        seenDocImages.add(imgPath)
                                        val htmlImg = "<div class=\"doc-img\"><img src=\"$dataUri\" alt=\"gambar\"/></div>"
                                        if (inRun) runExtras.append(htmlImg)
                                        else if (inPara) paraBuf.append(htmlImg)
                                        else if (inCell) cellBuf.append(htmlImg)
                                        else bodyHtml.append(htmlImg)
                                    }
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inText) runText.append(parser.text.orEmpty())
                    }
                    XmlPullParser.END_TAG -> {
                        when (name) {
                            "t" -> inText = false
                            "rPr" -> inRPr = false
                            "r" -> if (inRun) {
                                flushRun()
                                inRun = false
                            }
                            "pPr" -> inPPr = false
                            "p" -> if (inPara) {
                                flushPara()
                                inPara = false
                            }
                            "txbxContent", "textbox" -> if (inShapeBoxDepth > 0) {
                                inShapeBoxDepth--
                                shapeFillColor = ""
                                val target = if (inCell) cellBuf else bodyHtml
                                target.append("</div>")
                            }
                            "tcPr" -> inTcPr = false
                            "tc" -> if (inCell) {
                                val attrs = mutableListOf<String>()
                                if (tcColSpan > 1) attrs.add("colspan=\"$tcColSpan\"")
                                if (tcBg.isNotBlank()) attrs.add("style=\"background:$tcBg\"")
                                val attrStr = if (attrs.isNotEmpty()) " ${attrs.joinToString(" ")}" else ""
                                rowBuf.append("<td$attrStr>${cellBuf}</td>")
                                inCell = false
                            }
                            "tr" -> if (inRow) {
                                bodyHtml.append("<tr>${rowBuf}</tr>")
                                inRow = false
                            }
                            "tbl" -> if (inTable) {
                                bodyHtml.append("</table></div>")
                                inTable = false
                            }
                            "body" -> inBody = false
                        }
                    }
                }
                event = parser.next()
            }
        }

        if (bodyHtml.isEmpty()) return null
        return wrapWordHtml(fileName = fileName, bodyHtml = bodyHtml.toString(), badge = "WORD", subtitle = "")
    }

    fun renderWordTextPage(
        fileName: String,
        plainText: String,
        badge: String = "WORD",
        subtitle: String = ""
    ): String {
        val body = plainText.lines()
            .joinToString("\n") { line ->
                val t = line.trimEnd()
                if (t.isBlank()) "<p class=\"empty-p\">&nbsp;</p>"
                else "<p>${esc(t)}</p>"
            }
        return wrapWordHtml(fileName = fileName, bodyHtml = body, badge = badge, subtitle = subtitle)
    }

    fun renderDocFromBytes(bytes: ByteArray, fileName: String): String? {
        if (bytes.isEmpty()) return null
        // 1. Misnamed DOCX/OOXML ZIP ("PK\x03\x04")
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
            val entries = runCatching { readZipEntries(ByteArrayInputStream(bytes)) }.getOrNull()
            if (!entries.isNullOrEmpty()) {
                renderDocx(entries, fileName)?.let { return it }
            }
        }
        val headText = String(bytes, 0, minOf(bytes.size, 512), Charsets.ISO_8859_1)
        val headLower = headText.trimStart().lowercase(Locale.ROOT)
        // 2. RTF document ("{\rtf") saved with .doc extension
        if (headLower.startsWith("{\\rtf")) {
            val parsed = parseRtfToText(bytes)
            if (parsed.isNotBlank()) {
                return renderWordTextPage(fileName, parsed, badge = "RTF", subtitle = "Mode Baca Dokumen RTF")
            }
        }
        // 3. HTML/Word Web export saved with .doc extension
        if (headLower.startsWith("<!doctype") || headLower.startsWith("<html") ||
            headLower.contains("<html") || headLower.contains("xmlns:w=")
        ) {
            return String(bytes, Charsets.UTF_8)
        }
        // 4. Legacy Word 97-2003 OLE2 binary (.doc): extract UTF-16LE + ASCII text cleanly
        val extracted = extractLegacyDocText(bytes)
        if (extracted.isNotBlank()) {
            return renderWordTextPage(
                fileName = fileName,
                plainText = extracted,
                badge = "DOC",
                subtitle = "Format Word (.doc) lama — mode baca teks terbaik. Gunakan 'App Lain' untuk tata letak penuh."
            )
        }
        return null
    }

    private fun parseRtfToText(bytes: ByteArray): String {
        val raw = String(bytes, Charsets.ISO_8859_1)
        val out = StringBuilder()
        var i = 0
        var depth = 0
        var skipDepth = -1
        while (i < raw.length && out.length < 120_000) {
            val ch = raw[i]
            when (ch) {
                '{' -> {
                    depth++
                    if (skipDepth < 0) {
                        val ahead = raw.substring(i, minOf(raw.length, i + 16)).lowercase(Locale.ROOT)
                        if (ahead.startsWith("{\\fonttbl") || ahead.startsWith("{\\colortbl") ||
                            ahead.startsWith("{\\stylesheet") || ahead.startsWith("{\\info") ||
                            ahead.startsWith("{\\pict") || ahead.startsWith("{\\*\\")
                        ) {
                            skipDepth = depth
                        }
                    }
                    i++
                }
                '}' -> {
                    if (skipDepth == depth) skipDepth = -1
                    depth = (depth - 1).coerceAtLeast(0)
                    i++
                }
                '\\' -> {
                    if (i + 1 >= raw.length) break
                    val next = raw[i + 1]
                    if (next == '\\' || next == '{' || next == '}') {
                        if (skipDepth < 0) out.append(next)
                        i += 2
                    } else if (next == '\'' && i + 3 < raw.length) {
                        if (skipDepth < 0) {
                            val code = raw.substring(i + 2, i + 4).toIntOrNull(16)
                            if (code != null) out.append(code.toChar())
                        }
                        i += 4
                    } else if (next == '~') {
                        if (skipDepth < 0) out.append(' ')
                        i += 2
                    } else {
                        var j = i + 1
                        while (j < raw.length && raw[j].isLetter()) j++
                        val word = raw.substring(i + 1, j)
                        var k = j
                        if (k < raw.length && (raw[k] == '-' || raw[k].isDigit())) {
                            k++
                            while (k < raw.length && raw[k].isDigit()) k++
                        }
                        val numStr = raw.substring(j, k)
                        if (k < raw.length && raw[k] == ' ') k++
                        if (skipDepth < 0) {
                            when (word) {
                                "par", "line" -> out.append('\n')
                                "tab" -> out.append('\t')
                                "u" -> {
                                    val code = numStr.toIntOrNull()
                                    if (code != null) {
                                        val u = if (code < 0) code + 65536 else code
                                        out.append(u.toChar())
                                        if (k < raw.length && raw[k] == '?') k++
                                    }
                                }
                            }
                        }
                        i = k
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    if (skipDepth < 0 && ch.code >= 32) out.append(ch)
                    i++
                }
            }
        }
        return out.toString()
            .lines()
            .map { it.trimEnd() }
            .joinToString("\n")
            .trim()
    }

    private fun extractLegacyDocText(bytes: ByteArray): String {
        val noiseTokens = listOf(
            "Microsoft Word", "Normal.dot", "Times New Roman", "Calibri", "Cambria",
            "Root Entry", "WordDocument", "SummaryInformation", "DocumentSummaryInformation",
            "CompObj", "1Table", "0Table", "WW8Num", "http://schemas."
        )
        fun isReadableLine(s: String): Boolean {
            val t = s.trim()
            if (t.length < 4) return false
            if (noiseTokens.any { t.contains(it, ignoreCase = true) && t.length < 60 }) return false
            val alnum = t.count { it.isLetterOrDigit() || it == ' ' }
            return alnum.toFloat() / t.length.toFloat() >= 0.72f
        }

        val sampleLen = minOf(bytes.size, 650_000)
        // Extract UTF-16LE runs (used by Word 97-2003 for Unicode & modern text)
        val utf16Lines = mutableListOf<String>()
        val uBuf = StringBuilder()
        var idx = 0
        while (idx + 1 < sampleLen) {
            val lo = bytes[idx].toInt() and 0xFF
            val hi = bytes[idx + 1].toInt() and 0xFF
            val ch = (hi shl 8) or lo
            val printable = hi == 0 && (lo in 32..126 || lo == 9 || lo == 10 || lo == 13 || lo in 160..255)
            if (printable) {
                if (lo == 13 || lo == 10) {
                    val line = uBuf.toString().trim()
                    if (isReadableLine(line)) utf16Lines.add(line)
                    uBuf.setLength(0)
                } else {
                    uBuf.append(ch.toChar())
                }
            } else {
                val line = uBuf.toString().trim()
                if (line.length >= 10 && isReadableLine(line)) utf16Lines.add(line)
                uBuf.setLength(0)
            }
            idx += 2
        }
        val utf16Last = uBuf.toString().trim()
        if (utf16Last.length >= 8 && isReadableLine(utf16Last)) utf16Lines.add(utf16Last)

        val asciiLines = mutableListOf<String>()
        if (utf16Lines.sumOf { it.length } < 80) {
            val aBuf = StringBuilder()
            for (i in 0 until sampleLen) {
                val c = bytes[i].toInt() and 0xFF
                if (c in 32..126 || c == 9 || c in 192..255) {
                    aBuf.append(c.toChar())
                } else {
                    val line = aBuf.toString().trim()
                    if (line.length >= 8 && isReadableLine(line)) asciiLines.add(line)
                    aBuf.setLength(0)
                }
            }
            val aLast = aBuf.toString().trim()
            if (aLast.length >= 8 && isReadableLine(aLast)) asciiLines.add(aLast)
        }

        val combined = if (utf16Lines.sumOf { it.length } >= asciiLines.sumOf { it.length }) {
            utf16Lines
        } else {
            asciiLines
        }
        return combined.distinct().joinToString("\n").take(60_000)
    }

    private fun wrapWordHtml(
        fileName: String,
        bodyHtml: String,
        badge: String,
        subtitle: String
    ): String {
        val subtitleHtml = if (subtitle.isNotBlank()) {
            "<div class=\"doc-note\">${esc(subtitle)}</div>"
        } else ""
        return """
            <!DOCTYPE html>
            <html><head><meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width,initial-scale=1.0,minimum-scale=0.5,maximum-scale=4.0,user-scalable=yes"/>
            <style>
              * { box-sizing: border-box; }
              body {
                margin: 0; padding: 10px 8px 32px;
                background: #E2E8F0;
                font-family: -apple-system, Roboto, "Segoe UI", Arial, sans-serif;
                color: #1E293B;
                font-size: 14px;
                line-height: 1.56;
                -webkit-text-size-adjust: 100%;
              }
              .office-ribbon {
                display: flex; align-items: center; gap: 8px;
                background: #185ABD; color: #FFFFFF;
                padding: 10px 14px; border-radius: 10px 10px 0 0;
                font-size: 12.5px; font-weight: 600;
                max-width: 820px; margin: 0 auto;
              }
              .badge {
                background: rgba(255,255,255,0.22);
                padding: 2px 7px; border-radius: 4px; font-size: 10.5px; letter-spacing: 0.4px;
                flex-shrink: 0;
              }
              .doc-title { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
              .doc-note {
                max-width: 820px; margin: 0 auto;
                background: #EFF6FF; color: #1E40AF;
                border-left: 3px solid #185ABD;
                padding: 8px 12px; font-size: 11.5px;
              }
              .page {
                background: #FFFFFF;
                max-width: 820px; margin: 0 auto 14px;
                padding: 22px 18px 34px;
                border-radius: 0 0 10px 10px;
                box-shadow: 0 4px 16px rgba(15,23,42,0.12);
                overflow-wrap: anywhere;
              }
              .page-break {
                margin: 18px -18px;
                border-top: 2px dashed #CBD5E1;
                text-align: center;
                position: relative;
              }
              .page-break span {
                position: relative; top: -10px;
                background: #F1F5F9; color: #64748B;
                font-size: 10px; font-weight: 600;
                padding: 2px 10px; border-radius: 10px;
                border: 1px solid #CBD5E1;
              }
              .doc-shape {
                border: 1.5px solid #94A3B8;
                border-left: 4px solid #185ABD;
                background: #F8FAFC;
                border-radius: 8px;
                padding: 10px 12px;
                margin: 10px 0;
              }
              h1 { font-size: 20px; color: #185ABD; margin: 12px 0 8px; line-height: 1.28; }
              h2 { font-size: 17px; color: #1E3A8A; margin: 12px 0 6px; line-height: 1.32; }
              h3 { font-size: 15px; color: #1F2937; margin: 10px 0 5px; }
              h4 { font-size: 14px; color: #374151; margin: 8px 0 4px; }
              p { margin: 0 0 8px; word-wrap: break-word; }
              p.empty-p { margin: 0 0 4px; font-size: 6px; }
              .bullet { color: #185ABD; font-weight: 700; margin-right: 4px; }
              .tbl-wrap { width: 100%; overflow-x: auto; margin: 10px 0 14px; }
              table { border-collapse: collapse; width: 100%; min-width: 220px; font-size: 12.5px; }
              td, th {
                border: 1px solid #CBD5E1; padding: 6px 8px; vertical-align: top;
                word-wrap: break-word;
              }
              td p { margin: 0 0 3px; }
              td p:last-child { margin-bottom: 0; }
              .doc-img { margin: 10px 0; text-align: center; }
              .doc-img img {
                max-width: 100%; height: auto; border-radius: 6px;
                border: 1px solid #E2E8F0; box-shadow: 0 1px 6px rgba(0,0,0,0.08);
              }
            </style></head><body>
              <div class="office-ribbon"><span class="badge">${esc(badge)}</span><span class="doc-title">${esc(fileName)}</span></div>
              $subtitleHtml
              <div class="page">$bodyHtml</div>
            </body></html>
        """.trimIndent()
    }

    // =========================================================================
    // EXCEL (.XLSX) MULTI-SHEET RENDERER
    // =========================================================================

    private data class XlsxFont(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val color: String? = null,
        val sizePt: Float = 0f
    )

    private val EXCEL_THEME_COLORS = listOf(
        "#FFFFFF", "#000000", "#E7E6E6", "#44546A", "#4472C4",
        "#ED7D31", "#A5A5A5", "#FFC000", "#5B9BD5", "#70AD47"
    )

    private fun resolveExcelColor(parser: XmlPullParser): String? {
        sanitizeHexColor(attrIgnoreNs(parser, "rgb"))?.let { return it }
        val theme = attrIgnoreNs(parser, "theme").toIntOrNull()
        if (theme != null && theme in EXCEL_THEME_COLORS.indices) {
            return EXCEL_THEME_COLORS[theme]
        }
        val indexed = attrIgnoreNs(parser, "indexed").toIntOrNull()
        if (indexed != null) {
            return when (indexed) {
                0, 64 -> "#000000"
                1, 9 -> "#FFFFFF"
                2, 10 -> "#FF0000"
                3, 11 -> "#00FF00"
                4, 12 -> "#0000FF"
                5, 13 -> "#FFFF00"
                22 -> "#C0C0C0"
                23 -> "#808080"
                42 -> "#CCFFCC"
                43 -> "#FFFF99"
                44 -> "#99CCFF"
                else -> null
            }
        }
        return null
    }

    private fun formatExcelNumber(raw: String, numFmtId: Int): String {
        val num = raw.toDoubleOrNull() ?: return raw
        if (numFmtId in setOf(14, 15, 16, 17, 22)) {
            if (num > 0 && num < 2958465) {
                val cal = Calendar.getInstance().apply {
                    set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_YEAR, num.toInt())
                }
                return SimpleDateFormat("dd/MM/yyyy", Locale("id", "ID")).format(cal.time)
            }
        }
        val symbols = DecimalFormatSymbols(Locale("id", "ID"))
        return when (numFmtId) {
            9 -> "${DecimalFormat("0", symbols).format(num * 100)}%"
            10 -> "${DecimalFormat("0.00", symbols).format(num * 100)}%"
            2 -> DecimalFormat("0.00", symbols).format(num)
            3 -> DecimalFormat("#,##0", symbols).format(num)
            4 -> DecimalFormat("#,##0.00", symbols).format(num)
            else -> if (raw.contains('.') && num % 1.0 == 0.0 && raw.length <= 12) {
                num.toLong().toString()
            } else raw
        }
    }

    private data class XlsxStyle(
        val fontIdx: Int = 0,
        val fillColor: String? = null,
        val hAlign: String = "",
        val wrap: Boolean = false,
        val numFmtId: Int = 0
    )

    private data class MergeRange(
        val r1: Int,
        val c1: Int,
        val r2: Int,
        val c2: Int
    )

    private data class SheetCell(
        val value: String,
        val styleIdx: Int,
        val isNumber: Boolean
    )

    fun parseXlsxWorkbook(entries: Map<String, ByteArray>, fileName: String): List<ExcelSheet> {
        val sharedStrings = parseSharedStrings(findEntry(entries, "xl/sharedStrings.xml"))
        val (fonts, fills, styles) = parseXlsxStyles(findEntry(entries, "xl/styles.xml"))
        val wbRels = parseRels(findEntry(entries, "xl/_rels/workbook.xml.rels"), "xl")
        val sheetTargets = parseWorkbookSheets(findEntry(entries, "xl/workbook.xml"), wbRels)
            .ifEmpty {
                entries.keys
                    .filter { Regex("^xl/worksheets/sheet\\d+\\.xml$", RegexOption.IGNORE_CASE).matches(it) }
                    .sortedBy { Regex("\\d+").find(it)?.value?.toIntOrNull() ?: 999 }
                    .mapIndexed { idx, p -> "Sheet ${idx + 1}" to p }
            }

        val imgCache = HashMap<String, String?>()
        val result = mutableListOf<ExcelSheet>()

        for ((sheetName, sheetPath) in sheetTargets) {
            val sBytes = findEntry(entries, sheetPath) ?: continue
            val html = renderXlsxSheetHtml(
                fileName = fileName,
                sheetName = sheetName,
                sheetPath = sheetPath,
                xmlBytes = sBytes,
                entries = entries,
                sharedStrings = sharedStrings,
                fonts = fonts,
                fills = fills,
                styles = styles,
                imgCache = imgCache
            )
            result.add(ExcelSheet(name = sheetName, html = html))
        }
        return result
    }

    private fun parseSharedStrings(xmlBytes: ByteArray?): List<String> {
        if (xmlBytes == null) return emptyList()
        val list = mutableListOf<String>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
            var inSi = false
            var inT = false
            val cur = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                val n = localName(parser.name)
                when (event) {
                    XmlPullParser.START_TAG -> {
                        if (n == "si") { inSi = true; cur.setLength(0) }
                        else if (inSi && n == "t") inT = true
                    }
                    XmlPullParser.TEXT -> if (inSi && inT) cur.append(parser.text.orEmpty())
                    XmlPullParser.END_TAG -> {
                        if (n == "t") inT = false
                        else if (n == "si") { list.add(cur.toString()); inSi = false }
                    }
                }
                event = parser.next()
            }
        }
        return list
    }

    private fun parseXlsxStyles(xmlBytes: ByteArray?): Triple<List<XlsxFont>, List<String?>, List<XlsxStyle>> {
        val fonts = mutableListOf<XlsxFont>()
        val fills = mutableListOf<String?>()
        val styles = mutableListOf<XlsxStyle>()
        if (xmlBytes == null) return Triple(fonts, fills, styles)

        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
            var section = ""
            var curBold = false; var curItalic = false; var curUnder = false
            var curColor: String? = null; var curSize = 0f
            var curFill: String? = null
            var curFontIdx = 0; var curFillIdx = 0; var curNumFmtId = 0; var curAlign = ""; var curWrap = false
            var inCellXfs = false

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                val n = localName(parser.name)
                when (event) {
                    XmlPullParser.START_TAG -> when (n) {
                        "fonts" -> section = "fonts"
                        "fills" -> section = "fills"
                        "cellXfs" -> { section = "xfs"; inCellXfs = true }
                        "font" -> if (section == "fonts") {
                            curBold = false; curItalic = false; curUnder = false; curColor = null; curSize = 0f
                        }
                        "b" -> if (section == "fonts") curBold = attrIgnoreNs(parser, "val") != "0"
                        "i" -> if (section == "fonts") curItalic = attrIgnoreNs(parser, "val") != "0"
                        "u" -> if (section == "fonts") curUnder = attrIgnoreNs(parser, "val") != "none"
                        "sz" -> if (section == "fonts") curSize = attrIgnoreNs(parser, "val").toFloatOrNull() ?: 0f
                        "color" -> if (section == "fonts") {
                            curColor = resolveExcelColor(parser)
                        }
                        "fill" -> if (section == "fills") curFill = null
                        "fgColor" -> if (section == "fills") {
                            curFill = resolveExcelColor(parser)
                        }
                        "xf" -> if (inCellXfs) {
                            curFontIdx = attrIgnoreNs(parser, "fontId").toIntOrNull() ?: 0
                            curFillIdx = attrIgnoreNs(parser, "fillId").toIntOrNull() ?: 0
                            curNumFmtId = attrIgnoreNs(parser, "numFmtId").toIntOrNull() ?: 0
                            curAlign = ""; curWrap = false
                        }
                        "alignment" -> if (inCellXfs) {
                            curAlign = attrIgnoreNs(parser, "horizontal")
                            curWrap = attrIgnoreNs(parser, "wrapText") == "1" || attrIgnoreNs(parser, "wrapText").equals("true", true)
                        }
                    }
                    XmlPullParser.END_TAG -> when (n) {
                        "font" -> if (section == "fonts") fonts.add(XlsxFont(curBold, curItalic, curUnder, curColor, curSize))
                        "fill" -> if (section == "fills") fills.add(curFill)
                        "xf" -> if (inCellXfs) {
                            val bg = fills.getOrNull(curFillIdx)
                            styles.add(XlsxStyle(curFontIdx, bg, curAlign, curWrap, curNumFmtId))
                        }
                        "cellXfs" -> { inCellXfs = false; section = "" }
                        "fonts", "fills" -> section = ""
                    }
                }
                event = parser.next()
            }
        }
        return Triple(fonts, fills, styles)
    }

    private fun parseWorkbookSheets(xmlBytes: ByteArray?, wbRels: Map<String, String>): List<Pair<String, String>> {
        if (xmlBytes == null) return emptyList()
        val list = mutableListOf<Pair<String, String>>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && localName(parser.name) == "sheet") {
                    val name = attrIgnoreNs(parser, "name").ifBlank { "Sheet ${list.size + 1}" }
                    val rId = attrIgnoreNs(parser, "id")
                    val target = wbRels[rId]
                    if (target != null) list.add(name to target)
                }
                event = parser.next()
            }
        }
        return list
    }

    private fun colRefToIndex(ref: String): Int {
        var idx = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') idx = idx * 26 + (ch - 'A' + 1)
            else if (ch in 'a'..'z') idx = idx * 26 + (ch - 'a' + 1)
            else break
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun rowRefToIndex(ref: String): Int {
        val digits = ref.filter { it in '0'..'9' }
        return (digits.toIntOrNull() ?: 1).minus(1).coerceAtLeast(0)
    }

    private fun colIndexToName(col: Int): String {
        var n = col + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.insert(0, ('A' + rem))
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun parseSheetImages(
        sheetPath: String,
        entries: Map<String, ByteArray>,
        imgCache: MutableMap<String, String?>
    ): List<String> {
        val dir = sheetPath.substringBeforeLast('/', "xl/worksheets")
        val file = sheetPath.substringAfterLast('/')
        val sheetRels = parseRels(findEntry(entries, "$dir/_rels/$file.rels"), dir)
        val uris = mutableListOf<String>()

        val drawingTargets = sheetRels.values.filter { it.contains("drawing", true) && it.endsWith(".xml", true) }
        for (drawPath in drawingTargets) {
            val dBytes = findEntry(entries, drawPath) ?: continue
            val dDir = drawPath.substringBeforeLast('/', "xl/drawings")
            val dFile = drawPath.substringAfterLast('/')
            val dRels = parseRels(findEntry(entries, "$dDir/_rels/$dFile.rels"), dDir)
            runCatching {
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(ByteArrayInputStream(dBytes), "UTF-8")
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && localName(parser.name) == "blip") {
                        val rId = attrIgnoreNs(parser, "embed").ifBlank { attrIgnoreNs(parser, "link") }
                        val imgPath = dRels[rId]
                        if (imgPath != null) {
                            buildImageDataUri(entries, imgPath, imgCache)?.let { uris.add(it) }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return uris
    }

    private fun renderXlsxSheetHtml(
        fileName: String,
        sheetName: String,
        sheetPath: String,
        xmlBytes: ByteArray,
        entries: Map<String, ByteArray>,
        sharedStrings: List<String>,
        fonts: List<XlsxFont>,
        fills: List<String?>,
        styles: List<XlsxStyle>,
        imgCache: MutableMap<String, String?>
    ): String {
        val grid = HashMap<Pair<Int, Int>, SheetCell>()
        val merges = mutableListOf<MergeRange>()
        val colWidths = HashMap<Int, Float>()
        var maxRow = 0
        var maxCol = 0

        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
            var curRowIdx = -1
            var curColIdx = 0
            var cellType = ""
            var cellStyle = 0
            var inVal = false
            var inT = false
            val textBuf = StringBuilder()

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                val n = localName(parser.name)
                when (event) {
                    XmlPullParser.START_TAG -> when (n) {
                        "col" -> {
                            val min = attrIgnoreNs(parser, "min").toIntOrNull() ?: 0
                            val maxC = attrIgnoreNs(parser, "max").toIntOrNull() ?: min
                            val w = attrIgnoreNs(parser, "width").toFloatOrNull() ?: 0f
                            if (min > 0 && w > 0f) {
                                for (c in (min - 1)..(maxC - 1).coerceAtMost(MAX_XLSX_COLS)) {
                                    colWidths[c] = (w * 7.8f).coerceIn(48f, 280f)
                                }
                            }
                        }
                        "row" -> {
                            val rAttr = attrIgnoreNs(parser, "r").toIntOrNull()
                            curRowIdx = if (rAttr != null) (rAttr - 1).coerceAtLeast(0) else curRowIdx + 1
                            curColIdx = 0
                        }
                        "c" -> {
                            val ref = attrIgnoreNs(parser, "r")
                            if (ref.isNotBlank()) {
                                curColIdx = colRefToIndex(ref)
                                val rowFromRef = rowRefToIndex(ref)
                                if (rowFromRef >= 0) curRowIdx = rowFromRef
                            }
                            cellType = attrIgnoreNs(parser, "t")
                            cellStyle = attrIgnoreNs(parser, "s").toIntOrNull() ?: 0
                            textBuf.setLength(0)
                        }
                        "v" -> inVal = true
                        "t" -> inT = true
                        "mergeCell" -> {
                            val ref = attrIgnoreNs(parser, "ref")
                            val parts = ref.split(':')
                            if (parts.size == 2) {
                                val r1 = rowRefToIndex(parts[0]); val c1 = colRefToIndex(parts[0])
                                val r2 = rowRefToIndex(parts[1]); val c2 = colRefToIndex(parts[1])
                                if (r1 < MAX_XLSX_ROWS && c1 < MAX_XLSX_COLS) {
                                    merges.add(MergeRange(r1, c1, r2.coerceAtMost(MAX_XLSX_ROWS - 1), c2.coerceAtMost(MAX_XLSX_COLS - 1)))
                                    if (r2 > maxRow) maxRow = r2
                                    if (c2 > maxCol) maxCol = c2
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT -> if (inVal || inT) textBuf.append(parser.text.orEmpty())
                    XmlPullParser.END_TAG -> when (n) {
                        "v" -> inVal = false
                        "t" -> inT = false
                        "c" -> {
                            if (curRowIdx in 0 until MAX_XLSX_ROWS && curColIdx in 0 until MAX_XLSX_COLS) {
                                val raw = textBuf.toString()
                                val value = when (cellType) {
                                    "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                                    "b" -> if (raw == "1") "TRUE" else "FALSE"
                                    else -> raw
                                }
                                val isNum = cellType.isEmpty() || cellType == "n"
                                if (value.isNotEmpty() || cellStyle > 0) {
                                    grid[curRowIdx to curColIdx] = SheetCell(value, cellStyle, isNum)
                                    if (curRowIdx > maxRow) maxRow = curRowIdx
                                    if (curColIdx > maxCol) maxCol = curColIdx
                                }
                            }
                            curColIdx++
                        }
                    }
                }
                event = parser.next()
            }
        }

        val clampedRows = (maxRow + 1).coerceIn(1, MAX_XLSX_ROWS)
        val clampedCols = (maxCol + 1).coerceIn(1, MAX_XLSX_COLS)

        val mergeOrigin = HashMap<Pair<Int, Int>, MergeRange>()
        val mergeHidden = HashSet<Pair<Int, Int>>()
        for (m in merges) {
            mergeOrigin[m.r1 to m.c1] = m
            for (r in m.r1..m.r2) for (c in m.c1..m.c2) {
                if (r != m.r1 || c != m.c1) mergeHidden.add(r to c)
            }
        }

        val images = parseSheetImages(sheetPath, entries, imgCache)

        val sb = StringBuilder()
        sb.append("""
            <!DOCTYPE html>
            <html><head><meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width,initial-scale=1.0,minimum-scale=0.1,maximum-scale=4.0,user-scalable=yes"/>
            <style>
              * { box-sizing: border-box; }
              body {
                margin: 0; padding: 0; background: #F1F5F9;
                font-family: -apple-system, Roboto, Arial, sans-serif; color: #1E293B;
              }
              .xl-header {
                position: sticky; top: 0; z-index: 30;
                background: #107C41; color: #FFFFFF;
                padding: 8px 12px; font-size: 12px; font-weight: 600;
                display: flex; justify-content: space-between; align-items: center;
              }
              .badge { background: rgba(255,255,255,0.22); padding: 2px 7px; border-radius: 4px; font-size: 10px; }
              .sheet-wrap { overflow: auto; background: #FFFFFF; }
              table { border-collapse: collapse; table-layout: auto; background: #FFFFFF; font-size: 12px; }
              th, td {
                border: 1px solid #CBD5E1; padding: 4px 7px; white-space: nowrap;
                vertical-align: middle; min-width: 56px;
              }
              th.corner {
                position: sticky; top: 0; left: 0; z-index: 20;
                background: #E2E8F0; min-width: 38px; width: 38px;
              }
              th.col-h {
                position: sticky; top: 0; z-index: 15;
                background: #E2E8F0; color: #334155; font-weight: 600;
                text-align: center; font-size: 11px;
              }
              th.row-h {
                position: sticky; left: 0; z-index: 10;
                background: #F1F5F9; color: #475569; font-weight: 600;
                text-align: center; font-size: 11px; min-width: 38px; width: 38px;
              }
              .xl-images { padding: 12px; background: #F8FAFC; border-top: 2px solid #CBD5E1; }
              .xl-images-title { font-size: 12px; font-weight: 700; color: #107C41; margin-bottom: 8px; }
              .xl-img-card {
                background: #FFFFFF; border: 1px solid #CBD5E1; border-radius: 8px;
                padding: 8px; margin-bottom: 10px; text-align: center;
              }
              .xl-img-card img { max-width: 100%; height: auto; border-radius: 4px; }
            </style></head><body>
              <div class="xl-header">
                <span><span class="badge">EXCEL</span> &nbsp;${esc(sheetName)}</span>
                <span style="opacity:0.85;font-size:11px">${esc(fileName)}</span>
              </div>
              <div class="sheet-wrap"><table><thead><tr><th class="corner"></th>
        """.trimIndent())

        for (c in 0 until clampedCols) {
            val wStyle = colWidths[c]?.let { " style=\"min-width:${it.toInt()}px\"" }.orEmpty()
            sb.append("<th class=\"col-h\"$wStyle>${colIndexToName(c)}</th>")
        }
        sb.append("</tr></thead><tbody>")

        for (r in 0 until clampedRows) {
            sb.append("<tr><th class=\"row-h\">${r + 1}</th>")
            for (c in 0 until clampedCols) {
                val key = r to c
                if (key in mergeHidden) continue
                val cell = grid[key]
                val m = mergeOrigin[key]
                val attrs = StringBuilder()
                if (m != null) {
                    val rs = (m.r2 - m.r1 + 1).coerceAtLeast(1)
                    val cs = (m.c2 - m.c1 + 1).coerceAtLeast(1)
                    if (rs > 1) attrs.append(" rowspan=\"$rs\"")
                    if (cs > 1) attrs.append(" colspan=\"$cs\"")
                }
                val css = mutableListOf<String>()
                if (cell != null) {
                    val st = styles.getOrNull(cell.styleIdx)
                    val f = st?.let { fonts.getOrNull(it.fontIdx) }
                    if (st?.fillColor != null && st.fillColor != "#000000") {
                        css.add("background:${st.fillColor}")
                    }
                    if (f?.bold == true) css.add("font-weight:700")
                    if (f?.italic == true) css.add("font-style:italic")
                    if (f?.underline == true) css.add("text-decoration:underline")
                    if (f?.color != null) css.add("color:${f.color}")
                    if (f != null && f.sizePt > 0f) css.add("font-size:${f.sizePt.coerceIn(8f, 24f)}pt")
                    when {
                        st?.hAlign.equals("center", true) -> css.add("text-align:center")
                        st?.hAlign.equals("right", true) -> css.add("text-align:right")
                        st?.hAlign.equals("left", true) -> css.add("text-align:left")
                        cell.isNumber -> css.add("text-align:right")
                    }
                    if (st?.wrap == true) css.add("white-space:pre-wrap;max-width:260px")
                }
                val displayText = if (cell != null && cell.isNumber && cell.value.isNotBlank()) {
                    val st = styles.getOrNull(cell.styleIdx)
                    if (st != null && st.numFmtId > 0) formatExcelNumber(cell.value, st.numFmtId) else cell.value
                } else {
                    cell?.value.orEmpty()
                }
                if (css.isNotEmpty()) attrs.append(" style=\"${css.joinToString(";")}\"")
                sb.append("<td$attrs>${esc(displayText)}</td>")
            }
            sb.append("</tr>")
        }
        sb.append("</tbody></table></div>")

        if (images.isNotEmpty()) {
            sb.append("<div class=\"xl-images\"><div class=\"xl-images-title\">Gambar di Sheet (${images.size})</div>")
            images.forEachIndexed { idx, uri ->
                sb.append("<div class=\"xl-img-card\"><img src=\"$uri\" alt=\"Gambar ${idx + 1}\"/></div>")
            }
            sb.append("</div>")
        }

        sb.append("</body></html>")
        return sb.toString()
    }

    // =========================================================================
    // POWERPOINT (.PPTX) RENDERER
    // =========================================================================

    fun renderPptx(entries: Map<String, ByteArray>, fileName: String): String? {
        val slidePaths = entries.keys
            .filter { Regex("^ppt/slides/slide\\d+\\.xml$", RegexOption.IGNORE_CASE).matches(it) }
            .sortedBy { Regex("\\d+").find(it)?.value?.toIntOrNull() ?: 999 }
        if (slidePaths.isEmpty()) return null

        val imgCache = HashMap<String, String?>()
        val slidesHtml = StringBuilder()

        slidePaths.forEachIndexed { idx, sPath ->
            val sBytes = findEntry(entries, sPath) ?: return@forEachIndexed
            val sDir = sPath.substringBeforeLast('/', "ppt/slides")
            val sFile = sPath.substringAfterLast('/')
            val sRels = parseRels(findEntry(entries, "$sDir/_rels/$sFile.rels"), sDir)

            val paras = mutableListOf<Triple<String, Boolean, String?>>() // text, isBullet, hexColor
            val slideTables = mutableListOf<String>()
            val imgs = mutableListOf<String>()
            var slideBgHex: String? = null

            runCatching {
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(ByteArrayInputStream(sBytes), "UTF-8")
                var inBg = false
                var inTbl = false
                var inTr = false
                var inTc = false
                var inP = false
                var inT = false
                var isBullet = false
                var isBoldRun = false
                var curColor: String? = null
                val cur = StringBuilder()
                val cellBuf = StringBuilder()
                val rowBuf = StringBuilder()
                val tblBuf = StringBuilder()
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    val n = localName(parser.name)
                    when (event) {
                        XmlPullParser.START_TAG -> when (n) {
                            "bg" -> inBg = true
                            "srgbClr" -> {
                                val hex = sanitizeHexColor(attrIgnoreNs(parser, "val"))
                                if (inBg && slideBgHex == null && hex != null) slideBgHex = hex
                                else if (inP && hex != null) curColor = hex
                            }
                            "tbl" -> { inTbl = true; tblBuf.setLength(0) }
                            "tr" -> if (inTbl) { inTr = true; rowBuf.setLength(0) }
                            "tc" -> if (inTr) { inTc = true; cellBuf.setLength(0) }
                            "p" -> { inP = true; isBullet = false; isBoldRun = false; curColor = null; cur.setLength(0) }
                            "buChar" -> if (inP) isBullet = true
                            "rPr" -> if (inP) {
                                val bAttr = attrIgnoreNs(parser, "b")
                                if (bAttr == "1" || bAttr.equals("true", true)) isBoldRun = true
                            }
                            "t" -> if (inP) inT = true
                            "blip" -> {
                                val rId = attrIgnoreNs(parser, "embed").ifBlank { attrIgnoreNs(parser, "link") }
                                val imgPath = sRels[rId]
                                if (imgPath != null) {
                                    buildImageDataUri(entries, imgPath, imgCache)?.let { imgs.add(it) }
                                }
                            }
                        }
                        XmlPullParser.TEXT -> if (inT) cur.append(parser.text.orEmpty())
                        XmlPullParser.END_TAG -> when (n) {
                            "bg" -> inBg = false
                            "t" -> inT = false
                            "p" -> {
                                val t = cur.toString().trim()
                                if (t.isNotEmpty()) {
                                    if (inTc) {
                                        if (cellBuf.isNotEmpty()) cellBuf.append(" ")
                                        cellBuf.append(esc(t))
                                    } else {
                                        paras.add(Triple(t, isBullet, if (isBoldRun) curColor ?: "#0F172A" else curColor))
                                    }
                                }
                                inP = false
                            }
                            "tc" -> if (inTc) {
                                rowBuf.append("<td>${cellBuf}</td>")
                                inTc = false
                            }
                            "tr" -> if (inTr) {
                                tblBuf.append("<tr>${rowBuf}</tr>")
                                inTr = false
                            }
                            "tbl" -> if (inTbl) {
                                slideTables.add("<div class=\"s-tbl\"><table>${tblBuf}</table></div>")
                                inTbl = false
                            }
                        }
                    }
                    event = parser.next()
                }
            }

            val bgStyle = slideBgHex?.let { " style=\"background:$it\"" }.orEmpty()
            slidesHtml.append("<div class=\"slide\"$bgStyle><div class=\"slide-head\"><span class=\"sbadge\">SLIDE ${idx + 1} / ${slidePaths.size}</span></div>")
            paras.forEachIndexed { pIdx, (text, bullet, color) ->
                val cStyle = color?.let { " style=\"color:$it\"" }.orEmpty()
                when {
                    pIdx == 0 && !bullet -> slidesHtml.append("<h2$cStyle>${esc(text)}</h2>")
                    bullet -> slidesHtml.append("<p class=\"s-bullet\"$cStyle>• ${esc(text)}</p>")
                    else -> slidesHtml.append("<p$cStyle>${esc(text)}</p>")
                }
            }
            slideTables.forEach { slidesHtml.append(it) }
            imgs.forEach { uri ->
                slidesHtml.append("<div class=\"s-img\"><img src=\"$uri\" alt=\"slide image\"/></div>")
            }
            if (paras.isEmpty() && slideTables.isEmpty() && imgs.isEmpty()) {
                slidesHtml.append("<p style=\"color:#94A3B8;font-style:italic\">(Slide kosong)</p>")
            }
            slidesHtml.append("</div>")
        }

        return """
            <!DOCTYPE html>
            <html><head><meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width,initial-scale=1.0,minimum-scale=0.1,maximum-scale=4.0,user-scalable=yes"/>
            <style>
              * { box-sizing: border-box; }
              body { margin: 0; padding: 10px 10px 24px; background: #1E293B; font-family: -apple-system, Roboto, Arial, sans-serif; }
              .ppt-bar { background: #C43E1C; color: #FFF; padding: 8px 12px; border-radius: 8px; margin-bottom: 12px; font-size: 12px; font-weight: 600; }
              .slide {
                background: #FFFFFF; color: #1E293B; border-radius: 10px;
                padding: 16px 18px 20px; margin: 0 auto 14px;
                max-width: 960px; aspect-ratio: 16 / 9;
                overflow-y: auto;
                box-shadow: 0 6px 18px rgba(0,0,0,0.32); border-top: 4px solid #C43E1C;
              }
              .slide-head { margin-bottom: 8px; }
              .sbadge { font-size: 10px; font-weight: 700; color: #C43E1C; background: #FEE2E2; padding: 2px 7px; border-radius: 4px; }
              h2 { font-size: 17px; margin: 6px 0 8px; color: #0F172A; line-height: 1.25; }
              p { margin: 0 0 6px; font-size: 13px; line-height: 1.45; }
              p.s-bullet { padding-left: 10px; }
              .s-tbl { overflow-x: auto; margin: 8px 0; }
              .s-tbl table { width: 100%; border-collapse: collapse; font-size: 11.5px; }
              .s-tbl td { border: 1px solid #CBD5E1; padding: 4px 6px; background: rgba(255,255,255,0.85); }
              .s-img { text-align: center; margin: 10px 0; }
              .s-img img { max-width: 100%; height: auto; border-radius: 6px; border: 1px solid #E2E8F0; }
            </style></head><body>
              <div class="ppt-bar">PPTX • ${esc(fileName)} (${slidePaths.size} slide · 16:9)</div>
              $slidesHtml
            </body></html>
        """.trimIndent()
    }
}

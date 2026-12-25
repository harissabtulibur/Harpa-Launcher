package com.harissabtulibur.harpalauncher.ui.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.Xml
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.webkit.WebSettings
import android.widget.LinearLayout
import android.widget.TableRow
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import android.content.res.ColorStateList
import com.harissabtulibur.harpalauncher.HarpaLauncherApp
import com.harissabtulibur.harpalauncher.data.FileCategory
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import com.harissabtulibur.harpalauncher.databinding.ActivityFileViewerBinding
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import com.harissabtulibur.harpalauncher.util.FileActionsHelper
import com.harissabtulibur.harpalauncher.util.FolderOpener
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

class FileViewerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFileViewerBinding
    private lateinit var currentFile: IndexedFileItem

    private var pdfDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var pdfPageIndex: Int = 0
    private var currentPdfBitmap: Bitmap? = null
    private var currentImageBitmap: Bitmap? = null
    private var zoomScale: Float = 1.0f
    private var baseTextSizeSp: Float = 13f
    private var baseImageWidthPx: Int = 0
    private var baseImageHeightPx: Int = 0
    private val pptCardViews = mutableListOf<LinearLayout>()
    private val pptBodyViews = mutableListOf<TextView>()
    private val pptTitleViews = mutableListOf<TextView>()
    private val tableCellViews = mutableListOf<TextView>()
    private val tableDataRows = mutableListOf<TableRow>()
    private var tableHeaderRow: TableRow? = null
    private var accentColorInt: Int = Color.parseColor("#3B82F6")
    private var currentPalette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")
    private var xlsxSheets: List<OfficeDocumentRenderer.ExcelSheet> = emptyList()
    private var activeSheetIndex: Int = 0
    private var currentOfficeHtml: String? = null
    private lateinit var scaleGestureDetector: ScaleGestureDetector

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFileViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        currentPalette = ThemeManager.getPalette(ThemeManager.getThemeColor(this))
        applyAccentTheme()
        lifecycleScope.launch {
            val savedAccent = runCatching {
                (application as HarpaLauncherApp).preferences.getSettings().accentColor
            }.getOrDefault("teal")
            accentColorInt = AccentColorHelper.getColorInt(savedAccent)
            applyAccentTheme()
        }
        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest { colorId ->
                currentPalette = ThemeManager.getPalette(colorId)
                applyAccentTheme()
            }
        }

        currentFile = IndexedFileItem(
            id = intent.getLongExtra(EXTRA_ID, 0L),
            name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "File" },
            path = intent.getStringExtra(EXTRA_PATH).orEmpty(),
            mimeType = intent.getStringExtra(EXTRA_MIME).orEmpty(),
            extension = intent.getStringExtra(EXTRA_EXT).orEmpty().lowercase(Locale.ROOT),
            category = FileCategory.OTHER,
            sizeBytes = intent.getLongExtra(EXTRA_SIZE, 0L),
            dateModified = intent.getLongExtra(EXTRA_DATE, 0L),
            folderName = intent.getStringExtra(EXTRA_FOLDER).orEmpty(),
            contentUri = intent.getStringExtra(EXTRA_URI).orEmpty()
        )
        com.harissabtulibur.harpalauncher.player.LastOpenedFileStore.save(this, currentFile)

        val extLabel = currentFile.extension.ifBlank {
            currentFile.name.substringAfterLast('.', "file")
        }.uppercase(Locale.ROOT)
        binding.viewerFileName.text = currentFile.name
        binding.viewerFileName.isClickable = true
        binding.viewerFileName.isFocusable = true
        binding.viewerFileName.setOnClickListener { showFileLocationFloatingDialog() }
        binding.viewerFileMeta.text =
            "Read-only · ${FileActionsHelper.formatSize(currentFile.sizeBytes)} · $extLabel"
        val displayLocation = currentFile.path.ifBlank {
            currentFile.contentUri.ifBlank { currentFile.folderName }
        }
        binding.viewerFilePath.text = displayLocation

        scaleGestureDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val next = (zoomScale * detector.scaleFactor).coerceIn(0.10f, 4.0f)
                    if (kotlin.math.abs(next - zoomScale) > 0.01f) {
                        zoomScale = next
                        applyZoom()
                    }
                    return true
                }
            }
        )

        binding.btnViewerBack.setOnClickListener { finish() }
        binding.btnViewerOpenFolder.setOnClickListener {
            val targetPath = currentFile.path.ifBlank { currentFile.folderName }
            FolderOpener.openFolderUniversal(this, targetPath, highlightPath = currentFile.path)
        }
        binding.btnViewerOpenExternal.setOnClickListener {
            FileActionsHelper.openExternal(this, currentFile)
        }
        binding.btnZoomOut.setOnClickListener {
            val step = if (zoomScale <= 0.35f) 0.10f else 0.25f
            zoomScale = (zoomScale - step).coerceIn(0.10f, 4.0f)
            applyZoom()
        }
        binding.btnZoomIn.setOnClickListener {
            val step = if (zoomScale < 0.35f) 0.10f else 0.25f
            zoomScale = (zoomScale + step).coerceIn(0.10f, 4.0f)
            applyZoom()
        }
        binding.btnZoomReset.setOnClickListener {
            zoomScale = 1.0f
            applyZoom()
        }
        binding.btnPdfPrev.setOnClickListener {
            if (pdfPageIndex > 0) {
                pdfPageIndex--
                renderPdfPage()
            }
        }
        binding.btnPdfNext.setOnClickListener {
            val count = pdfRenderer?.pageCount ?: 0
            if (pdfPageIndex < count - 1) {
                pdfPageIndex++
                renderPdfPage()
            }
        }

        configureOfficeWebView()
        applyZoom()
        loadFileContent()
    }

    private fun configureOfficeWebView() {
        binding.viewerOfficeWebView.settings.apply {
            javaScriptEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            useWideViewPort = true
            loadWithOverviewMode = true
            textZoom = 100
            cacheMode = WebSettings.LOAD_NO_CACHE
            defaultTextEncodingName = "utf-8"
        }
        binding.viewerOfficeWebView.setBackgroundColor(Color.parseColor("#E2E8F0"))
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::scaleGestureDetector.isInitialized && ev.pointerCount >= 2) {
            scaleGestureDetector.onTouchEvent(ev)
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun applyAccentTheme() {
        val p = currentPalette
        val density = resources.displayMetrics.density
        binding.viewerRoot.setBackgroundColor(p.background)
        binding.viewerToolbar.setBackgroundColor(p.surface)
        binding.viewerZoomControls.setBackgroundColor(p.subtleBg)
        binding.viewerPdfControls.setBackgroundColor(p.surface)
        window.statusBarColor = p.surface

        binding.btnViewerBack.imageTintList = ColorStateList.valueOf(p.iconTint)
        binding.viewerFileName.setTextColor(p.textPrimary)
        binding.viewerFileMeta.setTextColor(p.textSecondary)
        binding.viewerFilePath.setTextColor(p.textSecondary)
        binding.viewerTextContent.setTextColor(p.textPrimary)
        binding.viewerErrorText.setTextColor(p.textSecondary)
        binding.viewerZoomLabel.setTextColor(p.textPrimary)
        binding.viewerPdfPageLabel.setTextColor(p.textPrimary)

        binding.btnZoomOut.setTextColor(p.textPrimary)
        binding.btnZoomIn.setTextColor(p.textPrimary)
        binding.btnPdfPrev.setTextColor(p.textPrimary)
        binding.btnPdfNext.setTextColor(p.textPrimary)
        binding.btnZoomReset.setTextColor(accentColorInt)

        val btnDrawable = ThemeManager.makeOutlinedDrawable(
            fillColor = if (p.isLight) p.subtleBg else Color.parseColor("#26FFFFFF"),
            borderColor = ThemeManager.getOutlineColor(p.id, 180),
            cornerDp = 8f,
            strokeDp = 1f,
            density = density
        )
        binding.btnViewerOpenFolder.background = btnDrawable
        binding.btnViewerOpenExternal.background = btnDrawable.constantState?.newDrawable()?.mutate() ?: btnDrawable
        binding.btnViewerOpenFolder.setTextColor(p.textPrimary)
        binding.btnViewerOpenExternal.setTextColor(p.textPrimary)

        binding.viewerLoading.indeterminateTintList = ColorStateList.valueOf(accentColorInt)
        pptCardViews.forEach { card ->
            card.background = ThemeManager.makeOutlinedDrawable(
                fillColor = p.cardBg,
                borderColor = ThemeManager.getOutlineColor(p.id, 140),
                cornerDp = 12f,
                strokeDp = 1f,
                density = density
            )
        }
        pptTitleViews.forEach { it.setTextColor(if (p.isLight) p.iconTint else accentColorInt) }
        pptBodyViews.forEach { it.setTextColor(p.textPrimary) }
        tableHeaderRow?.setBackgroundColor(accentColorInt)
        val headerTextColor = ThemeManager.getContrastTextColor(accentColorInt)
        tableHeaderRow?.let { row ->
            for (i in 0 until row.childCount) {
                (row.getChildAt(i) as? TextView)?.setTextColor(headerTextColor)
            }
        }
        tableDataRows.forEachIndexed { idx, row ->
            row.setBackgroundColor(if (idx % 2 == 0) p.background else p.cardBg)
            for (i in 0 until row.childCount) {
                (row.getChildAt(i) as? TextView)?.setTextColor(p.textPrimary)
            }
        }
    }

    private fun applyZoom() {
        val pct = (zoomScale * 100f).toInt().coerceIn(10, 400)
        binding.viewerZoomLabel.text = "$pct%"
        binding.btnZoomOut.isEnabled = zoomScale > 0.101f
        binding.btnZoomIn.isEnabled = zoomScale < 3.99f

        if (binding.viewerOfficeWebView.visibility == View.VISIBLE && currentOfficeHtml != null) {
            binding.viewerOfficeWebView.settings.textZoom = pct.coerceIn(50, 260)
        }
        if (binding.viewerImageScroll.visibility == View.VISIBLE && baseImageWidthPx > 0 && baseImageHeightPx > 0) {
            val lp = binding.viewerImageView.layoutParams
            lp.width = (baseImageWidthPx * zoomScale).toInt().coerceAtLeast(1)
            lp.height = (baseImageHeightPx * zoomScale).toInt().coerceAtLeast(1)
            binding.viewerImageView.layoutParams = lp
        }
        if (binding.viewerTextScroll.visibility == View.VISIBLE) {
            binding.viewerTextContent.textSize = (baseTextSizeSp * zoomScale).coerceIn(4f, 48f)
            pptBodyViews.forEach { tv ->
                tv.textSize = (14f * zoomScale).coerceIn(4f, 48f)
            }
        }
        if (binding.viewerTableScroll.visibility == View.VISIBLE) {
            tableCellViews.forEach { tv ->
                tv.textSize = (12f * zoomScale).coerceIn(3.5f, 38f)
            }
        }
    }

    private fun injectWebViewZoom(html: String, pct: Int): String {
        if (pct == 100) return html
        val zoomStyle = "<style id=\"harpa-zoom\">body{zoom:${pct}%;transform-origin:top left;}</style>"
        return if (html.contains("</head>", ignoreCase = true)) {
            html.replaceFirst(Regex("</head>", RegexOption.IGNORE_CASE), "$zoomStyle</head>")
        } else {
            zoomStyle + html
        }
    }

    override fun onDestroy() {
        runCatching {
            binding.viewerOfficeWebView.stopLoading()
            binding.viewerOfficeWebView.loadUrl("about:blank")
            binding.viewerOfficeWebView.destroy()
        }
        binding.viewerImageView.setImageDrawable(null)
        currentPdfBitmap?.let { if (!it.isRecycled) it.recycle() }
        currentPdfBitmap = null
        currentImageBitmap?.let { if (!it.isRecycled) it.recycle() }
        currentImageBitmap = null
        runCatching { pdfRenderer?.close() }
        runCatching { pdfDescriptor?.close() }
        super.onDestroy()
    }

    private fun showFileLocationFloatingDialog() {
        val parentFolder = currentFile.path.takeIf { it.contains('/') }
            ?.substringBeforeLast('/')
            ?.ifBlank { "/" }
            ?: currentFile.folderName.ifBlank { "Tidak diketahui" }
        val fullPath = currentFile.path.ifBlank {
            currentFile.contentUri.ifBlank { parentFolder }
        }
        val msg = buildString {
            append("Nama File:\n")
            append(currentFile.name)
            append("\n\nFolder:\n")
            append(parentFolder)
            append("\n\nLokasi Lengkap:\n")
            append(fullPath)
            if (currentFile.extension.lowercase(Locale.ROOT) in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")) {
                append("\n\nCatatan: Gambar dibuka langsung di RAM (tanpa disimpan ke cache atau penyimpanan).")
            }
        }
        AlertDialog.Builder(this)
            .setTitle("Lokasi File")
            .setMessage(msg)
            .setPositiveButton("Buka Folder") { _, _ ->
                FolderOpener.openFolderUniversal(this, currentFile.path.ifBlank { currentFile.folderName })
            }
            .setNeutralButton("Salin Path") { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Lokasi File", fullPath))
                Toast.makeText(this, "Path disalin ke clipboard.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun openInputStream(): InputStream? {
        if (currentFile.contentUri.startsWith("content://")) {
            val fromUri = runCatching {
                contentResolver.openInputStream(Uri.parse(currentFile.contentUri))
            }.getOrNull()
            if (fromUri != null) return fromUri
        }
        if (currentFile.path.isNotBlank()) {
            val f = File(currentFile.path)
            if (f.exists() && f.canRead()) {
                val fromFile = runCatching { f.inputStream() }.getOrNull()
                if (fromFile != null) return fromFile
            }
        }
        if (currentFile.contentUri.isNotBlank() && !currentFile.contentUri.startsWith("content://")) {
            return runCatching { contentResolver.openInputStream(Uri.parse(currentFile.contentUri)) }.getOrNull()
        }
        return null
    }

    private fun openParcelDescriptor(): ParcelFileDescriptor? {
        if (currentFile.contentUri.startsWith("content://")) {
            return runCatching { contentResolver.openFileDescriptor(Uri.parse(currentFile.contentUri), "r") }.getOrNull()
        }
        val f = File(currentFile.path)
        if (f.exists() && f.canRead()) {
            return runCatching { ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY) }.getOrNull()
        }
        return null
    }

    private fun loadFileContent() {
        binding.viewerLoading.visibility = View.VISIBLE
        val ext = currentFile.extension.ifBlank {
            currentFile.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        }

        when (ext) {
            "pdf" -> loadPdf()
            "jpg", "jpeg", "png", "webp", "gif", "bmp" -> loadImage()
            "docx", "docm" -> loadDocx()
            "doc", "rtf" -> loadWordDoc()
            "pptx" -> loadPptx()
            "ppt" -> loadLegacyDocFallback("Format .ppt lama dideteksi (preview teks mentah). Gunakan tombol 'App Lain' untuk tampilan slide penuh.")
            "xlsx" -> loadXlsx()
            "csv" -> loadCsv()
            "xls" -> loadLegacyDocFallback("Format .xls lama dideteksi (preview teks mentah). Gunakan tombol 'App Lain' untuk tabel penuh.")
            else -> loadPlainText()
        }
    }

    private fun loadPdf() {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val pfd = openParcelDescriptor() ?: return@runCatching false
                    pdfDescriptor = pfd
                    pdfRenderer = PdfRenderer(pfd)
                    (pdfRenderer?.pageCount ?: 0) > 0
                }.getOrDefault(false)
            }
            binding.viewerLoading.visibility = View.GONE
            if (!ok) {
                showFallbackError("Tidak dapat memuat PDF secara lokal. Tekan 'App Lain' untuk membukanya.")
                return@launch
            }
            binding.viewerImageScroll.visibility = View.VISIBLE
            binding.viewerPdfControls.visibility = View.VISIBLE
            pdfPageIndex = 0
            renderPdfPage()
        }
    }

    private fun renderPdfPage() {
        val renderer = pdfRenderer ?: return
        val total = renderer.pageCount
        if (total <= 0) return
        val idx = pdfPageIndex.coerceIn(0, total - 1)
        binding.viewerPdfPageLabel.text = "${idx + 1} / $total"
        binding.btnPdfPrev.isEnabled = idx > 0
        binding.btnPdfNext.isEnabled = idx < total - 1

        lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    renderer.openPage(idx).use { page ->
                        val targetWidth = resources.displayMetrics.widthPixels.coerceIn(720, 1440)
                        val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                        val targetHeight = (page.height * scale).toInt().coerceIn(400, 2400)
                        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }.getOrNull()
            }
            if (bmp != null) {
                val prev = currentPdfBitmap
                currentPdfBitmap = bmp
                val screenW = resources.displayMetrics.widthPixels.coerceAtLeast(360)
                baseImageWidthPx = screenW
                baseImageHeightPx = (screenW.toFloat() * bmp.height / bmp.width.coerceAtLeast(1)).toInt()
                binding.viewerImageView.setImageBitmap(bmp)
                applyZoom()
                if (prev != null && prev !== bmp && !prev.isRecycled) prev.recycle()
            }
        }
    }

    private fun loadImage() {
        lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    // Strictly RAM-only decode: never write temp files or disk cache for viewed images
                    val bytes = openInputStream()?.use { it.readBytes() } ?: return@runCatching null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val maxDim = 1800
                    var sample = 1
                    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inMutable = false
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                }.getOrNull()
            }
            binding.viewerLoading.visibility = View.GONE
            if (bitmap == null) {
                showFallbackError("Gagal membaca gambar. Coba tombol 'App Lain'.")
                return@launch
            }
            val prevImg = currentImageBitmap
            currentImageBitmap = bitmap
            binding.viewerImageScroll.visibility = View.VISIBLE
            val screenW = resources.displayMetrics.widthPixels.coerceAtLeast(360)
            baseImageWidthPx = screenW
            baseImageHeightPx = (screenW.toFloat() * bitmap.height / bitmap.width.coerceAtLeast(1)).toInt()
            binding.viewerImageView.setImageBitmap(bitmap)
            if (prevImg != null && prevImg !== bitmap && !prevImg.isRecycled) prevImg.recycle()
            applyZoom()
        }
    }

    private fun loadPlainText() {
        lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    openInputStream()?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                        val buf = CharArray(120_000)
                        val read = reader.read(buf)
                        if (read <= 0) "(File kosong)"
                        else {
                            val str = String(buf, 0, read)
                            if (read == buf.size) "$str\n\n...(dipotong untuk performa, buka dengan App Lain untuk melihat penuh)"
                            else str
                        }
                    }
                }.getOrNull()
            }
            binding.viewerLoading.visibility = View.GONE
            if (text == null) {
                showFallbackError("Tidak dapat membaca teks file ini.")
                return@launch
            }
            binding.viewerTextScroll.visibility = View.VISIBLE
            binding.viewerTextContent.text = text
        }
    }

    private fun loadDocx() {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val rawBytes = runCatching {
                    openInputStream()?.use { stream ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var total = 0
                        while (total < 42 * 1024 * 1024) {
                            val r = stream.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            total += r
                        }
                        out.toByteArray()
                    }
                }.getOrNull() ?: return@withContext null

                if (rawBytes.isEmpty()) return@withContext null

                // 1. Primary rich OOXML Word viewer (headings, styles, bold/italic, colors, tables, shapes, images)
                val entries = runCatching {
                    OfficeDocumentRenderer.readZipEntries(ByteArrayInputStream(rawBytes))
                }.getOrNull()
                if (!entries.isNullOrEmpty()) {
                    val richHtml = runCatching {
                        OfficeDocumentRenderer.renderDocx(entries, currentFile.name)
                    }.getOrNull()
                    if (!richHtml.isNullOrBlank()) {
                        return@withContext ("Word Viewer" to richHtml)
                    }
                    // 2. Fallback: extract clean text from word/document*.xml wrapped in Word paper layout
                    val docXml = entries.entries.firstOrNull {
                        val l = it.key.lowercase(Locale.ROOT)
                        l.startsWith("word/document") && l.endsWith(".xml")
                    }?.value
                    val plain = docXml?.let {
                        runCatching { extractParagraphText(it, "w:t", "w:p") }.getOrNull()
                    }.orEmpty()
                    if (plain.isNotBlank()) {
                        return@withContext (
                            "Word Viewer (Teks)" to OfficeDocumentRenderer.renderWordTextPage(
                                currentFile.name,
                                plain,
                                badge = "WORD",
                                subtitle = "Tampilan teks ringan — gunakan 'App Lain' untuk elemen lanjutan."
                            )
                        )
                    }
                }

                // 3. Last fallback: misnamed .doc / RTF / HTML file saved with .docx extension
                val altHtml = runCatching {
                    OfficeDocumentRenderer.renderDocFromBytes(rawBytes, currentFile.name)
                }.getOrNull()
                if (!altHtml.isNullOrBlank()) {
                    "Word Viewer" to altHtml
                } else null
            }

            binding.viewerLoading.visibility = View.GONE
            if (result == null) {
                showFallbackError("Dokumen Word tidak terbaca (mungkin terenkripsi atau rusak). Tekan 'App Lain' untuk membukanya.")
                return@launch
            }
            showOfficeHtml(result.second, fitOverview = false)
            binding.viewerFileMeta.text =
                "${result.first} · ${FileActionsHelper.formatSize(currentFile.sizeBytes)}"
        }
    }

    private fun loadWordDoc() {
        lifecycleScope.launch {
            val html = withContext(Dispatchers.IO) {
                val rawBytes = runCatching {
                    openInputStream()?.use { stream ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var total = 0
                        while (total < 24 * 1024 * 1024) {
                            val r = stream.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            total += r
                        }
                        out.toByteArray()
                    }
                }.getOrNull() ?: return@withContext null
                runCatching {
                    OfficeDocumentRenderer.renderDocFromBytes(rawBytes, currentFile.name)
                }.getOrNull()
            }
            binding.viewerLoading.visibility = View.GONE
            if (html.isNullOrBlank()) {
                showFallbackError("Dokumen DOC tidak terbaca (mungkin terenkripsi atau format lama). Tekan 'App Lain'.")
                return@launch
            }
            showOfficeHtml(html, fitOverview = false)
            binding.viewerFileMeta.text =
                "Word Viewer (.${currentFile.extension.uppercase(Locale.ROOT)}) · ${FileActionsHelper.formatSize(currentFile.sizeBytes)}"
        }
    }

    private fun showOfficeHtml(html: String, fitOverview: Boolean = true) {
        currentOfficeHtml = html
        zoomScale = 1.0f
        binding.viewerOfficeWebView.settings.loadWithOverviewMode = fitOverview
        binding.viewerOfficeWebView.settings.textZoom = 100
        binding.viewerOfficeWebView.visibility = View.VISIBLE
        binding.viewerOfficeWebView.loadDataWithBaseURL(
            "https://harpa-viewer.local/",
            html,
            "text/html",
            "UTF-8",
            null
        )
        binding.viewerZoomLabel.text = "100%"
        binding.btnZoomOut.isEnabled = true
        binding.btnZoomIn.isEnabled = true
    }

    private fun loadLegacyDocFallback(note: String = "Format .doc lama (biner) — preview teks terbaik. Gunakan 'App Lain' untuk tampilan lengkap.") {
        lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = openInputStream()?.use { stream ->
                        val maxBytes = 250_000
                        val buf = ByteArray(maxBytes)
                        val len = stream.read(buf)
                        if (len > 0) buf.copyOf(len) else ByteArray(0)
                    } ?: return@runCatching null
                    val sb = StringBuilder()
                    var run = StringBuilder()
                    for (b in bytes) {
                        val c = b.toInt() and 0xFF
                        if (c in 32..126 || c == 10 || c == 13 || c == 9) {
                            run.append(c.toChar())
                        } else {
                            if (run.length >= 6) sb.append(run.toString().trim()).append("\n")
                            run = StringBuilder()
                        }
                    }
                    if (run.length >= 6) sb.append(run.toString().trim())
                    "$note\n\n${sb.toString().take(40_000)}"
                }.getOrNull()
            }
            binding.viewerLoading.visibility = View.GONE
            if (text.isNullOrBlank()) {
                showFallbackError("Tidak dapat mempratinjau file ini. Tekan 'App Lain'.")
                return@launch
            }
            binding.viewerTextScroll.visibility = View.VISIBLE
            binding.viewerTextContent.text = text
        }
    }

    private fun loadPptx() {
        lifecycleScope.launch {
            val html = withContext(Dispatchers.IO) {
                runCatching {
                    val entries = openInputStream()?.use { OfficeDocumentRenderer.readZipEntries(it) }
                        ?: return@runCatching null
                    OfficeDocumentRenderer.renderPptx(entries, currentFile.name)
                }.getOrNull()
            }
            binding.viewerLoading.visibility = View.GONE
            if (html.isNullOrBlank()) {
                showFallbackError("Presentasi PPTX tidak terbaca. Tekan 'App Lain'.")
                return@launch
            }
            showOfficeHtml(html)
            binding.viewerFileMeta.text =
                "PPTX Viewer (Read-only) · ${FileActionsHelper.formatSize(currentFile.sizeBytes)}"
        }
    }

    private fun loadXlsx() {
        lifecycleScope.launch {
            val sheets = withContext(Dispatchers.IO) {
                runCatching {
                    val entries = openInputStream()?.use { OfficeDocumentRenderer.readZipEntries(it) }
                        ?: return@runCatching emptyList()
                    OfficeDocumentRenderer.parseXlsxWorkbook(entries, currentFile.name)
                }.getOrDefault(emptyList())
            }
            binding.viewerLoading.visibility = View.GONE
            if (sheets.isEmpty()) {
                showFallbackError("Spreadsheet XLSX kosong atau tidak terbaca. Tekan 'App Lain'.")
                return@launch
            }
            xlsxSheets = sheets
            activeSheetIndex = 0
            binding.viewerFileMeta.text =
                "Excel Viewer · ${sheets.size} Sheet · ${FileActionsHelper.formatSize(currentFile.sizeBytes)}"
            renderSheetTabs()
            selectExcelSheet(0)
        }
    }

    private fun renderSheetTabs() {
        val bar = binding.viewerSheetTabs
        bar.removeAllViews()
        if (xlsxSheets.isEmpty()) {
            binding.viewerSheetTabsScroll.visibility = View.GONE
            return
        }
        binding.viewerSheetTabsScroll.visibility = View.VISIBLE
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        xlsxSheets.forEachIndexed { idx, sheet ->
            val selected = idx == activeSheetIndex
            val tab = TextView(this).apply {
                text = sheet.name
                textSize = 12.5f
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) Color.parseColor("#107C41") else Color.parseColor("#334155"))
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(6), dp(16), dp(6))
                background = GradientDrawable().apply {
                    cornerRadius = dp(6).toFloat()
                    setColor(if (selected) Color.WHITE else Color.parseColor("#CBD5E1"))
                    if (selected) setStroke(dp(2), Color.parseColor("#107C41"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(32)
                ).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener { selectExcelSheet(idx) }
            }
            bar.addView(tab)
        }
    }

    private fun selectExcelSheet(index: Int) {
        val sheet = xlsxSheets.getOrNull(index) ?: return
        activeSheetIndex = index
        renderSheetTabs()
        showOfficeHtml(sheet.html)
    }

    private fun loadCsv() {
        lifecycleScope.launch {
            val rows = withContext(Dispatchers.IO) {
                runCatching {
                    openInputStream()?.bufferedReader(Charsets.UTF_8)?.useLines { lines ->
                        lines.take(200).map { line ->
                            line.split(',').map { it.trim().removeSurrounding("\"") }
                        }.toList()
                    }.orEmpty()
                }.getOrDefault(emptyList())
            }
            binding.viewerLoading.visibility = View.GONE
            if (rows.isEmpty()) {
                showFallbackError("File CSV kosong atau tidak terbaca.")
                return@launch
            }
            renderTableRows(rows)
        }
    }

    private fun renderTableRows(rows: List<List<String>>) {
        binding.viewerTableScroll.visibility = View.VISIBLE
        val table = binding.viewerTableLayout
        table.removeAllViews()
        tableCellViews.clear()
        tableDataRows.clear()
        tableHeaderRow = null
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()
        val headerTextColor = ThemeManager.getContrastTextColor(accentColorInt)

        rows.take(150).forEachIndexed { rIdx, cols ->
            val row = TableRow(this).apply {
                setBackgroundColor(
                    when {
                        rIdx == 0 -> accentColorInt
                        rIdx % 2 == 0 -> currentPalette.cardBg
                        else -> currentPalette.background
                    }
                )
            }
            if (rIdx == 0) tableHeaderRow = row else tableDataRows.add(row)
            cols.take(20).forEach { cellText ->
                val tv = TextView(this).apply {
                    text = cellText
                    textSize = 12f
                    setTextColor(if (rIdx == 0) headerTextColor else currentPalette.textPrimary)
                    typeface = if (rIdx == 0) Typeface.DEFAULT_BOLD else Typeface.MONOSPACE
                    setPadding(dp(10), dp(7), dp(10), dp(7))
                    gravity = Gravity.START
                    maxWidth = dp(220)
                }
                tableCellViews.add(tv)
                row.addView(tv)
            }
            table.addView(row)
        }
        applyZoom()
    }

    private fun extractParagraphText(xmlBytes: ByteArray, textTag: String, paraTag: String): String {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        val sb = StringBuilder()
        var inText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == textTag) inText = true
                }
                XmlPullParser.TEXT -> {
                    if (inText) sb.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == textTag) inText = false
                    else if (parser.name == paraTag && sb.isNotEmpty() && !sb.endsWith("\n")) {
                        sb.append("\n")
                    }
                }
            }
            event = parser.next()
        }
        return sb.toString().lines().filter { it.isNotBlank() }.joinToString("\n\n")
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        val list = mutableListOf<String>()
        var inSi = false
        var inT = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        current.setLength(0)
                    } else if (inSi && parser.name == "t") {
                        inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inT) current.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "t") inT = false
                    else if (parser.name == "si") {
                        list.add(current.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseXlsxSheet(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var cellType = ""
        var inVal = false
        var inInlineT = false
        val cellText = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        cellType = parser.getAttributeValue(null, "t").orEmpty()
                        cellText.setLength(0)
                    }
                    "v" -> inVal = true
                    "t" -> inInlineT = true
                }
                XmlPullParser.TEXT -> {
                    if (inVal || inInlineT) cellText.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> inVal = false
                    "t" -> inInlineT = false
                    "c" -> {
                        val raw = cellText.toString()
                        val resolved = if (cellType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                        } else raw
                        currentRow.add(resolved)
                    }
                    "row" -> {
                        if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun showFallbackError(msg: String) {
        binding.viewerErrorText.text = msg
        binding.viewerErrorText.visibility = View.VISIBLE
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val EXTRA_ID = "file_id"
        private const val EXTRA_NAME = "file_name"
        private const val EXTRA_PATH = "file_path"
        private const val EXTRA_MIME = "file_mime"
        private const val EXTRA_EXT = "file_ext"
        private const val EXTRA_SIZE = "file_size"
        private const val EXTRA_DATE = "file_date"
        private const val EXTRA_FOLDER = "file_folder"
        private const val EXTRA_URI = "file_uri"

        private val SUPPORTED_EXTENSIONS = setOf(
            "pdf", "doc", "docx", "docm", "rtf", "ppt", "pptx", "xls", "xlsx", "csv",
            "jpg", "jpeg", "png", "webp", "gif", "bmp",
            "txt", "md", "json", "log", "xml", "html", "vcf"
        )

        fun isSupported(item: IndexedFileItem): Boolean {
            val ext = item.extension.ifBlank {
                item.name.substringAfterLast('.', "")
            }.lowercase(Locale.ROOT)
            return ext in SUPPORTED_EXTENSIONS
        }

        fun createIntent(context: Context, item: IndexedFileItem): Intent {
            return Intent(context, FileViewerActivity::class.java).apply {
                putExtra(EXTRA_ID, item.id)
                putExtra(EXTRA_NAME, item.name)
                putExtra(EXTRA_PATH, item.path)
                putExtra(EXTRA_MIME, item.mimeType)
                putExtra(EXTRA_EXT, item.extension)
                putExtra(EXTRA_SIZE, item.sizeBytes)
                putExtra(EXTRA_DATE, item.dateModified)
                putExtra(EXTRA_FOLDER, item.folderName)
                putExtra(EXTRA_URI, item.contentUri)
            }
        }
    }
}

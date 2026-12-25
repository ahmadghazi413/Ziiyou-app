package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.model.AppLang
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class RenderedSlide(
    val pageNumber: Int,
    val title: String = "",
    val bodyLines: List<String> = emptyList(),
    val bitmap: Bitmap? = null,
    val isWarning: Boolean = false,
)

object DocumentRenderer {

    suspend fun copyDocumentToCache(
        context: Context,
        uri: Uri,
        rawDisplayName: String,
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val cacheFolder = File(context.cacheDir, "shared_docs").apply { mkdirs() }
            // Keep cache tidy (max ~15 recent files)
            cacheFolder.listFiles()
                ?.sortedByDescending { it.lastModified() }
                ?.drop(15)
                ?.forEach { runCatching { it.delete() } }

            val safeName = rawDisplayName
                .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
                .trim()
                .ifBlank { "materi_${System.currentTimeMillis()}" }
                .take(80)
            val target = File(cacheFolder, "${System.currentTimeMillis()}_$safeName")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            } ?: return@runCatching null

            if (target.length() == 0L) {
                target.delete()
                return@runCatching null
            }
            target
        }.getOrNull()
    }

    suspend fun loadPresentationSlides(
        context: Context,
        documentPathOrUri: String,
        title: String,
        fileTypeLabel: String,
        lang: AppLang,
    ): List<RenderedSlide> = withContext(Dispatchers.IO) {
        val localFile = resolveLocalFile(context, documentPathOrUri, title)
            ?: return@withContext listOf(
                RenderedSlide(
                    pageNumber = 1,
                    title = title,
                    bodyLines = listOf(
                        tr(
                            lang,
                            "Tidak dapat membaca file dari penyimpanan perangkat. Coba pilih ulang file.",
                            "Unable to read file from device storage. Please pick the file again.",
                        ),
                    ),
                    isWarning = true,
                ),
            )

        val ext = title.substringAfterLast('.', fileTypeLabel)
            .lowercase(Locale.ROOT)
            .trim()

        return@withContext when {
            ext == "pdf" || isPdfFile(localFile) -> renderPdf(localFile, title, lang)
            ext == "pptx" || ext == "ppsx" || ext == "potx" -> renderPptx(localFile, title, lang)
            ext == "ppt" -> handleLegacyPpt(localFile, title, lang)
            ext == "docx" -> renderDocx(localFile, title, lang)
            ext == "xlsx" -> renderXlsx(localFile, title, lang)
            ext in listOf("html", "htm", "xhtml") || isHtmlFile(localFile) -> renderHtml(localFile, title, lang)
            ext in listOf("txt", "csv", "md", "json", "log") -> renderPlainText(localFile, title)
            isZipArchive(localFile) -> {
                // Unknown extension but OOXML zip container (some Android file managers strip .pptx extension)
                val pptxAttempt = renderPptx(localFile, title, lang)
                if (pptxAttempt.any { !it.isWarning }) pptxAttempt else renderDocx(localFile, title, lang)
            }
            else -> listOf(
                RenderedSlide(
                    pageNumber = 1,
                    title = title,
                    bodyLines = listOf(
                        tr(
                            lang,
                            "Format .$ext berhasil dimuat dan siap dicoret-coret bersama.",
                            ".$ext file loaded and ready for live annotation.",
                        ),
                    ),
                ),
            )
        }
    }

    private fun resolveLocalFile(context: Context, pathOrUri: String, fallbackName: String): File? {
        if (pathOrUri.startsWith("/")) {
            val f = File(pathOrUri)
            if (f.exists() && f.length() > 0L) return f
        }
        val uri = Uri.parse(pathOrUri)
        val filePath = uri.path
        if (uri.scheme == "file" && !filePath.isNullOrBlank()) {
            val f = File(filePath)
            if (f.exists() && f.length() > 0L) return f
        }
        if (uri.scheme == "content") {
            return runCatching {
                val cacheFolder = File(context.cacheDir, "shared_docs").apply { mkdirs() }
                val target = File(cacheFolder, "tmp_${System.currentTimeMillis()}_${fallbackName.take(40)}")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                if (target.exists() && target.length() > 0L) target else null
            }.getOrNull()
        }
        return null
    }

    private fun isPdfFile(file: File): Boolean = runCatching {
        FileInputStream(file).use {
            val buf = ByteArray(4)
            it.read(buf) == 4 && String(buf, Charsets.US_ASCII) == "%PDF"
        }
    }.getOrDefault(false)

    private fun isZipArchive(file: File): Boolean = runCatching {
        FileInputStream(file).use {
            val buf = ByteArray(2)
            it.read(buf) == 2 && buf[0] == 0x50.toByte() && buf[1] == 0x4B.toByte()
        }
    }.getOrDefault(false)

    private fun isLegacyOle2File(file: File): Boolean = runCatching {
        FileInputStream(file).use {
            val buf = ByteArray(4)
            it.read(buf) == 4 &&
                buf[0] == 0xD0.toByte() &&
                buf[1] == 0xCF.toByte() &&
                buf[2] == 0x11.toByte() &&
                buf[3] == 0xE0.toByte()
        }
    }.getOrDefault(false)

    private fun renderPdf(file: File, title: String, lang: AppLang): List<RenderedSlide> {
        return runCatching {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    val total = renderer.pageCount.coerceAtMost(40)
                    if (total == 0) {
                        return@runCatching listOf(
                            RenderedSlide(
                                pageNumber = 1,
                                title = title,
                                bodyLines = listOf(tr(lang, "PDF tidak memiliki halaman.", "PDF has no pages.")),
                                isWarning = true,
                            ),
                        )
                    }
                    (0 until total).map { index ->
                        renderer.openPage(index).use { page ->
                            val maxWidth = 1280
                            val ratio = if (page.width > 0) page.height.toFloat() / page.width.toFloat() else 0.75f
                            val targetW = maxWidth
                            val targetH = (targetW * ratio).toInt().coerceIn(320, 1920)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            RenderedSlide(
                                pageNumber = index + 1,
                                title = "$title · ${index + 1}/$total",
                                bitmap = bmp,
                            )
                        }
                    }
                }
            }
        }.getOrElse { err ->
            listOf(
                RenderedSlide(
                    pageNumber = 1,
                    title = title,
                    bodyLines = listOf(
                        tr(
                            lang,
                            "Gagal merender PDF: ${err.localizedMessage ?: "Format rusak"}",
                            "Failed to render PDF: ${err.localizedMessage ?: "Corrupted file"}",
                        ),
                    ),
                    isWarning = true,
                ),
            )
        }
    }

    private fun renderPptx(file: File, title: String, lang: AppLang): List<RenderedSlide> {
        return runCatching {
            val slideXmlEntries = mutableMapOf<Int, ByteArray>()
            val mediaBitmaps = mutableListOf<Bitmap>()

            ZipInputStream(FileInputStream(file)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    val slideMatch = Regex("^ppt/slides/slide(\\d+)\\.xml$").matchEntire(name)
                    if (slideMatch != null) {
                        val num = slideMatch.groupValues[1].toIntOrNull() ?: 0
                        slideXmlEntries[num] = zip.readBytes()
                    } else if (
                        name.startsWith("ppt/media/") &&
                        (name.endsWith(".png", true) || name.endsWith(".jpg", true) || name.endsWith(".jpeg", true)) &&
                        mediaBitmaps.size < 12
                    ) {
                        val bytes = zip.readBytes()
                        if (bytes.size <= 4 * 1024 * 1024) {
                            decodeScaledBitmap(bytes, 1024)?.let { mediaBitmaps.add(it) }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            if (slideXmlEntries.isEmpty()) {
                return@runCatching listOf(
                    RenderedSlide(
                        pageNumber = 1,
                        title = title,
                        bodyLines = listOf(
                            tr(
                                lang,
                                "Slide PPTX tidak ditemukan di dalam arsip file ini.",
                                "No PPTX slides were found inside this file.",
                            ),
                        ),
                        isWarning = true,
                    ),
                )
            }

            val ordered = slideXmlEntries.entries.sortedBy { it.key }
            ordered.mapIndexed { idx, (_, xmlBytes) ->
                val paragraphs = extractXmlParagraphs(xmlBytes, textTag = "t", paragraphTag = "p")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                val slideTitle = paragraphs.firstOrNull()
                    ?: "${tr(lang, "Slide", "Slide")} ${idx + 1}"
                val body = if (paragraphs.size > 1) paragraphs.drop(1) else emptyList()
                val fallbackImg = if (body.isEmpty() && idx < mediaBitmaps.size) mediaBitmaps[idx] else null
                RenderedSlide(
                    pageNumber = idx + 1,
                    title = slideTitle,
                    bodyLines = if (body.isEmpty() && fallbackImg == null) {
                        listOf(tr(lang, "(Slide gambar / tanpa teks)", "(Visual slide / no text)"))
                    } else {
                        body
                    },
                    bitmap = fallbackImg,
                )
            }
        }.getOrElse { err ->
            listOf(
                RenderedSlide(
                    pageNumber = 1,
                    title = title,
                    bodyLines = listOf(
                        tr(
                            lang,
                            "Gagal membaca PPTX: ${err.localizedMessage ?: "File tidak valid"}",
                            "Failed to read PPTX: ${err.localizedMessage ?: "Invalid file"}",
                        ),
                    ),
                    isWarning = true,
                ),
            )
        }
    }

    private fun handleLegacyPpt(file: File, title: String, lang: AppLang): List<RenderedSlide> {
        if (isZipArchive(file)) {
            return renderPptx(file, title, lang)
        }
        val isOle = isLegacyOle2File(file)
        return listOf(
            RenderedSlide(
                pageNumber = 1,
                title = title,
                bodyLines = listOf(
                    if (isOle) {
                        tr(
                            lang,
                            "File ini menggunakan format PowerPoint lama (.ppt biner 97-2003). Simpan ulang sebagai .pptx atau export ke .pdf agar seluruh slide dapat dirender otomatis.",
                            "This file uses the legacy binary .ppt (97-2003) format. Re-save as .pptx or export to .pdf to render every slide natively.",
                        )
                    } else {
                        tr(
                            lang,
                            "Format presentasi tidak dikenali. Gunakan file .pptx atau .pdf.",
                            "Unrecognized presentation format. Please use .pptx or .pdf.",
                        )
                    },
                ),
                isWarning = true,
            ),
        )
    }

    private fun renderDocx(file: File, title: String, lang: AppLang): List<RenderedSlide> {
        return runCatching {
            var docXml: ByteArray? = null
            ZipInputStream(FileInputStream(file)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        docXml = zip.readBytes()
                        break
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            val bytes = docXml ?: return@runCatching listOf(
                RenderedSlide(
                    pageNumber = 1,
                    title = title,
                    bodyLines = listOf(tr(lang, "Isi dokumen DOCX kosong.", "DOCX document content is empty.")),
                    isWarning = true,
                ),
            )
            val paragraphs = extractXmlParagraphs(bytes, textTag = "t", paragraphTag = "p")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (paragraphs.isEmpty()) {
                return@runCatching listOf(
                    RenderedSlide(
                        pageNumber = 1,
                        title = title,
                        bodyLines = listOf(tr(lang, "Dokumen tidak memiliki paragraf teks.", "Document contains no text paragraphs.")),
                    ),
                )
            }
            paragraphs.chunked(9).mapIndexed { index, chunk ->
                RenderedSlide(
                    pageNumber = index + 1,
                    title = "$title · Hal ${index + 1}",
                    bodyLines = chunk,
                )
            }
        }.getOrElse {
            listOf(
                RenderedSlide(
                    pageNumber = 1,
                    title = title,
                    bodyLines = listOf(tr(lang, "Gagal membaca file DOCX.", "Failed to read DOCX file.")),
                    isWarning = true,
                ),
            )
        }
    }

    private fun renderXlsx(file: File, title: String, lang: AppLang): List<RenderedSlide> {
        return runCatching {
            var sharedStringsBytes: ByteArray? = null
            val sheetEntries = mutableListOf<Pair<String, ByteArray>>()
            ZipInputStream(FileInputStream(file)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "xl/sharedStrings.xml") {
                        sharedStringsBytes = zip.readBytes()
                    } else if (entry.name.startsWith("xl/worksheets/sheet") && entry.name.endsWith(".xml")) {
                        sheetEntries.add(entry.name to zip.readBytes())
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            val sharedStrings = sharedStringsBytes?.let {
                extractXmlParagraphs(it, textTag = "t", paragraphTag = "si")
            } ?: emptyList()

            if (sharedStrings.isNotEmpty()) {
                sharedStrings.filter { it.isNotBlank() }.chunked(12).mapIndexed { idx, lines ->
                    RenderedSlide(
                        pageNumber = idx + 1,
                        title = "$title · Sheet ${idx + 1}",
                        bodyLines = lines,
                    )
                }
            } else {
                listOf(
                    RenderedSlide(
                        pageNumber = 1,
                        title = title,
                        bodyLines = listOf(
                            tr(
                                lang,
                                "${sheetEntries.size} worksheet ditemukan dan siap dicoret-coret.",
                                "${sheetEntries.size} worksheets loaded and ready for annotation.",
                            ),
                        ),
                    ),
                )
            }
        }.getOrElse {
            listOf(
                RenderedSlide(
                    pageNumber = 1,
                    title = title,
                    bodyLines = listOf(tr(lang, "Gagal membuka file XLSX.", "Failed to open XLSX file.")),
                    isWarning = true,
                ),
            )
        }
    }

    private fun isHtmlFile(file: File): Boolean = runCatching {
        FileInputStream(file).use { input ->
            val buf = ByteArray(256)
            val read = input.read(buf)
            if (read <= 0) return@use false
            val head = String(buf, 0, read, Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
            head.startsWith("<!doctype html") || head.startsWith("<html") || head.contains("<body")
        }
    }.getOrDefault(false)

    private fun renderHtml(file: File, title: String, lang: AppLang): List<RenderedSlide> {
        return runCatching {
            val maxHtmlBytes = 512 * 1024
            val raw = FileInputStream(file).use { input ->
                val buf = ByteArray(maxHtmlBytes)
                var totalRead = 0
                while (totalRead < maxHtmlBytes) {
                    val n = input.read(buf, totalRead, maxHtmlBytes - totalRead)
                    if (n <= 0) break
                    totalRead += n
                }
                String(buf, 0, totalRead, Charsets.UTF_8)
            }
            val docTitleMatch = Regex("(?is)<title[^>]*>(.*?)</title>").find(raw)
            val docTitle = docTitleMatch?.groupValues?.getOrNull(1)
                ?.let { android.text.Html.fromHtml(it, android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim() }
                ?.takeIf { it.isNotBlank() }
                ?: title

            // Strip head, comments, and executable/embedded blocks safely (no script/iframe execution)
            val stripped = raw
                .replace(Regex("(?is)<!--.*?-->"), " ")
                .replace(Regex("(?is)<head\\b[^>]*>.*?</head>"), "\n")
                .replace(Regex("(?is)<script\\b[^>]*>.*?</script>"), "\n")
                .replace(Regex("(?is)<script\\b[^>]*>.*$"), "\n")
                .replace(Regex("(?is)<style\\b[^>]*>.*?</style>"), "\n")
                .replace(Regex("(?is)<style\\b[^>]*>.*$"), "\n")
                .replace(Regex("(?is)<noscript\\b[^>]*>.*?</noscript>"), "\n")
                .replace(Regex("(?is)<iframe\\b[^>]*>.*?</iframe>"), "\n")
                .replace(Regex("(?is)<iframe\\b[^>]*/>"), "\n")
                .replace(Regex("(?is)<object\\b[^>]*>.*?</object>"), "\n")
                .replace(Regex("(?is)<embed\\b[^>]*>"), "\n")
                .replace(Regex("(?is)<form\\b[^>]*>.*?</form>"), "\n")
                .replace(Regex("(?is)<svg\\b[^>]*>.*?</svg>"), "\n")
                .replace(Regex("(?is)<(br|hr)\\s*/?>"), "\n")
                .replace(Regex("(?is)</(p|div|li|tr|h[1-6]|section|article|header|footer|blockquote)>"), "\n")
                .replace(Regex("(?is)<(h[1-6])\\b[^>]*>"), "\n[H] ")
                .replace(Regex("(?is)<li\\b[^>]*>"), "\n- ")
                .replace(Regex("(?is)<[^>]+>"), " ")

            val decoded = android.text.Html.fromHtml(
                stripped.replace("\n", "<br/>"),
                android.text.Html.FROM_HTML_MODE_COMPACT,
            ).toString()

            val lines = decoded
                .lines()
                .map { it.replace(Regex("[ \\t\\u00A0]+"), " ").trim() }
                .filter { it.isNotEmpty() }
                .map { line -> line.removePrefix("[H] ").trim() }
                .filter { it.isNotEmpty() }

            if (lines.isEmpty()) {
                return@runCatching listOf(
                    RenderedSlide(
                        pageNumber = 1,
                        title = docTitle,
                        bodyLines = listOf(
                            tr(
                                lang,
                                "File HTML tidak berisi teks yang dapat ditampilkan.",
                                "HTML file contains no displayable text.",
                            ),
                        ),
                        isWarning = true,
                    ),
                )
            }

            lines.take(300).chunked(10).mapIndexed { index, chunk ->
                RenderedSlide(
                    pageNumber = index + 1,
                    title = if (index == 0) docTitle else "$docTitle · Hal ${index + 1}",
                    bodyLines = chunk,
                )
            }
        }.getOrElse { err ->
            listOf(
                RenderedSlide(
                    pageNumber = 1,
                    title = title,
                    bodyLines = listOf(
                        tr(
                            lang,
                            "Gagal membaca file HTML: ${err.localizedMessage ?: "Format tidak valid"}",
                            "Failed to read HTML file: ${err.localizedMessage ?: "Invalid format"}",
                        ),
                    ),
                    isWarning = true,
                ),
            )
        }
    }

    private fun renderPlainText(file: File, title: String): List<RenderedSlide> {
        val lines = runCatching { file.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
            .filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            return listOf(RenderedSlide(pageNumber = 1, title = title, bodyLines = listOf("(Kosong)")))
        }
        return lines.chunked(14).mapIndexed { index, chunk ->
            RenderedSlide(
                pageNumber = index + 1,
                title = "$title · ${index + 1}",
                bodyLines = chunk,
            )
        }
    }

    private fun extractXmlParagraphs(
        xmlBytes: ByteArray,
        textTag: String,
        paragraphTag: String,
    ): List<String> {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = true
        }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val paragraphs = mutableListOf<String>()
        val currentParagraph = StringBuilder()
        var inText = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val localName = parser.name?.substringAfter(':') ?: ""
                    if (localName == paragraphTag) {
                        currentParagraph.clear()
                    } else if (localName == textTag) {
                        inText = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText) {
                        currentParagraph.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    val localName = parser.name?.substringAfter(':') ?: ""
                    if (localName == textTag) {
                        inText = false
                    } else if (localName == paragraphTag) {
                        val line = currentParagraph.toString().trim()
                        if (line.isNotEmpty()) paragraphs.add(line)
                        currentParagraph.clear()
                    }
                }
            }
            eventType = parser.next()
        }
        return paragraphs
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxWidth: Int): Bitmap? {
        return runCatching {
            val opts = android.graphics.BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var sample = 1
            while (opts.outWidth / sample > maxWidth) {
                sample *= 2
            }
            val decodeOpts = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sample
            }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        }.getOrNull()
    }

    suspend fun encodeImageUriToDataUrl(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1280,
        quality: Int = 78,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val boundsOpts = android.graphics.BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: return@runCatching null

            var sample = 1
            while (maxOf(boundsOpts.outWidth, boundsOpts.outHeight) / sample > maxDimension) {
                sample *= 2
            }
            val decodeOpts = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sample
            }
            val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            val scaled = scaleBitmapIfNeeded(bmp, maxDimension)
            val out = java.io.ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (scaled !== bmp) scaled.recycle()
            bmp.recycle()
            val b64 = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        }.getOrNull()
    }

    suspend fun encodeSlidesToJpegDataUrls(
        slides: List<RenderedSlide>,
        maxPages: Int = 25,
        quality: Int = 76,
    ): Pair<Float, List<String>> = withContext(Dispatchers.IO) {
        var aspectRatio = 16f / 9f
        val pages = slides.take(maxPages).mapNotNull { slide ->
            val createdLocally = slide.bitmap == null
            val bmp = slide.bitmap ?: renderTextSlideBitmap(slide)
            if (bmp.width > 0 && bmp.height > 0) {
                aspectRatio = bmp.width.toFloat() / bmp.height.toFloat()
            }
            val scaled = scaleBitmapIfNeeded(bmp, 1200)
            val out = java.io.ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (scaled !== bmp) scaled.recycle()
            if (createdLocally) bmp.recycle()
            val b64 = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        }
        aspectRatio to pages
    }

    private fun scaleBitmapIfNeeded(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth || src.width <= 0 || src.height <= 0) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val targetH = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxWidth, targetH, true)
    }

    private fun renderTextSlideBitmap(slide: RenderedSlide): Bitmap {
        val w = 1280
        val h = 720
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(if (slide.isWarning) Color.parseColor("#1E1B2E") else Color.parseColor("#F8FAFC"))

        val accentPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (slide.isWarning) Color.parseColor("#F59E0B") else Color.parseColor("#6D5CE7")
        }
        canvas.drawRect(0f, 0f, w.toFloat(), 10f, accentPaint)

        val titlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (slide.isWarning) Color.WHITE else Color.parseColor("#0F172A")
            textSize = 40f
            isFakeBoldText = true
        }
        val bodyPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (slide.isWarning) Color.parseColor("#E2E8F0") else Color.parseColor("#1E293B")
            textSize = 27f
        }
        val footerPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (slide.isWarning) Color.parseColor("#94A3B8") else Color.parseColor("#64748B")
            textSize = 20f
        }

        val left = 64f
        val maxTextWidth = w - 128f
        var y = 92f

        for (line in wrapText(slide.title.ifBlank { "Slide ${slide.pageNumber}" }, titlePaint, maxTextWidth).take(2)) {
            canvas.drawText(line, left, y, titlePaint)
            y += 52f
        }
        val dividerPaint = android.graphics.Paint().apply {
            color = if (slide.isWarning) Color.parseColor("#475569") else Color.parseColor("#CBD5E1")
            strokeWidth = 2f
        }
        y += 8f
        canvas.drawLine(left, y, w - 64f, y, dividerPaint)
        y += 46f

        outer@ for (raw in slide.bodyLines) {
            val wrapped = wrapText("• $raw", bodyPaint, maxTextWidth)
            for (line in wrapped) {
                if (y > h - 72f) break@outer
                canvas.drawText(line, left, y, bodyPaint)
                y += 38f
            }
            y += 8f
        }

        canvas.drawText("Zii You! · Slide ${slide.pageNumber}", left, h - 28f, footerPaint)
        return bmp
    }

    private fun wrapText(text: String, paint: android.graphics.Paint, maxWidth: Float): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    fun decodeDataUrlToBitmap(dataUrl: String, maxWidth: Int = 1440): Bitmap? = runCatching {
        val base64Part = dataUrl.substringAfter("base64,", "")
        if (base64Part.isBlank() || base64Part.length > 16 * 1024 * 1024) return@runCatching null
        val bytes = android.util.Base64.decode(base64Part, android.util.Base64.DEFAULT)
        decodeScaledBitmap(bytes, maxWidth)
    }.getOrNull()
}

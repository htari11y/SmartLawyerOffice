package com.smartlawyer.office.domain.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import com.smartlawyer.office.data.local.DocumentChunkEntity
import com.smartlawyer.office.data.local.LibraryDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExtractedWord(val text: String, val confidence: Float, val needsHumanReview: Boolean)
data class OcrPageResult(val pageNumber: Int, val fullText: String, val words: List<ExtractedWord>)
data class RetrievedLegalSource(val sourceTitle: String, val articleNumber: String?, val effectiveStatus: String, val pageNumber: Int, val exactExcerpt: String, val similarityScore: Float)

class ArabicDocumentOcrEngine(private val context: Context) {
    private val tessDataManager = TessDataManager(context)
    private val aiVisionClient = RealCloudAiClient(context)

    private fun rotateIfNeeded(uri: Uri, bmp: Bitmap): Bitmap {
        val deg = runCatching {
            context.contentResolver.openInputStream(uri)?.use { inp ->
                when (ExifInterface(inp).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
        if (deg == 0f) return bmp
        val m = Matrix().apply { postRotate(deg) }
        val rot = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        if (rot !== bmp) bmp.recycle()
        return rot
    }

    private fun preprocessForOcr(src: Bitmap, isHandwritten: Boolean): Bitmap {
        val targetMin = if (isHandwritten) 2200 else 1800
        val scale = if (src.width < targetMin) (targetMin.toFloat() / src.width.toFloat()).coerceAtMost(3f) else 1f
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale > 1f) Bitmap.createScaledBitmap(src, w, h, true) else src
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        val hist = IntArray(256)
        val gray = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val l = (((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8).coerceIn(0, 255)
            gray[i] = l
            hist[l]++
        }
        // Otsu threshold
        var sum = 0L
        for (t in 0..255) sum += t.toLong() * hist[t]
        var sumB = 0L; var wB = 0L; var maxVar = -1.0; var thresh = 140
        val total = pixels.size.toLong()
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0L) continue
            val wF = total - wB
            if (wF == 0L) break
            sumB += t.toLong() * hist[t]
            val mB = sumB.toDouble() / wB
            val mF = (sum - sumB).toDouble() / wF
            val v = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (v > maxVar) { maxVar = v; thresh = t }
        }
        val cut = if (isHandwritten) (thresh - 12).coerceIn(70, 200) else thresh.coerceIn(80, 210)
        for (i in gray.indices) {
            pixels[i] = if (gray[i] < cut) Color.BLACK else Color.WHITE
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== src) scaled.recycle()
        return out
    }

    private fun cleanOcrText(raw: String): String = raw
        .replace(Regex("\\b96(\\d{1,3})\\b"), "%$1")
        .replace(Regex("[|~`^_\\\\]{2,}"), " ")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()

    suspend fun processDocumentImage(bitmap: Bitmap, pageNumber: Int, isHandwritten: Boolean = false): OcrPageResult = withContext(Dispatchers.IO) {
        val aiText = runCatching { aiVisionClient.extractFullTextWithAiVision(bitmap, isHandwritten) }.getOrNull()
        if (!aiText.isNullOrBlank()) {
            return@withContext OcrPageResult(pageNumber, cleanOcrText(aiText), emptyList())
        }
        val prep = tessDataManager.ensureLanguageModelsDownloaded()
        if (prep.isFailure) return@withContext OcrPageResult(pageNumber, "خطأ تحميل نماذج اللغة: ${prep.exceptionOrNull()?.message}", emptyList())
        val prepared = preprocessForOcr(bitmap, isHandwritten)
        val tessApi = TessBaseAPI()
        try {
            if (!tessApi.init(tessDataManager.tesseractRootDir.absolutePath, "ara")) {
                return@withContext OcrPageResult(pageNumber, "فشل تهيئة محرك التعرف الضوئي", emptyList())
            }
            tessApi.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
            tessApi.setVariable("preserve_interword_spaces", "1")
            tessApi.setVariable("tessedit_char_blacklist", "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ")
            tessApi.setImage(prepared)
            val cleaned = cleanOcrText(tessApi.utF8Text.orEmpty())
            OcrPageResult(pageNumber, cleaned, emptyList())
        } finally {
            tessApi.recycle()
            if (prepared !== bitmap) prepared.recycle()
        }
    }

    suspend fun extractTextFromImageUri(uri: Uri, isHandwritten: Boolean = false): String = withContext(Dispatchers.IO) {
        val rawBmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@withContext ""
        val bmp = rotateIfNeeded(uri, rawBmp)
        try { processDocumentImage(bmp, 1, isHandwritten).fullText } finally { bmp.recycle() }
    }

    suspend fun extractTextFromPdfUri(uri: Uri, isHandwritten: Boolean = false): String = withContext(Dispatchers.IO) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext ""
        val sb = StringBuilder()
        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val bmp = Bitmap.createBitmap((page.width * 2.5f).toInt().coerceAtLeast(1500), (page.height * 2.5f).toInt().coerceAtLeast(2000), Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val txt = processDocumentImage(bmp, i + 1, isHandwritten).fullText
                        bmp.recycle()
                        if (txt.isNotBlank()) {
                            if (renderer.pageCount > 1) sb.appendLine("--- صفحة ${i + 1} ---")
                            sb.appendLine(txt)
                        }
                    }
                }
            }
        }
        sb.toString().trim()
    }
}

class LocalLegalRagEngine(private val libraryDao: LibraryDao) {
    private val stopWords = setOf("قدم", "لي", "رايا", "قانونيا", "مفصلا", "مدعما", "بالمواد", "القانونيه", "حول", "صغ", "عريضه", "دعوي", "قضائيه", "رسميه", "متكامله", "الاركان", "اعد", "مذكره", "دفاع", "ورد", "قانوني", "رصين", "ما", "هو", "هي", "حكم", "في", "من", "على", "الي", "عن", "هل", "يجوز", "كيف", "شرح", "تفسير", "القانون", "اليمني")

    private fun normalizeAr(s: String): String =
        s.replace(Regex("[\\u064B-\\u065F\\u0640]"), "").replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')

    suspend fun indexTextDocument(sourceName: String, filePath: String, country: String, pagesText: Map<Int, String>) = withContext(Dispatchers.IO) {
        pagesText.forEach { (pageNo, text) ->
            if (text.isNotBlank()) {
                libraryDao.insertChunk(DocumentChunkEntity(sourceName = sourceName, filePath = filePath, country = country, articleNumber = null, status = "مفهرس محلياً", pageNumber = pageNo, content = text.take(1800), embeddingJson = "[]"))
            }
        }
    }

    suspend fun retrieveRelevantSources(query: String, country: String, topK: Int = 8): List<RetrievedLegalSource> = withContext(Dispatchers.IO) {
        val rawTokens = normalizeAr(query).split(Regex("[^\\w\\u0600-\\u06FF]+"))
            .filter { it.length > 2 }
            .map { it.removePrefix("ال").removePrefix("وال").removePrefix("بال").removePrefix("لل").removePrefix("كال") }
            .filter { it.length > 1 }
        val keywords = rawTokens.filterNot { it in stopWords }.ifEmpty { rawTokens }
        val chunks = libraryDao.getChunksByCountry(country).ifEmpty { libraryDao.getChunksByCountry("الجمهورية اليمنية") }
        chunks.map { chunk ->
            val titleNorm = normalizeAr(chunk.sourceName)
            val bodyNorm = normalizeAr(chunk.content)
            val artNorm = normalizeAr(chunk.articleNumber.orEmpty())
            var score = 0f
            for (kw in keywords) {
                if (artNorm == kw) score += 5f
                if (titleNorm.contains(kw)) score += 3f
                if (bodyNorm.contains(kw)) score += 2f
            }
            RetrievedLegalSource(chunk.sourceName, chunk.articleNumber, chunk.status, chunk.pageNumber, chunk.content, score)
        }.filter { it.similarityScore > 0f }.sortedByDescending { it.similarityScore }.take(topK)
    }
}

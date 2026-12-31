package com.smartlawyer.office.domain.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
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

    private fun preprocessForOcr(src: Bitmap, isHandwritten: Boolean): Bitmap {
        val minWidth = if (isHandwritten) 1800 else 1500
        val scale = if (src.width < minWidth) minWidth.toFloat() / src.width.toFloat() else 1f
        val targetW = (src.width * scale).toInt().coerceAtLeast(1)
        val targetH = (src.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale > 1f) Bitmap.createScaledBitmap(src, targetW, targetH, true) else src
        val out = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val contrast = if (isHandwritten) 1.65f else 1.35f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val cm = ColorMatrix(floatArrayOf(contrast, 0f, 0f, 0f, translate, 0f, contrast, 0f, 0f, translate, 0f, 0f, contrast, 0f, translate, 0f, 0f, 0f, 1f, 0f))
        cm.postConcat(ColorMatrix().apply { setSaturation(0f) })
        canvas.drawBitmap(scaled, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    suspend fun processDocumentImage(bitmap: Bitmap, pageNumber: Int, isHandwritten: Boolean = false): OcrPageResult = withContext(Dispatchers.IO) {
        val prep = tessDataManager.ensureLanguageModelsDownloaded()
        if (prep.isFailure) return@withContext OcrPageResult(pageNumber, "خطأ OCR: ${prep.exceptionOrNull()?.message}", emptyList())
        val prepared = preprocessForOcr(bitmap, isHandwritten)
        val tessApi = TessBaseAPI()
        try {
            if (!tessApi.init(tessDataManager.tesseractRootDir.absolutePath, "ara+eng")) {
                return@withContext OcrPageResult(pageNumber, "فشل تهيئة Tesseract", emptyList())
            }
            tessApi.pageSegMode = if (isHandwritten) TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK else TessBaseAPI.PageSegMode.PSM_AUTO_OSD
            tessApi.setImage(prepared)
            val rawText = tessApi.utF8Text ?: ""
            OcrPageResult(pageNumber, rawText.trim(), emptyList())
        } finally {
            tessApi.recycle()
            if (prepared !== bitmap) prepared.recycle()
        }
    }

    suspend fun extractTextFromImageUri(uri: Uri, isHandwritten: Boolean = false): String = withContext(Dispatchers.IO) {
        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@withContext ""
        try { processDocumentImage(bmp, 1, isHandwritten).fullText } finally { bmp.recycle() }
    }

    suspend fun extractTextFromPdfUri(uri: Uri, isHandwritten: Boolean = false): String = withContext(Dispatchers.IO) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext ""
        val sb = StringBuilder()
        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val bmp = Bitmap.createBitmap((page.width * 2).coerceAtLeast(1200), (page.height * 2).coerceAtLeast(1600), Bitmap.Config.ARGB_8888)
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
    private fun normalizeAr(s: String): String =
        s.replace(Regex("[\\u064B-\\u065F\\u0640]"), "").replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')

    suspend fun indexTextDocument(sourceName: String, filePath: String, country: String, pagesText: Map<Int, String>) = withContext(Dispatchers.IO) {
        pagesText.forEach { (pageNo, text) ->
            if (text.isNotBlank()) {
                libraryDao.insertChunk(DocumentChunkEntity(sourceName = sourceName, filePath = filePath, country = country, articleNumber = null, status = "مفهرس محلياً", pageNumber = pageNo, content = text.take(1500), embeddingJson = "[]"))
            }
        }
    }

    suspend fun retrieveRelevantSources(query: String, country: String, topK: Int = 8): List<RetrievedLegalSource> = withContext(Dispatchers.IO) {
        val keywords = normalizeAr(query).split(Regex("[^\\w\\u0600-\\u06FF]+"))
            .filter { it.length > 2 }
            .map { it.removePrefix("ال").removePrefix("وال").removePrefix("بال").removePrefix("لل") }
            .filter { it.length > 1 }
        val chunks = libraryDao.getChunksByCountry(country).ifEmpty { libraryDao.getChunksByCountry("الجمهورية اليمنية") }
        chunks.map { chunk ->
            val bodyNorm = normalizeAr("${chunk.content} ${chunk.sourceName} ${chunk.articleNumber.orEmpty()}")
            val hits = keywords.count { bodyNorm.contains(it, ignoreCase = true) }
            RetrievedLegalSource(chunk.sourceName, chunk.articleNumber, chunk.status, chunk.pageNumber, chunk.content, hits.toFloat())
        }.filter { it.similarityScore > 0f }.sortedByDescending { it.similarityScore }.take(topK)
    }
}

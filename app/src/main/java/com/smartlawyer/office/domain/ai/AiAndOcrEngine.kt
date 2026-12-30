package com.smartlawyer.office.domain.ai

import android.content.Context
import android.graphics.Bitmap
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

    suspend fun processDocumentImage(bitmap: Bitmap, pageNumber: Int, isHandwritten: Boolean = false): OcrPageResult = withContext(Dispatchers.IO) {
        val prep = tessDataManager.ensureLanguageModelsDownloaded()
        if (prep.isFailure) return@withContext OcrPageResult(pageNumber, "خطأ OCR: ${prep.exceptionOrNull()?.message}", emptyList())
        val tessApi = TessBaseAPI()
        try {
            if (!tessApi.init(tessDataManager.tesseractRootDir.absolutePath, "ara+eng")) {
                return@withContext OcrPageResult(pageNumber, "فشل تهيئة Tesseract", emptyList())
            }
            tessApi.pageSegMode = if (isHandwritten) TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK else TessBaseAPI.PageSegMode.PSM_AUTO_OSD
            tessApi.setImage(bitmap)
            val rawText = tessApi.utF8Text ?: ""
            OcrPageResult(pageNumber, rawText.trim(), emptyList())
        } finally {
            tessApi.recycle()
        }
    }
}

class LocalLegalRagEngine(private val libraryDao: LibraryDao) {
    suspend fun indexTextDocument(sourceName: String, filePath: String, country: String, pagesText: Map<Int, String>) = withContext(Dispatchers.IO) {
        pagesText.forEach { (pageNo, text) ->
            if (text.isNotBlank()) {
                libraryDao.insertChunk(
                    DocumentChunkEntity(sourceName = sourceName, filePath = filePath, country = country, articleNumber = null, status = "مفهرس محلياً", pageNumber = pageNo, content = text.take(1500), embeddingJson = "[]")
                )
            }
        }
    }

    suspend fun retrieveRelevantSources(query: String, country: String, topK: Int = 8): List<RetrievedLegalSource> = withContext(Dispatchers.IO) {
        val norm = { s: String -> s.replace(Regex("[\u064B-\u065F\u0640]"), "").replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي') }
        val keywords = norm(query).split(Regex("[^\p{L}\p{N}]+")).filter { it.length > 2 }.map { it.removePrefix("ال").removePrefix("وال").removePrefix("بال").removePrefix("لل") }.filter { it.length > 1 }
        val chunks = libraryDao.getChunksByCountry(country).ifEmpty { libraryDao.getChunksByCountry("الجمهورية اليمنية") }
        chunks.map { chunk ->
            val bodyNorm = norm(chunk.content + " " + chunk.sourceName + " " + (chunk.articleNumber ?: ""))
            val hits = keywords.count { bodyNorm.contains(it, ignoreCase = true) }
            RetrievedLegalSource(chunk.sourceName, chunk.articleNumber, chunk.status, chunk.pageNumber, chunk.content, hits.toFloat())
        }.filter { it.similarityScore > 0f }.sortedByDescending { it.similarityScore }.take(topK)
    }
}

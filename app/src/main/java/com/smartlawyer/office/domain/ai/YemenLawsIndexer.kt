package com.smartlawyer.office.domain.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import com.smartlawyer.office.data.local.DocumentChunkEntity
import com.smartlawyer.office.data.local.LibraryDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.xwpf.extractor.XWPFWordExtractor
import org.apache.poi.xwpf.usermodel.XWPFDocument
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class YemenIndexSummary(val filesCount: Int, val articlesCount: Int, val folderPath: String)

class YemenLawsIndexer(private val context: Context, private val libraryDao: LibraryDao) {
    private val ocrEngine = ArabicDocumentOcrEngine(context)
    private val articleRegex = Regex("""(?m)^[\s\*\#\-]*(?:ال)?مادة\s*(?:رقم\s*)?\(?\s*(\d+)\s*\)?[\s:\-–\.]*""")

    fun defaultYemenLawsDir(): File {
        val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val primary = File(dl, "مجموعه القوانين والتشريعات")
        if (primary.exists()) return primary
        val alt = File(dl, "مجموعة القوانين والتشريعات")
        return if (alt.exists()) alt else primary
    }

    suspend fun indexFolderRecursive(rootDir: File, onProgress: (String) -> Unit = {}): YemenIndexSummary = withContext(Dispatchers.IO) {
        if (!rootDir.exists()) rootDir.mkdirs()
        val supported = setOf("pdf", "docx", "txt", "md")
        val files = rootDir.walkTopDown().filter { it.isFile && it.extension.lowercase() in supported }.toList()
        var totalArticles = 0
        files.forEachIndexed { idx, file ->
            onProgress("فهرسة (${idx + 1}/${files.size}): ${file.nameWithoutExtension}")
            totalArticles += indexSingleFile(file)
        }
        val totalInDb = libraryDao.countChunksByCountry("الجمهورية اليمنية")
        YemenIndexSummary(files.size, if (totalArticles > 0) totalArticles else totalInDb, rootDir.absolutePath)
    }

    suspend fun indexDocumentTreeUri(treeUri: Uri, onProgress: (String) -> Unit = {}): YemenIndexSummary = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext YemenIndexSummary(0, 0, "")
        val collected = mutableListOf<DocumentFile>()
        fun collect(node: DocumentFile) {
            for (child in node.listFiles()) {
                if (child.isDirectory) collect(child)
                else if (child.isFile) {
                    val n = child.name.orEmpty().lowercase()
                    if (n.endsWith(".pdf") || n.endsWith(".docx") || n.endsWith(".txt") || n.endsWith(".md")) collected.add(child)
                }
            }
        }
        collect(root)
        var totalArticles = 0
        collected.forEachIndexed { idx, doc ->
            val name = doc.name ?: "law_${idx + 1}.pdf"
            onProgress("فهرسة (${idx + 1}/${collected.size}): $name")
            val tmp = File(context.cacheDir, "law_tmp_$name")
            context.contentResolver.openInputStream(doc.uri)?.use { inp -> FileOutputStream(tmp).use { out -> inp.copyTo(out) } }
            if (tmp.exists()) {
                totalArticles += indexSingleFile(tmp, customTitle = name.substringBeforeLast('.'), virtualPath = doc.uri.toString())
                tmp.delete()
            }
        }
        YemenIndexSummary(collected.size, totalArticles, root.name ?: "مجلد القوانين")
    }

    private suspend fun indexSingleFile(file: File, customTitle: String? = null, virtualPath: String? = null): Int {
        val sourceTitle = customTitle ?: file.nameWithoutExtension
        val storePath = virtualPath ?: file.absolutePath
        libraryDao.deleteChunksByFilePath(storePath)
        val pages = extractAllPages(file)
        var count = 0
        for ((pageNo, text) in pages) {
            if (text.isBlank()) continue
            val chunks = splitIntoArticles(text)
            for ((artNo, artText) in chunks) {
                libraryDao.insertChunk(
                    DocumentChunkEntity(
                        sourceName = sourceTitle,
                        filePath = storePath,
                        country = "الجمهورية اليمنية",
                        articleNumber = artNo,
                        status = "تشريع يمني نافذ",
                        pageNumber = pageNo,
                        content = artText.take(2200),
                        embeddingJson = "[]"
                    )
                )
                count++
            }
        }
        return count
    }

    private fun splitIntoArticles(text: String): List<Pair<String?, String>> {
        val matches = articleRegex.findAll(text).toList()
        if (matches.isEmpty()) {
            return text.chunked(1400).filter { it.isNotBlank() }.map { null to it.trim() }
        }
        val out = mutableListOf<Pair<String?, String>>()
        if (matches.first().range.first > 40) {
            out.add(null to text.substring(0, matches.first().range.first).trim())
        }
        for (i in matches.indices) {
            val start = matches[i].range.first
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else text.length
            val artNum = matches[i].groupValues[1]
            val body = text.substring(start, end).trim()
            if (body.isNotEmpty()) out.add(artNum to body)
        }
        return out
    }

    private suspend fun extractAllPages(file: File): Map<Int, String> {
        val res = mutableMapOf<Int, String>()
        when (file.extension.lowercase()) {
            "txt", "md" -> res[1] = file.readText(Charsets.UTF_8)
            "docx" -> FileInputStream(file).use { fis ->
                XWPFDocument(fis).use { doc ->
                    XWPFWordExtractor(doc).use { ext -> res[1] = ext.text.orEmpty() }
                }
            }
            "pdf" -> ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val bmp = Bitmap.createBitmap((page.width * 2).coerceAtLeast(1100), (page.height * 2).coerceAtLeast(1500), Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val txt = ocrEngine.processDocumentImage(bmp, i + 1, false).fullText
                            bmp.recycle()
                            if (txt.isNotBlank()) res[i + 1] = txt
                        }
                    }
                }
            }
        }
        return res
    }
}

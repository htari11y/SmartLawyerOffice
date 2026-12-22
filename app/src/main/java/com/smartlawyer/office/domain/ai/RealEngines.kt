package com.smartlawyer.office.domain.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.apache.poi.xwpf.extractor.XWPFWordExtractor
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.TimeUnit

class RealDocumentReader(private val context: Context) {
    private val ocrEngine = ArabicDocumentOcrEngine(context)

    suspend fun extractPagesFromFile(file: File): Map<Int, String> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<Int, String>()
        when (file.extension.lowercase()) {
            "txt", "md", "html" -> {
                result[1] = file.readText(Charsets.UTF_8)
            }
            "docx" -> {
                FileInputStream(file).use { fis ->
                    val doc = XWPFDocument(fis)
                    val extractor = XWPFWordExtractor(doc)
                    result[1] = extractor.text ?: ""
                    extractor.close()
                }
            }
            "pdf" -> {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    val renderer = PdfRenderer(pfd)
                    val maxPages = minOf(renderer.pageCount, 30)
                    for (i in 0 until maxPages) {
                        val page = renderer.openPage(i)
                        val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val ocr = ocrEngine.processDocumentImage(bmp, i + 1)
                        if (ocr.fullText.isNotBlank()) {
                            result[i + 1] = ocr.fullText
                        }
                        bmp.recycle()
                        page.close()
                    }
                    renderer.close()
                }
            }
        }
        return@withContext result
    }
}

class RealCloudAiClient(private val context: Context) {
    private val prefs = context.getSharedPreferences("smart_lawyer_ai_config", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    fun saveApiKey(apiKey: String) {
        prefs.edit().putString("gemini_api_key", apiKey.trim()).apply()
    }

    fun getApiKey(): String = prefs.getString("gemini_api_key", "") ?: ""

    suspend fun generateRealLegalResponse(systemPrompt: String, userPrompt: String): String = withContext(Dispatchers.IO) {
        val apiKey = getApiKey()
        if (apiKey.isBlank()) {
            return@withContext "خطأ إعداد: لم يتم إدخال مفتاح الذكاء الاصطناعي (Gemini API Key). يرجى فتح الإعدادات وإدخال المفتاح لتفعيل الصياغة والتحليل الحقيقي."
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + apiKey
        val fullText = "$systemPrompt\n\nطلب المحامي:\n$userPrompt"

        val jsonBody = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().put(
                    JSONObject().put("text", fullText)
                ))
            ))
        }

        val request = Request.Builder()
            .url(url)
            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext "فشل الاتصال بخادم الذكاء الاصطناعي (${response.code}): $bodyStr"
                }
                val root = JSONObject(bodyStr)
                return@withContext root.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
            }
        } catch (e: Exception) {
            return@withContext "تعذر الاتصال بالشبكة: ${e.message}"
        }
    }
}

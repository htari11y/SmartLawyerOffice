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
        .readTimeout(90, TimeUnit.SECONDS).build()

    fun setSelectedProvider(m: AiProviderMode) =
        prefs.edit().putString("selected_ai_provider", m.name).apply()

    fun getSelectedProvider(): AiProviderMode =
        runCatching { AiProviderMode.valueOf(prefs.getString("selected_ai_provider", "CLOUD_GEMINI")!!) }
            .getOrDefault(AiProviderMode.CLOUD_GEMINI)

    fun getProviderDisplayName(m: AiProviderMode) = when (m) {
        AiProviderMode.CLOUD_GEMINI -> "Gemini"
        AiProviderMode.CLOUD_OPENAI -> "ChatGPT"
        AiProviderMode.CLOUD_DEEPSEEK -> "DeepSeek"
        AiProviderMode.LOCAL_ON_DEVICE -> "محلي"
        else -> m.name
    }

    private fun keyName(m: AiProviderMode) = "${m.name.lowercase()}_key"
    fun saveApiKeyFor(m: AiProviderMode, k: String) =
        prefs.edit().putString(keyName(m), k.trim()).apply()

    fun getApiKeyFor(m: AiProviderMode): String =
        if (m == AiProviderMode.LOCAL_ON_DEVICE) "LOCAL"
        else prefs.getString(keyName(m), "") ?: ""

    fun saveApiKey(k: String) = saveApiKeyFor(getSelectedProvider(), k)
    fun getApiKey(): String = getApiKeyFor(getSelectedProvider())

    suspend fun generateRealLegalResponse(
        sys: String, usr: String, m: AiProviderMode = getSelectedProvider()
    ): String = withContext(Dispatchers.IO) {
        if (m == AiProviderMode.LOCAL_ON_DEVICE)
            return@withContext "$sys\n\n[الوضع المحلي]: $usr"
        val k = getApiKeyFor(m)
        if (k.isBlank())
            return@withContext "أدخل مفتاح ${getProviderDisplayName(m)} في الإعدادات."
        try {
            when (m) {
                AiProviderMode.CLOUD_GEMINI -> callGemini(k, sys, usr)
                AiProviderMode.CLOUD_OPENAI -> callOpenAi(
                    "https://api.openai.com/v1/chat/completions",
                    k, "gpt-4o-mini", sys, usr
                )
                AiProviderMode.CLOUD_DEEPSEEK -> callOpenAi(
                    "https://api.deepseek.com/chat/completions",
                    k, "deepseek-chat", sys, usr
                )
                else -> "غير مدعوم"
            }
        } catch (e: Exception) { "خطأ شبكة: ${e.message}" }
    }

    private fun callGemini(k: String, sys: String, usr: String): String {
        val u = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$k"
        val p1 = JSONObject().put("text", "$sys\n\n$usr")
        val c1 = JSONObject().put("parts", JSONArray().put(p1))
        val b = JSONObject().put("contents", JSONArray().put(c1))
        val req = Request.Builder().url(u)
            .post(b.toString().toRequestBody("application/json".toMediaType())).build()
        client.newCall(req).execute().use { res ->
            val s = res.body?.string() ?: ""
            if (!res.isSuccessful) return "خطأ Gemini (${res.code}): $s"
            return JSONObject(s).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
                .getJSONObject(0).getString("text")
        }
    }

    private fun callOpenAi(u: String, k: String, mod: String, sys: String, usr: String): String {
        val msgs = JSONArray()
            .put(JSONObject().put("role", "system").put("content", sys))
            .put(JSONObject().put("role", "user").put("content", usr))
        val b = JSONObject().put("model", mod).put("messages", msgs)
        val req = Request.Builder().url(u)
            .addHeader("Authorization", "Bearer $k")
            .post(b.toString().toRequestBody("application/json".toMediaType())).build()
        client.newCall(req).execute().use { res ->
            val s = res.body?.string() ?: ""
            if (!res.isSuccessful) return "خطأ (${res.code}): $s"
            return JSONObject(s).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content")
        }
    }
}

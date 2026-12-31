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

    suspend fun extractFullTextWithAiVision(bitmap: Bitmap, isHandwritten: Boolean): String? = withContext(Dispatchers.IO) {
        val apiKey = getApiKeyFor(AiProviderMode.CLOUD_GEMINI).trim().ifBlank { getApiKey().trim() }
        if (apiKey.isBlank() || apiKey == "LOCAL") return@withContext null
        val baos = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, baos)
        val b64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
        val kind = if (isHandwritten) "مكتوبة بخط اليد (خط عربي/رقعة/نسخ) ومطبوعة" else "مطبوعة وقضائية"
        val prompt = "أنت خبير تفريغ وثائق قضائية وقانونية. اقرأ هذه الصورة ($kind) واستخرج جميع النصوص المكتوبة فيها بالكامل حرفياً وبنفس الترتيب من أعلى الصفحة إلى أسفلها، بما في ذلك الترويسة، التواريخ، الأرقام، الأسماء، المتن، الهوامش، التوقيعات والأختام، دون حذف أو اختصار أو تلخيص أي كلمة. أخرج النص المستخرج فقط بدون مقدمات."
        val host = listOf("generativelanguage", "googleapis", "com").joinToString(".")
        val jsonBody = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray()
                    .put(JSONObject().put("text", prompt))
                    .put(JSONObject().put("inline_data", JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", b64)
                    }))
                )
            ))
        }.toString()
        for (model in listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-flash-latest", "gemini-1.5-flash", "gemini-1.5-pro")) {
            val url = "https://$host/v1beta/models/$model:generateContent?key=$apiKey"
            val req = Request.Builder().url(url).post(jsonBody.toRequestBody("application/json".toMediaType())).build()
            runCatching {
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val root = JSONObject(res.body?.string().orEmpty())
                        val txt = root.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
                        if (txt.isNotBlank()) return@withContext txt
                    }
                }
            }
        }
        null
    }

    suspend fun generateRealLegalResponse(systemPrompt: String, userPrompt: String): String = withContext(Dispatchers.IO) {
        val prov = getSelectedProvider()
        val apiKey = getApiKey().trim().takeIf { it.isNotBlank() && it != "LOCAL" }
            ?: getApiKeyFor(AiProviderMode.CLOUD_GEMINI).trim().takeIf { it.isNotBlank() }
            ?: getApiKeyFor(AiProviderMode.CLOUD_OPENAI).trim().takeIf { it.isNotBlank() }
            ?: getApiKeyFor(AiProviderMode.CLOUD_DEEPSEEK).trim()
        if (apiKey.isBlank()) {
            return@withContext "تنبيه: لم يتم إدخال مفتاح الذكاء الاصطناعي (Gemini API Key). يرجى فتح الإعدادات وإدخال مفتاح صالح يبدأ بـ AIzaSy لتفعيل المساعد الذكي."
        }

        val host = listOf("generativelanguage", "googleapis", "com").joinToString(".")
        val models = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-flash-latest", "gemini-1.5-flash", "gemini-1.5-pro")
        val fullText = "$systemPrompt\n\nطلب المحامي:\n$userPrompt"
        val jsonBody = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().put(
                    JSONObject().put("text", fullText)
                ))
            ))
        }.toString()

        var lastError = ""
        for (model in models) {
            val url = "https://$host/v1beta/models/$model:generateContent?key=$apiKey"
            val request = Request.Builder()
                .url(url)
                .post(jsonBody.toRequestBody("application/json".toMediaType()))
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string() ?: ""
                    if (response.isSuccessful) {
                        val root = JSONObject(bodyStr)
                        return@withContext root.getJSONArray("candidates")
                            .getJSONObject(0)
                            .getJSONObject("content")
                            .getJSONArray("parts")
                            .getJSONObject(0)
                            .getString("text")
                    }
                    lastError = when (response.code) {
                        400 -> "مفتاح Gemini API غير صالح (400). تأكد من نسخ المفتاح كاملاً بدون مسافات من Google AI Studio وإعادة حفظه في الإعدادات."
                        403 -> "مفتاح API غير مفعّل أو محظور الصلاحيات (403). تأكد من تفعيل Generative Language API."
                        429 -> "تم تجاوز الحد المجاني المسموح به حالياً في حساب Gemini (429). انتظر دقيقة واحدة ثم أعد المحاولة، أو استخدم مفتاحاً بحصة نشطة."
                        else -> "خطأ من خادم الذكاء الاصطناعي (${response.code})."
                    }
                    if (response.code == 400 || response.code == 403) return@withContext lastError
                }
            } catch (e: Exception) {
                lastError = "تعذر الاتصال بالشبكة: ${e.message}"
            }
        }
        return@withContext lastError
    }
}

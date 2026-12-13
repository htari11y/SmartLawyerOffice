package com.smartlawyer.office.domain.media

import android.content.Context
import android.util.Base64
import com.smartlawyer.office.domain.ai.RealCloudAiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class GeminiAudioTranscriber(private val context: Context) : ArabicSpeechTranscriber {
    private val aiConfig = RealCloudAiClient(context)
    private val client = OkHttpClient.Builder().connectTimeout(60, TimeUnit.SECONDS).readTimeout(180, TimeUnit.SECONDS).build()
    override suspend fun transcribeAudioFile(audioFile: File): List<AudioTranscriptSegment> = withContext(Dispatchers.IO) {
        val apiKey = aiConfig.getApiKey()
        if (apiKey.isBlank() || !audioFile.exists()) {
            return@withContext listOf(AudioTranscriptSegment("00:00", "00:00", "تنبيه", "أدخل مفتاح Gemini API في الإعدادات لتفريغ الصوت."))
        }
        try {
            val base64Audio = Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
            val url = "https://googleapis.com"
            val parts = JSONArray().apply {
                put(JSONObject().put("text", "فرغ هذا التسجيل الصوتي باللغة العربية حرفياً بدقة تامة. أعد النتيجة كسطور واضحة."))
                put(JSONObject().put("inline_data", JSONObject().apply { put("mime_type", "audio/wav"); put("data", base64Audio) }))
            }
            val bodyJson = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            val req = Request.Builder().url(url).post(bodyJson.toString().toRequestBody("application/json".toMediaType())).build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string() ?: return@withContext emptyList()
                if (!res.isSuccessful) return@withContext listOf(AudioTranscriptSegment("00:00", "00:00", "خطأ", "فشل التفريغ: ${res.code}"))
                val text = JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                text.lines().filter { it.isNotBlank() }.map { AudioTranscriptSegment("00:00", "00:00", "تفريغ صوتي", it.trim()) }
            }
        } catch (e: Exception) { listOf(AudioTranscriptSegment("00:00", "00:00", "خطأ", "استثناء: ${e.message}")) }
    }
}

package com.smartlawyer.office.domain.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class TessDataManager(private val context: Context) {
    val tesseractRootDir: File = File(context.filesDir, "tesseract").apply { mkdirs() }
    private val tessDataDir: File = File(tesseractRootDir, "tessdata").apply { mkdirs() }
    private val client = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(180, TimeUnit.SECONDS).build()
    private val bestRepo = "https://raw." + "githubusercontent" + ".com/tesseract-ocr/tessdata_best/main/"
    private val modelUrls = mapOf(
        "ara.traineddata" to (bestRepo + "ara.traineddata"),
        "eng.traineddata" to (bestRepo + "eng.traineddata")
    )
    fun areLanguageModelsReady(): Boolean {
        val ara = File(tessDataDir, "ara.traineddata")
        val eng = File(tessDataDir, "eng.traineddata")
        // tessdata_best/ara.traineddata حجمه أكبر من 2MB بينما fast أصغر من 1.5MB
        return ara.exists() && ara.length() > 5_000_000L && eng.exists() && eng.length() > 1_000_000L
    }
    suspend fun ensureLanguageModelsDownloaded(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (areLanguageModelsReady()) return@withContext Result.success(Unit)
            for ((name, url) in modelUrls) {
                val target = File(tessDataDir, name)
                val minSize = if (name == "ara.traineddata") 5_000_000L else 1_000_000L
                if (target.exists() && target.length() > minSize) continue
                val tmp = File(tessDataDir, "$name.tmp")
                client.newCall(Request.Builder().url(url).build()).execute().use { res ->
                    if (!res.isSuccessful) return@withContext Result.failure(Exception("HTTP ${res.code}"))
                    val stream = res.body?.byteStream() ?: return@withContext Result.failure(Exception("Empty"))
                    FileOutputStream(tmp).use { out -> stream.copyTo(out) }
                }
                if (target.exists()) target.delete()
                tmp.renameTo(target)
            }
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }
}

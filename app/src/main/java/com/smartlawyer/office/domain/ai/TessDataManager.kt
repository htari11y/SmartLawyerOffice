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
    private val client = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()
    private val baseRepo = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/"
    private val modelUrls = mapOf(
        "ara.traineddata" to (baseRepo + "ara.traineddata"),
        "eng.traineddata" to (baseRepo + "eng.traineddata")
    )
    fun areLanguageModelsReady(): Boolean {
        val ara = File(tessDataDir, "ara.traineddata")
        val eng = File(tessDataDir, "eng.traineddata")
        return ara.exists() && ara.length() > 100_000L && eng.exists() && eng.length() > 100_000L
    }
    suspend fun ensureLanguageModelsDownloaded(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (areLanguageModelsReady()) return@withContext Result.success(Unit)
            for ((name, url) in modelUrls) {
                val target = File(tessDataDir, name)
                if (target.exists() && target.length() > 100_000L) continue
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

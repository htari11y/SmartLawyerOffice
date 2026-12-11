package com.smartlawyer.office.domain.ai

import android.content.Context
import androidx.room.withTransaction
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import com.smartlawyer.office.data.local.DocumentChunkEntity
import com.smartlawyer.office.data.local.SmartLawyerDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SeedLawArticle(
    val country: String,
    val jurisdiction: String,
    @SerializedName("law_name") val lawName: String,
    @SerializedName("article_number") val articleNumber: String,
    val status: String,
    @SerializedName("page_number") val pageNumber: Int,
    val content: String
)

class LibrarySeedImporter(
    private val context: Context,
    private val database: SmartLawyerDatabase
) {
    private val preferences = context.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )
    private val gson = Gson()

    suspend fun importInitialLawsIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (preferences.getBoolean(SEED_VERSION_KEY, false)) return@withContext 0

        val articles = context.assets.open(SEED_ASSET_NAME)
            .bufferedReader(Charsets.UTF_8)
            .use { reader ->
                val type = object : TypeToken<List<SeedLawArticle>>() {}.type
                gson.fromJson<List<SeedLawArticle>>(reader, type)
            } ?: error("Legal library seed asset is empty or invalid.")

        require(articles.isNotEmpty()) { "Legal library seed contains no records." }
        articles.forEachIndexed { index, article ->
            require(
                article.country.isNotBlank() &&
                    article.jurisdiction.isNotBlank() &&
                    article.lawName.isNotBlank() &&
                    article.articleNumber.isNotBlank() &&
                    article.content.isNotBlank() &&
                    article.pageNumber > 0
            ) {
                "Invalid legal-library seed record at index $index."
            }
        }

        val chunks = articles.map { article ->
            DocumentChunkEntity(
                sourceName = article.lawName,
                sourceAsset = SEED_ASSET_NAME,
                country = article.country,
                jurisdiction = article.jurisdiction,
                articleNumber = article.articleNumber,
                claimedStatus = article.status,
                verificationStatus = "UNVERIFIED",
                isVerified = false,
                pageNumber = article.pageNumber,
                content = article.content
            )
        }

        database.withTransaction {
            database.lawyerDao().insertLibraryChunks(chunks)
        }

        check(preferences.edit().putBoolean(SEED_VERSION_KEY, true).commit()) {
            "Could not persist legal-library seed import state."
        }
        chunks.size
    }

    private companion object {
        const val PREFERENCES_NAME = "smart_lawyer_seed_prefs"
        const val SEED_VERSION_KEY = "yemen_laws_seed_unverified_v1"
        const val SEED_ASSET_NAME = "yemen_laws_seed.json"
    }
}

package com.smartlawyer.office.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import net.sqlcipher.database.SupportFactory
import com.smartlawyer.office.domain.security.SecurityAndBackupManager

@Entity(tableName = "clients")
data class ClientEntity(
    @PrimaryKey(autoGenerate = true) val clientId: Long = 0,
    val fullName: String,
    val phone: String = "",
    val address: String = ""
)

@Entity(
    tableName = "cases",
    foreignKeys = [
        ForeignKey(
            entity = ClientEntity::class,
            parentColumns = ["clientId"],
            childColumns = ["clientId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("clientId"), Index(value = ["caseNumber", "year"], unique = true)]
)
data class CaseEntity(
    @PrimaryKey(autoGenerate = true) val caseId: Long = 0,
    val clientId: Long,
    val caseNumber: String,
    val year: Int,
    val courtName: String,
    val caseType: String,
    val status: String,
    val stage: String
)

@Entity(
    tableName = "hearings",
    foreignKeys = [
        ForeignKey(
            entity = CaseEntity::class,
            parentColumns = ["caseId"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("caseId"), Index("hearingDateEpochMillis")]
)
data class HearingEntity(
    @PrimaryKey(autoGenerate = true) val hearingId: Long = 0,
    val caseId: Long,
    val hearingDateEpochMillis: Long,
    val decisionType: String? = null,
    val minutesText: String = "",
    val isUpdated: Boolean = false,
    val remindersDisabled: Boolean = false
)

@Entity(
    tableName = "financial_transactions",
    foreignKeys = [
        ForeignKey(
            entity = CaseEntity::class,
            parentColumns = ["caseId"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("caseId")]
)
data class FinancialTransactionEntity(
    @PrimaryKey(autoGenerate = true) val transactionId: Long = 0,
    val caseId: Long,
    val amountMinorUnits: Long,
    val type: String,
    val occurredAtEpochMillis: Long,
    val notes: String = ""
)

@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(
            entity = CaseEntity::class,
            parentColumns = ["caseId"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("caseId")]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val documentId: Long = 0,
    val caseId: Long? = null,
    val displayName: String,
    val filePath: String,
    val mimeType: String,
    val extractedText: String = "",
    val createdAtEpochMillis: Long
)

@Entity(
    tableName = "document_chunks",
    indices = [
        Index(value = ["sourceAsset", "sourceName", "articleNumber"], unique = true),
        Index(value = ["country", "jurisdiction", "isVerified"])
    ]
)
data class DocumentChunkEntity(
    @PrimaryKey(autoGenerate = true) val chunkId: Long = 0,
    val sourceName: String,
    val sourceAsset: String,
    val country: String,
    val jurisdiction: String,
    val articleNumber: String,
    val claimedStatus: String,
    val verificationStatus: String = "UNVERIFIED",
    val isVerified: Boolean = false,
    val pageNumber: Int,
    val content: String,
    val embeddingJson: String? = null
)

@Dao
interface SmartLawyerDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertClient(client: ClientEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCase(caseEntity: CaseEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertHearing(hearing: HearingEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransaction(transaction: FinancialTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLibraryChunks(chunks: List<DocumentChunkEntity>): List<Long>

    @Query("SELECT * FROM cases ORDER BY year DESC, caseNumber")
    fun observeCases(): Flow<List<CaseEntity>>

    @Query("SELECT * FROM hearings WHERE isUpdated = 0 AND remindersDisabled = 0")
    suspend fun getUnresolvedHearings(): List<HearingEntity>

    @Query("SELECT COUNT(*) FROM cases WHERE status = :activeStatus")
    fun observeActiveCaseCount(activeStatus: String = "ACTIVE"): Flow<Int>

    @Query(
        "SELECT * FROM document_chunks " +
            "WHERE country = :country AND jurisdiction = :jurisdiction AND isVerified = 1"
    )
    suspend fun getVerifiedLibraryChunks(
        country: String,
        jurisdiction: String
    ): List<DocumentChunkEntity>
}

@Database(
    entities = [
        ClientEntity::class,
        CaseEntity::class,
        HearingEntity::class,
        FinancialTransactionEntity::class,
        DocumentEntity::class,
        DocumentChunkEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class SmartLawyerDatabase : RoomDatabase() {
    abstract fun lawyerDao(): SmartLawyerDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `document_chunks` (
                        `chunkId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sourceName` TEXT NOT NULL,
                        `sourceAsset` TEXT NOT NULL,
                        `country` TEXT NOT NULL,
                        `jurisdiction` TEXT NOT NULL,
                        `articleNumber` TEXT NOT NULL,
                        `claimedStatus` TEXT NOT NULL,
                        `verificationStatus` TEXT NOT NULL,
                        `isVerified` INTEGER NOT NULL,
                        `pageNumber` INTEGER NOT NULL,
                        `content` TEXT NOT NULL,
                        `embeddingJson` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_document_chunks_sourceAsset_sourceName_articleNumber` " +
                        "ON `document_chunks` (`sourceAsset`, `sourceName`, `articleNumber`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_document_chunks_country_jurisdiction_isVerified` " +
                        "ON `document_chunks` (`country`, `jurisdiction`, `isVerified`)"
                )
            }
        }

        fun create(context: Context, securityManager: SecurityAndBackupManager): SmartLawyerDatabase {
            val passphrase = securityManager.getOrCreateDatabasePassphrase()
            return Room.databaseBuilder(
                context.applicationContext,
                SmartLawyerDatabase::class.java,
                "smart_lawyer_office.db"
            )
                .openHelperFactory(SupportFactory(passphrase))
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}

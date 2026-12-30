package com.smartlawyer.office.data.local

import android.content.Context
import androidx.room.*
import com.smartlawyer.office.domain.security.SecurityAndBackupManager
import kotlinx.coroutines.flow.Flow
import net.sqlcipher.database.SupportFactory

@Entity(tableName = "clients")
data class ClientEntity(
    @PrimaryKey(autoGenerate = true) val clientId: Long = 0,
    val serialNumber: Long = 0,
    val fullName: String,
    val clientType: String = ClientTypes.NATURAL,
    val nationality: String? = null,
    val idType: String? = null,
    val nationalId: String? = null,
    val professionOrRole: String? = null,
    val phone: String = "",
    val secondaryPhone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val companyName: String? = null,
    val legalRepresentativeName: String? = null,
    val legalRepresentativeRole: String? = null,
    val legalRepresentativeContact: String? = null,
    val powerOfAttorneyNumber: String? = null,
    val powerOfAttorneyDate: String? = null,
    val powerOfAttorneyIssuer: String? = null,
    val powerOfAttorneyNotes: String? = null,
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    val clientRole: String = "موكل",
    val archiveFolderPath: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cases",
    foreignKeys = [ForeignKey(
        entity = ClientEntity::class,
        parentColumns = ["clientId"],
        childColumns = ["clientId"],
        onDelete = ForeignKey.RESTRICT
    )],
    indices = [Index("clientId"), Index("caseNumber")]
)
data class CaseEntity(
    @PrimaryKey(autoGenerate = true) val caseId: Long = 0,
    val clientId: Long,
    val clientCapacity: String = "مدعي",
    val caseNumber: String,
    val registrationYear: Int,
    val courtOrProsecution: String,
    val judgeName: String?,
    val caseType: String,
    val subject: String,
    val litigationStage: String,
    val opponentsInfo: String,
    val status: String,
    val agreedFees: Double = 0.0,
    val advancePayment: Double = 0.0,
    val archiveFolderPath: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "hearings",
    foreignKeys = [ForeignKey(
        entity = CaseEntity::class,
        parentColumns = ["caseId"],
        childColumns = ["caseId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("caseId"), Index("hearingDate")]
)
data class HearingEntity(
    @PrimaryKey(autoGenerate = true) val hearingId: Long = 0,
    val caseId: Long,
    val hearingDate: Long,
    val hearingTime: String,
    val courtDecision: String?,
    val decisionCategory: String,
    val nextHearingDate: Long?,
    val attendingLawyer: String,
    val notes: String?,
    val isMinutesUpdated: Boolean = false,
    val isAlarmDismissed: Boolean = false,
    val postponementReason: String? = null,
    val resultRecordedAt: Long? = null,
    val previousHearingId: Long? = null,
    val minutes: String? = null,
    val courtName: String? = null,
    val judicialCircuit: String? = null,
    val reminderAt: Long? = null
)

@Entity(
    tableName = "financial_transactions",
    indices = [Index("caseId")]
)
data class FinancialTransactionEntity(
    @PrimaryKey(autoGenerate = true) val transId: Long = 0,
    val caseId: Long,
    val clientId: Long,
    val transType: String,
    val amount: Double,
    val description: String,
    val receiptNumber: String,
    val transDate: Long = System.currentTimeMillis(),
    val currencyCode: String = "YER",
    val exchangeRate: Double = 1.0,
    val amountInYer: Double = amount,
    val voucherCategory: String = "RECEIPT"
)

@Entity(
    tableName = "archived_documents",
    indices = [Index("caseId"), Index("clientId"), Index("docCategory"), Index("hearingId")]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val docId: Long = 0,
    val caseId: Long?,
    val clientId: Long?,
    val title: String,
    val filePath: String,
    val fileExtension: String,
    val docCategory: String,
    val extractedText: String,
    val tags: String,
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val hearingId: Long? = null
)

@Entity(tableName = "library_chunks", indices = [Index("country")])
data class DocumentChunkEntity(
    @PrimaryKey(autoGenerate = true) val chunkId: Long = 0,
    val sourceName: String,
    val filePath: String,
    val country: String,
    val jurisdiction: String? = "عام",
    val articleNumber: String?,
    val status: String,
    val pageNumber: Int,
    val content: String,
    val embeddingJson: String
)

data class HearingWithCaseAndClient(
    @Embedded val hearing: HearingEntity,
    val caseNumber: String,
    val registrationYear: Int,
    val clientName: String,
    val clientCapacity: String = "مدعي",
    val caseCourt: String,
    val opponentsInfo: String,
    val clientId: Long,
    val attachmentCount: Int
)

data class CaseWithClientInfo(
    @Embedded val caseEntity: CaseEntity,
    val clientName: String
)

data class ClientCaseStatusCount(
    val status: String,
    val total: Int
)

@Dao
interface ClientDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertClient(client: ClientEntity): Long

    @Update
    suspend fun updateClient(client: ClientEntity)

    @Query("SELECT COALESCE(MAX(serialNumber), 0) + 1 FROM clients")
    suspend fun nextSerialNumber(): Long

    @Query("SELECT * FROM clients WHERE clientId = :id LIMIT 1")
    suspend fun getClientById(id: Long): ClientEntity?

    @Query("SELECT * FROM clients WHERE fullName = :name AND isArchived = 0 LIMIT 1")
    suspend fun findClientByName(name: String): ClientEntity?

    @Query("SELECT * FROM clients WHERE isArchived = :includeArchived OR isArchived = 0 ORDER BY serialNumber DESC")
    fun observeClients(includeArchived: Boolean = false): Flow<List<ClientEntity>>

    @Query("SELECT * FROM clients WHERE (:includeArchived = 1 OR isArchived = 0) AND (fullName LIKE '%' || :q || '%' OR CAST(serialNumber AS TEXT) = :q OR phone LIKE '%' || :q || '%' OR IFNULL(secondaryPhone, '') LIKE '%' || :q || '%' OR IFNULL(nationalId, '') LIKE '%' || :q || '%') ORDER BY serialNumber DESC")
    fun searchClients(q: String, includeArchived: Boolean = false): Flow<List<ClientEntity>>

    @Query("UPDATE clients SET isArchived = 1, archivedAt = :archivedAt WHERE clientId = :clientId")
    suspend fun archiveClientLogically(clientId: Long, archivedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM cases WHERE clientId = :clientId ORDER BY updatedAt DESC")
    fun observeCasesForClient(clientId: Long): Flow<List<CaseEntity>>

    @Query("SELECT status, COUNT(*) AS total FROM cases WHERE clientId = :clientId GROUP BY status")
    fun observeCaseStatusCountsForClient(clientId: Long): Flow<List<ClientCaseStatusCount>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuditLog(log: ClientAuditLogEntity)

    @Query("SELECT * FROM client_audit_logs WHERE clientId = :clientId ORDER BY changedAt DESC")
    fun observeAuditLogs(clientId: Long): Flow<List<ClientAuditLogEntity>>
}

@Dao
interface HearingDao {
    @Query("DELETE FROM hearings WHERE hearingId = :hearingId")
    suspend fun deleteHearingById(hearingId: Long)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHearing(hearing: HearingEntity): Long

    @Query("SELECT h.*, c.caseNumber, c.registrationYear, cl.fullName AS clientName, c.clientCapacity, c.courtOrProsecution AS caseCourt, c.opponentsInfo, c.clientId AS clientId, (SELECT COUNT(*) FROM archived_documents d WHERE d.hearingId = h.hearingId) AS attachmentCount FROM hearings h INNER JOIN cases c ON h.caseId = c.caseId INNER JOIN clients cl ON c.clientId = cl.clientId WHERE h.hearingId = :hearingId")
    suspend fun getHearingWithCaseAndClient(hearingId: Long): HearingWithCaseAndClient?

    @Query("SELECT h.*, c.caseNumber, c.registrationYear, cl.fullName AS clientName, c.clientCapacity, c.courtOrProsecution AS caseCourt, c.opponentsInfo, c.clientId AS clientId, (SELECT COUNT(*) FROM archived_documents d WHERE d.hearingId = h.hearingId) AS attachmentCount FROM hearings h INNER JOIN cases c ON h.caseId = c.caseId INNER JOIN clients cl ON c.clientId = cl.clientId WHERE h.isMinutesUpdated = 0 AND h.isAlarmDismissed = 0 AND h.decisionCategory IN ('قادمة', 'مجدولة') ORDER BY h.hearingDate ASC")
    suspend fun getUnupdatedActiveHearings(): List<HearingWithCaseAndClient>

    @Query("SELECT h.*, c.caseNumber, c.registrationYear, cl.fullName AS clientName, c.clientCapacity, c.courtOrProsecution AS caseCourt, c.opponentsInfo, c.clientId AS clientId, (SELECT COUNT(*) FROM archived_documents d WHERE d.hearingId = h.hearingId) AS attachmentCount FROM hearings h INNER JOIN cases c ON h.caseId = c.caseId INNER JOIN clients cl ON c.clientId = cl.clientId ORDER BY h.hearingDate DESC, h.hearingId DESC")
    fun observeAllHearings(): Flow<List<HearingWithCaseAndClient>>

    @Query("SELECT * FROM hearings WHERE decisionCategory IN ('قادمة', 'مجدولة') AND reminderAt IS NOT NULL AND isAlarmDismissed = 0")
    suspend fun getHearingsWithActiveReminders(): List<HearingEntity>

    @Query("SELECT * FROM hearings WHERE previousHearingId = :previousHearingId ORDER BY hearingId DESC LIMIT 1")
    suspend fun getNextHearingForPrevious(previousHearingId: Long): HearingEntity?

    @Update
    suspend fun updateHearing(hearing: HearingEntity)

    @Query("UPDATE hearings SET isAlarmDismissed = 1 WHERE hearingId = :hearingId")
    suspend fun dismissHearingAlarm(hearingId: Long)

    @Query("SELECT * FROM hearings WHERE caseId = :caseId ORDER BY hearingDate DESC, hearingId DESC")
    fun observeCaseHearingsHistory(caseId: Long): Flow<List<HearingEntity>>

    @Query("SELECT h.*, c.caseNumber, c.registrationYear, cl.fullName AS clientName, c.clientCapacity, c.courtOrProsecution AS caseCourt, c.opponentsInfo, c.clientId AS clientId, (SELECT COUNT(*) FROM archived_documents d WHERE d.hearingId = h.hearingId) AS attachmentCount FROM hearings h INNER JOIN cases c ON h.caseId = c.caseId INNER JOIN clients cl ON c.clientId = cl.clientId WHERE (:caseId IS NULL OR h.caseId = :caseId) ORDER BY h.hearingDate DESC, h.hearingId DESC")
    suspend fun getAllHearingsForPrint(caseId: Long?): List<HearingWithCaseAndClient>

    @Query("SELECT * FROM hearings WHERE decisionCategory IN ('قادمة', 'مجدولة') ORDER BY hearingDate ASC")
    fun observeUpcomingHearings(): Flow<List<HearingEntity>>

    @Query("SELECT COUNT(*) FROM hearings WHERE decisionCategory IN ('قادمة', 'مجدولة')")
    fun observeUpcomingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM hearings WHERE decisionCategory = 'تأجلت'")
    fun observePostponedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM hearings WHERE decisionCategory = 'انعقدت'")
    fun observeHeldCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertHearingAuditLog(log: HearingAuditLogEntity)

    @Query("SELECT * FROM hearing_audit_logs WHERE hearingId = :hearingId ORDER BY changedAt DESC")
    fun observeHearingAuditLogs(hearingId: Long): Flow<List<HearingAuditLogEntity>>
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM archived_documents ORDER BY createdAt DESC")
    fun observeAllDocuments(): Flow<List<DocumentEntity>>
    @Query("SELECT * FROM archived_documents WHERE title LIKE '%' || :q || '%' OR docCategory LIKE '%' || :q || '%' OR extractedText LIKE '%' || :q || '%' ORDER BY createdAt DESC")
    fun searchDocuments(q: String): Flow<List<DocumentEntity>>
    @Query("SELECT * FROM archived_documents WHERE caseId = :caseId ORDER BY createdAt DESC")
    fun observeDocumentsForCase(caseId: Long): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Query("SELECT * FROM archived_documents WHERE hearingId = :hearingId ORDER BY createdAt DESC")
    fun observeDocumentsForHearing(hearingId: Long): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM archived_documents WHERE hearingId = :hearingId ORDER BY createdAt DESC")
    suspend fun getDocumentsForHearing(hearingId: Long): List<DocumentEntity>

    @Query("DELETE FROM archived_documents WHERE docId = :docId AND hearingId = :hearingId")
    suspend fun deleteHearingDocument(docId: Long, hearingId: Long)
    @Query("SELECT * FROM archived_documents WHERE docId IN (:ids)")
    suspend fun getDocumentsByIds(ids: List<Long>): List<DocumentEntity>

}

@Dao
interface CaseDao {
    @Query("DELETE FROM cases WHERE caseId = :caseId")
    suspend fun deleteCaseById(caseId: Long)
    @Update
    suspend fun updateCase(caseEntity: CaseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCase(caseEntity: CaseEntity): Long

    @Query("SELECT * FROM cases WHERE caseId = :caseId")
    suspend fun getCaseById(caseId: Long): CaseEntity?

    @Query("SELECT c.*, cl.fullName AS clientName FROM cases c INNER JOIN clients cl ON c.clientId = cl.clientId ORDER BY c.updatedAt DESC")
    fun observeAllCasesWithClients(): Flow<List<CaseWithClientInfo>>

    @Query("SELECT c.*, cl.fullName AS clientName FROM cases c INNER JOIN clients cl ON c.clientId = cl.clientId WHERE (:caseId IS NULL OR c.caseId = :caseId) ORDER BY c.updatedAt DESC")
    suspend fun getAllCasesWithClientsForPrint(caseId: Long?): List<CaseWithClientInfo>

    suspend fun getFullCaseDossierText(caseId: Long): String {
        val c = getCaseById(caseId) ?: return "ملف القضية غير موجود."
        return "رقم القضية: ${c.caseNumber}/${c.registrationYear} | المحكمة: ${c.courtOrProsecution} | النوع: ${c.caseType} | الموضوع: ${c.subject} | المرحلة: ${c.litigationStage} | الخصوم: ${c.opponentsInfo}"
    }
}

@Dao
interface FinancialDao {
    @Query("SELECT * FROM financial_transactions WHERE caseId = :caseId ORDER BY transDate DESC")
    fun observeTransactionsForCase(caseId: Long): Flow<List<FinancialTransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: FinancialTransactionEntity): Long

    @Update
    suspend fun updateTransaction(transaction: FinancialTransactionEntity)

    @Query("DELETE FROM financial_transactions WHERE transId = :transId")
    suspend fun deleteTransactionById(transId: Long)

    @Query("SELECT * FROM financial_transactions WHERE transId = :transId")
    suspend fun getTransactionById(transId: Long): FinancialTransactionEntity?

    @Query("SELECT * FROM financial_transactions ORDER BY transDate DESC")
    fun observeAllTransactions(): Flow<List<FinancialTransactionEntity>>
}

@Dao
interface LibraryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunk(chunk: DocumentChunkEntity)

    @Query("SELECT * FROM library_chunks WHERE country = :country")
    suspend fun getChunksByCountry(country: String): List<DocumentChunkEntity>

    @Query("DELETE FROM library_chunks WHERE filePath = :filePath")
    suspend fun deleteChunksByFilePath(filePath: String)

    @Query("SELECT COUNT(*) FROM library_chunks WHERE country = :country")
    suspend fun countChunksByCountry(country: String): Int
}

val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE cases ADD COLUMN clientCapacity TEXT NOT NULL DEFAULT 'مدعي'")
    }
}

val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE cases ADD COLUMN advancePayment REAL NOT NULL DEFAULT 0.0")
        db.execSQL("ALTER TABLE financial_transactions ADD COLUMN currencyCode TEXT NOT NULL DEFAULT 'YER'")
        db.execSQL("ALTER TABLE financial_transactions ADD COLUMN exchangeRate REAL NOT NULL DEFAULT 1.0")
        db.execSQL("ALTER TABLE financial_transactions ADD COLUMN amountInYer REAL NOT NULL DEFAULT 0.0")
        db.execSQL("UPDATE financial_transactions SET amountInYer = amount WHERE amountInYer = 0.0")
        db.execSQL("ALTER TABLE financial_transactions ADD COLUMN voucherCategory TEXT NOT NULL DEFAULT 'RECEIPT'")
        db.execSQL("UPDATE financial_transactions SET voucherCategory = transType")
    }
}

@Database(
    entities = [
        ClientEntity::class,
        CaseEntity::class,
        HearingEntity::class,
        FinancialTransactionEntity::class,
        DocumentEntity::class,
        DocumentChunkEntity::class,
        ClientAuditLogEntity::class,
        HearingAuditLogEntity::class
    ],
    version = 7,
    exportSchema = true
)
abstract class SmartLawyerDatabase : RoomDatabase() {
    abstract fun clientDao(): ClientDao
    abstract fun hearingDao(): HearingDao
    abstract fun documentDao(): DocumentDao
    abstract fun caseDao(): CaseDao
    abstract fun financialDao(): FinancialDao
    abstract fun libraryDao(): LibraryDao

    companion object {
        @Volatile
        private var INSTANCE: SmartLawyerDatabase? = null

        fun getInstance(context: Context): SmartLawyerDatabase {
            return INSTANCE ?: synchronized(this) {
                val passphrase = SecurityAndBackupManager(context).getOrCreateDatabasePassphrase()
                val factory = SupportFactory(passphrase)
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    SmartLawyerDatabase::class.java,
                    "smart_lawyer_office.db"
                )
                    .openHelperFactory(factory)
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

package com.smartlawyer.office.data.repository

import android.content.Context
import com.smartlawyer.office.data.local.*
import com.smartlawyer.office.domain.ai.AiProviderMode
import com.smartlawyer.office.domain.ai.HybridLegalAssistant
import com.smartlawyer.office.domain.ai.LocalLegalRagEngine
import com.smartlawyer.office.domain.ai.RetrievedLegalSource
import com.smartlawyer.office.domain.alarm.HearingAlarmScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

class SmartLawyerRepository(private val context: Context) {
    private val db = SmartLawyerDatabase.getInstance(context)
    private val clientDao = db.clientDao()
    private val caseDao = db.caseDao()
    private val hearingDao = db.hearingDao()
    private val financialDao = db.financialDao()
    private val documentDao = db.documentDao()
    val clientOps = ClientRepositoryOps(context)
    private val libraryDao = db.libraryDao()

    private val alarmScheduler = HearingAlarmScheduler(context)
    private val ragEngine = LocalLegalRagEngine(libraryDao)
    private val legalAssistant = HybridLegalAssistant(ragEngine, caseDao)

    private val rootArchiveDir = File(context.getExternalFilesDir(null), "SmartLawyerArchive").apply {
        if (!exists()) mkdirs()
    }

    fun observeAllCases(): Flow<List<CaseWithClientInfo>> = caseDao.observeAllCasesWithClients()
    fun observeAllFinancials(): Flow<List<FinancialTransactionEntity>> = financialDao.observeAllTransactions()
    fun observeAllDocuments(): Flow<List<DocumentEntity>> = documentDao.observeAllDocuments()
    fun searchDocuments(q: String): Flow<List<DocumentEntity>> = documentDao.searchDocuments(q)
    fun observeDocumentsForCase(caseId: Long): Flow<List<DocumentEntity>> = documentDao.observeDocumentsForCase(caseId)
    fun observeTransactionsForCase(caseId: Long): Flow<List<FinancialTransactionEntity>> = financialDao.observeTransactionsForCase(caseId)

    suspend fun updateFullCase(id: Long, num: String, yr: Int, cl: String, cap: String, crt: String, jdg: String, subj: String, opp: String) = withContext(Dispatchers.IO) {
        val cur = caseDao.getCaseById(id) ?: return@withContext
        val cId = clientDao.findClientByName(cl.trim())?.clientId ?: cur.clientId
        caseDao.updateCase(cur.copy(clientId = cId, caseNumber = num.trim(), registrationYear = yr, clientCapacity = cap.trim().ifEmpty { "مدعي" }, courtOrProsecution = crt.trim(), judgeName = jdg.trim(), subject = subj.trim(), opponentsInfo = opp.trim(), updatedAt = System.currentTimeMillis()))
    }
    suspend fun deleteCase(id: Long) = withContext(Dispatchers.IO) { caseDao.deleteCaseById(id) }
    suspend fun deleteHearing(id: Long) = withContext(Dispatchers.IO) { hearingDao.deleteHearingById(id) }
    suspend fun updateCaseOpponents(caseId: Long, newOpponents: String) = withContext(Dispatchers.IO) {
        val current = caseDao.getCaseById(caseId) ?: return@withContext
        caseDao.updateCase(current.copy(opponentsInfo = newOpponents.trim(), updatedAt = System.currentTimeMillis()))
    }

    suspend fun saveNewCaseWithClient(
        caseNumber: String,
        year: Int,
        clientName: String,
        courtName: String,
        judgeName: String,
        subject: String,
        opponentsInfo: String = "",
        agreedFees: Double = 0.0,
        clientCapacity: String = "مدعي"
    ): Long = withContext(Dispatchers.IO) {
        val cleanClient = clientName.trim()
        val existingClient = clientDao.findClientByName(cleanClient)
        val clientId = existingClient?.clientId ?: clientOps.registerClient(
            ClientDraftInput(fullName = cleanClient, clientType = ClientTypes.NATURAL)
        )
        val caseDir = File(rootArchiveDir, "Case_${caseNumber}_${year}").apply { mkdirs() }
        caseDao.insertCase(
            CaseEntity(
                clientId = clientId,
                clientCapacity = clientCapacity.trim().ifEmpty { "مدعي" },
                caseNumber = caseNumber.trim(),
                registrationYear = year,
                courtOrProsecution = courtName.trim(),
                judgeName = judgeName.trim(),
                caseType = "مدني/تجاري",
                subject = subject.trim(),
                litigationStage = "ابتدائي",
                opponentsInfo = opponentsInfo.trim(),
                status = "متداولة",
                agreedFees = agreedFees,
                archiveFolderPath = caseDir.absolutePath
            )
        )
    }

    suspend fun getNextVoucherNumber(cat: String, caseId: Long): String = withContext(Dispatchers.IO) {
        val all = financialDao.observeAllTransactions().first()
        val sc = when (cat) {
            "EXPENSE" -> all.filter { it.voucherCategory == "EXPENSE" }
            "CONFIRMATION" -> all.filter { it.voucherCategory == "CONFIRMATION" && (caseId <= 0L || it.caseId == caseId) }
            else -> all.filter { it.voucherCategory == "RECEIPT" && it.caseId == caseId }
        }
        val mx = sc.mapNotNull { it.receiptNumber.filter(Char::isDigit).toIntOrNull() }.maxOrNull() ?: 0
        "%03d".format(java.util.Locale.ENGLISH, mx + 1)
    }

    suspend fun saveFinancialTransaction(
        isReceipt: Boolean, amount: Double, description: String, receiptNumber: String,
        caseId: Long = 0L, clientId: Long = 0L,
        currencyCode: String = "YER", exchangeRate: Double = 1.0,
        voucherCategory: String = if (isReceipt) "RECEIPT" else "EXPENSE"
    ): Long = withContext(Dispatchers.IO) {
        val rate = if (currencyCode == "YER" || exchangeRate <= 0.0) 1.0 else exchangeRate
        val inYer = amount * rate
        val allEx = financialDao.observeAllTransactions().first()
        val sc = when (voucherCategory) {
            "EXPENSE" -> allEx.filter { it.voucherCategory == "EXPENSE" }
            "CONFIRMATION" -> allEx.filter { it.voucherCategory == "CONFIRMATION" && it.caseId == caseId }
            else -> allEx.filter { it.voucherCategory == "RECEIPT" && it.caseId == caseId }
        }
        val cln = receiptNumber.trim()
        val finalNo = if (cln.isBlank() || sc.any { it.receiptNumber == cln }) "%03d".format(java.util.Locale.ENGLISH, (sc.mapNotNull { it.receiptNumber.filter(Char::isDigit).toIntOrNull() }.maxOrNull() ?: 0) + 1) else cln
        financialDao.insertTransaction(
            FinancialTransactionEntity(
                caseId = caseId, clientId = clientId,
                transType = if (voucherCategory == "EXPENSE") "EXPENSE" else voucherCategory,
                amount = amount, description = description, receiptNumber = finalNo,
                currencyCode = currencyCode, exchangeRate = rate, amountInYer = inYer,
                voucherCategory = voucherCategory
            )
        )
    }

    suspend fun updateFinancialTransaction(
        transId: Long, isReceipt: Boolean, amount: Double, description: String,
        receiptNumber: String, caseId: Long, currencyCode: String, exchangeRate: Double,
        voucherCategory: String
    ) = withContext(Dispatchers.IO) {
        val existing = financialDao.getTransactionById(transId) ?: return@withContext
        val clientId = if (caseId > 0L) caseDao.getCaseById(caseId)?.clientId ?: 0L else 0L
        val rate = if (currencyCode == "YER" || exchangeRate <= 0.0) 1.0 else exchangeRate
        financialDao.updateTransaction(
            existing.copy(
                caseId = caseId, clientId = clientId,
                transType = if (voucherCategory == "EXPENSE") "EXPENSE" else voucherCategory,
                amount = amount, description = description, receiptNumber = receiptNumber,
                currencyCode = currencyCode, exchangeRate = rate, amountInYer = amount * rate,
                voucherCategory = voucherCategory
            )
        )
    }

    suspend fun deleteFinancialTransaction(transId: Long) = withContext(Dispatchers.IO) {
        financialDao.deleteTransactionById(transId)
    }

    suspend fun updateCaseFees(caseId: Long, agreedFees: Double, advancePayment: Double) = withContext(Dispatchers.IO) {
        val cur = caseDao.getCaseById(caseId) ?: return@withContext
        caseDao.updateCase(cur.copy(agreedFees = agreedFees, advancePayment = advancePayment, updatedAt = System.currentTimeMillis()))
    }

    suspend fun getPendingHearingsForDashboard(): List<HearingWithCaseAndClient> =
        withContext(Dispatchers.IO) { hearingDao.getUnupdatedActiveHearings() }

    suspend fun requestAiLegalDraft(
        caseId: Long?,
        country: String,
        jurisdiction: String,
        docType: String,
        prompt: String,
        provider: AiProviderMode
    ): Pair<String, List<RetrievedLegalSource>> {
        return legalAssistant.generateGroundedDraft(caseId, country, jurisdiction, docType, prompt, provider)
    }
}

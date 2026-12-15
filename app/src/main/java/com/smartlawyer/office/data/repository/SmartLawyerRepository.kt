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
import kotlinx.coroutines.withContext
import java.io.File

class SmartLawyerRepository(private val context: Context) {
    private val db = SmartLawyerDatabase.getInstance(context)
    private val clientDao = db.clientDao()
    private val caseDao = db.caseDao()
    private val hearingDao = db.hearingDao()
    private val financialDao = db.financialDao()
    private val libraryDao = db.libraryDao()

    private val alarmScheduler = HearingAlarmScheduler(context)
    private val ragEngine = LocalLegalRagEngine(libraryDao)
    private val legalAssistant = HybridLegalAssistant(ragEngine, caseDao)

    private val rootArchiveDir = File(context.getExternalFilesDir(null), "SmartLawyerArchive").apply {
        if (!exists()) mkdirs()
    }

    fun observeAllCases(): Flow<List<CaseWithClientInfo>> = caseDao.observeAllCasesWithClients()
    fun observeAllFinancials(): Flow<List<FinancialTransactionEntity>> = financialDao.observeAllTransactions()

    suspend fun saveNewCaseWithClient(
        caseNumber: String,
        year: Int,
        clientName: String,
        courtName: String,
        judgeName: String,
        subject: String,
        opponentsInfo: String = "",
    agreedFees: Double = 0.0
    ): Long = withContext(Dispatchers.IO) {
        val existingClient = clientDao.findClientByName(clientName.trim())
        val clientId = existingClient?.clientId ?: run {
            val safeName = clientName.replace(Regex("[^\\w\\u0600-\\u06FF\\s]"), "_")
            val clientDir = File(rootArchiveDir, "Client_$safeName").apply { mkdirs() }
            clientDao.insertClient(
                ClientEntity(
                    fullName = clientName.trim(),
                    nationalId = null,
                    phone = "",
                    address = null,
                    clientRole = "موكل",
                    archiveFolderPath = clientDir.absolutePath
                )
            )
        }
        val caseDir = File(rootArchiveDir, "Case_${caseNumber}_${year}").apply { mkdirs() }
        caseDao.insertCase(
            CaseEntity(
                clientId = clientId,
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

    suspend fun saveFinancialTransaction(
        isReceipt: Boolean,
        amount: Double,
        description: String,
        receiptNumber: String
    ): Long = withContext(Dispatchers.IO) {
        financialDao.insertTransaction(
            FinancialTransactionEntity(
                caseId = 0L,
                clientId = 0L,
                transType = if (isReceipt) "RECEIPT" else "EXPENSE",
                amount = amount,
                description = description,
                receiptNumber = receiptNumber
            )
        )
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

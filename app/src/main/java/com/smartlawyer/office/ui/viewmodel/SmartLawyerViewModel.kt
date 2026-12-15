package com.smartlawyer.office.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartlawyer.office.data.local.*
import com.smartlawyer.office.data.repository.SmartLawyerRepository
import com.smartlawyer.office.domain.ai.*
import com.smartlawyer.office.domain.alarm.HearingAlarmScheduler
import com.smartlawyer.office.ui.screens.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class SmartLawyerUiState(
    val isLoading: Boolean = false,
    val todayHearingsCount: Int = 0,
    val overdueAlertsCount: Int = 0,
    val hearingsList: List<UpcomingHearingUiModel> = emptyList(),
    val currentDraftText: String = "",
    val citedReferences: List<String> = emptyList(),
    val activeAiProvider: AiProviderMode = AiProviderMode.CLOUD_GEMINI,
    val statusMessage: String? = null
)

class SmartLawyerViewModel(application: Application) : AndroidViewModel(application) {
    private val db = SmartLawyerDatabase.getInstance(application)
    private val repository = SmartLawyerRepository(application.applicationContext)
    private val ragEngine = LocalLegalRagEngine(db.libraryDao())
    private val docReader = RealDocumentReader(application.applicationContext)
    val cloudAiClient = RealCloudAiClient(application.applicationContext)
    private val realAssistant = HybridLegalAssistant(ragEngine, db.caseDao(), cloudAiClient)
    private val alarmScheduler = HearingAlarmScheduler(application.applicationContext)

    private val _uiState = MutableStateFlow(SmartLawyerUiState())
    val uiState: StateFlow<SmartLawyerUiState> = _uiState.asStateFlow()

    val liveCasesList: StateFlow<List<CaseUiItem>> = repository.observeAllCases()
        .map { list ->
            list.map { item ->
                CaseUiItem(
                    caseId = item.caseEntity.caseId,
                    caseNumber = item.caseEntity.caseNumber,
                    year = item.caseEntity.registrationYear,
                    clientName = item.clientName,
                    courtName = item.caseEntity.courtOrProsecution,
                    judgeName = item.caseEntity.judgeName ?: "غير محدد",
                    stage = item.caseEntity.litigationStage,
                    status = item.caseEntity.status,
                    opponentsInfo = item.caseEntity.opponentsInfo
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveHearingsList: StateFlow<List<UpcomingHearingUiModel>> = db.hearingDao().observeAllHearings()
        .map { rows ->
            val fmt = SimpleDateFormat("yyyy/MM/dd", Locale("ar"))
            rows.map { row ->
                val h = row.hearing
                UpcomingHearingUiModel(
                    hearingId = h.hearingId,
                    caseNumber = row.caseNumber,
                    clientName = row.clientName,
                    courtName = h.courtName?.takeIf { it.isNotBlank() } ?: row.caseCourt,
                    dateAndTime = "${fmt.format(Date(h.hearingDate))} • ${h.hearingTime}",
                    isOverdueMinutes = !h.isMinutesUpdated && h.hearingDate < System.currentTimeMillis(),
                    caseId = h.caseId,
                    registrationYear = row.registrationYear,
                    opponentsInfo = row.opponentsInfo,
                    hearingDateMillis = h.hearingDate,
                    hearingTime = h.hearingTime,
                    status = h.decisionCategory,
                    minutes = h.minutes.orEmpty(),
                    courtDecision = h.courtDecision.orEmpty(),
                    judicialCircuit = h.judicialCircuit.orEmpty(),
                    reminderAt = h.reminderAt,
                    postponementReason = h.postponementReason.orEmpty(),
                    nextHearingDate = h.nextHearingDate,
                    attachmentCount = row.attachmentCount
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveFinancialsList: StateFlow<List<FinancialItemUi>> = repository.observeAllFinancials()
        .map { list ->
            val fmt = SimpleDateFormat("yyyy/MM/dd", Locale("ar"))
            list.map { t ->
                FinancialItemUi(
                    transId = t.transId,
                    receiptNumber = t.receiptNumber,
                    clientAndCase = "قيد مالي",
                    description = t.description,
                    amount = t.amount,
                    isReceipt = t.transType == "RECEIPT",
                    dateFormatted = fmt.format(Date(t.transDate))
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshDashboardData()
    }

    fun indexRealLocalLibraryFolder(folderPath: String, country: String = "الجمهورية اليمنية") {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true, statusMessage = "جاري فهرسة الملفات الحقيقية في المجلد...") }
            val dir = File(folderPath)
            if (!dir.exists()) dir.mkdirs()
            val files = dir.listFiles()?.filter { it.isFile && it.extension.lowercase() in listOf("pdf", "docx", "txt") } ?: emptyList()
            var indexedPagesCount = 0
            for (file in files) {
                val pages = docReader.extractPagesFromFile(file)
                if (pages.isNotEmpty()) {
                    ragEngine.indexTextDocument(file.nameWithoutExtension, file.absolutePath, country, pages)
                    indexedPagesCount += pages.size
                }
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    statusMessage = "تمت فهرسة ${files.size} ملف حقيقي ($indexedPagesCount صفحة) في المكتبة المحلية"
                )
            }
        }
    }

    fun scheduleRealHearing(caseId: Long, caseNum: String, client: String, dateMillis: Long, time: String, lawyer: String, reminderTime: String, courtName: String, judicialCircuit: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val parsedReminderTime = try {
                java.time.LocalTime.parse(reminderTime.trim())
            } catch (_: Exception) {
                _uiState.update { it.copy(statusMessage = "وقت التنبيه غير صحيح؛ استخدم صيغة HH:mm مثل 17:00") }
                return@launch
            }
            val hearingLocalDate = java.time.Instant.ofEpochMilli(dateMillis)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
            val reminderAtMillis = java.time.LocalDateTime.of(hearingLocalDate, parsedReminderTime)
                .atZone(java.time.ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()

            val hId = db.hearingDao().insertHearing(
                HearingEntity(
                    caseId = caseId,
                    hearingDate = dateMillis,
                    hearingTime = time,
                    courtDecision = null,
                    decisionCategory = "قادمة",
                    nextHearingDate = null,
                    attendingLawyer = lawyer,
                    courtName = courtName.trim(),
                    judicialCircuit = judicialCircuit.trim(),
                    reminderAt = reminderAtMillis,
                    notes = null
                )
            )
            alarmScheduler.scheduleAlert(hId, reminderAtMillis)
            refreshDashboardData()
            _uiState.update { it.copy(statusMessage = "تمت جدولة الجلسة وتفعيل التنبيه في الوقت المحدد") }
        }
    }

    fun attachDocumentToHearing(hearingId: Long, caseId: Long, uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val case = db.caseDao().getCaseById(caseId)
                    ?: throw IllegalArgumentException("القضية المرتبطة بالمرفق غير موجودة.")
                var displayName = "مرفق الجلسة"
                getApplication<Application>().contentResolver.query(
                    uri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) displayName = cursor.getString(index) ?: displayName
                    }
                }
                val extension = displayName.substringAfterLast('.', "bin").lowercase(Locale.ROOT)
                db.documentDao().insertDocument(
                    DocumentEntity(
                        caseId = caseId,
                        clientId = case.clientId,
                        title = displayName,
                        filePath = uri.toString(),
                        fileExtension = extension,
                        docCategory = "مرفق جلسة",
                        extractedText = "",
                        tags = "hearing:$hearingId",
                        hearingId = hearingId
                    )
                )
                _uiState.update { it.copy(statusMessage = "تم ربط المرفق بالجلسة بنجاح") }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusMessage = e.message ?: "تعذّر حفظ مرفق الجلسة") }
            }
        }
    }

    fun updateRealHearingMinutes(hearingId: Long, decision: String, category: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val details = db.hearingDao().getHearingWithCaseAndClient(hearingId) ?: return@launch
            db.hearingDao().insertHearing(
                details.hearing.copy(
                    courtDecision = decision,
                    decisionCategory = category,
                    isMinutesUpdated = true
                )
            )
            refreshDashboardData()
            _uiState.update { it.copy(statusMessage = "تم تحديث محضر الجلسة وإيقاف التنبيه المتكرر") }
        }
    }

    fun createAndSaveCase(number: String, yearStr: String, client: String, court: String, judge: String, subject: String, opponentsInfo: String) {
        viewModelScope.launch {
            val yr = yearStr.toIntOrNull() ?: 2026
            repository.saveNewCaseWithClient(number, yr, client, court, judge, subject, opponentsInfo)
            _uiState.update { it.copy(statusMessage = "تم حفظ القضية $number/$yr في قاعدة البيانات بنجاح") }
        }
    }

    fun addFinancialVoucher(isReceipt: Boolean, amount: Double, desc: String, receiptNo: String) {
        viewModelScope.launch {
            repository.saveFinancialTransaction(isReceipt, amount, desc, receiptNo)
            _uiState.update { it.copy(statusMessage = "تم حفظ السند المالي رقم #$receiptNo بنجاح") }
        }
    }

    fun refreshDashboardData() {
        viewModelScope.launch {
            val pendingList = repository.getPendingHearingsForDashboard()
            val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale("ar"))
            val uiHearings = pendingList.map { item ->
                val isOverdue = System.currentTimeMillis() > item.hearing.hearingDate
                UpcomingHearingUiModel(
                    hearingId = item.hearing.hearingId,
                    caseNumber = item.caseNumber,
                    clientName = item.clientName,
                    courtName = item.hearing.courtName?.takeIf { it.isNotBlank() } ?: item.caseCourt,
                    dateAndTime = "${dateFormat.format(Date(item.hearing.hearingDate))} • ${item.hearing.hearingTime}",
                    isOverdueMinutes = isOverdue
                )
            }
            _uiState.update {
                it.copy(
                    overdueAlertsCount = uiHearings.count { h -> h.isOverdueMinutes },
                    hearingsList = uiHearings
                )
            }
        }
    }

    fun generateLegalDocument(caseId: Long?, country: String, jurisdiction: String, docType: String, prompt: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, statusMessage = "جاري التحليل والصياغة عبر الذكاء الاصطناعي...") }
            val (draft, sources) = realAssistant.generateGroundedDraft(caseId, country, jurisdiction, docType, prompt, _uiState.value.activeAiProvider)
            val refs = sources.map { "${it.sourceTitle} - مادة (${it.articleNumber ?: "عام"})" }
            _uiState.update { it.copy(isLoading = false, currentDraftText = draft, citedReferences = refs, statusMessage = "اكتملت الصياغة") }
        }
    }

    fun handleToolbarAction(actionId: String) {
        if (actionId == "REFRESH") refreshDashboardData()
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}

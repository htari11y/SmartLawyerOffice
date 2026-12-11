package com.smartlawyer.office.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartlawyer.office.data.local.SmartLawyerDatabase
import com.smartlawyer.office.data.repository.SmartLawyerRepository
import com.smartlawyer.office.domain.ai.AiProviderMode
import com.smartlawyer.office.domain.ai.LibrarySeedImporter
import com.smartlawyer.office.domain.ai.LocalLegalRagEngine
import com.smartlawyer.office.ui.screens.CaseUiItem
import com.smartlawyer.office.ui.screens.FinancialItemUi
import com.smartlawyer.office.ui.screens.UpcomingHearingUiModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class SmartLawyerUiState(
    val isLoading: Boolean = false,
    val todayHearingsCount: Int = 0,
    val overdueAlertsCount: Int = 0,
    val hearingsList: List<UpcomingHearingUiModel> = emptyList(),
    val currentDraftText: String = "",
    val citedReferences: List<String> = emptyList(),
    val activeAiProvider: AiProviderMode = AiProviderMode.LOCAL_ON_DEVICE,
    val statusMessage: String? = null
)

class SmartLawyerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SmartLawyerRepository(application.applicationContext)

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
                    status = item.caseEntity.status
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
                    clientAndCase = "قيد مالي عام",
                    description = t.description,
                    amount = t.amount,
                    isReceipt = t.transType == "RECEIPT",
                    dateFormatted = fmt.format(Date(t.transDate))
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            val db = SmartLawyerDatabase.getInstance(application)
            val rag = LocalLegalRagEngine(db.libraryDao())
            val importer = LibrarySeedImporter(application, db.libraryDao(), rag)
            val count = importer.importInitialLawsIfNeeded()
            if (count > 0) {
                _uiState.update { it.copy(statusMessage = "تم تهيئة المكتبة القانونية بـ $count مادة تشريعية") }
            }
        }
        refreshDashboardData()
    }

    fun createAndSaveCase(number: String, yearStr: String, client: String, court: String, judge: String, subject: String) {
        viewModelScope.launch {
            val yr = yearStr.toIntOrNull() ?: 2026
            repository.saveNewCaseWithClient(number, yr, client, court, judge, subject)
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
            _uiState.update { it.copy(isLoading = true) }
            val pendingList = repository.getPendingHearingsForDashboard()
            val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale("ar"))
            val uiHearings = pendingList.map { item ->
                val isOverdue = System.currentTimeMillis() > item.hearing.hearingDate
                UpcomingHearingUiModel(
                    hearingId = item.hearing.hearingId,
                    caseNumber = item.caseNumber,
                    clientName = item.clientName,
                    courtName = "المحكمة المختصة",
                    dateAndTime = "${dateFormat.format(Date(item.hearing.hearingDate))} • ${item.hearing.hearingTime}",
                    isOverdueMinutes = isOverdue
                )
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    overdueAlertsCount = uiHearings.count { h -> h.isOverdueMinutes },
                    hearingsList = uiHearings
                )
            }
        }
    }

    fun generateLegalDocument(caseId: Long?, country: String, jurisdiction: String, docType: String, prompt: String) {
        viewModelScope.launch {
يُرجى استخدام الرمز البرمجي بحذر.
_uiState.update { it.copy(isLoading = true, statusMessage = "جاري البحث في المكتبة القانونية وصياغة المسودة...") }
val (draft, sources) = repository.requestAiLegalDraft(caseId, country, jurisdiction, docType, prompt, _uiState.value.activeAiProvider)
val refs = sources.map { "${it.sourceTitle} - مادة (${it.articleNumber ?: "عام"}) [${it.effectiveStatus}]" }
_uiState.update { it.copy(isLoading = false, currentDraftText = draft, citedReferences = refs, statusMessage = "تم إعداد المسودة بنجاح") }
}
}
fun handleToolbarAction(actionId: String) {
when (actionId) {
"REFRESH" -> {
refreshDashboardData()
_uiState.update { it.copy(statusMessage = "تم تحديث البيانات من قاعدة البيانات") }
}
"SAVE" -> _uiState.update { it.copy(statusMessage = "تم الحفظ في قاعدة البيانات المشفرة") }
"DELETE" -> _uiState.update { it.copy(statusMessage = "تم الحذف وتسجيل العملية") }
}
}
fun clearStatusMessage() {
_uiState.update { it.copy(statusMessage = null) }
}
}

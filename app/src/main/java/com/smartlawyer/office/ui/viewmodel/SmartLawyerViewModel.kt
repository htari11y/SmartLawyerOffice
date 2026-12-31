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
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import com.smartlawyer.office.data.local.ClientEntity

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

data class OfficialLetterhead(
    val rightText: String = "",
    val bismillah: String = "بسم الله الرحمن الرحيم",
    val logoIconIndex: Int = 0,
    val hijriDate: String = "",
    val attachments: String = "",
    val autoSerial: String = "",
    val autoGregorianDate: String = "",
    val addressLine: String = ""
)

class SmartLawyerViewModel(application: Application) : AndroidViewModel(application) {
    private val db = SmartLawyerDatabase.getInstance(application)
    private val repository = SmartLawyerRepository(application.applicationContext)
    val clientOps get() = repository.clientOps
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
                    clientCapacity = item.caseEntity.clientCapacity,
                    subject = item.caseEntity.subject,
                    courtName = item.caseEntity.courtOrProsecution,
                    judgeName = item.caseEntity.judgeName ?: "غير محدد",
                    stage = item.caseEntity.litigationStage,
                    status = item.caseEntity.status,
                    opponentsInfo = item.caseEntity.opponentsInfo
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val liveClientsList: StateFlow<List<ClientEntity>> = db.clientDao().observeClients(includeArchived = false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveHearingsList: StateFlow<List<UpcomingHearingUiModel>> = db.hearingDao().observeAllHearings()
        .map { rows ->
            val fmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
            rows.map { row ->
                val h = row.hearing
                UpcomingHearingUiModel(
                    hearingId = h.hearingId,
                    caseNumber = row.caseNumber,
                    clientName = row.clientName,
                    clientCapacity = row.clientCapacity,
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
                    notes = h.notes.orEmpty(),
                    attachmentCount = row.attachmentCount
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveFinancialsList: StateFlow<List<FinancialItemUi>> = combine(
        repository.observeAllFinancials(), repository.observeAllCases()
    ) { list, cases ->
        val map = cases.associateBy { it.caseEntity.caseId }
        val fmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
        list.map { t ->
            val c = map[t.caseId]
            val inYer = if (t.amountInYer > 0.0) t.amountInYer else t.amount * t.exchangeRate
            FinancialItemUi(
                transId = t.transId, receiptNumber = t.receiptNumber,
                clientAndCase = if (c != null) "قضية ${c.caseEntity.caseNumber} • ${c.clientName}" else "قيد مالي عام",
                description = t.description, amount = t.amount,
                isReceipt = t.transType != "EXPENSE", dateFormatted = fmt.format(Date(t.transDate)),
                caseId = t.caseId, accountNumber = if (c != null) "${c.caseEntity.caseNumber}/${c.caseEntity.registrationYear}" else "000", clientName = c?.clientName ?: "حساب مالي عام", transDateMillis = t.transDate, currencyCode = t.currencyCode, exchangeRate = t.exchangeRate,
                amountInYer = inYer, voucherCategory = t.voucherCategory
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveCaseFeeSummaries: StateFlow<List<com.smartlawyer.office.ui.screens.CaseFeeSummaryUi>> = combine(
        repository.observeAllCases(), repository.observeAllFinancials()
    ) { cases, txs ->
        cases.map { c ->
            val cid = c.caseEntity.caseId
            val caseTxs = txs.filter { it.caseId == cid }
            val receiptsYer = caseTxs.filter { it.transType != "EXPENSE" }.sumOf { if (it.amountInYer > 0.0) it.amountInYer else it.amount * it.exchangeRate }
            val expensesYer = caseTxs.filter { it.transType == "EXPENSE" }.sumOf { if (it.amountInYer > 0.0) it.amountInYer else it.amount * it.exchangeRate }
            val totalRec = c.caseEntity.advancePayment + receiptsYer
            com.smartlawyer.office.ui.screens.CaseFeeSummaryUi(
                caseId = cid, caseNumber = c.caseEntity.caseNumber, year = c.caseEntity.registrationYear,
                clientName = c.clientName, courtName = c.caseEntity.courtOrProsecution,
                agreedFees = c.caseEntity.agreedFees, advancePayment = c.caseEntity.advancePayment,
                totalCollected = totalRec, totalExpenses = expensesYer,
                remainingBalance = (c.caseEntity.agreedFees - totalRec).coerceAtLeast(0.0)
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalAgreedFees: StateFlow<Double> = repository.observeAllCases()
        .map { it.sumOf { c -> c.caseEntity.agreedFees } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    private val _archiveSearch = MutableStateFlow("")
    fun setArchiveSearchQuery(q: String) { _archiveSearch.value = q.trim() }

    val liveDocumentsList: StateFlow<List<ArchivedDocUiItem>> = _archiveSearch
        .flatMapLatest { q -> if (q.isBlank()) repository.observeAllDocuments() else repository.searchDocuments(q) }
        .map { docs ->
            docs.map { d ->
                ArchivedDocUiItem(
                    docId = d.docId, title = d.title, category = d.docCategory,
                    caseOrClientInfo = when { d.hearingId != null -> "جلسة #${d.hearingId}"; d.caseId != null -> "قضية #${d.caseId}"; else -> "أرشيف عام" },
                    extension = d.fileExtension, version = d.version
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        fun registerArchivedUri(uri: android.net.Uri, defaultTitle: String, category: String) {
        viewModelScope.launch(Dispatchers.IO) {
            var name = defaultTitle
            getApplication<Application>().contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) { val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (i >= 0) name = c.getString(i) ?: name }
            }
            val ext = name.substringAfterLast('.', "pdf").lowercase(Locale.ROOT)
            db.documentDao().insertDocument(DocumentEntity(caseId = null, clientId = null, title = name, filePath = uri.toString(), fileExtension = ext, docCategory = category, extractedText = "", tags = category))
            _uiState.update { it.copy(statusMessage = "تم حفظ الملف في الأرشيف: $name") }
        }
    }

    suspend fun getDocumentById(docId: Long): DocumentEntity? = withContext(Dispatchers.IO) {
        db.documentDao().getDocumentsByIds(listOf(docId)).firstOrNull()
    }

    init {
        refreshDashboardData()
    }

    private val yemenIndexer = YemenLawsIndexer(application.applicationContext, db.libraryDao())

    fun indexRealLocalLibraryFolder(folderPath: String, country: String = "الجمهورية اليمنية") {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true, statusMessage = "جاري فهرسة القوانين واللوائح والمجلدات الفرعية...") }
            val targetDir = if (folderPath.isBlank()) yemenIndexer.defaultYemenLawsDir() else File(folderPath)
            val summary = yemenIndexer.indexFolderRecursive(targetDir) { progress ->
                _uiState.update { it.copy(statusMessage = progress) }
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    statusMessage = "تمت فهرسة ${summary.filesCount} قانون/لائحة (${summary.articlesCount} مادة/فقرة) في المساعد الذكي"
                )
            }
        }
    }

    fun scheduleRealHearing(caseId: Long, caseNum: String, client: String, dateMillis: Long, time: String, lawyer: String, reminderAtMillis: Long, courtName: String, judicialCircuit: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (reminderAtMillis <= 0L) {
                _uiState.update { it.copy(statusMessage = "حدد تاريخ ووقت التنبيه بصورة صحيحة.") }
                return@launch
            }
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
            db.hearingDao().updateHearing(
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

    fun observeCaseDocuments(caseId: Long): Flow<List<ArchivedDocUiItem>> =
        repository.observeDocumentsForCase(caseId).map { docs ->
            docs.map { d ->
                ArchivedDocUiItem(
                    docId = d.docId,
                    title = d.title,
                    category = d.docCategory,
                    caseOrClientInfo = "قضية #$caseId",
                    extension = d.fileExtension,
                    version = d.version
                )
            }
        }

    fun observeCaseTransactions(caseId: Long): Flow<List<FinancialItemUi>> =
        repository.observeTransactionsForCase(caseId).map { list ->
            val fmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
            list.map { t ->
                FinancialItemUi(
                    transId = t.transId,
                    receiptNumber = t.receiptNumber,
                    clientAndCase = "قضية #$caseId",
                    description = t.description,
                    amount = t.amount,
                    isReceipt = t.transType == "RECEIPT",
                    dateFormatted = fmt.format(Date(t.transDate))
                )
            }
        }

    fun updateCaseOpponents(caseId: Long, opponents: String) {
        viewModelScope.launch {
            repository.updateCaseOpponents(caseId, opponents)
            _uiState.update { it.copy(statusMessage = "تم تحديث بيانات الخصوم بنجاح") }
        }
    }

    fun editExistingCase(id: Long, num: String, yrStr: String, cl: String, cap: String, crt: String, jdg: String, subj: String, opp: String) {
        viewModelScope.launch { repository.updateFullCase(id, num, yrStr.toIntOrNull() ?: 2026, cl, cap, crt, jdg, subj, opp); _uiState.update { it.copy(statusMessage = "تم تعديل بيانات القضية بنجاح") } }
    }
    fun deleteCase(id: Long) { viewModelScope.launch { repository.deleteCase(id); _uiState.update { it.copy(statusMessage = "تم حذف القضية") } } }
    fun deleteHearing(id: Long) { viewModelScope.launch { repository.deleteHearing(id); refreshDashboardData(); _uiState.update { it.copy(statusMessage = "تم حذف الجلسة") } } }
    fun createAndSaveCase(number: String, yearStr: String, client: String, court: String, judge: String, subject: String, opponentsInfo: String, clientCapacity: String = "مدعي") {
        viewModelScope.launch {
            val yr = yearStr.toIntOrNull() ?: 2026
            repository.saveNewCaseWithClient(number, yr, client, court, judge, subject, opponentsInfo, 0.0, clientCapacity)
            _uiState.update { it.copy(statusMessage = "تم حفظ القضية $number/$yr في قاعدة البيانات بنجاح") }
        }
    }

    suspend fun getNextVoucherNumber(cat: String, cid: Long): String = repository.getNextVoucherNumber(cat, cid)

    fun addFinancialVoucher(
        isReceipt: Boolean, amount: Double, desc: String, receiptNo: String, caseId: Long = 0L,
        currencyCode: String = "YER", exchangeRate: Double = 1.0, voucherCategory: String = if (isReceipt) "RECEIPT" else "EXPENSE"
    ) {
        viewModelScope.launch {
            val clientId = if (caseId > 0L) db.caseDao().getCaseById(caseId)?.clientId ?: 0L else 0L
            repository.saveFinancialTransaction(isReceipt, amount, desc, receiptNo, caseId, clientId, currencyCode, exchangeRate, voucherCategory)
            _uiState.update { it.copy(statusMessage = "تم حفظ السند المالي رقم #$receiptNo بنجاح") }
        }
    }
    fun updateFinancialVoucher(transId: Long, isReceipt: Boolean, amount: Double, desc: String, receiptNo: String, caseId: Long, currencyCode: String, exchangeRate: Double, voucherCategory: String) {
        viewModelScope.launch {
            repository.updateFinancialTransaction(transId, isReceipt, amount, desc, receiptNo, caseId, currencyCode, exchangeRate, voucherCategory)
            _uiState.update { it.copy(statusMessage = "تم تعديل السند رقم #$receiptNo") }
        }
    }
    fun deleteFinancialVoucher(transId: Long) {
        viewModelScope.launch {
            repository.deleteFinancialTransaction(transId)
            _uiState.update { it.copy(statusMessage = "تم حذف السند المالي") }
        }
    }
    fun updateCaseFeesAndAdvance(caseId: Long, agreedFees: Double, advancePayment: Double) {
        viewModelScope.launch {
            repository.updateCaseFees(caseId, agreedFees, advancePayment)
            _uiState.update { it.copy(statusMessage = "تم تحديث أتعاب القضية") }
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
                    todayHearingsCount = if (java.time.LocalTime.now().isBefore(java.time.LocalTime.of(14, 0))) {
                        val td = java.time.LocalDate.now()
                        db.hearingDao().getAllHearingsForPrint(null).count { r ->
                            val hd = java.time.Instant.ofEpochMilli(r.hearing.hearingDate).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                            val nd = r.hearing.nextHearingDate?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
                            (nd == td) || (hd == td && r.hearing.previousHearingId == null)
                        }
                    } else 0,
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

    suspend fun buildCasesPrintText(caseId: Long? = null, caseIds: List<Long> = emptyList()): String = withContext(Dispatchers.IO) {
    val allCases = db.caseDao().getAllCasesWithClientsForPrint(
            if (caseIds.isEmpty()) caseId else null
        )
        val cases = when {
            caseIds.isNotEmpty() -> allCases.filter { it.caseEntity.caseId in caseIds }
            caseId != null -> allCases.filter { it.caseEntity.caseId == caseId }
            else -> allCases
        }
    if (cases.isEmpty()) return@withContext "لا توجد قضايا مسجلة."

    val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale("ar"))

    buildString {
        for ((caseIndex, row) in cases.withIndex()) {
            if (caseIndex > 0) {
                appendLine()
                appendLine("════════════════════════════════")
                appendLine()
            }

            val c = row.caseEntity
            val hearings = db.hearingDao().getAllHearingsForPrint(c.caseId)

            appendLine("القضية رقم: ${c.caseNumber}/${c.registrationYear}")
            appendLine("الموكل: ${row.clientName}")
            appendLine("الخصم: ${c.opponentsInfo}")
            appendLine("المحكمة: ${c.courtOrProsecution}")
            appendLine("القاضي: ${c.judgeName.orEmpty()}")
            appendLine("نوع القضية: ${c.caseType}")
            appendLine("الموضوع: ${c.subject}")
            appendLine("المرحلة: ${c.litigationStage}")
            appendLine("الحالة: ${c.status}")
            appendLine("الأتعاب المتفق عليها: ${c.agreedFees}")
            appendLine("سجل الجلسات:")

            if (hearings.isEmpty()) {
                appendLine("لا توجد جلسات مسجلة لهذه القضية.")
            }

            hearings.forEachIndexed { index, hrow ->
                val h = hrow.hearing
                appendLine("${index + 1}) ${dateFormat.format(Date(h.hearingDate))} • ${h.hearingTime} — ${h.decisionCategory}")
                appendLine("   المحكمة: ${h.courtName ?: hrow.caseCourt} | اسم القاضي: ${h.judicialCircuit.orEmpty()}")
                appendLine("   الموعد القادم: ${h.nextHearingDate?.let { dateFormat.format(Date(it)) } ?: "—"}")
                appendLine("   التنبيه: ${h.reminderAt?.let { dateFormat.format(Date(it)) + " " + SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(it)) } ?: "—"}")
                appendLine("   القرار: ${h.courtDecision.orEmpty()}")
                appendLine("   المحضر: ${h.minutes.orEmpty()}")
                appendLine("   الملاحظات: ${h.notes.orEmpty()}")
            }
        }
    }
}

suspend fun buildHearingsPrintText(caseId: Long? = null, hearingIds: List<Long> = emptyList()): String = withContext(Dispatchers.IO) {
        val allRows = db.hearingDao().getAllHearingsForPrint(
            if (hearingIds.isEmpty()) caseId else null
        )
        val byId = allRows.associateBy { it.hearing.hearingId }
        val lastDecisionByCase = allRows.filter { !it.hearing.courtDecision.isNullOrBlank() }.sortedWith(compareBy({ it.hearing.hearingDate }, { it.hearing.hearingId })).associate { it.hearing.caseId to it.hearing.courtDecision!!.trim() }
        val effectiveNextMillis: (com.smartlawyer.office.data.local.HearingWithCaseAndClient) -> Long? = { r ->
            r.hearing.nextHearingDate
                ?: if (r.hearing.decisionCategory in listOf("قادمة", "مجدولة")) r.hearing.hearingDate else null
        }
        val startOfTodayMillis = java.time.LocalDate.now()
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val sortedRows = allRows.sortedWith(
            compareBy<com.smartlawyer.office.data.local.HearingWithCaseAndClient> { effectiveNextMillis(it) ?: Long.MAX_VALUE }
                .thenBy { it.hearing.hearingDate }
        )
        val baseRows = when {
            hearingIds.isNotEmpty() -> sortedRows.filter { it.hearing.hearingId in hearingIds }
            caseId != null -> sortedRows.filter { it.hearing.caseId == caseId }
            else -> sortedRows
        }
        val upcomingOnly = false
        val rows = if (upcomingOnly && hearingIds.isEmpty()) {
            baseRows.filter { r ->
                val nextMs = effectiveNextMillis(r)
                r.hearing.decisionCategory in listOf("قادمة", "مجدولة") &&
                    nextMs != null &&
                    nextMs >= startOfTodayMillis
            }
        } else {
            baseRows
        }
        if (rows.isEmpty()) return@withContext "لا توجد جلسات مسجلة للطباعة."
        val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale("ar"))
        rows.joinToString("\n\n──────────────────────────────\n\n") { row ->
            val h = row.hearing
            buildString {
                appendLine("القضية: ${row.caseNumber}/${row.registrationYear} | الموكل: ${row.clientName}")
                appendLine("الخصم: ${row.opponentsInfo}")
                appendLine("المحكمة: ${h.courtName ?: row.caseCourt} | اسم القاضي: ${h.judicialCircuit.orEmpty()}")
                appendLine("تاريخ الجلسة: ${dateFormat.format(Date(h.hearingDate))} • ${h.hearingTime}")
                appendLine("الحالة: ${h.decisionCategory}")
                appendLine("الموعد القادم: ${h.nextHearingDate?.let { dateFormat.format(Date(it)) } ?: "—"}")
                appendLine("التنبيه: ${h.reminderAt?.let { dateFormat.format(Date(it)) + " " + SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(it)) } ?: "—"}")
                appendLine("قرار المحكمة: ${h.courtDecision.orEmpty()}")
                appendLine("محضر الجلسة: ${h.minutes.orEmpty()}")
                appendLine("الملاحظات: ${h.notes.orEmpty()}")
                appendLine("سبب التأجيل: ${h.postponementReason.orEmpty()}")
            }
        }
    }

    /**
     * يبني جدول القضايا (عناوين + صفوف) للطباعة.
     * @param caseIds قائمة معرّفات القضايا المحددة (فارغة = الكل)
     */
    suspend fun buildCasesPrintTable(
        caseId: Long? = null,
        caseIds: List<Long> = emptyList(),
        selectedColumns: Collection<String>? = null
    ): Pair<List<String>, List<List<String>>> = withContext(Dispatchers.IO) {
        val allCases = db.caseDao().getAllCasesWithClientsForPrint(
            if (caseIds.isEmpty()) caseId else null
        )
        val cases = when {
            caseIds.isNotEmpty() -> allCases.filter { it.caseEntity.caseId in caseIds }
            caseId != null -> allCases.filter { it.caseEntity.caseId == caseId }
            else -> allCases
        }
        if (cases.isEmpty()) return@withContext (emptyList<String>() to emptyList<List<String>>())

        val allCols: List<Triple<String, String, (Int, com.smartlawyer.office.data.local.CaseWithClientInfo) -> String>> = listOf(
            Triple("number", "#") { idx, _ -> (idx + 1).toString() },
            Triple("caseNumber", "رقم القضية") { _, row -> row.caseEntity.caseNumber },
            Triple("year", "السنة") { _, row -> row.caseEntity.registrationYear.toString() },
            Triple("client", "الموكل") { _, row -> row.clientName },
            Triple("court", "المحكمة") { _, row -> row.caseEntity.courtOrProsecution },
            Triple("judge", "القاضي") { _, row -> row.caseEntity.judgeName.orEmpty() },
            Triple("subject", "الموضوع") { _, row -> row.caseEntity.subject },
            Triple("opponents", "الخصوم") { _, row -> row.caseEntity.opponentsInfo },
            Triple("status", "الحالة") { _, row -> row.caseEntity.status },
            Triple("stage", "المرحلة") { _, row -> row.caseEntity.litigationStage }
        )
        val activeCols = if (selectedColumns == null) allCols
            else allCols.filter { it.first in selectedColumns }
        val headers = activeCols.map { it.second }
        val rows = cases.mapIndexed { idx, row ->
            activeCols.map { it.third(idx, row) }
        }
        headers to rows
    }

    /**
     * يبني جدول الجلسات (عناوين + صفوف) للطباعة.
     * يشمل: التاريخ، الوقت، القضية، الموكل، المحكمة، الحالة، قرار المحكمة، الملاحظات، الموعد القادم، سبب التأجيل.
     */
    suspend fun buildHearingsPrintTable(
        caseId: Long? = null,
        hearingIds: List<Long> = emptyList(),
        selectedColumns: Collection<String>? = null,
        upcomingOnly: Boolean = false
    ): Pair<List<String>, List<List<String>>> = withContext(Dispatchers.IO) {
        val allRows = db.hearingDao().getAllHearingsForPrint(
            if (hearingIds.isEmpty()) caseId else null
        )
        val byId = allRows.associateBy { it.hearing.hearingId }
        val lastDecisionByCase = allRows.filter { !it.hearing.courtDecision.isNullOrBlank() }.sortedWith(compareBy({ it.hearing.hearingDate }, { it.hearing.hearingId })).associate { it.hearing.caseId to it.hearing.courtDecision!!.trim() }
        val startOfTodayMs = java.time.LocalDate.now()
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val effNextMs: (com.smartlawyer.office.data.local.HearingWithCaseAndClient) -> Long? = { r ->
            r.hearing.nextHearingDate
                ?: if (r.hearing.decisionCategory in listOf("قادمة", "مجدولة") && r.hearing.previousHearingId == null) r.hearing.hearingDate else null
        }
        val sortedRows = allRows.sortedWith(
            compareBy<com.smartlawyer.office.data.local.HearingWithCaseAndClient> { effNextMs(it) ?: Long.MAX_VALUE }
                .thenBy { it.hearing.hearingDate }
        )
        val baseRows = when {
            hearingIds.isNotEmpty() -> sortedRows.filter { it.hearing.hearingId in hearingIds }
            caseId != null -> sortedRows.filter { it.hearing.caseId == caseId }
            else -> sortedRows
        }
        val rows = if (upcomingOnly && hearingIds.isEmpty()) {
            baseRows.filter { r ->
                val nMs = effNextMs(r)
                val isChildPlaceholder = r.hearing.decisionCategory in listOf("قادمة", "مجدولة") && r.hearing.previousHearingId != null
                !isChildPlaceholder && nMs != null && nMs >= startOfTodayMs
            }
        } else {
            baseRows
        }
        if (rows.isEmpty()) return@withContext (emptyList<String>() to emptyList<List<String>>())

        val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale("ar"))
        val allCols: List<Triple<String, String, (Int, com.smartlawyer.office.data.local.HearingWithCaseAndClient) -> String>> = listOf(
            Triple("number", "#") { idx, _ -> (idx + 1).toString() },
            Triple("case", "رقم القضية") { _, r -> "${r.caseNumber}/${r.registrationYear}" },
            Triple("client", "اسم الموكل") { _, r -> r.clientName },
            Triple("capacity", "صفته") { _, r -> r.clientCapacity },
            Triple("opponent", "اسم الخصم") { _, r -> r.opponentsInfo },
            Triple("court", "المحكمة") { _, r -> r.hearing.courtName ?: r.caseCourt },
            Triple("judge", "اسم القاضي") { _, r -> r.hearing.judicialCircuit.orEmpty() },
            Triple("date", "تاريخ الجلسة") { _, r -> val prev = r.hearing.previousHearingId?.let { byId[it] }; dateFmt.format(Date(prev?.hearing?.hearingDate ?: r.hearing.hearingDate)) },
            Triple("status", "حالة الجلسة") { _, r -> val prev = r.hearing.previousHearingId?.let { byId[it] }; prev?.hearing?.decisionCategory?.takeIf { it.isNotBlank() } ?: r.hearing.decisionCategory },
            Triple("decision", "قرار المحكمة") { _, r -> r.hearing.courtDecision?.trim()?.takeIf { it.isNotEmpty() } ?: r.hearing.previousHearingId?.let { byId[it]?.hearing?.courtDecision?.trim() }?.takeIf { it.isNotEmpty() } ?: lastDecisionByCase[r.hearing.caseId] ?: r.hearing.notes?.trim().orEmpty() },
            Triple("minutes", "محضر الجلسة") { _, r -> r.hearing.minutes.orEmpty() },
            Triple("next", "الموعد القادم") { _, r -> (r.hearing.nextHearingDate ?: if (r.hearing.decisionCategory in listOf("قادمة", "مجدولة")) r.hearing.hearingDate else null)?.let { dateFmt.format(Date(it)) } ?: "—" },
            Triple("time", "الوقت") { _, r -> r.hearing.hearingTime },
            Triple("lawyer", "المحامي الحاضر") { _, r -> r.hearing.attendingLawyer.orEmpty() },
            Triple("notes", "الملاحظات") { _, r -> r.hearing.notes.orEmpty() }
        )
        val colMap = allCols.associateBy { it.first }
        val activeCols = if (selectedColumns == null) allCols else selectedColumns.mapNotNull { colMap[it] }
        val headers = activeCols.map { it.second }
        val data = rows.mapIndexed { idx, r ->
            activeCols.map { it.third(idx, r) }
        }
        headers to data
    }

    fun getOfficeName(): String = getApplication<Application>()
        .getSharedPreferences("smart_lawyer_prefs", android.content.Context.MODE_PRIVATE)
        .getString("office_header_name", "مكتب المحامي ؛ محمد يوسف الهتاري") ?: "مكتب المحامي ؛ محمد يوسف الهتاري"

    fun saveOfficeName(name: String) {
        val clean = name.trim().ifEmpty { "مكتب المحامي ؛ محمد يوسف الهتاري" }
        getApplication<Application>().getSharedPreferences("smart_lawyer_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("office_header_name", clean).apply()
        _uiState.update { it.copy(statusMessage = "تم حفظ اسم المكتب: $clean") }
    }

    fun getOfficialLetterhead(category: String = "HEARINGS", incrementSerial: Boolean = false): OfficialLetterhead {
        val prefs = getApplication<Application>().getSharedPreferences("smart_lawyer_prefs", android.content.Context.MODE_PRIVATE)
        val now = java.time.LocalDate.now()
        val yr = now.year
        val savedYr = prefs.getInt("lh_serial_year_$category", yr)
        var seq = if (savedYr == yr) prefs.getInt("lh_serial_seq_$category", 0) else 0
        if (incrementSerial) {
            seq += 1
            prefs.edit().putInt("lh_serial_year_$category", yr).putInt("lh_serial_seq_$category", seq).apply()
        }
        val nextNum = if (incrementSerial) seq else (seq + 1)
        val serialStr = "(%02d - %d)".format(java.util.Locale.ENGLISH, nextNum, yr)
        val gregStr = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd", java.util.Locale.ENGLISH))
        val defaultHijri = runCatching {
            val h = java.time.chrono.HijrahDate.from(now)
            "%02d/%02d/%d هـ".format(java.util.Locale.ENGLISH, h.get(java.time.temporal.ChronoField.DAY_OF_MONTH), h.get(java.time.temporal.ChronoField.MONTH_OF_YEAR), h.get(java.time.temporal.ChronoField.YEAR))
        }.getOrDefault("")
        return OfficialLetterhead(
            rightText = prefs.getString("lh_right_text", "") ?: "",
            bismillah = prefs.getString("lh_bismillah", "بسم الله الرحمن الرحيم") ?: "بسم الله الرحمن الرحيم",
            logoIconIndex = prefs.getInt("lh_logo_idx", 0),
            hijriDate = prefs.getString("lh_hijri_date", defaultHijri) ?: defaultHijri,
            attachments = prefs.getString("lh_attachments", "") ?: "",
            autoSerial = serialStr,
            autoGregorianDate = gregStr,
            addressLine = prefs.getString("lh_address_line", "") ?: ""
        )
    }

    fun saveOfficialLetterhead(rightText: String, bismillah: String, logoIdx: Int, hijriDate: String, attachments: String, addressLine: String = "") {
        val prefs = getApplication<Application>().getSharedPreferences("smart_lawyer_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit()
            .putString("lh_right_text", rightText.trim())
            .putString("lh_bismillah", bismillah.trim().ifEmpty { "بسم الله الرحمن الرحيم" })
            .putInt("lh_logo_idx", logoIdx)
            .putString("lh_hijri_date", hijriDate.trim())
            .putString("lh_attachments", attachments.trim())
            .putString("lh_address_line", addressLine.trim())
            .apply()
        _uiState.update { it.copy(statusMessage = "تم حفظ بيانات ترويسة الطباعة الرسمية") }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    suspend fun buildDocumentsPrintText(docIds: List<Long>): String = withContext(Dispatchers.IO) {
        if (docIds.isEmpty()) return@withContext "لا توجد مستندات محددة للطباعة."
        val docs = db.documentDao().getDocumentsByIds(docIds)
        if (docs.isEmpty()) return@withContext "لم يُعثر على مستندات بالمعرّفات المحددة."
        val sb = StringBuilder()
        sb.appendLine("سجل المستندات المؤرشفة المحددة")
        sb.appendLine("عدد المستندات: ${docs.size}")
        sb.appendLine("=".repeat(40))
        docs.forEachIndexed { idx, d ->
            sb.appendLine("${idx + 1}. ${d.title}")
            sb.appendLine("   التصنيف: ${d.docCategory}")
            sb.appendLine("   القضية/الموكل: caseId=${d.caseId ?: "—"} | clientId=${d.clientId ?: "—"}")
            sb.appendLine("   الامتداد: ${d.fileExtension} | الإصدار: ${d.version}")
            sb.appendLine("   المسار: ${d.filePath}")
            sb.appendLine("-".repeat(40))
        }
        sb.toString()
    }

}

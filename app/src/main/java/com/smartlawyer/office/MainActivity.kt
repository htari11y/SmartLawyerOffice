package com.smartlawyer.office

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.smartlawyer.office.domain.documents.DocumentConverterAndPrinter
import com.smartlawyer.office.domain.documents.PrintPageConfig
import com.smartlawyer.office.domain.security.SecurityAndBackupManager
import com.smartlawyer.office.ui.screens.*
import com.smartlawyer.office.ui.theme.SmartLawyerTheme
import com.smartlawyer.office.ui.viewmodel.SmartLawyerViewModel
import kotlinx.coroutines.launch
import java.io.File
import com.smartlawyer.office.ui.components.PrintOptionsDialog
import com.smartlawyer.office.ui.components.PrintColumnOption
import com.smartlawyer.office.ui.components.PrintRowOption

class MainActivity : FragmentActivity() {
    private val viewModel: SmartLawyerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                9001
            )
        }

        val securityManager = SecurityAndBackupManager(this)
        val docPrinter = DocumentConverterAndPrinter(this)

        val scannerOptions = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(50)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF, GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        val documentScanner = GmsDocumentScanning.getClient(scannerOptions)

        setContent {
            SmartLawyerTheme {
                var isAuthenticated by remember { mutableStateOf(false) }
                var currentRoute by remember { mutableStateOf("DASHBOARD") }
                var selectedCaseNumberFilter by remember { mutableStateOf<String?>(null) }
                var selectedCaseIdForDetails by remember { mutableStateOf<Long?>(null) }
                var localLibraryPath by remember { mutableStateOf(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS).absolutePath) }

                var pendingPrint by remember { mutableStateOf<PendingPrintRequest?>(null) }

                val caseColumnOptions = remember {
                    listOf(
                        PrintColumnOption("number", "#"),
                        PrintColumnOption("caseNumber", "رقم القضية"),
                        PrintColumnOption("year", "السنة"),
                        PrintColumnOption("client", "الموكل"),
                        PrintColumnOption("court", "المحكمة"),
                        PrintColumnOption("judge", "القاضي"),
                        PrintColumnOption("subject", "الموضوع"),
                        PrintColumnOption("opponents", "الخصوم"),
                        PrintColumnOption("status", "الحالة"),
                        PrintColumnOption("stage", "المرحلة")
                    )
                }
                val hearingColumnOptions = remember {
                    listOf(
                        PrintColumnOption("number", "#"),
                        PrintColumnOption("case", "رقم القضية"),
                        PrintColumnOption("client", "اسم الموكل"),
                        PrintColumnOption("capacity", "صفته"),
                        PrintColumnOption("opponent", "اسم الخصم"),
                        PrintColumnOption("court", "المحكمة"),
                        PrintColumnOption("judge", "اسم القاضي"),
                        PrintColumnOption("date", "تاريخ الجلسة"),
                        PrintColumnOption("status", "حالة الجلسة"),
                        PrintColumnOption("decision", "قرار المحكمة"),
                        PrintColumnOption("minutes", "محضر الجلسة"),
                        PrintColumnOption("next", "الموعد القادم"),
                        PrintColumnOption("time", "الوقت"),
                        PrintColumnOption("lawyer", "المحامي الحاضر"),
                        PrintColumnOption("notes", "الملاحظات")
                    )
                }

                val uiState by viewModel.uiState.collectAsState()
                val liveCases by viewModel.liveCasesList.collectAsState()
                val liveClients by viewModel.liveClientsList.collectAsState()
                val liveHearings by viewModel.liveHearingsList.collectAsState()
                val liveFinancials by viewModel.liveFinancialsList.collectAsState()
                    val liveCaseFeeSummaries by viewModel.liveCaseFeeSummaries.collectAsState()
                val totalAgreedFees by viewModel.totalAgreedFees.collectAsState()
                val liveDocuments by viewModel.liveDocumentsList.collectAsState()

                val totalCollected = remember(liveFinancials) { liveFinancials.filter { it.isReceipt }.sumOf { it.amount } }
                val totalExpenses = remember(liveFinancials) { liveFinancials.filter { !it.isReceipt }.sumOf { it.amount } }

                val scannerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
                    if (result.resultCode == RESULT_OK) {
                        val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
                        val sp = getSharedPreferences("smart_lawyer_prefs", MODE_PRIVATE)
                        val customTreeStr = sp.getString("scan_save_tree_uri", null)
                        val saveAsImage = sp.getBoolean("scan_save_as_image", false)
                        val defaultDir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "SmartLawyer_Scans").apply { mkdirs() }

                        fun saveStreamToTarget(srcUri: android.net.Uri, fileName: String, mimeType: String): android.net.Uri {
                            if (!customTreeStr.isNullOrBlank()) {
                                val treeUri = android.net.Uri.parse(customTreeStr)
                                val parentDocUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(
                                    treeUri,
                                    android.provider.DocumentsContract.getTreeDocumentId(treeUri)
                                )
                                val createdUri = runCatching {
                                    android.provider.DocumentsContract.createDocument(contentResolver, parentDocUri, mimeType, fileName)
                                }.getOrNull()
                                if (createdUri != null) {
                                    contentResolver.openInputStream(srcUri)?.use { inp ->
                                        contentResolver.openOutputStream(createdUri)?.use { out -> inp.copyTo(out) }
                                    }
                                    return createdUri
                                }
                            }
                            val outFile = File(defaultDir, fileName)
                            contentResolver.openInputStream(srcUri)?.use { inp -> outFile.outputStream().use { out -> inp.copyTo(out) } }
                            return android.net.Uri.fromFile(outFile)
                        }

                        val pdfUri = scanResult?.pdf?.uri
                        val pages = scanResult?.pages.orEmpty()
                        if (!saveAsImage && pdfUri != null) {
                            val fname = "مستند_ممسوح_${System.currentTimeMillis()}.pdf"
                            val finalUri = saveStreamToTarget(pdfUri, fname, "application/pdf")
                            viewModel.registerArchivedUri(finalUri, fname, "مستند PDF عالي الدقة")
                            Toast.makeText(this@MainActivity, "تم حفظ PDF في مجلد الحفظ: $fname", Toast.LENGTH_LONG).show()
                        } else if (pages.isNotEmpty()) {
                            pages.forEachIndexed { idx, page ->
                                val fname = "صورة_ممسوحة_${System.currentTimeMillis()}_${idx + 1}.jpg"
                                val finalUri = saveStreamToTarget(page.imageUri, fname, "image/jpeg")
                                viewModel.registerArchivedUri(finalUri, fname, "صورة عالية الدقة")
                            }
                            Toast.makeText(this@MainActivity, "تم حفظ (${pages.size}) صورة عالية الدقة في مجلد الحفظ", Toast.LENGTH_LONG).show()
                        }
                    }
                }

                val mediaPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                    if (uri != null) {
                        viewModel.registerArchivedUri(uri, "ملف_وسائط_${System.currentTimeMillis()}", "وسائط مستوردة")
                    }
                }

                var pendingSlbUri by remember { mutableStateOf<android.net.Uri?>(null) }
                val globalImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) {
                        runCatching { contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        var dispName = ""
                        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) dispName = c.getString(0) ?: ""
                        }
                        if (dispName.endsWith(".slb", true) || uri.toString().endsWith(".slb", true)) {
                            pendingSlbUri = uri
                        } else {
                            viewModel.registerArchivedUri(uri, dispName.ifBlank { "مستورد_${System.currentTimeMillis()}" }, "ملف مستورد")
                        }
                    }
                }

                var previewDialogData by remember { mutableStateOf<Pair<String, String>?>(null) }

                fun buildScreenSummaryText(): Pair<String, String> = when (currentRoute) {
                    "CASE_DETAILS" -> {
                        val c = liveCases.firstOrNull { it.caseId == selectedCaseIdForDetails }
                        if (c != null) "ملف القضية ${c.caseNumber}/${c.year}" to "القضية: ${c.caseNumber}/${c.year}\nالموكل: ${c.clientName}\nالخصم: ${c.opponentsInfo}\nالمحكمة: ${c.courtName}\nالموضوع: ${c.subject}"
                        else "ملف القضية" to "لا توجد بيانات"
                    }
                    "CLIENTS" -> "سجل الموكلين (${liveClients.size})" to liveClients.joinToString("\n") { "#${it.serialNumber} • ${it.fullName} • ${it.phone}" }.ifBlank { "لا يوجد موكلون" }
                    "CASES" -> "سجل القضايا (${liveCases.size})" to liveCases.joinToString("\n") { "قضية ${it.caseNumber}/${it.year} • ${it.clientName}" }.ifBlank { "لا توجد قضايا" }
                    "HEARINGS" -> "جدول الجلسات (${liveHearings.size})" to liveHearings.joinToString("\n") { "${it.dateAndTime} • قضية ${it.caseNumber}" }.ifBlank { "لا توجد جلسات" }
                    "FINANCIALS" -> "الملخص المالي" to "الأتعاب: $totalAgreedFees ر.ي\nالمستلم: $totalCollected ر.ي\nالمصروفات: $totalExpenses ر.ي"
                    "AI_DRAFTER" -> "مسودة المساعد" to uiState.currentDraftText.ifBlank { "لا توجد مسودة" }
                    else -> "مكتب المحامي الذكي" to "القضايا: ${liveCases.size} | الجلسات: ${liveHearings.size} | غير محدثة: ${uiState.overdueAlertsCount}"
                }

                fun handleGlobalToolbar(action: String) {
                    when (action) {
                        "SAVE" -> { viewModel.refreshDashboardData(); Toast.makeText(this@MainActivity, "تم حفظ ومزامنة البيانات بنجاح", Toast.LENGTH_SHORT).show() }
                        "COPY", "CUT" -> {
                            val (t, b) = buildScreenSummaryText()
                            val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText(t, "$t\n$b"))
                            Toast.makeText(this@MainActivity, "تم نسخ البيانات إلى الحافظة", Toast.LENGTH_SHORT).show()
                        }
                        "PASTE" -> {
                            val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clipTxt = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                            Toast.makeText(this@MainActivity, if (clipTxt.isNotBlank()) "نص الحافظة: ${clipTxt.take(60)}" else "الحافظة فارغة", Toast.LENGTH_SHORT).show()
                        }
                        "ADD" -> when (currentRoute) {
                            "CASE_DETAILS" -> { val c = liveCases.firstOrNull { it.caseId == selectedCaseIdForDetails }; if (c != null) { selectedCaseNumberFilter = c.caseNumber; currentRoute = "HEARINGS" } }
                            "ARCHIVE", "LIBRARY", "SCANNER" -> globalImportLauncher.launch(arrayOf("*/*"))
                            else -> currentRoute = "CASES"
                        }
                        "EDIT" -> when (currentRoute) {
                            "CASE_DETAILS" -> currentRoute = "CASES"
                            "DASHBOARD" -> currentRoute = "HEARINGS"
                            else -> Toast.makeText(this@MainActivity, "اختر السجل المطلوب ثم اضغط تعديل", Toast.LENGTH_SHORT).show()
                        }
                        "DELETE" -> Toast.makeText(this@MainActivity, "حدد السجل بالضغط المطوّل أولاً لحذفه", Toast.LENGTH_SHORT).show()
                        "SEARCH" -> if (currentRoute in listOf("DASHBOARD", "CASE_DETAILS", "FINANCIALS")) currentRoute = "CASES" else Toast.makeText(this@MainActivity, "استخدم خانة البحث أعلى القائمة", Toast.LENGTH_SHORT).show()
                        "PREVIEW" -> previewDialogData = buildScreenSummaryText()
                        "SHARE" -> {
                            val (t, b) = buildScreenSummaryText()
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_SUBJECT, t); putExtra(android.content.Intent.EXTRA_TEXT, "$t\n\n$b") }
                            startActivity(android.content.Intent.createChooser(send, "مشاركة عبر"))
                        }
                        "PRINT" -> { val (t, b) = buildScreenSummaryText(); printReport(t, b, docPrinter) }
                        "IMPORT" -> globalImportLauncher.launch(arrayOf("*/*"))
                        "EXPORT" -> {
                            when (currentRoute) {
                                "CASES", "CASE_DETAILS" -> pendingPrint = PendingPrintRequest.Cases(liveCases.map { it.caseId })
                                "HEARINGS" -> pendingPrint = PendingPrintRequest.Hearings(liveHearings.map { it.hearingId })
                                "FINANCIALS" -> {
                                    val headers = listOf("المصروفات", "المتبقي", "إجمالي المستلم", "الدفعة المقدمة", "الأتعاب المتفق عليها", "الموكل", "رقم القضية")
                                    val rows = liveCaseFeeSummaries.map { c ->
                                        listOf(String.format(java.util.Locale.US, "%,.2f", c.totalExpenses), String.format(java.util.Locale.US, "%,.2f", c.remainingBalance), String.format(java.util.Locale.US, "%,.2f", c.totalCollected), String.format(java.util.Locale.US, "%,.2f", c.advancePayment), String.format(java.util.Locale.US, "%,.2f", c.agreedFees), c.clientName, "${c.caseNumber}/${c.year}")
                                    }
                                    printTableReport("تقرير أتعاب جميع القضايا", headers to rows, docPrinter, viewModel.getOfficialLetterhead("FINANCIALS", true))
                                }
                                "CLIENTS" -> {
                                    val headers = listOf("العنوان", "الهوية", "الهاتف", "الاسم الكامل", "الرقم")
                                    val rows = liveClients.map { cl ->
                                        listOf(cl.address.orEmpty(), cl.nationalId.orEmpty(), cl.phone.orEmpty(), cl.fullName, cl.serialNumber.toString())
                                    }
                                    printTableReport("سجل بيانات الموكلين", headers to rows, docPrinter, viewModel.getOfficialLetterhead("CLIENTS", true))
                                }
                                else -> lifecycleScope.launch {
                                    runCatching {
                                        val txt = viewModel.buildCasesPrintText()
                                        val dlDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                                        dlDir.mkdirs()
                                        val outFile = File(dlDir, "تصدير_المكتب_${System.currentTimeMillis()}.docx")
                                        docPrinter.exportTextToRtlDocx("تقرير شامل - مكتب المحامي الذكي", txt, outFile)
                                        Toast.makeText(this@MainActivity, "تم التصدير إلى Download: ${outFile.name}", Toast.LENGTH_LONG).show()
                                    }.onFailure { e ->
                                        Toast.makeText(this@MainActivity, e.message ?: "تعذّر التصدير", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        }
                        else -> handleGlobalToolbar(action)
                    }
                }

                LaunchedEffect(Unit) {
                    securityManager.authenticateLawyer(
                        activity = this@MainActivity,
                        onSuccess = { isAuthenticated = true },
                        onError = { err -> Toast.makeText(this@MainActivity, "تنبيه أمني: $err", Toast.LENGTH_LONG).show() }
                    )
                }

                LaunchedEffect(uiState.statusMessage) {
                    uiState.statusMessage?.let { msg ->
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        viewModel.clearStatusMessage()
                    }
                }

                BackHandler(enabled = currentRoute != "DASHBOARD") { currentRoute = if (currentRoute == "CASE_DETAILS") "CASES" else "DASHBOARD" }

                if (!isAuthenticated) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("بانتظار التحقق بالبصمة لفتح مكتب المحامي الذكي...")
                    }
                } else {
                    when (currentRoute) {
                        "DASHBOARD" -> SmartLawyerDashboardScreen(
                            activeCasesCount = liveCases.size,
                            todayHearingsCount = liveHearings.count { hearing ->
                                java.time.Instant.ofEpochMilli(hearing.hearingDateMillis)
                                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate() == java.time.LocalDate.now()
                            },
                            overdueAlertsCount = uiState.overdueAlertsCount,
                            pendingFeesTotal = "${totalCollected - totalExpenses} ر.ي",
                            hearingsList = liveHearings,
                            onNavigateToSection = { selectedRoute ->
                                if (selectedRoute == "NOTIFICATIONS") {
                                    selectedCaseNumberFilter = null
                                    currentRoute = "HEARINGS"
                                } else {
                                    currentRoute = selectedRoute
                                }
                            },
                            onOpenHearingUpdate = { currentRoute = "HEARINGS" },
                            onOpenAiAssistant = { currentRoute = "AI_DRAFTER" },
                            onGlobalSearch = { query ->
                                if (query.isNotBlank()) {
                                    val matchedCase = liveCases.firstOrNull {
                                        it.caseNumber.contains(query, true) ||
                                            it.clientName.contains(query, true) ||
                                            it.opponentsInfo.contains(query, true)
                                    }
                                    val matchedClient = liveClients.firstOrNull {
                                        it.fullName.contains(query, true) ||
                                            it.phone.contains(query, true) ||
                                            it.serialNumber.toString() == query
                                    }
                                    when {
                                        matchedCase != null -> {
                                            selectedCaseIdForDetails = matchedCase.caseId
                                            currentRoute = "CASE_DETAILS"
                                        }
                                        matchedClient != null -> currentRoute = "CLIENTS"
                                        else -> Toast.makeText(this@MainActivity, "لا توجد نتيجة مطابقة في القضايا أو الموكلين", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onToolbarAction = { action -> handleGlobalToolbar(action) }
                        )
                        "CASES" -> CasesAndClientsScreen(
                            cases = liveCases,
                            clients = liveClients,
                            onAddNewCase = { num, yr, client, court, judge, subj, opponents, cap -> viewModel.createAndSaveCase(num, yr, client, court, judge, subj, opponents, cap) },
                            onEditCase = { id, num, yr, cl, cap, crt, jdg, subj, opp -> viewModel.editExistingCase(id, num, yr, cl, cap, crt, jdg, subj, opp) },
                            onDeleteCase = { id -> viewModel.deleteCase(id) },
                            onSelectCase = { caseId ->
                                selectedCaseIdForDetails = caseId
                                currentRoute = "CASE_DETAILS"
                            },
                            onPrintSelected = { ids ->
                                pendingPrint = PendingPrintRequest.Cases(ids)
                            },
                            onToolbarAction = { action ->
                                when (action) {
                                    "BACK" -> currentRoute = "DASHBOARD"
                                    "PRINT" -> lifecycleScope.launch {
                                        runCatching { viewModel.buildCasesPrintText() }
                                            .onSuccess { body -> printReport("سجل القضايا", body, docPrinter) }
                                            .onFailure { error -> Toast.makeText(this@MainActivity, error.message ?: "تعذرت طباعة القضايا", Toast.LENGTH_LONG).show() }
                                    }
                                    else -> handleGlobalToolbar(action)
                                }
                            }
                        )
                        "CASE_DETAILS" -> {
                            val targetCase = liveCases.firstOrNull { it.caseId == selectedCaseIdForDetails }
                            if (targetCase == null) {
                                currentRoute = "CASES"
                            } else {
                                val caseHearings = remember(liveHearings, targetCase.caseId) {
                                    liveHearings.filter { it.caseId == targetCase.caseId }
                                }
                                val caseDocs by remember(targetCase.caseId) {
                                    viewModel.observeCaseDocuments(targetCase.caseId)
                                }.collectAsState(initial = emptyList())
                                val caseTrans by remember(targetCase.caseId) {
                                    viewModel.observeCaseTransactions(targetCase.caseId)
                                }.collectAsState(initial = emptyList())
                                CaseDetailsScreen(
                                    caseItem = targetCase,
                                    opponentsInfo = targetCase.opponentsInfo,
                                    caseHearings = caseHearings,
                                    caseDocuments = caseDocs,
                                    caseTransactions = caseTrans,
                                    onSaveOpponents = { newOpp -> viewModel.updateCaseOpponents(targetCase.caseId, newOpp) },
                                    onAddHearingForCase = {
selectedCaseNumberFilter = targetCase.caseNumber
currentRoute = "HEARINGS"
},
onScanDocForCase = { currentRoute = "SCANNER" },
onAddPaymentForCase = { currentRoute = "FINANCIALS" },
onToolbarAction = { action ->
if (action == "BACK") currentRoute = "CASES"
else handleGlobalToolbar(action)
}
)
}
}
"CLIENTS" -> {
val clientOps = viewModel.clientOps
                            var clientQuery by remember { mutableStateOf("") }
                            var selectedClient by remember { mutableStateOf<com.smartlawyer.office.data.local.ClientEntity?>(null) }
                            val clients by remember(clientQuery) { clientOps.observeClients(clientQuery, includeArchived = true) }.collectAsState(initial = emptyList())
                            val cCases by remember(selectedClient?.clientId) {
                                val id = selectedClient?.clientId
                                if (id != null) clientOps.observeClientCases(id) else kotlinx.coroutines.flow.flowOf(emptyList())
                            }.collectAsState(initial = emptyList())
                            val cCounts by remember(selectedClient?.clientId) {
                                val id = selectedClient?.clientId
                                if (id != null) clientOps.observeCaseCounts(id) else kotlinx.coroutines.flow.flowOf(emptyList())
                            }.collectAsState(initial = emptyList())
                            val cLogs by remember(selectedClient?.clientId) {
                                val id = selectedClient?.clientId
                                if (id != null) clientOps.observeAuditLogs(id) else kotlinx.coroutines.flow.flowOf(emptyList())
                            }.collectAsState(initial = emptyList())
                            ClientsManagementScreen(
                                clients = clients,
                                searchQuery = clientQuery,
                                selectedClient = selectedClient,
                                clientCases = cCases,
                                caseCounts = cCounts,
                                auditLogs = cLogs,
                                onSearchChange = { clientQuery = it },
                                onSelectClient = { selectedClient = it },
                                onSaveNew = { draft -> lifecycleScope.launch { clientOps.registerClient(draft) } },
                                onSaveEdit = { id, draft -> lifecycleScope.launch { clientOps.updateClientWithHistory(id, draft) } },
                                onArchive = { id -> lifecycleScope.launch { clientOps.archiveClient(id) } },
                                onToolbarAction = { action -> if (action == "BACK") currentRoute = "DASHBOARD" else handleGlobalToolbar(action) }
                            )
                        }
                        "HEARINGS" -> androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
                        HearingsAndDeadlinesScreen(
                                cases = liveCases,
                                hearings = liveHearings,
                                clients = liveClients,
                                caseNumberFilter = selectedCaseNumberFilter,
                                onScheduleHearing = { cId, cNum, cl, dMs, t, law, reminder, court, circuit ->
                                    viewModel.scheduleRealHearing(cId, cNum, cl, dMs, t, law, reminder, court, circuit)
                                },
                                onAttachDocument = { hId, cId, uri ->
                                    viewModel.attachDocumentToHearing(hId, cId, uri)
                                },
                                onOutcomeSaved = { viewModel.refreshDashboardData() },
                                onDeleteHearing = { id -> viewModel.deleteHearing(id) },
                                onPrintSelected = { ids, upcomingOnly ->
                                    if (ids.isEmpty()) Toast.makeText(this@MainActivity, "حدد جلسة واحدة على الأقل", Toast.LENGTH_SHORT).show()
                                    else pendingPrint = PendingPrintRequest.Hearings(ids, upcomingOnly)
                                },
                                onToolbarAction = { action ->
                                    when (action) {
                                        "BACK" -> {
                                            if (!selectedCaseNumberFilter.isNullOrBlank()) {
                                                selectedCaseNumberFilter = null
                                                currentRoute = "CASES"
                                            } else {
                                                currentRoute = "DASHBOARD"
                                            }
                                        }
                                        "PRINT" -> lifecycleScope.launch {
                                            val selectedId = selectedCaseNumberFilter?.let { number ->
                                                liveCases.firstOrNull { it.caseNumber == number }?.caseId
                                            }
                                            if (!selectedCaseNumberFilter.isNullOrBlank() && selectedId == null) {
                                                Toast.makeText(this@MainActivity, "تعذر تحديد القضية المختارة للطباعة", Toast.LENGTH_LONG).show()
                                            } else {
                                                val title = selectedCaseNumberFilter?.let { "ملف القضية $it" } ?: "سجل الجلسات"
                                                val rows = viewModel.liveHearingsList.value
                                        val ids: List<Long> = if (selectedId != null)
                                            rows.filter { it.caseId == selectedId }.map { it.hearingId }
                                        else
                                            rows.map { it.hearingId }
                                        pendingPrint = PendingPrintRequest.Hearings(ids)
                                            }
                                        }
                                        else -> handleGlobalToolbar(action)
                                    }
                                }
                            )
                        }
                        "FINANCIALS" -> FinancialsScreen(
                            totalAgreed = totalAgreedFees,
                            totalCollected = totalCollected + liveCaseFeeSummaries.sumOf { it.advancePayment },
                            totalExpenses = totalExpenses,
                            transactions = liveFinancials,
                            cases = liveCases,
                            caseFeeSummaries = liveCaseFeeSummaries,
                            onAddTransaction = { isReceipt, amount, desc, receiptNo, caseId, curr, rate, cat -> viewModel.addFinancialVoucher(isReceipt, amount, desc, receiptNo, caseId, curr, rate, cat) },
                            onUpdateTransaction = { id, isReceipt, amount, desc, receiptNo, caseId, curr, rate, cat -> viewModel.updateFinancialVoucher(id, isReceipt, amount, desc, receiptNo, caseId, curr, rate, cat) },
                            onDeleteTransaction = { id -> viewModel.deleteFinancialVoucher(id) },
                            onUpdateCaseFees = { cid, ag, adv -> viewModel.updateCaseFeesAndAdvance(cid, ag, adv) },
                            fetchNextVoucherNo = { cat, cid -> viewModel.getNextVoucherNumber(cat, cid) },
                            onPrintVouchers = { items, repTitle, sStr, eStr, isConf ->
                                val sdf = java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.US)
                                val sMs = runCatching { if (sStr.isNotBlank()) sdf.parse(sStr)?.time else null }.getOrNull()
                                val eMs = runCatching { if (eStr.isNotBlank()) (sdf.parse(eStr)?.time ?: 0L) + 86399999L else null }.getOrNull()
                                val flt = items.filter { (sMs == null || it.transDateMillis >= sMs) && (eMs == null || it.transDateMillis <= eMs) }.sortedBy { it.transDateMillis }
                                val headers = listOf("مدين", "دائن", "الرصيد", "حالته", "العملة", "التاريخ", "المستند", "رقمه", "البيان")
                                var bal = 0.0; var sDeb = 0.0; var sCred = 0.0
                                val rows = mutableListOf<List<String>>()
                                flt.forEach { t ->
                                    val isDeb = t.voucherCategory == "EXPENSE"
                                    val deb = if (isDeb) t.amountInYer else 0.0
                                    val cred = if (!isDeb) t.amountInYer else 0.0
                                    sDeb += deb; sCred += cred; bal += (cred - deb)
                                    val st = when { bal > 0.005 -> "دائن"; bal < -0.005 -> "مدين"; else -> "متوازن" }
                                    val dType = when (t.voucherCategory) { "EXPENSE" -> "سند صرف"; "CONFIRMATION" -> "سند مصادقة"; else -> "سند قبض" }
                                    val ex = if (t.currencyCode != "YER") " (${String.format(java.util.Locale.US, "%,.2f", t.amount)} ${t.currencyCode} × ${t.exchangeRate})" else ""
                                    rows.add(listOf(if (deb > 0.0) String.format(java.util.Locale.US, "%,.2f", deb) else "0", if (cred > 0.0) String.format(java.util.Locale.US, "%,.2f", cred) else "0", String.format(java.util.Locale.US, "%,.2f", kotlin.math.abs(bal)), st, "ريال يمني", t.dateFormatted, dType, t.receiptNumber, "${t.description} — حساب: ${t.accountNumber} (${t.clientName})$ex"))
                                }
                                val fSt = when { bal > 0.005 -> "دائن"; bal < -0.005 -> "مدين"; else -> "متوازن" }
                                rows.add(listOf(String.format(java.util.Locale.US, "%,.2f", sDeb), String.format(java.util.Locale.US, "%,.2f", sCred), "—", "—", "الإجمالي", "—", "—", "—", "إجمالي الحركة خلال الفترة"))
                                rows.add(listOf(if (bal < 0.0) String.format(java.util.Locale.US, "%,.2f", kotlin.math.abs(bal)) else "0", if (bal >= 0.0) String.format(java.util.Locale.US, "%,.2f", bal) else "0", String.format(java.util.Locale.US, "%,.2f", kotlin.math.abs(bal)), fSt, "الرصيد النهائي", "—", "—", "—", "الرصيد النهائي ($fSt): ${String.format(java.util.Locale.US, "%,.2f", kotlin.math.abs(bal))} ريال يمني"))
                                val fc = flt.firstOrNull()
                                val aName = if (flt.map { it.caseId }.distinct().size == 1 && fc != null) fc.clientName else "كافة الحسابات والقضايا"
                                val aNum = if (flt.map { it.caseId }.distinct().size == 1 && fc != null) fc.accountNumber else "عام"
                                val stR = listOf("اسم الحساب : $aName", "رقم الحساب : $aNum", "نوع العملة : ريال يمني (تفصيلي)").joinToString(System.lineSeparator())
                                val stL = "خلال الفترة من ${sStr.ifBlank { flt.firstOrNull()?.dateFormatted ?: "البداية" }} إلى ${eStr.ifBlank { flt.lastOrNull()?.dateFormatted ?: "تاريخه" }}"
                                val fDec = if (isConf) "يعتبر الحساب مطابقاً إذا لم تتم المراجعة خلال 15 يوماً من تاريخه، وأنا الموقع أدناه صاحب الحساب ($aName) أصادق على صحة الرصيد المبين أعلاه." else "يعتبر الحساب مطابقاً إذا لم تتم المراجعة خلال 15 يوماً من تاريخه."
                                val rSg = if (isConf) "أنا الموقع أدناه صاحب الحساب / التوقيع : .........................." else "توقيع صاحب الحساب : .........................."
                                runCatching {
                                    docPrinter.printPdfDocument(repTitle, PrintPageConfig()) { sc, out ->
                                        docPrinter.renderTableToPdf(repTitle, headers, rows, sc, out, viewModel.getOfficialLetterhead("FINANCIALS", true), stR, stL, fDec, rSg, "توقيع المحامي / المدير : ..........................")
                                    }
                                }.onFailure { err -> Toast.makeText(this@MainActivity, err.message ?: "خطأ طباعة", Toast.LENGTH_LONG).show() }
                            },
                            onPrintCaseFeesReport = { singleCase ->
                                val list = if (singleCase != null) listOf(singleCase) else liveCaseFeeSummaries
                                val repTitle = if (singleCase != null) "كشف أتعاب القضية ${singleCase.caseNumber}/${singleCase.year} - ${singleCase.clientName}" else "تقرير أتعاب جميع القضايا"
                                val headers = listOf("المصروفات", "المتبقي", "إجمالي المستلم", "الدفعة المقدمة", "الأتعاب المتفق عليها", "الموكل", "رقم القضية")
                                val rows = list.map { c ->
                                    listOf(String.format(java.util.Locale.US, "%,.2f", c.totalExpenses), String.format(java.util.Locale.US, "%,.2f", c.remainingBalance), String.format(java.util.Locale.US, "%,.2f", c.totalCollected), String.format(java.util.Locale.US, "%,.2f", c.advancePayment), String.format(java.util.Locale.US, "%,.2f", c.agreedFees), c.clientName, "${c.caseNumber}/${c.year}")
                                }
                                printTableReport(repTitle, headers to rows, docPrinter, viewModel.getOfficialLetterhead("FINANCIALS", true))
                            },
                            onToolbarAction = { action -> if (action == "BACK") currentRoute = "DASHBOARD" else handleGlobalToolbar(action) }
                        )
                        "LIBRARY" -> LegalLibraryScreen(
                            localLibraryPath = localLibraryPath,
                            onChangeLibraryPath = { newPath -> localLibraryPath = newPath },
                            onSendToAiAssistant = { prompt ->
                                viewModel.generateLegalDocument(null, "الجمهورية اليمنية", "المحكمة المختصة", "تفسير وتحليل نص قانوني", prompt)
                                currentRoute = "AI_DRAFTER"
                            },
                            onToolbarAction = { action -> if (action == "BACK") currentRoute = "DASHBOARD" else handleGlobalToolbar(action) }
                        )
                        "ARCHIVE", "SCANNER" -> ArchiveAndScannerScreen(
                            localLibraryPath = localLibraryPath,
                            documents = liveDocuments,
                            onChangeLibraryPath = { newPath ->
                                localLibraryPath = newPath
                                viewModel.indexRealLocalLibraryFolder(newPath)
                            },
                            onLaunchCameraScanner = { _ ->
                                documentScanner.getStartScanIntent(this@MainActivity)
                                    .addOnSuccessListener { scannerLauncher.launch(IntentSenderRequest.Builder(it).build()) }
                                    .addOnFailureListener { e ->
                                        Toast.makeText(this@MainActivity, "تعذر تشغيل الماسح: ${e.message}", Toast.LENGTH_LONG).show()
                                    }
                            },
                            onImportAudioOrVideo = { mediaPickerLauncher.launch("*/*") },
                            onSearchByContent = { q -> viewModel.setArchiveSearchQuery(q) },
                            onSaveToAppArchive = { uri, title, cat -> viewModel.registerArchivedUri(uri, title, cat) },
                            onOpenDocument = { docId ->
                                lifecycleScope.launch {
                                    val doc = viewModel.getDocumentById(docId) ?: return@launch
                                    runCatching {
                                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                            setDataAndType(android.net.Uri.parse(doc.filePath), "*/*")
                                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        startActivity(intent)
                                    }.onFailure { Toast.makeText(this@MainActivity, "تعذر فتح الملف", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            onToolbarAction = { action -> if (action == "BACK") currentRoute = "DASHBOARD" else handleGlobalToolbar(action) },

                            onPrintSelected = { ids ->
                                lifecycleScope.launch {
                                    runCatching { viewModel.buildDocumentsPrintText(ids) }
                                        .onSuccess { body ->
                                            printReport("سجل المستندات المؤرشفة المحددة", body, docPrinter)
                                        }
                                        .onFailure { error ->
                                            android.widget.Toast.makeText(
                                                this@MainActivity,
                                                "فشل تجهيز الطباعة: ${error.message}",
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        }
                                }
                            }
                        )
                        "AI_DRAFTER" -> LegalDraftingStudioScreen(
                            initialDraftText = uiState.currentDraftText,
                            citedReferences = uiState.citedReferences,
                            cases = liveCases,
                            onIndexLibrary = { viewModel.indexRealLocalLibraryFolder(localLibraryPath) },
                            onGenerateWithAi = { cId, country, court, docType, prompt ->
                                viewModel.generateLegalDocument(cId, country, court, docType, prompt)
                            },
                            onExportWord = { title, body ->
                                val outFile = File(getExternalFilesDir(null), "$title.docx")
                                docPrinter.exportTextToRtlDocx(title, body, outFile)
                                Toast.makeText(this, "تم التصدير إلى Word: ${outFile.name}", Toast.LENGTH_LONG).show()
                            },
                            onExportPdfAndPrint = { title, body ->
                                val config = PrintPageConfig()
    docPrinter.printPdfDocument(title, config) { selectedConfig, outputPdf ->
        docPrinter.renderLegalTextToPdf(title, body, selectedConfig, outputPdf)
    }
},
onToolbarAction = { action -> if (action == "BACK") currentRoute = "DASHBOARD" else handleGlobalToolbar(action) }
)
"DEADLINES" -> DeadlinesCalculatorScreen(onToolbarAction = { act -> if (act == "BACK") currentRoute = "DASHBOARD" else handleGlobalToolbar(act) })
                        "SETTINGS" -> SettingsScreen(initialLetterhead = viewModel.getOfficialLetterhead("HEARINGS", false), onSaveLetterhead = { r, b, idx, h, att, addr -> viewModel.saveOfficialLetterhead(r, b, idx, h, att, addr) }, 
currentApiKey = viewModel.cloudAiClient.getApiKey(),
onSaveApiKey = { key ->
viewModel.cloudAiClient.saveApiKey(key)
Toast.makeText(this, "تم حفظ مفتاح الذكاء الاصطناعي وتفعيله", Toast.LENGTH_SHORT).show()
},
onCreateBackup = { pass ->
lifecycleScope.launch {
val archiveDir = File(getExternalFilesDir(null), "SmartLawyerArchive")
val destZip = File(getExternalFilesDir(null), "Backup_${System.currentTimeMillis()}.slb")
securityManager.createEncryptedBackup(pass, archiveDir, destZip)
.onSuccess { f -> Toast.makeText(this@MainActivity, "تم حفظ النسخة المشفرة في Download: ${f.name}", Toast.LENGTH_LONG).show() }
.onFailure { e -> Toast.makeText(this@MainActivity, e.message ?: "خطأ نسخ احتياطي", Toast.LENGTH_LONG).show() }
}
},
onRestoreBackup = { pass, uri ->
lifecycleScope.launch {
val archiveDir = File(getExternalFilesDir(null), "SmartLawyerArchive")
securityManager.restoreEncryptedBackupFromUri(pass, uri, archiveDir)
.onSuccess {
Toast.makeText(this@MainActivity, "تمت استعادة البيانات بنجاح! أعد تشغيل التطبيق.", Toast.LENGTH_LONG).show()
recreate()
}
.onFailure { e -> Toast.makeText(this@MainActivity, e.message ?: "فشلت الاستعادة", Toast.LENGTH_LONG).show() }
}
},
onToolbarAction = { action -> if (action == "BACK") currentRoute = "DASHBOARD" else handleGlobalToolbar(action) }
)
}
if (uiState.isLoading) {
Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

        previewDialogData?.let { (pTitle, pBody) ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { previewDialogData = null },
                title = { Text(pTitle, fontWeight = FontWeight.Bold) },
                text = { androidx.compose.foundation.layout.Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) { Text(pBody) } },
                confirmButton = { androidx.compose.material3.Button(onClick = { previewDialogData = null; printReport(pTitle, pBody, docPrinter) }) { Text("طباعة PDF") } },
                dismissButton = { androidx.compose.material3.OutlinedButton(onClick = { previewDialogData = null }) { Text("إغلاق") } }
            )
        }

        pendingSlbUri?.let { slbUri ->
            var slbPass by remember { mutableStateOf("") }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingSlbUri = null },
                title = { Text("استعادة نسخة احتياطية مشفرة (.slb)") },
                text = {
                    androidx.compose.material3.OutlinedTextField(
                        value = slbPass,
                        onValueChange = { slbPass = it },
                        label = { Text("أدخل كلمة مرور النسخة الاحتياطية") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    androidx.compose.material3.Button(onClick = {
                        val u = slbUri
                        val pw = slbPass
                        pendingSlbUri = null
                        lifecycleScope.launch {
                            val archiveDir = File(getExternalFilesDir(null), "SmartLawyerArchive")
                            securityManager.restoreEncryptedBackupFromUri(pw, u, archiveDir)
                                .onSuccess {
                                    Toast.makeText(this@MainActivity, "تمت استعادة البيانات بنجاح!", Toast.LENGTH_LONG).show()
                                    recreate()
                                }
                                .onFailure { e -> Toast.makeText(this@MainActivity, e.message ?: "فشلت الاستعادة", Toast.LENGTH_LONG).show() }
                        }
                    }) { Text("استعادة الآن") }
                },
                dismissButton = {
                    androidx.compose.material3.OutlinedButton(onClick = { pendingSlbUri = null }) { Text("إلغاء") }
                }
            )
        }


        pendingPrint?.let { req ->
            when (req) {
                is PendingPrintRequest.Cases -> PrintOptionsDialog(
                    title = "طباعة القضايا المحددة",
                    columns = caseColumnOptions,
                    rows = liveCases.filter { it.caseId in req.ids }
                        .map { PrintRowOption(it.caseId, "قضية ${it.caseNumber}/${it.year} - ${it.clientName}") },
                    onDismiss = { pendingPrint = null },
                    onConfirm = { cols, rowIds ->
                        pendingPrint = null
                        lifecycleScope.launch {
                            runCatching {
                                viewModel.buildCasesPrintTable(caseIds = rowIds.toList(), selectedColumns = cols)
                            }.onSuccess { table ->
                                printTableReport("سجل القضايا المحددة", table, docPrinter, viewModel.getOfficialLetterhead("CASES", true))
                            }.onFailure { e ->
                                Toast.makeText(this@MainActivity, e.message ?: "خطأ طباعة", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
                is PendingPrintRequest.Hearings -> PrintOptionsDialog(
                    title = "طباعة الجلسات المحددة",
                    columns = hearingColumnOptions,
                    rows = liveHearings.filter { it.hearingId in req.ids }
                        .map { PrintRowOption(it.hearingId, "${it.dateAndTime} - ${it.caseNumber}") },
                    onDismiss = { pendingPrint = null },
                    onConfirm = { cols, rowIds ->
                        pendingPrint = null
                        lifecycleScope.launch {
                            runCatching {
                                viewModel.buildHearingsPrintTable(hearingIds = rowIds.toList(), selectedColumns = cols, upcomingOnly = req.upcomingOnly)
                            }.onSuccess { table ->
                                printTableReport("سجل الجلسات المحددة", table, docPrinter, viewModel.getOfficialLetterhead("HEARINGS", true))
                            }.onFailure { e ->
                                Toast.makeText(this@MainActivity, e.message ?: "خطأ طباعة", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
            }
        }
}
}
}
}

    private fun printReport(title: String, body: String, printer: DocumentConverterAndPrinter) {
        if (body.isBlank() || body.startsWith("لا توجد")) {
            Toast.makeText(this, body.ifBlank { "لا توجد بيانات للطباعة" }, Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            val config = PrintPageConfig()
        printer.printPdfDocument(title, config) { selectedConfig, outputPdf ->
            printer.renderLegalTextToPdf(title, body, selectedConfig, outputPdf)
        }
            Toast.makeText(this, "تم تجهيز التقرير؛ اختر الطابعة أو حفظ بصيغة PDF", Toast.LENGTH_LONG).show()
        }.onFailure { error ->
            Toast.makeText(this, error.message ?: "تعذرت معالجة ملف الطباعة", Toast.LENGTH_LONG).show()
        }
    }

    private sealed class PendingPrintRequest {
        data class Cases(val ids: List<Long>) : PendingPrintRequest()
        data class Hearings(val ids: List<Long>, val upcomingOnly: Boolean = false) : PendingPrintRequest()
    }

    private fun printTableReport(
        title: String,
        table: Pair<List<String>, List<List<String>>>,
        printer: DocumentConverterAndPrinter,
        letterhead: com.smartlawyer.office.ui.viewmodel.OfficialLetterhead? = null
    ) {
        val (headers, rows) = table
        if (headers.isEmpty() || rows.isEmpty()) {
            Toast.makeText(this, "لا توجد بيانات للطباعة", Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            val config = PrintPageConfig()
        printer.printPdfDocument(title, config) { selectedConfig, outputPdf ->
            printer.renderTableToPdf(title, headers, rows, selectedConfig, outputPdf, letterhead = letterhead)
        }
            Toast.makeText(this, "تم تجهيز الجدول؛ اختر الطابعة أو احفظ PDF", Toast.LENGTH_LONG).show()
        }.onFailure { error ->
            Toast.makeText(this, error.message ?: "تعذرت معالجة الطباعة", Toast.LENGTH_LONG).show()
        }
    }

}

@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.smartlawyer.office.ui.screens
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.domain.alarm.LegalDeadlineEngine
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch


@Composable
fun HearingsAndDeadlinesScreen(
    cases: List<CaseUiItem>,
    hearings: List<UpcomingHearingUiModel>,
    clients: List<com.smartlawyer.office.data.local.ClientEntity> = emptyList(),
    caseNumberFilter: String? = null,
    onScheduleHearing: (caseId: Long, caseNum: String, client: String, dateMillis: Long, time: String, lawyer: String, reminderAtMillis: Long, courtName: String, judicialCircuit: String) -> Unit,
    onAttachDocument: (hearingId: Long, caseId: Long, uri: android.net.Uri) -> Unit,
    onToolbarAction: (String) -> Unit,
    onPrintSelected: (List<Long>) -> Unit = {},
    onOutcomeSaved: () -> Unit = {}
) {
    var showAddHearing by remember { mutableStateOf(false) }
    var selectedHearingIds by remember { mutableStateOf(setOf<Long>()) }
    var hearingSelectionMode by remember { mutableStateOf(false) }
    var selectedHearingForUpdate by remember { mutableStateOf<UpcomingHearingUiModel?>(null) }
    var selectedFilter by remember { mutableStateOf("الكل") }
    var attachmentTarget by remember { mutableStateOf<UpcomingHearingUiModel?>(null) }
    val screenContext = androidx.compose.ui.platform.LocalContext.current
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = attachmentTarget
        if (uri != null && target != null) {
            runCatching {
                screenContext.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onAttachDocument(target.hearingId, target.caseId, uri)
        }
        attachmentTarget = null
    }

    // حاسبة المدد القانونية الفورية
    var statutoryDaysInput by remember { mutableStateOf("60") }
    val calculatedDate = remember(statutoryDaysInput) {
        val days = statutoryDaysInput.toIntOrNull() ?: 60
        LegalDeadlineEngine.calculateDeadline(LocalDate.now(), days)
            .format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
    }

    if (showAddHearing) {
        val context = androidx.compose.ui.platform.LocalContext.current
        var expandedCases by remember { mutableStateOf(false) }
        var selectedCase by remember { mutableStateOf<CaseUiItem?>(null) }
        var dateMillis by remember {
            mutableStateOf(
                java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }.timeInMillis
            )
        }
        var timeStr by remember { mutableStateOf("09:00 ص") }
        var reminderTimeStr by remember { mutableStateOf("17:00") }
        var reminderDateMillis by remember { mutableStateOf(dateMillis) }
        var courtNameStr by remember { mutableStateOf("") }
        var judicialCircuitStr by remember { mutableStateOf("") }
        var lawyerStr by remember { mutableStateOf("المحامي الأصيل") }
        var newHearingError by remember { mutableStateOf<String?>(null) }

        val dateLabel = remember(dateMillis) {
            java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale("ar"))
                .format(java.util.Date(dateMillis))
        }
        val reminderDateLabel = remember(reminderDateMillis) {
            java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale("ar"))
                .format(java.util.Date(reminderDateMillis))
        }

        AlertDialog(
            onDismissRequest = { showAddHearing = false },
            title = { Text("جدولة جلسة جديدة وتحديد وقت التنبيه") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("القضية", fontWeight = FontWeight.Bold)

                    Box {
                        OutlinedButton(
                            onClick = { expandedCases = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                selectedCase?.let {
                                    "${it.caseNumber} / ${it.year} — ${it.clientName}"
                                } ?: "اختر القضية من السجل"
                            )
                        }

                        DropdownMenu(
                            expanded = expandedCases,
                            onDismissRequest = { expandedCases = false }
                        ) {
                            cases.forEach { item ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${item.caseNumber} / ${item.year} — ${item.clientName}")
                                    },
                                    onClick = {
                                        selectedCase = item
                                        courtNameStr = item.courtName
                                        expandedCases = false
                                    }
                                )
                            }
                        }
                    }

                    if (cases.isEmpty()) {
                        Text("لا توجد قضايا مسجلة للاختيار.")
                    }

                    OutlinedButton(
                        onClick = {
                            val cal = java.util.Calendar.getInstance().apply {
                                timeInMillis = dateMillis
                            }
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    dateMillis = java.util.Calendar.getInstance().apply {
                                        set(year, month, day, 0, 0, 0)
                                        set(java.util.Calendar.MILLISECOND, 0)
                                    }.timeInMillis
                                },
                                cal.get(java.util.Calendar.YEAR),
                                cal.get(java.util.Calendar.MONTH),
                                cal.get(java.util.Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تاريخ الجلسة: $dateLabel")
                    }

                    OutlinedTextField(
                        value = timeStr,
                        onValueChange = { timeStr = it },
                        label = { Text("وقت الجلسة") },
                        singleLine = true
                    )

                    OutlinedButton(
                        onClick = {
                            val cal = java.util.Calendar.getInstance().apply { timeInMillis = reminderDateMillis }
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    reminderDateMillis = java.util.Calendar.getInstance().apply {
                                        set(year, month, day, 0, 0, 0)
                                        set(java.util.Calendar.MILLISECOND, 0)
                                    }.timeInMillis
                                },
                                cal.get(java.util.Calendar.YEAR),
                                cal.get(java.util.Calendar.MONTH),
                                cal.get(java.util.Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("تاريخ التنبيه المستقل: $reminderDateLabel") }

                    OutlinedTextField(
                        value = reminderTimeStr,
                        onValueChange = { reminderTimeStr = it; newHearingError = null },
                        label = { Text("وقت التنبيه (HH:mm)") },
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = courtNameStr,
                        onValueChange = { courtNameStr = it },
                        label = { Text("المحكمة (من القضية ويمكن تعديلها)") },
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = selectedCase?.opponentsInfo.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("الخصم المسجل في القضية") },
                        minLines = 1
                    )

                    OutlinedTextField(
                        value = judicialCircuitStr,
                        onValueChange = { judicialCircuitStr = it },
                        label = { Text("اسم القاضي") },
                        singleLine = true
                    )

                    newHearingError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                    OutlinedTextField(
                        value = lawyerStr,
                        onValueChange = { lawyerStr = it },
                        label = { Text("المحامي الحاضر") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedCase != null && timeStr.isNotBlank(),
                    onClick = {
                        val parsedReminder = runCatching { java.time.LocalTime.parse(reminderTimeStr.trim()) }.getOrNull()
                        if (parsedReminder == null) {
                            newHearingError = "وقت التنبيه غير صحيح؛ أدخل الوقت بصيغة HH:mm مثل 17:00."
                            return@Button
                        }
                        selectedCase?.let { item ->
                            onScheduleHearing(
                                item.caseId,
                                item.caseNumber,
                                item.clientName,
                                dateMillis,
                                timeStr,
                                lawyerStr,
                                java.time.LocalDateTime.of(
                                    java.time.Instant.ofEpochMilli(reminderDateMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate(),
                                    parsedReminder
                                ).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
                                courtNameStr.trim(),
                                judicialCircuitStr.trim()
                            )
                            showAddHearing = false
                        }
                    }
                ) {
                    Text("حفظ وجدولة المنبه")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showAddHearing = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    selectedHearingForUpdate?.let { item ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val outcomeRepo = remember { com.smartlawyer.office.data.repository.HearingOutcomeRepository(ctx) }
        val scope = rememberCoroutineScope()
        var status by remember(item.hearingId) { mutableStateOf(item.status.takeIf { it in com.smartlawyer.office.data.local.HearingStatuses.ALL }.orEmpty()) }
        var minutesText by remember(item.hearingId) { mutableStateOf(item.minutes) }
        var courtDecisionText by remember(item.hearingId) { mutableStateOf(item.courtDecision) }
        var courtNameText by remember(item.hearingId) { mutableStateOf(item.courtName) }
        var circuitText by remember(item.hearingId) { mutableStateOf(item.judicialCircuit) }
        var nextDateText by remember { mutableStateOf("") }
        var nextHearingTimeText by remember { mutableStateOf("09:00") }
        var reminderDateText by remember { mutableStateOf(LocalDate.now().toString()) }
        var reminderTimeText by remember { mutableStateOf("17:00") }
        var postponeReason by remember { mutableStateOf("") }
        var notesText by remember(item.hearingId) { mutableStateOf(item.notes) }
        var validationError by remember { mutableStateOf<String?>(null) }
        var isSaving by remember { mutableStateOf(false) }

        val showPostponeFields = status == com.smartlawyer.office.data.local.HearingStatuses.POSTPONED
        val showNextAppointmentFields = showPostponeFields ||
            status == com.smartlawyer.office.data.local.HearingStatuses.HELD

        AlertDialog(
            onDismissRequest = { if (!isSaving) selectedHearingForUpdate = null },
            title = { Text("تسجيل نتيجة الجلسة (${item.caseNumber})") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("رقم الجلسة: #${item.hearingId} | قضية: ${item.caseNumber} | المدعي: ${item.clientName}${if (item.opponentsInfo.isNotBlank()) " | الخصم: ${item.opponentsInfo}" else ""}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("تاريخ ووقت الجلسة: ${item.dateAndTime}", fontSize = 12.sp)
                    Text("حالة الجلسة:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        com.smartlawyer.office.data.local.HearingStatuses.ALL.take(3).forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st, fontSize = 11.sp) })
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        com.smartlawyer.office.data.local.HearingStatuses.ALL.drop(3).forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st, fontSize = 11.sp) })
                        }
                    }
                    OutlinedTextField(
                                value = courtNameText,
                                onValueChange = { courtNameText = it; validationError = null },
                                label = { Text("المحكمة") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = circuitText,
                                onValueChange = { circuitText = it; validationError = null },
                                label = { Text("اسم القاضي") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = minutesText,
                                onValueChange = { minutesText = it; validationError = null },
                                label = { Text("محضر الجلسة") },
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = courtDecisionText,
                                onValueChange = { courtDecisionText = it; validationError = null },
                                label = { Text("قرار المحكمة") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = notesText,
                                onValueChange = { notesText = it; validationError = null },
                                label = { Text("ملاحظات الجلسة") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (showNextAppointmentFields) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = nextDateText,
                                onValueChange = { nextDateText = it; validationError = null },
                                label = { Text("الموعد القادم (YYYY-MM-DD)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = {
                                val base = outcomeRepo.parseIsoDateOrNull(nextDateText) ?: LocalDate.now()
                                android.app.DatePickerDialog(
                                    ctx,
                                    { _, y, m, d ->
                                        nextDateText = LocalDate.of(y, m + 1, d).toString()
                                        validationError = null
                                    },
                                    base.year,
                                    base.monthValue - 1,
                                    base.dayOfMonth
                                ).show()
                            }) { Text("اختيار") }
                        }
                        OutlinedTextField(
                            value = nextHearingTimeText,
                            onValueChange = { nextHearingTimeText = it; validationError = null },
                            label = { Text("وقت الجلسة القادمة (HH:mm)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = reminderDateText,
                                onValueChange = { reminderDateText = it; validationError = null },
                                label = { Text("تاريخ التنبيه المستقل (YYYY-MM-DD)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = {
                                val base = outcomeRepo.parseIsoDateOrNull(reminderDateText) ?: LocalDate.now()
                                android.app.DatePickerDialog(
                                    ctx,
                                    { _, y, m, d ->
                                        reminderDateText = LocalDate.of(y, m + 1, d).toString()
                                        validationError = null
                                    },
                                    base.year,
                                    base.monthValue - 1,
                                    base.dayOfMonth
                                ).show()
                            }) { Text("اختيار") }
                        }
                        OutlinedTextField(
                            value = reminderTimeText,
                            onValueChange = { reminderTimeText = it; validationError = null },
                            label = { Text("وقت التنبيه (HH:mm)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (showPostponeFields) {
                            OutlinedTextField(
                                value = postponeReason,
                                onValueChange = { postponeReason = it },
                                label = { Text("سبب التأجيل") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    validationError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSaving,
                    onClick = {
                        if (status !in com.smartlawyer.office.data.local.HearingStatuses.ALL) {
                            validationError = "اختر حالة الجلسة أولًا."
                            return@Button
                        }
                        if (showPostponeFields && nextDateText.trim().isEmpty()) {
                            validationError = "يجب تحديد الموعد الجديد عند تأجيل الجلسة."
                            return@Button
                        }
                        if (nextDateText.trim().isNotEmpty() && outcomeRepo.parseIsoDateOrNull(nextDateText) == null) {
                            validationError = "تاريخ الموعد القادم غير صالح (استخدم YYYY-MM-DD)."
                            return@Button
                        }
                        if (showNextAppointmentFields && nextDateText.trim().isNotEmpty() && reminderDateText.trim().isNotEmpty() && outcomeRepo.parseIsoDateOrNull(reminderDateText) == null) {
                            validationError = "تاريخ التنبيه غير صالح (استخدم YYYY-MM-DD)."
                            return@Button
                        }
                        if (showNextAppointmentFields && nextDateText.trim().isNotEmpty() && runCatching { java.time.LocalTime.parse(reminderTimeText.trim()) }.isFailure) {
                            validationError = "وقت التنبيه غير صالح (استخدم HH:mm)."
                            return@Button
                        }
                        isSaving = true
                        scope.launch {
                            val res = outcomeRepo.saveHearingOutcome(
                                com.smartlawyer.office.data.repository.HearingOutcomeInput(
                                    hearingId = item.hearingId,
                                        status = status,
                                        minutes = minutesText,
                                        courtDecision = courtDecisionText,
                                        nextHearingIsoDate = if (showNextAppointmentFields) nextDateText else "",
                                        postponementReason = if (showPostponeFields) postponeReason else "",
                                        notes = notesText,
                                        reminderIsoDate = if (showNextAppointmentFields) reminderDateText.trim() else "",
                                        reminderTime = reminderTimeText.trim(),
                                        nextHearingTime = nextHearingTimeText.trim(),
                                        courtName = courtNameText.trim(),
                                        judicialCircuit = circuitText.trim()
                                )
                            )
                            isSaving = false
                            if (res.isSuccess) {
                                android.widget.Toast.makeText(ctx, "تم حفظ نتيجة الجلسة بنجاح", android.widget.Toast.LENGTH_SHORT).show()
                                onOutcomeSaved()
                                selectedHearingForUpdate = null
                            } else {
                                validationError = res.exceptionOrNull()?.message ?: "تعذّر حفظ نتيجة الجلسة."
                            }
                        }
                    }
                ) { Text(if (isSaving) "جاري الحفظ..." else "حفظ النتيجة") }
            },
            dismissButton = {
                OutlinedButton(enabled = !isSaving, onClick = { selectedHearingForUpdate = null }) { Text("إلغاء") }
            }
        )
    }

    Scaffold(
        topBar = {
            SmartLawyerActionToolbar(onActionTriggered = { action ->
                when (action) {
                    "ADD" -> showAddHearing = true
                    "PRINT" -> onPrintSelected(selectedHearingIds.toList())
                    else -> onToolbarAction(action)
                }
            })
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("إدارة الجلسات وحاسبة المدد القانونية", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }

            // حاسبة المدد القانونية المراعية للعطلات
            item {
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5F9))) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("حاسبة المدد القانونية (مع استثناء العطلات الرسمية):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = statutoryDaysInput,
                                onValueChange = { statutoryDaysInput = it },
                                label = { Text("المدة بالأيام (60 استئناف / 15 جزائي)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }
                        Text("تاريخ انتهاء الميعاد القانوني من اليوم: $calculatedDate", fontWeight = FontWeight.Bold, color = Color(0xFF2F855A), fontSize = 13.sp)
                    }
                }
            }

            item {
                Button(onClick = { showAddHearing = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("+ تسجيل جلسة جديدة وتحديد وقت التنبيه")
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("الكل", "اليوم", "القادمة", "المؤجلة", "السجل السابق").forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter) }
                        )
                    }
                }
            }

            val today = LocalDate.now()
            val sourceHearings = if (selectedFilter == "الكل" || caseNumberFilter.isNullOrBlank()) {
                hearings
            } else {
                hearings.filter { it.caseNumber == caseNumberFilter }
            }
            val visibleHearings = sourceHearings.filter { hearing ->
                val date = if (hearing.hearingDateMillis > 0L)
                    java.time.Instant.ofEpochMilli(hearing.hearingDateMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                else LocalDate.MIN
                when (selectedFilter) {
                    "اليوم" -> date == today
                    "القادمة" -> hearing.status in listOf("قادمة", "مجدولة") && date >= today
                    "المؤجلة" -> hearing.status == com.smartlawyer.office.data.local.HearingStatuses.POSTPONED
                    "السجل السابق" -> hearing.status !in listOf("قادمة", "مجدولة")
                    else -> true
                }
            }
            item {
                            if (hearingSelectionMode) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Text("المحدد: ${selectedHearingIds.size}", modifier = Modifier.weight(1f))
                                    OutlinedButton(onClick = {
                                        selectedHearingIds = visibleHearings.map { it.hearingId }.toSet()
                                    }) { Text("الكل") }
                                    OutlinedButton(onClick = {
                                        selectedHearingIds = visibleHearings.map { it.hearingId }.toSet() - selectedHearingIds
                                    }) { Text("عكس") }
                                    OutlinedButton(onClick = {
                                        selectedHearingIds = emptySet()
                                        hearingSelectionMode = false
                                    }) { Text("إلغاء") }

                                }
                            }
                        }
                        if (visibleHearings.isEmpty()) {
                item { Text("لا توجد جلسات ضمن هذا التصنيف.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(visibleHearings, key = { it.hearingId }) { item ->
                Box(modifier = Modifier.fillMaxWidth().combinedClickable(
                    onClick = {
                        if (hearingSelectionMode) {
                            selectedHearingIds = if (item.hearingId in selectedHearingIds)
                                selectedHearingIds - item.hearingId
                            else selectedHearingIds + item.hearingId
                            if (selectedHearingIds.isEmpty()) hearingSelectionMode = false
                        }
                    },
                    onLongClick = {
                        hearingSelectionMode = true
                        selectedHearingIds = selectedHearingIds + item.hearingId
                    }
                )) {
                    val clientPhone = clients.firstOrNull { it.fullName == item.clientName }?.phone ?: ""
                    HearingAlertCard(
                        hearing = item,
                        onUpdateClick = { selectedHearingForUpdate = item },
                        onAttachClick = {
                            attachmentTarget = item
                            attachmentPicker.launch(arrayOf("*/*"))
                        },
                        clientPhone = clientPhone
                    )
                    if (item.hearingId in selectedHearingIds) {
                        Text("✓", modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(10.dp), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    currentApiKey: String,
    onSaveApiKey: (String) -> Unit,
    onCreateBackup: (String) -> Unit,
    onToolbarAction: (String) -> Unit
) {
    var apiKeyInput by remember { mutableStateOf(currentApiKey) }
    var backupPassword by remember { mutableStateOf("") }

    Scaffold(topBar = { SmartLawyerActionToolbar(onActionTriggered = onToolbarAction) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("إعدادات النظام والذكاء الاصطناعي والأمان", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إعداد مفتاح الذكاء الاصطناعي الحقيقي (Gemini API Key):", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("ألصق مفتاح API هنا (AIzaSy...)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(onClick = { onSaveApiKey(apiKeyInput) }, modifier = Modifier.fillMaxWidth()) {
                        Text("حفظ وتفعيل الذكاء الاصطناعي")
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("النسخ الاحتياطي المشفر (AES-256):", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedTextField(
                        value = backupPassword,
                        onValueChange = { backupPassword = it },
                        label = { Text("كلمة مرور تشفير النسخة الاحتياطية") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedButton(
                        onClick = { if (backupPassword.isNotBlank()) onCreateBackup(backupPassword) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("إنشاء نسخة احتياطية مشفرة الآن")
                    }
                }
            }
        }
    }
}

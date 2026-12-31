@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.smartlawyer.office.ui.screens

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.data.local.ClientEntity
import com.smartlawyer.office.data.repository.HearingOutcomeInput
import com.smartlawyer.office.data.repository.HearingOutcomeRepository
import com.smartlawyer.office.domain.alarm.LegalDeadlineEngine
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter

@Composable
fun HearingsAndDeadlinesScreen(
    cases: List<CaseUiItem>,
    hearings: List<UpcomingHearingUiModel>,
    clients: List<ClientEntity> = emptyList(),
    caseNumberFilter: String? = null,
    onScheduleHearing: (Long, String, String, Long, String, String, Long, String, String) -> Unit,
    onAttachDocument: (Long, Long, Uri) -> Unit,
    onToolbarAction: (String) -> Unit,
    onPrintSelected: (List<Long>, Boolean) -> Unit = { _, _ -> },
    onOutcomeSaved: () -> Unit = {},
    onDeleteHearing: (Long) -> Unit = {}
) {
    val ctx = LocalContext.current
    var showAdd by remember { mutableStateOf(false) }
    var selIds by remember { mutableStateOf(setOf<Long>()) }
    var selMode by remember { mutableStateOf(false) }
    var editItem by remember { mutableStateOf<UpcomingHearingUiModel?>(null) }
    var filterTab by remember { mutableStateOf("الكل") }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(true) }
    var attTarget by remember { mutableStateOf<UpcomingHearingUiModel?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val t = attTarget
        if (uri != null && t != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            onAttachDocument(t.hearingId, t.caseId, uri)
        }
        attTarget = null
    }
    if (showAdd) {
        NewHearingDialog(cases = cases, hearings = hearings, onDismiss = { showAdd = false }) { cId, cNum, cl, dMs, t, law, rem, crt, jdg ->
            onScheduleHearing(cId, cNum, cl, dMs, t, law, rem, crt, jdg); showAdd = false
        }
    }
    editItem?.let { item ->
        HearingRecordDialog(item = item, cases = cases, allHearings = hearings, onDismiss = { editItem = null }, onSaved = { onOutcomeSaved(); editItem = null }) {
            attTarget = item; picker.launch(arrayOf("*/*"))
        }
    }
    Scaffold(topBar = {
        SmartLawyerActionToolbar(onActionTriggered = { act ->
            when (act) {
                "ADD" -> showAdd = true
                "EDIT" -> {
                    val t = hearings.firstOrNull { it.hearingId in selIds } ?: hearings.firstOrNull()
                    if (t != null) editItem = t else Toast.makeText(ctx, "لا توجد جلسة للتعديل", Toast.LENGTH_SHORT).show()
                }
                "DELETE" -> {
                    val id = selIds.firstOrNull()
                    if (id != null) { onDeleteHearing(id); selIds = emptySet(); selMode = false }
                    else Toast.makeText(ctx, "حدد جلسة بالضغط المطوّل أولاً لحذفها", Toast.LENGTH_SHORT).show()
                }
                "SEARCH" -> { showSearch = !showSearch }
                "PRINT" -> {
                    val isUpcomingTab = filterTab == "القادمة"
                    val idsToPrint = if (selIds.isNotEmpty()) selIds.toList() else if (isUpcomingTab) hearings.map { it.hearingId } else emptyList()
                    onPrintSelected(idsToPrint, isUpcomingTab)
                }
                else -> onToolbarAction(act)
            }
        })
    }) { pad ->
        var visibleIdsRef by remember { mutableStateOf(emptyList<Long>()) }
        Box(modifier = Modifier.fillMaxSize().padding(pad)) {
        LazyColumn(modifier = Modifier.fillMaxSize().imePadding().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("إدارة الجلسات والمواعيد القضائية", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            item { Button(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) { Text("+ تسجيل جلسة جديدة") } }
            if (showSearch) { item { OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, label = { Text("بحث برقم القضية أو الموكل أو الخصم أو المحكمة أو القرار") }, singleLine = true, modifier = Modifier.fillMaxWidth(), trailingIcon = { if (searchQuery.isNotEmpty()) TextButton(onClick = { searchQuery = "" }) { Text("مسح") } }) } }
            item {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("الكل", "اليوم", "القادمة", "المؤجلة", "السجل السابق").forEach { f ->
                        FilterChip(selected = filterTab == f, onClick = { filterTab = f }, label = { Text(f) })
                    }
                }
            }
            val today = LocalDate.now()
            val inWin = LocalTime.now().isBefore(LocalTime.of(14, 0))
            val src = if (filterTab in listOf("الكل", "اليوم") || caseNumberFilter.isNullOrBlank()) hearings else hearings.filter { it.caseNumber == caseNumberFilter }
            val q = searchQuery.trim()
            val pIds = src.filter { it.nextHearingDate != null && it.nextHearingDate > 0L && Instant.ofEpochMilli(it.nextHearingDate).atZone(ZoneId.systemDefault()).toLocalDate() == today }.map { it.hearingId }.toSet()
            val visible = src.filter { h ->
                val matchQ = q.isEmpty() || h.caseNumber.contains(q, true) || h.clientName.contains(q, true) || h.courtName.contains(q, true) || h.status.contains(q, true) || h.courtDecision.contains(q, true)
                if (!matchQ) return@filter false
                val d = if (h.hearingDateMillis > 0L) Instant.ofEpochMilli(h.hearingDateMillis).atZone(ZoneId.systemDefault()).toLocalDate() else LocalDate.MIN
                val nd = if (h.nextHearingDate != null && h.nextHearingDate > 0L) Instant.ofEpochMilli(h.nextHearingDate).atZone(ZoneId.systemDefault()).toLocalDate() else LocalDate.MIN
                when (filterTab) {
                    "اليوم" -> inWin && ((nd == today) || (d == today && h.hearingId !in pIds && src.none { p -> p.caseId == h.caseId && p.hearingId in pIds }))
                    "القادمة" -> h.status in listOf("قادمة", "مجدولة") && d >= today
                    "المؤجلة" -> h.status in listOf("تأجيل", "تأجلت")
                    "السجل السابق" -> h.status !in listOf("قادمة", "مجدولة")
                    else -> true
                }
            }
            visibleIdsRef = visible.map { it.hearingId }
            if (visible.isEmpty()) item { Text("لا توجد جلسات ضمن هذا التصنيف.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(visible, key = { it.hearingId }) { item ->
                Box(modifier = Modifier.fillMaxWidth().combinedClickable(
                    onClick = { if (selMode) { selIds = if (item.hearingId in selIds) selIds - item.hearingId else selIds + item.hearingId; if (selIds.isEmpty()) selMode = false } else editItem = item },
                    onLongClick = { selMode = true; selIds = selIds + item.hearingId }
                )) {
                    val phone = clients.firstOrNull { it.fullName == item.clientName }?.phone ?: ""
                    HearingAlertCard(hearing = item, onUpdateClick = { editItem = item }, onAttachClick = { attTarget = item; picker.launch(arrayOf("*/*")) }, clientPhone = phone)
                    if (item.hearingId in selIds) Text("✓", modifier = Modifier.align(Alignment.TopEnd).padding(10.dp), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        com.smartlawyer.office.ui.components.FloatingSelectionPill(
            selectedCount = selIds.size,
            onSelectAll = { selIds = visibleIdsRef.toSet() },
            onInvertSelection = { selIds = visibleIdsRef.toSet() - selIds; if (selIds.isEmpty()) selMode = false },
            onClearSelection = { selIds = emptySet(); selMode = false },
            modifier = Modifier.align(Alignment.TopCenter)
        )
        }
    }
}

@Composable
private fun NewHearingDialog(
    cases: List<CaseUiItem>,
    hearings: List<UpcomingHearingUiModel>,
    onDismiss: () -> Unit,
    onSave: (Long, String, String, Long, String, String, Long, String, String) -> Unit
) {
    val ctx = LocalContext.current
    var expCase by remember { mutableStateOf(false) }
    var selCase by remember { mutableStateOf<CaseUiItem?>(null) }
    var hDate by remember { mutableStateOf(LocalDate.now()) }
    var timeStr by remember { mutableStateOf("09:00") }
    var remDate by remember { mutableStateOf(LocalDate.now()) }
    var remTime by remember { mutableStateOf("17:00") }
    var courtStr by remember { mutableStateOf("") }
    var judgeStr by remember { mutableStateOf("") }
    var lawyerStr by remember { mutableStateOf("المحامي الأصيل") }
    var errMsg by remember { mutableStateOf<String?>(null) }
    var askEarlier by remember { mutableStateOf(false) }

    val lastNext = remember(selCase, hearings) {
        selCase?.let { c ->
            hearings.filter { it.caseId == c.caseId }.mapNotNull { it.nextHearingDate }.filter { it > 0L }.maxOrNull()
                ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        }
    }
    fun commitSave() {
        val c = selCase ?: return
        val rT = runCatching { LocalTime.parse(remTime.trim()) }.getOrNull() ?: LocalTime.of(17, 0)
        val dMs = hDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val rMs = LocalDateTime.of(remDate, rT).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        onSave(c.caseId, c.caseNumber, c.clientName, dMs, timeStr.trim(), lawyerStr.trim(), rMs, courtStr.trim(), judgeStr.trim())
    }
    if (askEarlier) {
        AlertDialog(onDismissRequest = { askEarlier = false }, title = { Text("تنبيه تاريخ الجلسة") },
            text = { Text("تاريخ الجلسة لا يوافق تاريخ الموعد القادم للجلسة السابقة هل تريد الحفظ على أي حال") },
            confirmButton = { Button(onClick = { askEarlier = false; commitSave() }) { Text("أوافق") } },
            dismissButton = { OutlinedButton(onClick = { askEarlier = false }) { Text("لا أوافق") } })
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("تسجيل جلسة جديدة") },
        text = {
            Column(modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = expCase, onExpandedChange = { expCase = !expCase }) {
                    OutlinedTextField(value = selCase?.let { "${it.caseNumber}/${it.year} — ${it.clientName}" } ?: "", onValueChange = {}, readOnly = true, label = { Text("1. رقم القضية *") }, modifier = Modifier.menuAnchor().fillMaxWidth(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expCase) })
                    ExposedDropdownMenu(expanded = expCase, onDismissRequest = { expCase = false }) {
                        cases.forEach { c ->
                            DropdownMenuItem(text = { Text("${c.caseNumber}/${c.year} — ${c.clientName}") }, onClick = {
                                selCase = c; courtStr = c.courtName; judgeStr = c.judgeName; expCase = false; errMsg = null
                                val autoD = hearings.filter { it.caseId == c.caseId }.mapNotNull { it.nextHearingDate }.filter { it > 0L }.maxOrNull()?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
                                hDate = autoD ?: LocalDate.now()
                            })
                        }
                    }
                }
                selCase?.let { c ->
                    OutlinedTextField(value = c.clientName, onValueChange = {}, readOnly = true, label = { Text("2. اسم الموكل") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = c.clientCapacity, onValueChange = {}, readOnly = true, label = { Text("3. صفته") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = c.opponentsInfo, onValueChange = {}, readOnly = true, label = { Text("4. اسم الخصم") }, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = courtStr, onValueChange = { courtStr = it }, label = { Text("5. اسم المحكمة أو النيابة") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = judgeStr, onValueChange = { judgeStr = it }, label = { Text("6. اسم القاضي") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedButton(onClick = {
                    DatePickerDialog(ctx, { _, y, m, d -> hDate = LocalDate.of(y, m + 1, d); errMsg = null }, hDate.year, hDate.monthValue - 1, hDate.dayOfMonth).show()
                }, modifier = Modifier.fillMaxWidth()) { Text("7. تاريخ الجلسة: $hDate") }
                OutlinedTextField(value = timeStr, onValueChange = { timeStr = it }, label = { Text("وقت الجلسة (HH:mm)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = lawyerStr, onValueChange = { lawyerStr = it }, label = { Text("المحامي الحاضر") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                errMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Button(enabled = selCase != null && timeStr.isNotBlank(), onClick = {
                val today = LocalDate.now()
                if (hDate.isAfter(today) && (lastNext == null || hDate != lastNext)) {
                    errMsg = "تاريخ الجلسة غير صحيح يجب أن يكون سابق على تاريخ الموعد القادم"
                } else if (lastNext != null && hDate.isAfter(lastNext)) {
                    errMsg = "تاريخ الجلسة غير صحيح يجب أن يكون سابق على تاريخ الموعد القادم"
                } else if (lastNext != null && hDate.isBefore(lastNext)) {
                    askEarlier = true
                } else {
                    commitSave()
                }
            }) { Text("حفظ بيانات الجلسة") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun HearingRecordDialog(
    item: UpcomingHearingUiModel,
    cases: List<CaseUiItem>,
    allHearings: List<UpcomingHearingUiModel>,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onAttach: () -> Unit
) {
    val ctx = LocalContext.current
    val repo = remember { HearingOutcomeRepository(ctx) }
    val scope = rememberCoroutineScope()
    val linkedCase = remember(item.caseId, cases) { cases.firstOrNull { it.caseId == item.caseId } }
    val isLast = remember(item, allHearings) { allHearings.filter { it.caseId == item.caseId }.maxByOrNull { it.hearingId }?.hearingId == item.hearingId }
    val clearExtra = isLast && item.status in listOf("قادمة", "مجدولة")

    val statusOptions = listOf("انعقدت", "تأجيل", "استبعاد", "صدر الحكم")
    val decisionPresets = listOf("تنفيذ القرار السابق", "حجز القضية للإطلاع", "محجوز للحكم", "شطبت", "وقف الدعوى")

    var status by remember { mutableStateOf(item.status.takeIf { it in statusOptions } ?: "انعقدت") }
    var expStatus by remember { mutableStateOf(false) }
    var decisionText by remember { mutableStateOf(if (clearExtra) "" else item.courtDecision) }
    var expDecision by remember { mutableStateOf(false) }
    var minutesText by remember { mutableStateOf(if (clearExtra) "" else item.minutes) }
    var lawyerText by remember { mutableStateOf("المحامي الأصيل") }
    var nextDate by remember { mutableStateOf<LocalDate?>(if (clearExtra) null else item.nextHearingDate?.takeIf { it > 0L }?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }) }
    var nextTimeStr by remember { mutableStateOf("09:00") }
    var remDate by remember { mutableStateOf<LocalDate?>(null) }
    var remTimeStr by remember { mutableStateOf("17:00") }
    var notesText by remember { mutableStateOf(if (clearExtra) "" else item.notes) }
    var errText by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var showImportBtn by remember { mutableStateOf(false) }
    val hDateStr = remember(item.hearingDateMillis) {
        if (item.hearingDateMillis > 0L) Instant.ofEpochMilli(item.hearingDateMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString() else LocalDate.now().toString()
    }
    val needNext = status in listOf("انعقدت", "تأجيل", "تأجلت")
    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("سجل الجلسة #${item.hearingId} (قضية ${item.caseNumber})") },
        text = {
            Column(modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = "${item.caseNumber}/${item.registrationYear}", onValueChange = {}, readOnly = true, label = { Text("1. رقم القضية") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = item.clientName, onValueChange = {}, readOnly = true, label = { Text("2. اسم الموكل") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = linkedCase?.clientCapacity ?: item.clientCapacity, onValueChange = {}, readOnly = true, label = { Text("3. صفته") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = item.opponentsInfo, onValueChange = {}, readOnly = true, label = { Text("4. اسم الخصم") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = item.courtName, onValueChange = {}, readOnly = true, label = { Text("5. اسم المحكمة أو النيابة") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = item.judicialCircuit, onValueChange = {}, readOnly = true, label = { Text("6. اسم القاضي") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = hDateStr, onValueChange = {}, readOnly = true, label = { Text("7. تاريخ الجلسة") }, modifier = Modifier.fillMaxWidth())
                ExposedDropdownMenuBox(expanded = expStatus, onExpandedChange = { expStatus = !expStatus }) {
                    OutlinedTextField(value = status, onValueChange = {}, readOnly = true, label = { Text("8. حالة الجلسة *") }, modifier = Modifier.menuAnchor().fillMaxWidth(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expStatus) })
                    ExposedDropdownMenu(expanded = expStatus, onDismissRequest = { expStatus = false }) {
                        statusOptions.forEach { st -> DropdownMenuItem(text = { Text(st) }, onClick = { status = st; expStatus = false; errText = null }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = expDecision, onExpandedChange = { expDecision = !expDecision }) {
                    OutlinedTextField(value = decisionText, onValueChange = { decisionText = it }, label = { Text("9. قرار المحكمة (اختر أو اكتب)") }, modifier = Modifier.menuAnchor().fillMaxWidth(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expDecision) })
                    ExposedDropdownMenu(expanded = expDecision, onDismissRequest = { expDecision = false }) {
                        decisionPresets.forEach { pr -> DropdownMenuItem(text = { Text(pr) }, onClick = { decisionText = pr; expDecision = false }) }
                    }
                }
                val clipMgr = androidx.compose.ui.platform.LocalClipboardManager.current
                OutlinedTextField(value = minutesText, onValueChange = { minutesText = it }, label = { Text("11. محضر الجلسة (كتابة / نسخ / استيراد)") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onAttach, modifier = Modifier.weight(1f)) { Text("📎 استيراد ملف/صورة", fontSize = 12.sp) }
                    OutlinedButton(onClick = { clipMgr.getText()?.text?.let { minutesText = if (minutesText.isBlank()) it else "$minutesText\n$it" } }, modifier = Modifier.weight(0.8f)) { Text("📋 لصق نص", fontSize = 12.sp) }
                }
                                if (needNext) {
                    OutlinedButton(onClick = {
                        val b = nextDate ?: LocalDate.now().plusDays(7)
                        DatePickerDialog(ctx, { _, y, m, d -> nextDate = LocalDate.of(y, m + 1, d); errText = null }, b.year, b.monthValue - 1, b.dayOfMonth).show()
                    }, modifier = Modifier.fillMaxWidth()) { Text("12. الموعد القادم: ${nextDate?.toString() ?: "اختر من التقويم"}") }
                    OutlinedTextField(value = nextTimeStr, onValueChange = { nextTimeStr = it }, label = { Text("13. وقت الجلسة القادمة (HH:mm)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedButton(onClick = {
                        val b = remDate ?: (nextDate?.minusDays(1) ?: LocalDate.now())
                        DatePickerDialog(ctx, { _, y, m, d -> remDate = LocalDate.of(y, m + 1, d); errText = null }, b.year, b.monthValue - 1, b.dayOfMonth).show()
                    }, modifier = Modifier.fillMaxWidth()) { Text("14. تاريخ التنبيه القادم: ${remDate?.toString() ?: "تلقائي قبل الموعد"}") }
                    OutlinedTextField(value = remTimeStr, onValueChange = { remTimeStr = it }, label = { Text("وقت التنبيه (HH:mm)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                OutlinedTextField(value = lawyerText, onValueChange = { lawyerText = it }, label = { Text("15. المحامي الحاضر") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = notesText, onValueChange = { notesText = it }, label = { Text("16. الملاحظات") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                errText?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Button(enabled = !saving, onClick = {
                val today = LocalDate.now()
                if (needNext) {
                    val nd = nextDate
                    if (nd == null || !nd.isAfter(today)) { errText = "التاريخ قديم لا يمكن الحفظ — الموعد القادم غير صحيح"; return@Button }
                    val rd = remDate ?: nd.minusDays(1)
                    if (rd.isBefore(today) || rd.isAfter(nd)) { errText = "موعد التنبيه القادم يجب أن يكون في زمن قادم وسابق على الموعد القادم"; return@Button }
                }
                saving = true
                scope.launch {
                    val res = repo.saveHearingOutcome(HearingOutcomeInput(
                        hearingId = item.hearingId, status = status, minutes = minutesText, courtDecision = decisionText,
                        nextHearingIsoDate = if (needNext) (nextDate?.toString() ?: "") else "",
                        postponementReason = if (status in listOf("تأجيل", "تأجلت")) decisionText else "",
                        notes = notesText, reminderIsoDate = if (needNext) (remDate?.toString() ?: "") else "",
                        reminderTime = remTimeStr.trim(), nextHearingTime = nextTimeStr.trim(),
                        courtName = item.courtName, judicialCircuit = item.judicialCircuit
                    ))
                    saving = false
                    if (res.isSuccess) { Toast.makeText(ctx, "تم حفظ بيانات الجلسة وترحيل السجل", Toast.LENGTH_SHORT).show(); onSaved() }
                    else errText = res.exceptionOrNull()?.message ?: "تعذر حفظ الجلسة"
                }
            }) { Text(if (saving) "جاري الحفظ..." else "حفظ بيانات الجلسة") }
        },
        dismissButton = { OutlinedButton(enabled = !saving, onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun SettingsScreen(
    currentApiKey: String,
    onSaveApiKey: (String) -> Unit,
    onCreateBackup: (String) -> Unit,
    onRestoreBackup: (String, Uri) -> Unit = { _, _ -> },
    onToolbarAction: (String) -> Unit,
    initialLetterhead: com.smartlawyer.office.ui.viewmodel.OfficialLetterhead = com.smartlawyer.office.ui.viewmodel.OfficialLetterhead(),
    onSaveLetterhead: (String, String, Int, String, String, String) -> Unit = { _, _, _, _, _, _ -> }
) {
    var apiKeyInput by remember { mutableStateOf(currentApiKey) }
    var backupPassword by remember { mutableStateOf("") }
    var rightText by remember { mutableStateOf(initialLetterhead.rightText) }
    var bismillah by remember { mutableStateOf(initialLetterhead.bismillah) }
    var logoIdx by remember { mutableIntStateOf(initialLetterhead.logoIconIndex) }
    var hijriDate by remember { mutableStateOf(initialLetterhead.hijriDate) }
    var attachments by remember { mutableStateOf(initialLetterhead.attachments) }
    var addressLine by remember { mutableStateOf(initialLetterhead.addressLine) }

    Scaffold(topBar = { SmartLawyerActionToolbar(onActionTriggered = onToolbarAction) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).imePadding().padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("إعدادات النظام والطباعة والأمان", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ترويسة الطباعة الرسمية (تظهر أعلى الصفحة الأولى):", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                    Text("1. أعلى يمين الترويسة (بيانات المكتب):", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    OutlinedTextField(
                        value = rightText,
                        onValueChange = { rightText = it },
                        label = { Text("اسم المكتب والبيانات المهنية") },
                        placeholder = { Text("مثلا: مكتب المحامي محمد يوسف الهتاري", color = Color.Gray) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("2. أعلى وسط الترويسة:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    OutlinedTextField(
                        value = bismillah,
                        onValueChange = { bismillah = it },
                        label = { Text("عبارة الافتتاح") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "⚖️ ميزان العدالة", 1 to "🏛️ شعار القضاء", 2 to "📜 شعار المحاماة").forEach { (i, lbl) ->
                            FilterChip(selected = logoIdx == i, onClick = { logoIdx = i }, label = { Text(lbl, fontSize = 12.sp) })
                        }
                    }
                    Text("3. أعلى يسار الترويسة (4 أسطر):", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("• الرقم (تلقائي سنوي): ${initialLetterhead.autoSerial}", fontSize = 12.sp, color = Color(0xFF2F855A))
                    OutlinedTextField(
                        value = hijriDate,
                        onValueChange = { hijriDate = it },
                        label = { Text("الموافق (التاريخ الهجري)") },
                        placeholder = { Text("مثلا: 29/06/1448 هـ", color = Color.Gray) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text("• التاريخ (تلقائي): ${initialLetterhead.autoGregorianDate}", fontSize = 12.sp, color = Color(0xFF2F855A))
                    OutlinedTextField(
                        value = attachments,
                        onValueChange = { attachments = it },
                        label = { Text("المرفقات") },
                        placeholder = { Text("مثلا: حافظة مستندات / صورة الحكم", color = Color.Gray) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(value = addressLine, onValueChange = { addressLine = it }, label = { Text("شريط العنوان والهاتف أسفل الترويسة") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(onClick = { onSaveLetterhead(rightText, bismillah, logoIdx, hijriDate, attachments, addressLine) }, modifier = Modifier.fillMaxWidth()) {
                        Text("حفظ إعدادات ترويسة الطباعة")
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                val aiCtx = LocalContext.current
                val aiClient = remember { com.smartlawyer.office.domain.ai.RealCloudAiClient(aiCtx) }
                var sel by remember { mutableStateOf(aiClient.getSelectedProvider()) }
                var keyIn by remember { mutableStateOf(aiClient.getApiKeyFor(sel)) }
                val list = listOf(
                    com.smartlawyer.office.domain.ai.AiProviderMode.CLOUD_GEMINI to "Gemini",
                    com.smartlawyer.office.domain.ai.AiProviderMode.CLOUD_OPENAI to "ChatGPT",
                    com.smartlawyer.office.domain.ai.AiProviderMode.CLOUD_DEEPSEEK to "DeepSeek",
                    com.smartlawyer.office.domain.ai.AiProviderMode.LOCAL_ON_DEVICE to "محلي"
                )
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مزود المساعد الذكي:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        list.forEach { (m, lbl) ->
                            FilterChip(
                                selected = sel == m,
                                onClick = {
                                    sel = m
                                    aiClient.setSelectedProvider(m)
                                    keyIn = aiClient.getApiKeyFor(m)
                                },
                                label = { Text(lbl, fontSize = 12.sp) }
                            )
                        }
                    }
                    if (sel != com.smartlawyer.office.domain.ai.AiProviderMode.LOCAL_ON_DEVICE) {
                        OutlinedTextField(
                            value = keyIn,
                            onValueChange = { keyIn = it },
                            label = { Text("مفتاح API للمزود المختار") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    Button(
                        onClick = {
                            aiClient.setSelectedProvider(sel)
                            if (sel != com.smartlawyer.office.domain.ai.AiProviderMode.LOCAL_ON_DEVICE) {
                                aiClient.saveApiKeyFor(sel, keyIn)
                                onSaveApiKey(keyIn)
                            } else {
                                Toast.makeText(aiCtx, "تم تفعيل الوضع المحلي", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("حفظ وتفعيل (${aiClient.getProviderDisplayName(sel)})") }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("النسخ الاحتياطي المشفر (AES-256):", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedTextField(value = backupPassword, onValueChange = { backupPassword = it }, label = { Text("كلمة مرور تشفير النسخة الاحتياطية") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null && backupPassword.isNotBlank()) onRestoreBackup(backupPassword, uri)
                    }
                    val localCtx = LocalContext.current
                    OutlinedButton(onClick = { if (backupPassword.isNotBlank()) onCreateBackup(backupPassword) }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء نسخة احتياطية مشفرة في Download") }
                    Button(
                        onClick = {
                            if (backupPassword.isBlank()) Toast.makeText(localCtx, "أدخل كلمة المرور أولاً", Toast.LENGTH_SHORT).show()
                            else restoreLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("استعادة نسخة احتياطية مشفرة (.slb)") }
                }
            }
        }
    }
}

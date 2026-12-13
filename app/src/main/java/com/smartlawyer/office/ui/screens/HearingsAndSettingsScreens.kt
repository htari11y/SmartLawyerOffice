package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.domain.alarm.LegalDeadlineEngine
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun HearingsAndDeadlinesScreen(
    hearings: List<UpcomingHearingUiModel>,
    onScheduleHearing: (caseId: Long, caseNum: String, client: String, dateMillis: Long, time: String, lawyer: String) -> Unit,
    onUpdateMinutes: (hearingId: Long, decision: String, category: String) -> Unit,
    onToolbarAction: (String) -> Unit
) {
    var showAddHearing by remember { mutableStateOf(false) }
    var selectedHearingForUpdate by remember { mutableStateOf<UpcomingHearingUiModel?>(null) }

    // حاسبة المدد القانونية الفورية
    var statutoryDaysInput by remember { mutableStateOf("60") }
    val calculatedDate = remember(statutoryDaysInput) {
        val days = statutoryDaysInput.toIntOrNull() ?: 60
        LegalDeadlineEngine.calculateDeadline(LocalDate.now(), days)
            .format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
    }

    if (showAddHearing) {
        var caseNum by remember { mutableStateOf("") }
        var clientName by remember { mutableStateOf("") }
        var timeStr by remember { mutableStateOf("09:00 ص") }
        var lawyerStr by remember { mutableStateOf("المحامي الأصيل") }

        AlertDialog(
            onDismissRequest = { showAddHearing = false },
            title = { Text("جدولة جلسة جديدة وتفعيل منبه 5:00 م") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = caseNum, onValueChange = { caseNum = it }, label = { Text("رقم القضية") }, singleLine = true)
                    OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("اسم الموكل") }, singleLine = true)
                    OutlinedTextField(value = timeStr, onValueChange = { timeStr = it }, label = { Text("وقت الجلسة") }, singleLine = true)
                    OutlinedTextField(value = lawyerStr, onValueChange = { lawyerStr = it }, label = { Text("المحامي الحاضر") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (caseNum.isNotBlank() && clientName.isNotBlank()) {
                        onScheduleHearing(1L, caseNum, clientName, System.currentTimeMillis(), timeStr, lawyerStr)
                        showAddHearing = false
                    }
                }) { Text("حفظ وجدولة المنبه") }
            },
            dismissButton = { OutlinedButton(onClick = { showAddHearing = false }) { Text("إلغاء") } }
        )
    }

    selectedHearingForUpdate?.let { item ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val outcomeRepo = remember { com.smartlawyer.office.data.repository.HearingOutcomeRepository(ctx) }
        val scope = rememberCoroutineScope()
        var status by remember { mutableStateOf(com.smartlawyer.office.data.local.HearingStatuses.HELD) }
        var decisionText by remember { mutableStateOf("") }
        var nextDateText by remember { mutableStateOf("") }
        var postponeReason by remember { mutableStateOf("") }
        var validationError by remember { mutableStateOf<String?>(null) }
        var isSaving by remember { mutableStateOf(false) }

        val mentionsPostpone = decisionText.contains("تأجيل") || decisionText.contains("التأجيل")
        val showPostponeFields = status == com.smartlawyer.office.data.local.HearingStatuses.POSTPONED || mentionsPostpone

        AlertDialog(
            onDismissRequest = { if (!isSaving) selectedHearingForUpdate = null },
            title = { Text("تسجيل نتيجة الجلسة (${item.caseNumber})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        value = decisionText,
                        onValueChange = { decisionText = it; validationError = null },
                        label = { Text("المحضر والقرار") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (showPostponeFields) {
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
                            value = postponeReason,
                            onValueChange = { postponeReason = it },
                            label = { Text("سبب التأجيل") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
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
                        if (nextDateText.trim().isNotEmpty() && outcomeRepo.parseIsoDateOrNull(nextDateText) == null) {
                            validationError = "تاريخ الموعد القادم غير صالح (استخدم YYYY-MM-DD)."
                            return@Button
                        }
                        isSaving = true
                        scope.launch {
                            val res = outcomeRepo.saveHearingOutcome(
                                com.smartlawyer.office.data.repository.HearingOutcomeInput(
                                    hearingId = item.hearingId,
                                    status = status,
                                    decisionAndMinutes = decisionText,
                                    nextHearingIsoDate = if (showPostponeFields) nextDateText else "",
                                    postponementReason = if (showPostponeFields) postponeReason else ""
                                )
                            )
                            isSaving = false
                            if (res.isSuccess) {
                                android.widget.Toast.makeText(ctx, "تم حفظ نتيجة الجلسة بنجاح", android.widget.Toast.LENGTH_SHORT).show()
                                onUpdateMinutes(item.hearingId, decisionText, status)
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
                if (action == "ADD") showAddHearing = true else onToolbarAction(action)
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
                    Text("+ تسجيل جلسة جديدة (مع تنبيه الساعة 5:00 مساءً)")
                }
            }

            items(hearings, key = { it.hearingId }) { item ->
                HearingAlertCard(hearing = item, onUpdateClick = { selectedHearingForUpdate = item })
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
            modifier = Modifier.fillMaxSize().padding(padding).padding(14.dp),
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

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
        var decisionText by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("تأجيل") }

        AlertDialog(
            onDismissRequest = { selectedHearingForUpdate = null },
            title = { Text("تحديث محضر الجلسة (${item.caseNumber})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("نوع القرار (تأجيل / حجز للحكم / تم النطق بالحكم)") }, singleLine = true)
                    OutlinedTextField(value = decisionText, onValueChange = { decisionText = it }, label = { Text("ما جرى في الجلسة وقرار المحكمة") }, minLines = 3)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateMinutes(item.hearingId, decisionText, category)
                    selectedHearingForUpdate = null
                }) { Text("حفظ المحضر وإيقاف التنبيه") }
            },
            dismissButton = { OutlinedButton(onClick = { selectedHearingForUpdate = null }) { Text("إلغاء") } }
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

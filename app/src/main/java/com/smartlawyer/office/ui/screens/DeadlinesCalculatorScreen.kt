package com.smartlawyer.office.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.domain.alarm.LegalDeadlineEngine
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun DeadlinesCalculatorScreen(onToolbarAction: (String) -> Unit) {
    val ctx = LocalContext.current
    var startDate by remember { mutableStateOf(LocalDate.now()) }
    var daysStr by remember { mutableStateOf("60") }
    var breakStart by remember { mutableStateOf<LocalDate?>(null) }
    var breakEnd by remember { mutableStateOf<LocalDate?>(null) }

    val breakRange = remember(breakStart, breakEnd) {
        val s = breakStart; val e = breakEnd
        if (s != null && e != null && !e.isBefore(s)) s..e else null
    }
    val resultDate = remember(startDate, daysStr, breakRange) {
        LegalDeadlineEngine.calculateDeadline(startDate, daysStr.toIntOrNull() ?: 60, emptySet(), breakRange)
            .format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
    }
    Scaffold(topBar = { SmartLawyerActionToolbar(onActionTriggered = onToolbarAction) }) { pad ->
        Column(modifier = Modifier.fillMaxSize().padding(pad).imePadding().padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("حاسبة المدد والمواعيد القانونية المستقلة", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        DatePickerDialog(ctx, { _, y, m, d -> startDate = LocalDate.of(y, m + 1, d) }, startDate.year, startDate.monthValue - 1, startDate.dayOfMonth).show()
                    }, modifier = Modifier.fillMaxWidth()) { Text("تاريخ بدء الميعاد: $startDate") }
                    OutlinedTextField(value = daysStr, onValueChange = { daysStr = it }, label = { Text("المدة بالأيام (60 استئناف / 15 جزائي / 30 تظلم)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("15" to "جزائي 15", "30" to "تظلم 30", "60" to "استئناف 60").forEach { (v, lbl) ->
                            FilterChip(selected = daysStr == v, onClick = { daysStr = v }, label = { Text(lbl) })
                        }
                    }
                    Text("استبعاد الإجازة القضائية (اختياري):", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { val b = breakStart ?: LocalDate.now(); DatePickerDialog(ctx, { _, y, m, d -> breakStart = LocalDate.of(y, m + 1, d) }, b.year, b.monthValue - 1, b.dayOfMonth).show() }, modifier = Modifier.weight(1f)) { Text(breakStart?.toString() ?: "بداية الإجازة") }
                        OutlinedButton(onClick = { val b = breakEnd ?: (breakStart ?: LocalDate.now()); DatePickerDialog(ctx, { _, y, m, d -> breakEnd = LocalDate.of(y, m + 1, d) }, b.year, b.monthValue - 1, b.dayOfMonth).show() }, modifier = Modifier.weight(1f)) { Text(breakEnd?.toString() ?: "نهاية الإجازة") }
                    }
                    Text("• يُستبعد تلقائياً: يوم الجمعة، العطل الرسمية، عيد الفطر، عيد الأضحى، والإجازة القضائية.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    Text("تاريخ انتهاء الميعاد القانوني: $resultDate", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF2F855A))
                }
            }
        }
    }
}

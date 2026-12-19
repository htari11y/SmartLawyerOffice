package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar

@Composable
fun CaseDetailsScreen(
    caseItem: CaseUiItem,
    opponentsInfo: String,
    caseHearings: List<UpcomingHearingUiModel>,
    caseDocuments: List<ArchivedDocUiItem>,
    caseTransactions: List<FinancialItemUi>,
    onSaveOpponents: (String) -> Unit,
    onAddHearingForCase: () -> Unit,
    onScanDocForCase: () -> Unit,
    onAddPaymentForCase: () -> Unit,
    onToolbarAction: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var opponentsText by remember { mutableStateOf(opponentsInfo) }
    val tabs = listOf("البيانات والخصوم", "الجلسات", "المستندات", "كشف الحساب")
    Scaffold(topBar = { SmartLawyerActionToolbar(onActionTriggered = onToolbarAction) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp)) {
            Text("ملف القضية رقم: ${caseItem.caseNumber} / ${caseItem.year}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("الموكل: ${caseItem.clientName} • المحكمة: ${caseItem.courtName}", fontSize = 13.sp, color = Color.DarkGray)
            Spacer(modifier = Modifier.height(8.dp))
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                tabs.forEachIndexed { idx, title ->
                    Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(title, fontSize = 13.sp) })
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            when (selectedTab) {
                0 -> Column(modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("بيانات الخصوم ووكلائهم وعناوين التبليغ:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedTextField(value = opponentsText, onValueChange = { opponentsText = it }, modifier = Modifier.fillMaxWidth(), minLines = 4, label = { Text("أسماء الخصوم وعناوينهم") })
                    Button(onClick = { onSaveOpponents(opponentsText) }, modifier = Modifier.fillMaxWidth()) { Text("حفظ بيانات الخصوم") }
                }
                1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Button(onClick = onAddHearingForCase, modifier = Modifier.fillMaxWidth()) { Text("+ جدولة جلسة لهذه القضية") } }
                    items(caseHearings, key = { it.hearingId }) { h -> HearingAlertCard(hearing = h, onUpdateClick = {}) }
                }
                2 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Button(onClick = onScanDocForCase, modifier = Modifier.fillMaxWidth()) { Text("+ مسح أو إرفاق مستند للقضية") } }
                    items(caseDocuments, key = { it.docId }) { d ->
                        Card(shape = RoundedCornerShape(8.dp)) { Text("${d.title} (v${d.version})", modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold) }
                    }
                }
                3 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Button(onClick = onAddPaymentForCase, modifier = Modifier.fillMaxWidth()) { Text("+ تسجيل سند قبض أو مصروفات للقضية") } }
                    items(caseTransactions, key = { it.transId }) { t ->
                        Card(shape = RoundedCornerShape(8.dp)) { Text("#${t.receiptNumber} • ${t.description}: ${t.amount}", modifier = Modifier.padding(12.dp)) }
                    }
                }
            }
        }
    }
}

package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar

@Composable
fun LegalDraftingStudioScreen(
    initialDraftText: String,
    citedReferences: List<String>,
    onGenerateWithAi: (country: String, court: String, docType: String, prompt: String) -> Unit,
    onExportWord: (title: String, body: String) -> Unit,
    onExportPdfAndPrint: (title: String, body: String) -> Unit,
    onToolbarAction: (String) -> Unit
) {
    var country by remember { mutableStateOf("الجمهورية اليمنية") }
    var court by remember { mutableStateOf("المحكمة الابتدائية") }
    var docType by remember { mutableStateOf("عريضة دعوى / مذكرة دفاع") }
    var prompt by remember { mutableStateOf("") }
    var draftBody by remember(initialDraftText) { mutableStateOf(initialDraftText) }

    Scaffold(topBar = { SmartLawyerActionToolbar(onActionTriggered = onToolbarAction) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("استوديو الصياغة القانونية الذكي", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("الدولة") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = court, onValueChange = { court = it }, label = { Text("المحكمة المختصة") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = docType, onValueChange = { docType = it }, label = { Text("نوع المحرر") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("الوقائع والطلبات") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Button(onClick = { onGenerateWithAi(country, court, docType, prompt) }, enabled = prompt.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("صياغة بالذكاء الاصطناعي والمكتبة") }
            OutlinedTextField(value = draftBody, onValueChange = { draftBody = it }, label = { Text("المسودة القانونية") }, modifier = Modifier.fillMaxWidth(), minLines = 6)
            if (citedReferences.isNotEmpty()) {
                Text("المراجع القانونية المستشهد بها:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                citedReferences.forEach { ref -> Text("• $ref", fontSize = 12.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onExportWord("مذكرة_قانونية", draftBody) }, modifier = Modifier.weight(1f)) { Text("تصدير Word") }
                OutlinedButton(onClick = { onExportPdfAndPrint("مذكرة_قانونية", draftBody) }, modifier = Modifier.weight(1f)) { Text("طباعة PDF") }
            }
        }
    }
}

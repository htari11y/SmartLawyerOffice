package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar

data class ArchivedDocUiItem(val docId: Long, val title: String, val category: String, val caseOrClientInfo: String, val extension: String, val version: Int)

@Composable
fun ArchiveAndScannerScreen(
    localLibraryPath: String,
    documents: List<ArchivedDocUiItem>,
    onChangeLibraryPath: (String) -> Unit,
    onLaunchCameraScanner: (Boolean) -> Unit,
    onImportAudioOrVideo: () -> Unit,
    onSearchByContent: (String) -> Unit,
    onOpenDocument: (Long) -> Unit,
    onToolbarAction: (String) -> Unit
) {
    var pathInput by remember { mutableStateOf(localLibraryPath) }
    Scaffold(topBar = { SmartLawyerActionToolbar(onActionTriggered = onToolbarAction) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("الأرشفة الإلكترونية والماسح الذكي والمكتبة المحلية", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = pathInput, onValueChange = { pathInput = it }, label = { Text("مسار المكتبة المحلية") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(onClick = { onChangeLibraryPath(pathInput) }, modifier = Modifier.fillMaxWidth()) { Text("تحديث وفهرسة مجلد المكتبة") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onLaunchCameraScanner(false) }, modifier = Modifier.weight(1f)) { Text("مسح مستند OCR") }
                OutlinedButton(onClick = { onLaunchCameraScanner(true) }, modifier = Modifier.weight(1f)) { Text("خط يدوي OCR") }
            }
            OutlinedButton(onClick = onImportAudioOrVideo, modifier = Modifier.fillMaxWidth()) { Text("استيراد ملف صوتي أو فيديو") }
            LazyColumn { items(documents, key = { it.docId }) { d -> Text("${d.title} (${d.extension})", modifier = Modifier.padding(8.dp)) } }
        }
    }
}

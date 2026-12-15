package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.material3.ExperimentalMaterial3Api

data class ArchivedDocUiItem(
    val docId: Long,
    val title: String,
    val category: String,
    val caseOrClientInfo: String,
    val extension: String,
    val version: Int
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ArchiveAndScannerScreen(
    localLibraryPath: String,
    documents: List<ArchivedDocUiItem>,
    onChangeLibraryPath: (String) -> Unit,
    onLaunchCameraScanner: (Boolean) -> Unit,
    onImportAudioOrVideo: () -> Unit,
    onSearchByContent: (String) -> Unit,
    onOpenDocument: (Long) -> Unit,
    onToolbarAction: (String) -> Unit,
    onPrintSelected: (List<Long>) -> Unit = {}
) {
    var pathInput by remember(localLibraryPath) {
        mutableStateOf(localLibraryPath)
    }

    var searchInput by remember {
        mutableStateOf("")
    }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedDocIds by remember { mutableStateOf(setOf<Long>()) }

    Scaffold(
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    title = { Text("المحدد: ${selectedDocIds.size}") },
                    actions = {
                        TextButton(onClick = {
                            selectedDocIds = documents.map { it.docId }.toSet()
                        }) { Text("الكل") }
                        TextButton(onClick = {
                            selectedDocIds = documents.map { it.docId }.toSet() - selectedDocIds
                            if (selectedDocIds.isEmpty()) selectionMode = false
                        }) { Text("عكس") }
                        TextButton(onClick = {
                            selectedDocIds = emptySet()
                            selectionMode = false
                        }) { Text("إلغاء") }
                        Button(
                            enabled = selectedDocIds.isNotEmpty(),
                            onClick = { onPrintSelected(selectedDocIds.toList()) }
                        ) { Text("طباعة") }
                    }
                )
            } else {
                SmartLawyerActionToolbar(
                    onActionTriggered = onToolbarAction
                )
            }
        }
    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Text(
                "الأرشفة الإلكترونية والماسح الذكي",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = pathInput,
                onValueChange = { pathInput = it },
                label = { Text("مسار المكتبة المحلية") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Button(
                onClick = {
                    onChangeLibraryPath(pathInput)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("تحديث وفهرسة مجلد المكتبة")
            }

            HorizontalDivider()

            Text(
                "الماسح الذكي",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onLaunchCameraScanner(false)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("مسح مستند OCR")
                }

                OutlinedButton(
                    onClick = {
                        onLaunchCameraScanner(true)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("خط يدوي OCR")
                }
            }

            OutlinedButton(
                onClick = onImportAudioOrVideo,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("استيراد ملف صوتي أو فيديو")
            }

            HorizontalDivider()

            Text(
                "البحث في محتوى الأرشيف",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchInput,
                    onValueChange = { searchInput = it },
                    label = { Text("ابحث عن مستند أو نص") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )

                Button(
                    onClick = {
                        onSearchByContent(searchInput.trim())
                    },
                    enabled = searchInput.isNotBlank()
                ) {
                    Text("بحث")
                }
            }

            Text(
                "المستندات المؤرشفة (${documents.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            if (documents.isEmpty()) {
                Text(
                    "لا توجد مستندات مؤرشفة حالياً.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            } else {

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = documents,
                        key = { it.docId }
                    ) { d ->

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                onClick = {
                    if (selectionMode) {
                        selectedDocIds = if (d.docId in selectedDocIds)
                            selectedDocIds - d.docId
                        else
                            selectedDocIds + d.docId
                        if (selectedDocIds.isEmpty()) selectionMode = false
                    } else {
                        onOpenDocument(d.docId)
                    }
                },
                onLongClick = {
                    selectionMode = true
                    selectedDocIds = selectedDocIds + d.docId
                }
            ),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (d.docId in selectedDocIds)
                    MaterialTheme.colorScheme.secondaryContainer
                else
                    MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement =
                                        Arrangement.spacedBy(5.dp)
                                ) {

                                    Text(
                                        d.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )

                                    Text("التصنيف: ${d.category}")

                                    Text("القضية / الموكل: ${d.caseOrClientInfo}")

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement =
                                            Arrangement.SpaceBetween
                                    ) {
                                        Text("الملف: ${d.extension}")

                                        Text("الإصدار: ${d.version}")
                                    }

                                    Text(
                                        "فتح المستند",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            if (d.docId in selectedDocIds) {
                                Text(
                                    text = "✓",
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

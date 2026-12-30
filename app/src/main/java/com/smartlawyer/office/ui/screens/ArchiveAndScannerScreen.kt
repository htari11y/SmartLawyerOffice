package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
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
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val ocrEngine = remember { com.smartlawyer.office.domain.ai.ArabicDocumentOcrEngine(ctx) }
    val printer = remember { com.smartlawyer.office.domain.documents.DocumentConverterAndPrinter(ctx) }
    val yemenIndexer = remember {
        com.smartlawyer.office.domain.ai.YemenLawsIndexer(
            ctx,
            com.smartlawyer.office.data.local.SmartLawyerDatabase.getInstance(ctx).libraryDao()
        )
    }
    var isIndexingLaws by remember { mutableStateOf(false) }
    var lawsIndexStatus by remember { mutableStateOf<String?>(null) }

    val folderTreePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            isIndexingLaws = true
            lawsIndexStatus = "جاري فهرسة مجلد القوانين المختار..."
            scope.launch {
                val sum = yemenIndexer.indexDocumentTreeUri(treeUri) { prog -> lawsIndexStatus = prog }
                isIndexingLaws = false
                lawsIndexStatus = "اكتملت الفهرسة: ${sum.filesCount} ملف (${sum.articlesCount} مادة/فقرة) في المساعد الذكي"
            }
        }
    }
    var extractedText by remember { mutableStateOf("") }
    var isOcrBusy by remember { mutableStateOf(false) }
    var ocrStatus by remember { mutableStateOf<String?>(null) }
    var handwrittenMode by remember { mutableStateOf(true) }

    val offlineDocPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isOcrBusy = true
            ocrStatus = "جاري قراءة وتفريغ المستند محلياً بدون إنترنت..."
            scope.launch {
                val mime = ctx.contentResolver.getType(uri).orEmpty().lowercase()
                val text = runCatching {
                    if (mime.contains("pdf") || uri.toString().lowercase().endsWith(".pdf")) {
                        ocrEngine.extractTextFromPdfUri(uri, handwrittenMode)
                    } else {
                        ocrEngine.extractTextFromImageUri(uri, handwrittenMode)
                    }
                }.getOrElse { "تعذّر التفريغ: ${it.message}" }
                extractedText = text
                isOcrBusy = false
                ocrStatus = if (text.isBlank()) "لم يُعثر على نص واضح في الملف." else "تم التفريغ بنجاح — جاهز للطباعة الفورية"
            }
        }
    }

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

                    }
                )
            } else {
                SmartLawyerActionToolbar(
                    onActionTriggered = onToolbarAction
                )
            }
        }
    ) { padding ->

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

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

            Button(
                enabled = !isIndexingLaws,
                onClick = {
                    isIndexingLaws = true
                    val yDir = yemenIndexer.defaultYemenLawsDir()
                    lawsIndexStatus = "جاري البحث وفهرسة: ${yDir.name}..."
                    scope.launch {
                        val sum = yemenIndexer.indexFolderRecursive(yDir) { prog -> lawsIndexStatus = prog }
                        isIndexingLaws = false
                        lawsIndexStatus = if (sum.filesCount == 0)
                            "لم يُعثر على ملفات في المسار الافتراضي؛ اختر مجلد القوانين يدوياً أدناه."
                        else
                            "تمت إضافة ${sum.filesCount} قانون/لائحة (${sum.articlesCount} مادة/فقرة) إلى المساعد الذكي"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isIndexingLaws) "جاري فهرسة القوانين اليمنية..." else "فهرسة مجموعة القوانين والتشريعات اليمنية (كل المجلدات)")
            }

            OutlinedButton(
                enabled = !isIndexingLaws,
                onClick = { folderTreePicker.launch(null) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("اختيار مجلد قوانين ولوائح من الهاتف لفهرسته")
            }

            lawsIndexStatus?.let { msg ->
                Text(msg, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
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
                "تفريغ PDF وصور خط اليد إلى طباعة فورية (بدون إنترنت)",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = handwrittenMode,
                    onClick = { handwrittenMode = true },
                    label = { Text("وضع خط اليد") }
                )
                FilterChip(
                    selected = !handwrittenMode,
                    onClick = { handwrittenMode = false },
                    label = { Text("نص مطبوع") }
                )
            }

            Button(
                enabled = !isOcrBusy,
                onClick = { offlineDocPicker.launch(arrayOf("application/pdf", "image/*")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isOcrBusy) "جاري التفريغ المحلي..." else "اختيار ملف PDF أو صورة خط يد للتفريغ الفوري")
            }

            ocrStatus?.let { st ->
                Text(st, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            }

            if (extractedText.isNotEmpty() || isOcrBusy) {
                OutlinedTextField(
                    value = extractedText,
                    onValueChange = { extractedText = it },
                    label = { Text("النص المفرّغ (قابل للتعديل قبل الطباعة)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = extractedText.isNotBlank(),
                        onClick = {
                            val pdfFile = java.io.File(ctx.cacheDir, "تفريغ_مستند_${System.currentTimeMillis()}.pdf")
                            val cfg = com.smartlawyer.office.domain.documents.PrintPageConfig()
                            printer.renderLegalTextToPdf("مستخرج نصي - مكتب المحامي", extractedText, cfg, pdfFile)
                            printer.printPdfDocument("طباعة نص مفرّغ", pdfFile, cfg)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("طباعة فورية PDF")
                    }
                    OutlinedButton(
                        enabled = extractedText.isNotBlank(),
                        onClick = {
                            val docxFile = java.io.File(ctx.getExternalFilesDir(null), "تفريغ_${System.currentTimeMillis()}.docx")
                            printer.exportTextToRtlDocx("مستخرج نصي - مكتب المحامي", extractedText, docxFile)
                            android.widget.Toast.makeText(ctx, "تم الحفظ: ${docxFile.name}", android.widget.Toast.LENGTH_LONG).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("حفظ Word")
                    }
                }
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

                }
            }
            if (documents.isEmpty()) {
                item {
                    Text(
                        "لا توجد مستندات مؤرشفة حالياً.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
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

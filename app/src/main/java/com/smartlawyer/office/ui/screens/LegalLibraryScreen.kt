package com.smartlawyer.office.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.data.local.SmartLawyerDatabase
import com.smartlawyer.office.domain.ai.LocalLegalRagEngine
import com.smartlawyer.office.domain.ai.RetrievedLegalSource
import com.smartlawyer.office.domain.ai.YemenLawsIndexer
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar
import kotlinx.coroutines.launch

@Composable
fun LegalLibraryScreen(
    localLibraryPath: String,
    onChangeLibraryPath: (String) -> Unit,
    onSendToAiAssistant: (String) -> Unit,
    onToolbarAction: (String) -> Unit
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val db = remember { SmartLawyerDatabase.getInstance(ctx) }
    val indexer = remember { YemenLawsIndexer(ctx, db.libraryDao()) }
    val ragEngine = remember { LocalLegalRagEngine(db.libraryDao()) }

    var pathInput by remember(localLibraryPath) { mutableStateOf(localLibraryPath) }
    var isIndexing by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<RetrievedLegalSource>>(emptyList()) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            isIndexing = true
            statusMsg = "جاري فهرسة مجلد القوانين المختار..."
            scope.launch {
                val sum = indexer.indexDocumentTreeUri(treeUri) { p -> statusMsg = p }
                isIndexing = false
                statusMsg = "اكتملت فهرسة المكتبة: ${sum.filesCount} قانون/مرجع (${sum.articlesCount} مادة قانونية)"
            }
        }
    }

    Scaffold(topBar = { SmartLawyerActionToolbar(onActionTriggered = onToolbarAction) }) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad).imePadding().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("المكتبة القانونية والشرعية", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("مرجع القوانين اليمنية واللوائح التنفيذية والأحكام القضائية (فهرسة حتى 10 طبقات)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                OutlinedTextField(
                    value = pathInput,
                    onValueChange = { pathInput = it; onChangeLibraryPath(it) },
                    label = { Text("مسار المكتبة القانونية (Documents حتى 10 طبقات)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
            item {
                Button(
                    enabled = !isIndexing,
                    onClick = {
                        isIndexing = true
                        statusMsg = "جاري فهرسة مجلد Documents والمجلدات الفرعية..."
                        scope.launch {
                            val sum = indexer.indexFolderRecursive(indexer.defaultYemenLawsDir()) { p -> statusMsg = p }
                            isIndexing = false
                            statusMsg = "تمت فهرسة ${sum.filesCount} قانون/لائحة (${sum.articlesCount} مادة وفقرة)"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isIndexing) "جاري الفهرسة..." else "فهرسة مجلد Documents (حتى 10 طبقات)")
                }
            }
            item {
                OutlinedButton(
                    enabled = !isIndexing,
                    onClick = { folderPicker.launch(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("اختيار مجلد قوانين ومراجع شرعية من الهاتف")
                }
            }
            statusMsg?.let { msg ->
                item { Text(msg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) }
            }
            item { HorizontalDivider() }
            item {
                Text("البحث الفوري في نصوص القوانين والمواد المفهرسة", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("ابحث برقم المادة أو المصطلح القانوني...") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Button(
                        enabled = query.isNotBlank(),
                        onClick = {
                            scope.launch {
                                results = ragEngine.retrieveRelevantSources(query, "الجمهورية اليمنية", topK = 15)
                                if (results.isEmpty()) statusMsg = "لا توجد مواد مطابقة؛ تأكد من فهرسة مجلد القوانين أعلاه."
                            }
                        }
                    ) { Text("بحث") }
                }
            }
            items(results) { src ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${src.sourceTitle} • مادة (${src.articleNumber ?: "عام"}) • ص ${src.pageNumber}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(src.exactExcerpt, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                clipboard.setText(AnnotatedString("${src.sourceTitle} - مادة (${src.articleNumber ?: "عام"}):\n${src.exactExcerpt}"))
                                Toast.makeText(ctx, "تم نسخ نص المادة", Toast.LENGTH_SHORT).show()
                            }) { Text("نسخ المادة", fontSize = 12.sp) }
                            Button(onClick = {
                                onSendToAiAssistant("اشرح وفسّر هذا النص القانوني وكيفية الاستناد إليه:\n${src.sourceTitle} - مادة (${src.articleNumber ?: "عام"}):\n${src.exactExcerpt}")
                            }) { Text("تحليل بالمساعد الذكي", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }
}

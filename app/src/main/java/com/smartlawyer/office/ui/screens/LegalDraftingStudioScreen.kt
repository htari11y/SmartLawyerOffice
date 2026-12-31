package com.smartlawyer.office.ui.screens

import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar

private data class AiChatMessage(val isUser: Boolean, val text: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalDraftingStudioScreen(
    initialDraftText: String,
    citedReferences: List<String>,
    cases: List<CaseUiItem> = emptyList(),
    onIndexLibrary: () -> Unit = {},
    onGenerateWithAi: (caseId: Long?, country: String, court: String, docType: String, prompt: String) -> Unit,
    onExportWord: (title: String, body: String) -> Unit,
    onExportPdfAndPrint: (title: String, body: String) -> Unit,
    onToolbarAction: (String) -> Unit
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var activeTab by remember { mutableIntStateOf(0) }
    var country by remember { mutableStateOf("الجمهورية اليمنية") }
    var court by remember { mutableStateOf("المحكمة الابتدائية") }
    var docType by remember { mutableStateOf("استشارة / محرر قانوني") }
    var selectedCase by remember { mutableStateOf<CaseUiItem?>(null) }
    var expandCases by remember { mutableStateOf(false) }

    // حالة المحادثة الذكية
    var chatInput by remember { mutableStateOf("") }
    var attachedFileName by remember { mutableStateOf<String?>(null) }
    var attachedTextSnippet by remember { mutableStateOf("") }
    val chatMessages = remember {
        mutableStateListOf(
            AiChatMessage(false, "مرحباً بك في المساعد القانوني الذكي. اكتب سؤالك أو استشارتك في المربع أدناه، أو اختر أحد الخيارات السريعة.")
        )
    }

    // حالة الصياغة الرسمية
    var formalPrompt by remember { mutableStateOf("") }
    var draftBody by remember(initialDraftText) { mutableStateOf(initialDraftText) }

    // استقبال رد الذكاء الاصطناعي وإضافته تلقائياً للمحادثة والمسودة
    LaunchedEffect(initialDraftText) {
        if (initialDraftText.isNotBlank()) {
            if (chatMessages.lastOrNull()?.text != initialDraftText) {
                chatMessages.add(AiChatMessage(false, initialDraftText))
            }
            draftBody = initialDraftText
        }
    }

    val ocrAtt = remember { com.smartlawyer.office.domain.ai.ArabicDocumentOcrEngine(ctx) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val dName = runCatching { android.provider.DocumentsContract.getDocumentId(uri).substringAfterLast(":").substringAfterLast("/") }.getOrDefault("").ifBlank { uri.lastPathSegment ?: "مرفق" }
            attachedFileName = dName
            Toast.makeText(ctx, "جاري قراءة: $dName ...", Toast.LENGTH_SHORT).show()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                val txt = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val low = dName.lowercase()
                        when {
                            low.endsWith(".docx") -> ctx.contentResolver.openInputStream(uri)?.use { i -> org.apache.poi.xwpf.usermodel.XWPFDocument(i).use { d -> org.apache.poi.xwpf.extractor.XWPFWordExtractor(d).use { it.text.orEmpty().take(6000) } } }.orEmpty()
                            low.endsWith(".pdf") -> ocrAtt.extractTextFromPdfUri(uri, false).take(6000)
                            low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png") -> ocrAtt.extractTextFromImageUri(uri, true).take(6000)
                            else -> ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(6000) }.orEmpty()
                        }
                    }.getOrDefault("")
                }
                attachedTextSnippet = if (txt.isNotBlank()) "\n[محتوى المرفق ($dName)]:\n$txt" else "\n[مرفق: $dName]"
                Toast.makeText(ctx, if (txt.isNotBlank()) "تم استخراج ${txt.length} حرف من المرفق" else "تم إرفاق: $dName", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun sendQuestion(questionText: String, modeLabel: String = docType) {
        val clean = questionText.trim()
        if (clean.isBlank()) return
        val displayMsg = if (attachedFileName != null) "$clean\n📎 مرفق: $attachedFileName" else clean
        chatMessages.add(AiChatMessage(true, displayMsg))
        val fullQuery = clean + attachedTextSnippet
        chatInput = ""
        attachedFileName = null
        attachedTextSnippet = ""
        onGenerateWithAi(selectedCase?.caseId, country, court, modeLabel, fullQuery)
    }

    Scaffold(topBar = { SmartLawyerActionToolbar(onActionTriggered = onToolbarAction) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).imePadding()) {
            // شريط التبويب العلوي: محادثة ذكية / صياغة رسمية
            TabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("المساعد الذكي (سؤال وجواب)", fontWeight = FontWeight.Bold, fontSize = 13.sp) })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("الصياغة الرسمية المنظمة", fontWeight = FontWeight.Bold, fontSize = 13.sp) })
            }

            // شريط ربط القضية وفهرسة المكتبة المشترك
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1.4f)) {
                    OutlinedButton(onClick = { expandCases = true }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(selectedCase?.let { "قضية: ${it.caseNumber}/${it.year} - ${it.clientName}" } ?: "ربط بقضية (اختياري)", fontSize = 12.sp, maxLines = 1)
                    }
                    DropdownMenu(expanded = expandCases, onDismissRequest = { expandCases = false }) {
                        DropdownMenuItem(text = { Text("استشارة عامة (بدون قضية)") }, onClick = { selectedCase = null; expandCases = false })
                        cases.forEach { c ->
                            DropdownMenuItem(
                                text = { Text("قضية ${c.caseNumber}/${c.year} — ${c.clientName}") },
                                onClick = { selectedCase = c; if (c.courtName.isNotBlank()) court = c.courtName; expandCases = false }
                            )
                        }
                    }
                }
                OutlinedButton(onClick = onIndexLibrary, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {

Text("فهرسة المكتبة", fontSize = 11.sp, maxLines = 1)
}
}
if (activeTab == 0) {
// التبويب الأول: واجهة المحادثة التفاعلية مثل تطبيقات الذكاء الاصطناعي
Row(
modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 2.dp),
horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
val presets = listOf(
"استشارة قانونية" to "قدّم لي رأياً قانونياً مفصلاً مدعماً بالمواد القانونية حول: ",
"عريضة دعوى" to "صغ عريضة دعوى قضائية رسمية متكاملة الأركان حول: ",
"مذكرة دفاع" to "أعد مذكرة دفاع ورد قانوني رصين حول: ",
"طلب صورة حكم" to "صغ طلباً رسمياً موجهاً لرئيس المحكمة لاستخراج صورة طبق الأصل من الحكم في: ",
"تلخيص القضية" to "لخّص وقائع هذه القضية ونقاط القوة والضعف والطلبات الختامية."
)
presets.forEach { (label, prefix) ->
AssistChip(
onClick = {
docType = label
if (label == "تلخيص القضية" && selectedCase != null) {
sendQuestion(prefix, label)
} else {
chatInput = prefix
}
},
label = { Text(label, fontSize = 11.sp) }
)
}
}
LazyColumn(
modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
verticalArrangement = Arrangement.spacedBy(8.dp)
) {
items(chatMessages) { msg ->
val bg = if (msg.isUser) MaterialTheme.colorScheme.primaryContainer else Color(0xFFF1F5F9)
val align = if (msg.isUser) Alignment.End else Alignment.Start
Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = align) {
Surface(
shape = RoundedCornerShape(12.dp),
color = bg,
modifier = Modifier.fillMaxWidth(0.92f)
) {
Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
Text(
text = if (msg.isUser) "أنت:" else "المساعد القانوني:",
fontWeight = FontWeight.Bold,
fontSize = 11.sp,
color = MaterialTheme.colorScheme.primary
)
Text(text = msg.text, fontSize = 13.sp, color = Color.Black)
if (!msg.isUser && msg.text.length > 40) {
Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
TextButton(onClick = {
clipboard.setText(AnnotatedString(msg.text))
Toast.makeText(ctx, "تم نسخ الرد", Toast.LENGTH_SHORT).show()
}, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
Text("نسخ", fontSize = 11.sp)
}
TextButton(onClick = { onExportWord("رد_المساعد_القانوني", msg.text) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
Text("Word", fontSize = 11.sp)
}
TextButton(onClick = { onExportPdfAndPrint("رد_المساعد_القانوني", msg.text) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
Text("PDF", fontSize = 11.sp)
}
}
}
}
}
}
}
}
if (attachedFileName != null) {
Text("📎 مرفق جاهز: $attachedFileName", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp))
}
// مربع إدخال السؤال أسفل الشاشة مع زر الإرفاق وزر الإرسال
Surface(shadowElevation = 6.dp, color = Color.White) {
Row(
modifier = Modifier.fillMaxWidth().padding(8.dp),
verticalAlignment = Alignment.CenterVertically,
horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
OutlinedButton(
onClick = { filePicker.launch(arrayOf("*/*")) },
contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
) {
Text("📎", fontSize = 16.sp)
}
OutlinedTextField(
value = chatInput,
onValueChange = { chatInput = it },
placeholder = { Text("اكتب سؤالك أو طلبك القانوني هنا...", fontSize = 13.sp) },
modifier = Modifier.weight(1f),
maxLines = 4
)
Button(
onClick = { sendQuestion(chatInput) },
enabled = chatInput.isNotBlank(),
contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
) {
Text("إرسال", fontWeight = FontWeight.Bold, fontSize = 13.sp)
}
}
}
} else {
// التبويب الثاني: الصياغة الرسمية المنظمة
Column(
modifier = Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
verticalArrangement = Arrangement.spacedBy(8.dp)
) {
OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("الدولة") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
OutlinedTextField(value = court, onValueChange = { court = it }, label = { Text("المحكمة المختصة") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
OutlinedTextField(value = docType, onValueChange = { docType = it }, label = { Text("نوع المحرر") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
OutlinedTextField(value = formalPrompt, onValueChange = { formalPrompt = it }, label = { Text("الوقائع والطلبات") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
Button(
onClick = { onGenerateWithAi(selectedCase?.caseId, country, court, docType, formalPrompt) },
enabled = formalPrompt.isNotBlank(),
modifier = Modifier.fillMaxWidth()
) { Text("صياغة المحرر بالذكاء الاصطناعي") }
OutlinedTextField(value = draftBody, onValueChange = { draftBody = it }, label = { Text("المسودة القانونية") }, modifier = Modifier.fillMaxWidth(), minLines = 7)
if (citedReferences.isNotEmpty()) {
Text("المراجع القانونية المستشهد بها:", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF2F855A))
citedReferences.forEach { ref -> Text("• $ref", fontSize = 12.sp) }
}
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
Button(onClick = { onExportWord("مذكرة_قانونية", draftBody) }, enabled = draftBody.isNotBlank(), modifier = Modifier.weight(1f)) { Text("تصدير Word") }
OutlinedButton(onClick = { onExportPdfAndPrint("مذكرة_قانونية", draftBody) }, enabled = draftBody.isNotBlank(), modifier = Modifier.weight(1f)) { Text("طباعة PDF") }
}
}
}
}
}
}

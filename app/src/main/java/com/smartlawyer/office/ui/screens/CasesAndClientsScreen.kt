package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api

data class CaseUiItem(
    val caseId: Long,
    val caseNumber: String,
    val year: Int,
    val clientName: String,
    val courtName: String,
    val judgeName: String,
    val stage: String,
    val status: String,
    val opponentsInfo: String = "",
    val clientCapacity: String = "مدعي",
    val subject: String = ""
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CasesAndClientsScreen(
    cases: List<CaseUiItem>,
    clients: List<com.smartlawyer.office.data.local.ClientEntity> = emptyList(),
    onAddNewCase: (number: String, year: String, client: String, court: String, judge: String, subject: String, opponents: String, capacity: String) -> Unit,
    onEditCase: (caseId: Long, number: String, year: String, client: String, capacity: String, court: String, judge: String, subject: String, opponents: String) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onDeleteCase: (Long) -> Unit = {},
    onSelectCase: (Long) -> Unit,
    onToolbarAction: (String) -> Unit,
    dataNotice: String? = null,
    onPrintSelected: (List<Long>) -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    val screenCtx = androidx.compose.ui.platform.LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var editingCase by remember { mutableStateOf<CaseUiItem?>(null) }
    var selectedCaseIds by remember { mutableStateOf(setOf<Long>()) }
    var selectionMode by remember { mutableStateOf(false) }

    val filteredCases = remember(searchQuery, cases) {
        if (searchQuery.isBlank()) {
            cases
        } else {
            cases.filter {
                it.caseNumber.contains(searchQuery, ignoreCase = true) ||
                    it.clientName.contains(searchQuery, ignoreCase = true) ||
                    it.courtName.contains(searchQuery, ignoreCase = true) ||
        it.opponentsInfo.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    if (showAddDialog || editingCase != null) {
        AddCaseDialog(
            initialCase = editingCase,
            clients = clients,
            onDismiss = { showAddDialog = false; editingCase = null },
            onConfirm = { number, year, client, capacity, court, judge, subject, opponents ->
                val target = editingCase
                if (target == null) onAddNewCase(number, year, client, court, judge, subject, opponents, capacity)
                else onEditCase(target.caseId, number, year, client, capacity, court, judge, subject, opponents)
                showAddDialog = false; editingCase = null
            }
        )
    }

    Scaffold(
        topBar = {
            SmartLawyerActionToolbar(
                onActionTriggered = { action ->
                    when (action) {
                        "ADD" -> { editingCase = null; showAddDialog = true }
                        "EDIT" -> {
                            val found = cases.firstOrNull { it.caseId in selectedCaseIds } ?: cases.firstOrNull()
                            if (found != null) editingCase = found
                            else android.widget.Toast.makeText(screenCtx, "لا توجد قضايا للتعديل", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        "DELETE" -> {
                            val id = selectedCaseIds.firstOrNull()
                            if (id != null) { onDeleteCase(id); selectedCaseIds = emptySet(); selectionMode = false }
                            else android.widget.Toast.makeText(screenCtx, "حدد قضية بالضغط المطوّل أولاً لحذفها", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        "PRINT" -> onPrintSelected(selectedCaseIds.toList())
                        else -> onToolbarAction(action)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة قضية جديدة")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding).imePadding()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "سجل القضايا",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            if (!dataNotice.isNullOrBlank()) {
                Text(
                    text = dataNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text("بحث برقم القضية، الموكل، الخصم، أو المحكمة...")
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp)
            )

            if (selectionMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("المحدد: ${selectedCaseIds.size}", modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        selectedCaseIds = filteredCases.map { it.caseId }.toSet()
                    }) { Text("الكل") }
                    OutlinedButton(onClick = {
                        val ids = filteredCases.map { it.caseId }.toSet()
                        selectedCaseIds = ids - selectedCaseIds
                    }) { Text("عكس") }
                    OutlinedButton(onClick = {
                        selectedCaseIds = emptySet()
                        selectionMode = false
                    }) { Text("إلغاء") }

                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 72.dp)
            ) {
                items(filteredCases, key = { it.caseId }) { item ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (item.caseId in selectedCaseIds)
                                    MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth().combinedClickable(
                                onClick = {
                                    if (selectionMode) {
                                        selectedCaseIds = if (item.caseId in selectedCaseIds)
                                            selectedCaseIds - item.caseId
                                        else selectedCaseIds + item.caseId
                                        if (selectedCaseIds.isEmpty()) selectionMode = false
                                    } else onSelectCase(item.caseId)
                                },
                                onLongClick = {
                                    selectionMode = true
                                    selectedCaseIds = selectedCaseIds + item.caseId
                                }
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "قضية رقم: ${item.caseNumber} / ${item.year}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    AssistChip(
                                        onClick = { },
                                        label = {
                                            Text(item.stage, fontSize = 11.sp)
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = Color.Gray
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "الموكل: ${item.clientName} (${item.clientCapacity})",
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                if (item.opponentsInfo.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "الخصم: ${item.opponentsInfo}",
                            fontSize = 13.sp,
                            color = Color(0xFF8B3A3A),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Gavel,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = Color.Gray
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "${item.courtName} • القاضي: ${item.judgeName}",
                                        fontSize = 12.sp,
                                        color = Color.DarkGray,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (item.caseId in selectedCaseIds) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCaseDialog(
    initialCase: CaseUiItem? = null,
    clients: List<com.smartlawyer.office.data.local.ClientEntity> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, String, String, String, String) -> Unit
) {
    var caseNumber by remember { mutableStateOf(initialCase?.caseNumber ?: "") }
    var year by remember { mutableStateOf(initialCase?.year?.toString() ?: "2026") }
    var clientName by remember { mutableStateOf(initialCase?.clientName ?: "") }
    var clientCapacity by remember { mutableStateOf(initialCase?.clientCapacity ?: "مدعي") }
    var selectedClientPhone by remember { mutableStateOf("") }
    var clientDropdownExpanded by remember { mutableStateOf(false) }
    val dialogContext = androidx.compose.ui.platform.LocalContext.current
    var courtName by remember { mutableStateOf(initialCase?.courtName ?: "") }
    var opponentsInfo by remember { mutableStateOf(initialCase?.opponentsInfo ?: "") }
    var judgeName by remember { mutableStateOf(initialCase?.judgeName ?: "") }
    var subject by remember { mutableStateOf(initialCase?.subject ?: "") }
    val validYear = year.toIntOrNull()?.let { it in 1..9999 } == true

    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(if (initialCase == null) "تسجيل قضية جديدة" else "تعديل بيانات القضية", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = caseNumber,
                        onValueChange = { caseNumber = it },
                        label = { Text("رقم القضية") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = year,
                        onValueChange = { year = it.filter(Char::isDigit).take(4) },
                        label = { Text("السنة") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        isError = year.isNotBlank() && !validYear
                    )
                }
                ExposedDropdownMenuBox(
                    expanded = clientDropdownExpanded,
                    onExpandedChange = {
                        if (clients.isNotEmpty()) clientDropdownExpanded = !clientDropdownExpanded
                    }
                ) {
                    OutlinedTextField(
                        value = clientName,
                        onValueChange = { clientName = it },
                        label = { Text("اسم الموكل") },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        trailingIcon = {
                            if (clients.isNotEmpty()) {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientDropdownExpanded)
                            }
                        },
                        singleLine = true
                    )
                    if (clients.isNotEmpty()) {
                        ExposedDropdownMenu(
                            expanded = clientDropdownExpanded,
                            onDismissRequest = { clientDropdownExpanded = false }
                        ) {
                            clients.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.fullName) },
                                    onClick = {
                                        clientName = c.fullName
                                        selectedClientPhone = c.phone
                                        clientDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                if (selectedClientPhone.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val intent = android.content.Intent(android.content.Intent.ACTION_DIAL)
                            intent.data = android.net.Uri.parse("tel:${selectedClientPhone.trim()}")
                            dialogContext.startActivity(intent)
                        }, modifier = Modifier.weight(1f)) {
                            Text("📞 اتصال")
                        }
                        OutlinedButton(onClick = {
                            val digits = selectedClientPhone.filter { it.isDigit() }
                            val intl = when {
                                digits.startsWith("967") -> digits
                                digits.startsWith("0") -> "967" + digits.drop(1)
                                else -> "967" + digits
                            }
                            val wa = android.content.Intent(android.content.Intent.ACTION_VIEW)
                            wa.data = android.net.Uri.parse("https://wa.me/$intl")
                            dialogContext.startActivity(wa)
                        }, modifier = Modifier.weight(1f)) {
                            Text("💬 واتساب")
                        }
                    }
                }
                OutlinedTextField(value = clientCapacity, onValueChange = { clientCapacity = it }, label = { Text("صفته (مدعي / مدعى عليه / مستأنف...)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(
                    value = courtName,
                    onValueChange = { courtName = it },
                    label = { Text("المحكمة / النيابة") },
                    singleLine = true
                )
                OutlinedTextField(

                    value = opponentsInfo,

                    onValueChange = { opponentsInfo = it },

                    label = { Text("اسم الخصم / أسماء الخصوم") },

                    modifier = Modifier.fillMaxWidth(),

                    maxLines = 2

                )

                OutlinedTextField(

                    value = judgeName,
                    onValueChange = { judgeName = it },
                    label = { Text("اسم القاضي") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("موضوع الدعوى") },
                    maxLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        caseNumber.trim(),
                        year,
                        clientName.trim(),
                        clientCapacity.trim().ifEmpty { "مدعي" },
                        courtName.trim(),
                        judgeName.trim(),
                        subject.trim(),
                        opponentsInfo.trim()
                    )
                },
                enabled = caseNumber.isNotBlank() &&
                    clientName.isNotBlank() &&
                    validYear
            ) {
                Text("حفظ القضية")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

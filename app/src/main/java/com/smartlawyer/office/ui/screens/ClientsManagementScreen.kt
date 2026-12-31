package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.data.local.*
import com.smartlawyer.office.data.repository.ClientDraftInput
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import android.provider.ContactsContract

@Composable
fun ClientsManagementScreen(
    clients: List<ClientEntity>,
    searchQuery: String,
    selectedClient: ClientEntity?,
    clientCases: List<CaseEntity>,
    caseCounts: List<ClientCaseStatusCount>,
    auditLogs: List<ClientAuditLogEntity>,
    onSearchChange: (String) -> Unit,
    onSelectClient: (ClientEntity?) -> Unit,
    onSaveNew: (ClientDraftInput) -> Unit,
    onSaveEdit: (Long, ClientDraftInput) -> Unit,
    onArchive: (Long) -> Unit,
    onToolbarAction: (String) -> Unit
) {
    val screenCtx = androidx.compose.ui.platform.LocalContext.current
    var editingClient by remember { mutableStateOf<ClientEntity?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var selMode by remember { mutableStateOf(false) }
    var selClientIds by remember { mutableStateOf(setOf<Long>()) }

    if (showForm) {
        ClientFormDialog(
            initial = editingClient,
            onDismiss = { showForm = false; editingClient = null },
            onSubmit = { draft ->
                val target = editingClient
                if (target == null) onSaveNew(draft) else onSaveEdit(target.clientId, draft)
                showForm = false
                editingClient = null
            }
        )
    }

    Scaffold(topBar = { SmartLawyerActionToolbar(onActionTriggered = { act ->
        when (act) {
            "ADD" -> { editingClient = null; showForm = true }
            "EDIT" -> { val t = selectedClient ?: clients.firstOrNull(); if (t != null) { editingClient = t; showForm = true } else android.widget.Toast.makeText(screenCtx, "لا يوجد موكلون للتعديل", android.widget.Toast.LENGTH_SHORT).show() }
            "DELETE" -> if (selectedClient != null) { onArchive(selectedClient.clientId); onSelectClient(null) } else android.widget.Toast.makeText(screenCtx, "اختر موكلاً أولاً لحذفه/أرشفته", android.widget.Toast.LENGTH_SHORT).show()
            else -> onToolbarAction(act)
        }
    }) }) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text("إدارة بيانات الموكلين", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    label = { Text("بحث بالاسم أو الرقم التسلسلي أو الهاتف أو الهوية") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(onClick = { editingClient = null; showForm = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("+ تسجيل موكل جديد")
                }
            }
            items(clients, key = { "client_${it.clientId}" }) { c ->
                val cardContext = androidx.compose.ui.platform.LocalContext.current
                @OptIn(ExperimentalFoundationApi::class) val cardMod = Modifier.fillMaxWidth().combinedClickable(onClick = { if (selMode) { selClientIds = if (c.clientId in selClientIds) selClientIds - c.clientId else selClientIds + c.clientId; if (selClientIds.isEmpty()) selMode = false } else onSelectClient(c) }, onLongClick = { selMode = true; selClientIds = selClientIds + c.clientId; onSelectClient(c) })
                Card(modifier = cardMod) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("#${c.serialNumber} • ${c.fullName}", fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${c.clientType}${if (c.isArchived) " • مؤرشف" else ""}${if (c.phone.isNotBlank()) " • ${c.phone}" else ""}", fontSize = 12.sp, modifier = Modifier.weight(1f))
                            if (c.phone.isNotBlank()) {
                                androidx.compose.material3.TextButton(onClick = {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_DIAL)
                                    intent.data = android.net.Uri.parse("tel:${c.phone.trim()}")
                                    cardContext.startActivity(intent)
                                }) { Text("📞", fontSize = 14.sp) }
                                androidx.compose.material3.TextButton(onClick = {
                                    val digits = c.phone.filter { it.isDigit() }
                                    val intl = when {
                                        digits.startsWith("967") -> digits
                                        digits.startsWith("0") -> "967" + digits.drop(1)
                                        else -> "967" + digits
                                    }
                                    val wa = android.content.Intent(android.content.Intent.ACTION_VIEW)
                                    wa.data = android.net.Uri.parse("https://wa.me/$intl")
                                    cardContext.startActivity(wa)
                                }) { Text("💬", fontSize = 14.sp) }
                            }
                        }
                    }
                }
            }
            selectedClient?.let { c ->
                item {
                    HorizontalDivider()
                    Text("ملف الموكل #${c.serialNumber}: ${c.fullName}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("النوع: ${c.clientType} | القضايا المرتبطة: ${clientCases.size}", fontSize = 13.sp)
                    if (caseCounts.isNotEmpty()) {
                        Text("الحالات: " + caseCounts.joinToString(" • ") { "${it.status}: ${it.total}" }, fontSize = 12.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { editingClient = c; showForm = true }, modifier = Modifier.weight(1f)) { Text("تعديل البيانات") }
                        if (!c.isArchived) {
                            OutlinedButton(onClick = { onArchive(c.clientId) }, modifier = Modifier.weight(1f)) { Text("أرشفة الموكل") }
                        }
                    }
                }
                items(clientCases, key = { "case_${it.caseId}" }) { cs ->
                    Text("• قضية ${cs.caseNumber}/${cs.registrationYear} — ${cs.status}", fontSize = 13.sp)
                }
                if (auditLogs.isNotEmpty()) {
                    item { Text("سجل التعديلات المهمة:", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    items(auditLogs, key = { "log_${it.logId}" }) { lg ->
                        Text("- ${lg.fieldName}: ${lg.oldValue ?: "فارغ"} ← ${lg.newValue ?: "فارغ"}", fontSize = 12.sp)
                    }
                }
            }
        }
        com.smartlawyer.office.ui.components.FloatingSelectionPill(
            selectedCount = selClientIds.size,
            onSelectAll = { selClientIds = clients.map { it.clientId }.toSet() },
            onInvertSelection = { selClientIds = clients.map { it.clientId }.toSet() - selClientIds; if (selClientIds.isEmpty()) selMode = false },
            onClearSelection = { selClientIds = emptySet(); selMode = false },
            modifier = Modifier.align(Alignment.TopCenter)
        )
        }
    }
}

@Composable
private fun ClientFormDialog(
    initial: ClientEntity?,
    onDismiss: () -> Unit,
    onSubmit: (ClientDraftInput) -> Unit
) {
    var fullName by remember { mutableStateOf(initial?.fullName ?: "") }
    var clientType by remember { mutableStateOf(initial?.clientType ?: ClientTypes.NATURAL) }
    var nationality by remember { mutableStateOf(initial?.nationality ?: "") }
    var idType by remember { mutableStateOf(initial?.idType ?: "") }
    var nationalId by remember { mutableStateOf(initial?.nationalId ?: "") }
    var profession by remember { mutableStateOf(initial?.professionOrRole ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var secondaryPhone by remember { mutableStateOf(initial?.secondaryPhone ?: "") }
    val clientDialogContext = androidx.compose.ui.platform.LocalContext.current
    val primaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                val number = resolvePhoneFromUri(clientDialogContext, uri)
                if (!number.isNullOrBlank()) phone = number
            }
        }
    }
    val secondaryContactPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                val number = resolvePhoneFromUri(clientDialogContext, uri)
                if (!number.isNullOrBlank()) secondaryPhone = number
            }
        }
    }
    var email by remember { mutableStateOf(initial?.email ?: "") }
    var address by remember { mutableStateOf(initial?.address ?: "") }
    var companyName by remember { mutableStateOf(initial?.companyName ?: "") }
    var repName by remember { mutableStateOf(initial?.legalRepresentativeName ?: "") }
    var repRole by remember { mutableStateOf(initial?.legalRepresentativeRole ?: "") }
    var repContact by remember { mutableStateOf(initial?.legalRepresentativeContact ?: "") }
    var showPoa by remember { mutableStateOf(initial?.powerOfAttorneyNumber != null) }
    var poaNo by remember { mutableStateOf(initial?.powerOfAttorneyNumber ?: "") }
    var poaDate by remember { mutableStateOf(initial?.powerOfAttorneyDate ?: "") }
    var poaIssuer by remember { mutableStateOf(initial?.powerOfAttorneyIssuer ?: "") }
    var poaNotes by remember { mutableStateOf(initial?.powerOfAttorneyNotes ?: "") }

    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "تسجيل موكل جديد" else "تعديل بيانات الموكل #${initial.serialNumber}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("الاسم الكامل / الرباعي *") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = clientType == ClientTypes.NATURAL, onClick = { clientType = ClientTypes.NATURAL }, label = { Text(ClientTypes.NATURAL) })
                    FilterChip(selected = clientType == ClientTypes.LEGAL_ENTITY, onClick = { clientType = ClientTypes.LEGAL_ENTITY }, label = { Text(ClientTypes.LEGAL_ENTITY) })
                }
                if (clientType == ClientTypes.LEGAL_ENTITY) {
                    OutlinedTextField(value = companyName, onValueChange = { companyName = it }, label = { Text("اسم الشركة أو المؤسسة") }, singleLine = true)
                    OutlinedTextField(value = repName, onValueChange = { repName = it }, label = { Text("اسم الممثل القانوني") }, singleLine = true)
                    OutlinedTextField(value = repRole, onValueChange = { repRole = it }, label = { Text("صفة الممثل القانوني") }, singleLine = true)
                    OutlinedTextField(value = repContact, onValueChange = { repContact = it }, label = { Text("تواصل الممثل القانوني") }, singleLine = true)
                }
                OutlinedTextField(value = nationality, onValueChange = { nationality = it }, label = { Text("الجنسية (اختياري)") }, singleLine = true)
                OutlinedTextField(value = idType, onValueChange = { idType = it }, label = { Text("نوع الهوية (اختياري)") }, singleLine = true)
                OutlinedTextField(value = nationalId, onValueChange = { nationalId = it }, label = { Text("رقم الهوية أو الجواز (اختياري)") }, singleLine = true)
                OutlinedTextField(value = profession, onValueChange = { profession = it }, label = { Text("المهنة أو الصفة (اختياري)") }, singleLine = true)
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("الهاتف الأساسي (اختياري)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { primaryContactPicker.launch(
                            android.content.Intent(
                                android.content.Intent.ACTION_PICK,
                                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                            )
                        ) }) {
                            Icon(androidx.compose.material.icons.Icons.Default.Call, contentDescription = "جلب من جهات الاتصال")
                        }
                    }
                )
                OutlinedTextField(
                    value = secondaryPhone,
                    onValueChange = { secondaryPhone = it },
                    label = { Text("هاتف إضافي (اختياري)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { secondaryContactPicker.launch(
                            android.content.Intent(
                                android.content.Intent.ACTION_PICK,
                                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                            )
                        ) }) {
                            Icon(androidx.compose.material.icons.Icons.Default.Call, contentDescription = "جلب من جهات الاتصال")
                        }
                    }
                )
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("البريد الإلكتروني (اختياري)") }, singleLine = true)
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان التفصيلي (اختياري)") })
                TextButton(onClick = { showPoa = !showPoa }) {
                    Text(if (showPoa) "إخفاء بيانات الوكالة (اختياري)" else "+ إضافة بيانات وكالة (اختياري)")
                }
                if (showPoa) {
                    OutlinedTextField(value = poaNo, onValueChange = { poaNo = it }, label = { Text("رقم الوكالة") }, singleLine = true)
                    OutlinedTextField(value = poaDate, onValueChange = { poaDate = it }, label = { Text("تاريخ الوكالة") }, singleLine = true)
                    OutlinedTextField(value = poaIssuer, onValueChange = { poaIssuer = it }, label = { Text("جهة تحرير الوكالة") }, singleLine = true)
                    OutlinedTextField(value = poaNotes, onValueChange = { poaNotes = it }, label = { Text("ملاحظات الوكالة") })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = fullName.trim().isNotEmpty(),
                onClick = {
                    onSubmit(
                        ClientDraftInput(
                            fullName = fullName,
                            clientType = clientType,
                            nationality = nationality,
                            idType = idType,
                            nationalId = nationalId,
                            professionOrRole = profession,
                            phone = phone,
                            secondaryPhone = secondaryPhone,
                            email = email,
                            address = address,
                            companyName = companyName,
                            legalRepresentativeName = repName,
                            legalRepresentativeRole = repRole,
                            legalRepresentativeContact = repContact,
                            powerOfAttorneyNumber = poaNo,
                            powerOfAttorneyDate = poaDate,
                            powerOfAttorneyIssuer = poaIssuer,
                            powerOfAttorneyNotes = poaNotes
                        )
                    )
                }
            ) { Text("حفظ") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

/** يستخرج رقم هاتف من URI جهة اتصال — بعدة استراتيجيات. */
private fun resolvePhoneFromUri(
    context: android.content.Context,
    uri: android.net.Uri
): String? {
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                if (index >= 0) cursor.getString(index)?.trim()?.takeIf { it.isNotBlank() }
                else null
            } else null
        }
    }.getOrNull()
}

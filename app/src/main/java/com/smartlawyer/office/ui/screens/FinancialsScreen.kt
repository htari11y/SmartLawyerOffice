@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.smartlawyer.office.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar
import java.text.NumberFormat
import java.util.Locale

data class FinancialItemUi(
    val transId: Long,
    val receiptNumber: String,
    val clientAndCase: String,
    val description: String,
    val amount: Double,
    val isReceipt: Boolean,
    val dateFormatted: String,
    val caseId: Long = 0L,
    val accountNumber: String = "000",
    val clientName: String = "حساب مالي عام",
    val transDateMillis: Long = System.currentTimeMillis(),
    val currencyCode: String = "YER",
    val exchangeRate: Double = 1.0,
    val amountInYer: Double = amount,
    val voucherCategory: String = if (isReceipt) "RECEIPT" else "EXPENSE"
)

data class CaseFeeSummaryUi(
    val caseId: Long,
    val caseNumber: String,
    val year: Int,
    val clientName: String,
    val courtName: String,
    val agreedFees: Double,
    val advancePayment: Double,
    val totalCollected: Double,
    val totalExpenses: Double,
    val remainingBalance: Double
)

@Composable
fun FinancialsScreen(
    totalAgreed: Double,
    totalCollected: Double,
    totalExpenses: Double,
    transactions: List<FinancialItemUi>,
    cases: List<CaseUiItem> = emptyList(),
    caseFeeSummaries: List<CaseFeeSummaryUi> = emptyList(),
    onAddTransaction: (isReceipt: Boolean, amount: Double, desc: String, receiptNo: String, caseId: Long, currencyCode: String, exchangeRate: Double, voucherCategory: String) -> Unit,
    onUpdateTransaction: (transId: Long, isReceipt: Boolean, amount: Double, desc: String, receiptNo: String, caseId: Long, currencyCode: String, exchangeRate: Double, voucherCategory: String) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onDeleteTransaction: (Long) -> Unit = {},
    onUpdateCaseFees: (caseId: Long, agreedFees: Double, advancePayment: Double) -> Unit = { _, _, _ -> },
    fetchNextVoucherNo: suspend (String, Long) -> String = { _, _ -> "001" },
    onPrintVouchers: (List<FinancialItemUi>, String, String, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    onPrintCaseFeesReport: (CaseFeeSummaryUi?) -> Unit = {},
    onToolbarAction: (String) -> Unit,
    dataNotice: String? = null
) {
    val ctx = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showVoucherDialog by remember { mutableStateOf(false) }
    var voucherCategoryMode by remember { mutableStateOf("RECEIPT") }
    var editingVoucher by remember { mutableStateOf<FinancialItemUi?>(null) }
    var previewVoucher by remember { mutableStateOf<FinancialItemUi?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showPrintMenuDialog by remember { mutableStateOf(false) }
    var editingCaseFee by remember { mutableStateOf<CaseFeeSummaryUi?>(null) }
    var selectedCaseDetail by remember { mutableStateOf<CaseFeeSummaryUi?>(null) }

    val remainingBalance = (totalAgreed - totalCollected).coerceAtLeast(0.0)
    val netProfit = totalCollected - totalExpenses

    fun shareVouchersText(itemsToShare: List<FinancialItemUi>) {
        if (itemsToShare.isEmpty()) return
        val body = buildString {
            appendLine("=== مكتب المحامي الذكي — بيان مالي ===")
            itemsToShare.forEach { t ->
                val catLabel = when (t.voucherCategory) {
                    "EXPENSE" -> "سند صرف"
                    "CONFIRMATION" -> "سند مصادقة رصيد"
                    else -> "سند قبض أتعاب"
                }
                appendLine("• $catLabel رقم #${t.receiptNumber} (${t.dateFormatted})")
                appendLine("  الجهة/القضية: ${t.clientAndCase}")
                appendLine("  المبلغ: ${formatAmount(t.amount)} ${currencyArabicName(t.currencyCode)}")
                if (t.currencyCode != "YER") {
                    appendLine("  سعر الصرف: ${formatAmount(t.exchangeRate)} | المعادل باليمني: ${formatAmount(t.amountInYer)} ر.ي")
                }
                appendLine("  البيان: ${t.description}")
                appendLine("----------------------------")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "بيان مالي - مكتب المحامي الذكي")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        ctx.startActivity(Intent.createChooser(intent, "مشاركة السند عبر"))
    }

    if (showVoucherDialog || editingVoucher != null) {
        VoucherDialog(
            initial = editingVoucher,
            voucherCategory = editingVoucher?.voucherCategory ?: voucherCategoryMode,
            cases = cases,
            fetchNextVoucherNo = fetchNextVoucherNo,
            onDismiss = { showVoucherDialog = false; editingVoucher = null },
            onSave = { amount, description, receiptNumber, caseId, currencyCode, exchangeRate, category ->
                val isRec = category != "EXPENSE"
                val target = editingVoucher
                if (target == null) onAddTransaction(isRec, amount, description, receiptNumber, caseId, currencyCode, exchangeRate, category)
                else onUpdateTransaction(target.transId, isRec, amount, description, receiptNumber, caseId, currencyCode, exchangeRate, category)
                showVoucherDialog = false; editingVoucher = null
            }
        )
    }

    previewVoucher?.let { item ->
        val catLabel = when (item.voucherCategory) {
            "EXPENSE" -> "سند صرف ومصروفات قضائية"
            "CONFIRMATION" -> "سند مصادقة رصيد مالي"
            else -> "سند قبض أتعاب"
        }
        AlertDialog(
            onDismissRequest = { previewVoucher = null },
            title = { Text("$catLabel #${item.receiptNumber}", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("التاريخ: ${item.dateFormatted}", fontSize = 13.sp)
                    Text("القضية / الحساب: ${item.clientAndCase}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    HorizontalDivider()
                    Text("المبلغ: ${formatAmount(item.amount)} ${currencyArabicName(item.currencyCode)}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (item.voucherCategory == "EXPENSE") Color(0xFFC53030) else Color(0xFF2F855A))
                    if (item.currencyCode != "YER") {
                        Text("سعر الصرف للقيد: ${formatAmount(item.exchangeRate)} ر.ي", fontSize = 13.sp)
                        Text("المعادل بالريال اليمني: ${formatAmount(item.amountInYer)} ر.ي", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("البيان: ${item.description}", fontSize = 14.sp)
                    HorizontalDivider()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { previewVoucher = null; onPrintVouchers(listOf(item), "$catLabel رقم #${item.receiptNumber}", "", "", item.voucherCategory == "CONFIRMATION") }, modifier = Modifier.weight(1f)) { Text("طباعة PDF", fontSize = 12.sp) }
                        OutlinedButton(onClick = { shareVouchersText(listOf(item)) }, modifier = Modifier.weight(1f)) { Text("مشاركة", fontSize = 12.sp) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { previewVoucher = null; editingVoucher = item }, modifier = Modifier.weight(1f)) { Text("تعديل", fontSize = 12.sp) }
                        OutlinedButton(onClick = { previewVoucher = null; onDeleteTransaction(item.transId) }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC53030)), modifier = Modifier.weight(1f)) { Text("حذف", fontSize = 12.sp) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { previewVoucher = null }) { Text("إغلاق") } }
        )
    }

    if (showPrintMenuDialog) {
        var sDate by remember { mutableStateOf("") }
        var eDate by remember { mutableStateOf("") }
        var fCase by remember { mutableStateOf<CaseUiItem?>(null) }
        var expCase by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showPrintMenuDialog = false },
            title = { Text("طباعة كشوفات الحساب والمصادقات", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الفترة الزمنية (yyyy/MM/dd):", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = sDate, onValueChange = { sDate = it }, label = { Text("من تاريخ", fontSize = 11.sp) }, placeholder = { Text("2026/01/01") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = eDate, onValueChange = { eDate = it }, label = { Text("إلى تاريخ", fontSize = 11.sp) }, placeholder = { Text("2026/12/31") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    if (cases.isNotEmpty()) {
                        Box {
                            OutlinedButton(onClick = { expCase = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(fCase?.let { "حساب القضية: ${it.caseNumber}/${it.year} - ${it.clientName}" } ?: "تصفية بحساب قضية (أو الكل)", fontSize = 12.sp)
                            }
                            DropdownMenu(expanded = expCase, onDismissRequest = { expCase = false }) {
                                DropdownMenuItem(text = { Text("كافة القضايا والقيود") }, onClick = { fCase = null; expCase = false })
                                cases.forEach { c -> DropdownMenuItem(text = { Text("${c.caseNumber}/${c.year} - ${c.clientName}") }, onClick = { fCase = c; expCase = false }) }
                            }
                        }
                    }
                    val base = if (fCase == null) transactions else transactions.filter { it.caseId == fCase!!.caseId }
                    if (selectedIds.isNotEmpty()) Button(onClick = { showPrintMenuDialog = false; onPrintVouchers(transactions.filter { it.transId in selectedIds }, "كشف السندات المحددة (${selectedIds.size})", sDate.trim(), eDate.trim(), false) }, modifier = Modifier.fillMaxWidth()) { Text("طباعة السندات المحددة (${selectedIds.size})") }
                    Button(onClick = { showPrintMenuDialog = false; onPrintVouchers(base, if (fCase != null) "كشف حساب قضية" else "كشف حساب عام لجميع القضايا والقيود", sDate.trim(), eDate.trim(), false) }, modifier = Modifier.fillMaxWidth()) { Text("طباعة كشف حساب (جاري دائن/مدين)") }
                    OutlinedButton(onClick = { showPrintMenuDialog = false; onPrintVouchers(base, "مصادقة رصيد حساب", sDate.trim(), eDate.trim(), true) }, modifier = Modifier.fillMaxWidth()) { Text("طباعة مصادقة حساب (مع إقرار التوقيع)") }
                    OutlinedButton(onClick = { showPrintMenuDialog = false; onPrintVouchers(base.filter { it.voucherCategory == "RECEIPT" }, "كشف سندات القبض", sDate.trim(), eDate.trim(), false) }, modifier = Modifier.fillMaxWidth()) { Text("طباعة كشف سندات القبض") }
                    OutlinedButton(onClick = { showPrintMenuDialog = false; onPrintVouchers(base.filter { it.voucherCategory == "EXPENSE" }, "كشف سندات الصرف", sDate.trim(), eDate.trim(), false) }, modifier = Modifier.fillMaxWidth()) { Text("طباعة كشف سندات الصرف") }
                    OutlinedButton(onClick = { showPrintMenuDialog = false; onPrintCaseFeesReport(null) }, modifier = Modifier.fillMaxWidth()) { Text("طباعة تقرير أتعاب جميع القضايا") }
                }
            },
            confirmButton = { TextButton(onClick = { showPrintMenuDialog = false }) { Text("إغلاق") } }
        )
    }

    editingCaseFee?.let { cf ->
        var agreedTxt by remember { mutableStateOf(if (cf.agreedFees > 0.0) cf.agreedFees.toBigDecimal().stripTrailingZeros().toPlainString() else "") }
        var advanceTxt by remember { mutableStateOf(if (cf.advancePayment > 0.0) cf.advancePayment.toBigDecimal().stripTrailingZeros().toPlainString() else "") }
        AlertDialog(
            onDismissRequest = { editingCaseFee = null },
            title = { Text("تحديد أتعاب القضية ${cf.caseNumber}/${cf.year}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الموكل: ${cf.clientName}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    OutlinedTextField(value = agreedTxt, onValueChange = { agreedTxt = it }, label = { Text("الأتعاب المتفق عليها (ر.ي)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = advanceTxt, onValueChange = { advanceTxt = it }, label = { Text("الدفعة المقدمة (ر.ي)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { onUpdateCaseFees(cf.caseId, parseAmount(agreedTxt) ?: 0.0, parseAmount(advanceTxt) ?: 0.0); editingCaseFee = null }) { Text("حفظ الأتعاب") }
            },
            dismissButton = { OutlinedButton(onClick = { editingCaseFee = null }) { Text("إلغاء") } }
        )
    }

    selectedCaseDetail?.let { cf ->
        val caseTx = remember(cf.caseId, transactions) { transactions.filter { it.caseId == cf.caseId } }
        AlertDialog(
            onDismissRequest = { selectedCaseDetail = null },
            title = { Text("كشف أتعاب القضية ${cf.caseNumber}/${cf.year}", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الموكل: ${cf.clientName} • المحكمة: ${cf.courtName}", fontSize = 13.sp)
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DetailFeeRow("1. الأتعاب المتفق عليها:", cf.agreedFees, Color.Black)
                            DetailFeeRow("2. الدفعة المقدمة:", cf.advancePayment, Color(0xFF2B6CB0))
                            DetailFeeRow("3. إجمالي المستلم:", cf.totalCollected, Color(0xFF2F855A))
                            DetailFeeRow("4. إجمالي المتبقي:", cf.remainingBalance, Color(0xFFC53030))
                            DetailFeeRow("المصروفات القضائية:", cf.totalExpenses, Color.DarkGray)
                        }
                    }
                    Text("سندات القضية (${caseTx.size}):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    if (caseTx.isEmpty()) Text("لا توجد سندات مسجلة لهذه القضية بعد.", fontSize = 12.sp, color = Color.Gray)
                    else caseTx.forEach { t -> Text("• #${t.receiptNumber} (${t.dateFormatted}): ${formatAmount(t.amountInYer)} ر.ي — ${t.description}", fontSize = 12.sp) }
                }
            },
            confirmButton = { Button(onClick = { val target = cf; selectedCaseDetail = null; onPrintCaseFeesReport(target) }) { Text("طباعة كشف القضية PDF") } },
            dismissButton = { OutlinedButton(onClick = { selectedCaseDetail = null }) { Text("إلغاء") } }
        )
    }

    Scaffold(
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    title = { Text("المحدد: ${selectedIds.size}", fontSize = 16.sp) },
                    actions = {
                        TextButton(onClick = { selectedIds = transactions.map { it.transId }.toSet() }) { Text("الكل") }
                        IconButton(onClick = { onPrintVouchers(transactions.filter { it.transId in selectedIds }, "كشف السندات المحددة (${selectedIds.size})", "", "", false) }) { Icon(Icons.Default.Print, contentDescription = "طباعة") }
                        IconButton(onClick = { shareVouchersText(transactions.filter { it.transId in selectedIds }) }) { Icon(Icons.Default.Share, contentDescription = "مشاركة") }
                        IconButton(onClick = { selectedIds.forEach { onDeleteTransaction(it) }; selectedIds = emptySet(); selectionMode = false }) { Icon(Icons.Default.Delete, contentDescription = "حذف", tint = Color(0xFFC53030)) }
                        TextButton(onClick = { selectedIds = emptySet(); selectionMode = false }) { Text("إلغاء") }
                    }
                )
            } else {
                SmartLawyerActionToolbar(onActionTriggered = { act ->
                    when (act) {
                        "ADD" -> { editingVoucher = null; voucherCategoryMode = "RECEIPT"; showVoucherDialog = true }
                        "PRINT" -> showPrintMenuDialog = true
                        "EDIT" -> {
                            if (selectedTab == 0) {
                                val first = transactions.firstOrNull { it.transId in selectedIds } ?: transactions.firstOrNull()
                                if (first != null) editingVoucher = first
                            } else {
                                editingCaseFee = caseFeeSummaries.firstOrNull()
                            }
                        }
                        "DELETE" -> { val id = selectedIds.firstOrNull(); if (id != null) { onDeleteTransaction(id); selectedIds = emptySet(); selectionMode = false } }
                        else -> onToolbarAction(act)
                    }
                })
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "الإدارة المالية وحسابات الأتعاب", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    OutlinedButton(onClick = { showPrintMenuDialog = true }) { Text("طباعة وتقارير", fontSize = 12.sp) }
                }
            }
            if (!dataNotice.isNullOrBlank()) {
                item { Text(text = dataNotice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
            item {
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FinancialSummaryRow("إجمالي الأتعاب المتفق عليها (ر.ي):", totalAgreed)
                        FinancialSummaryRow("المبالغ المستلمة (ر.ي):", totalCollected, valueColor = Color(0xFF68D391))
                        FinancialSummaryRow("المتبقي عند الموكلين (ر.ي):", remainingBalance, valueColor = Color(0xFFFBD38D))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.2f))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "صافي الأرباح (المصروفات ${formatAmount(totalExpenses)}):", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(text = "${formatAmount(netProfit)} ر.ي", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { voucherCategoryMode = "RECEIPT"; editingVoucher = null; showVoucherDialog = true }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2F855A))) { Text("+ سند قبض", fontSize = 12.sp) }
                    Button(onClick = { voucherCategoryMode = "EXPENSE"; editingVoucher = null; showVoucherDialog = true }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC53030))) { Text("+ سند صرف", fontSize = 12.sp) }
                    Button(onClick = { voucherCategoryMode = "CONFIRMATION"; editingVoucher = null; showVoucherDialog = true }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B6CB0))) { Text("+ سند مصادقة", fontSize = 12.sp) }
                }
            }
            item {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("السندات والقيود (${transactions.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp) })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("أتعاب القضايا (${caseFeeSummaries.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp) })
                }
            }
            if (selectedTab == 0) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("اضغط لمعاينة السند • اضغط مطوّلاً للتحديد", fontSize = 12.sp, color = Color.Gray)
                        if (transactions.isNotEmpty() && !selectionMode) TextButton(onClick = { selectionMode = true }) { Text("تحديد متعدد", fontSize = 12.sp) }
                    }
                }
                if (transactions.isEmpty()) item { Text("لا توجد سندات أو قيود مالية مسجلة بعد.", color = Color.Gray, modifier = Modifier.padding(12.dp)) }
                items(transactions, key = { it.transId }) { transaction ->
                    val isSelected = transaction.transId in selectedIds
                    val badgeLabel = when (transaction.voucherCategory) { "EXPENSE" -> "سند صرف"; "CONFIRMATION" -> "سند مصادقة"; else -> "سند قبض" }
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                        colors = CardDefaults.cardColors(containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.White),
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = {
                                if (selectionMode) {
                                    selectedIds = if (isSelected) selectedIds - transaction.transId else selectedIds + transaction.transId
                                    if (selectedIds.isEmpty()) selectionMode = false
                                } else previewVoucher = transaction
                            },
                            onLongClick = { selectionMode = true; selectedIds = selectedIds + transaction.transId }
                        )
                    ) {
                        Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "$badgeLabel #${transaction.receiptNumber} • ${transaction.clientAndCase}", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(text = "${transaction.description} (${transaction.dateFormatted})", fontSize = 12.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (transaction.currencyCode != "YER") {
                                    Text(text = "صرف: ${formatAmount(transaction.exchangeRate)} | المعادل: ${formatAmount(transaction.amountInYer)} ر.ي", fontSize = 11.sp, color = Color(0xFF2B6CB0))
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${if (transaction.voucherCategory == "EXPENSE") "−" else "+"}${formatAmount(transaction.amount)} ${currencySymbol(transaction.currencyCode)}",
                                    color = when (transaction.voucherCategory) { "EXPENSE" -> Color(0xFFC53030); "CONFIRMATION" -> Color(0xFF2B6CB0); else -> Color(0xFF2F855A) },
                                    fontWeight = FontWeight.Bold, fontSize = 14.sp
                                )
                                if (isSelected) Text("✓ محدد", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("كشف أتعاب القضايا (اضغط للتفاصيل المستقلة)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        TextButton(onClick = { onPrintCaseFeesReport(null) }) { Text("طباعة الكل PDF", fontSize = 12.sp) }
                    }
                }
                if (caseFeeSummaries.isEmpty()) item { Text("لا توجد قضايا مسجلة بعد.", color = Color.Gray, modifier = Modifier.padding(12.dp)) }
                items(caseFeeSummaries, key = { it.caseId }) { cf ->
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { selectedCaseDetail = cf })
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "قضية ${cf.caseNumber}/${cf.year} • ${cf.clientName}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                                TextButton(onClick = { editingCaseFee = cf }) { Text("تعديل الأتعاب", fontSize = 12.sp) }
                            }
                            DetailFeeRow("الأتعاب المتفق عليها:", cf.agreedFees, Color.Black)
                            DetailFeeRow("الدفعة المقدمة:", cf.advancePayment, Color(0xFF2B6CB0))
                            DetailFeeRow("إجمالي المستلم:", cf.totalCollected, Color(0xFF2F855A))
                            DetailFeeRow("إجمالي المتبقي:", cf.remainingBalance, Color(0xFFC53030))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailFeeRow(label: String, amount: Double, color: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = Color.DarkGray)
        Text("${formatAmount(amount)} ر.ي", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun FinancialSummaryRow(label: String, amount: Double, valueColor: Color = Color.White) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(text = "${formatAmount(amount)} ر.ي", color = valueColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun VoucherDialog(
    initial: FinancialItemUi? = null,
    voucherCategory: String = "RECEIPT",
    cases: List<CaseUiItem> = emptyList(),
    fetchNextVoucherNo: suspend (String, Long) -> String = { _, _ -> "001" },
    onDismiss: () -> Unit,
    onSave: (Double, String, String, Long, String, Double, String) -> Unit
) {
    var selectedCase by remember { mutableStateOf(cases.firstOrNull { it.caseId == initial?.caseId }) }
    var expandCases by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf(initial?.amount?.toBigDecimal()?.stripTrailingZeros()?.toPlainString() ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var receiptNumber by remember { mutableStateOf(initial?.receiptNumber ?: "") }
    LaunchedEffect(initial, voucherCategory, selectedCase) { if (initial == null) receiptNumber = fetchNextVoucherNo(voucherCategory, selectedCase?.caseId ?: 0L) }
    var currencyCode by remember { mutableStateOf(initial?.currencyCode ?: "YER") }
    var exchangeRateText by remember { mutableStateOf(if (initial != null && initial.currencyCode != "YER") initial.exchangeRate.toBigDecimal().stripTrailingZeros().toPlainString() else "") }

    val amount = remember(amountText) { parseAmount(amountText) }
    val rate = remember(currencyCode, exchangeRateText) { if (currencyCode == "YER") 1.0 else (parseAmount(exchangeRateText) ?: 0.0) }
    val equivalentYer = remember(amount, rate) { (amount ?: 0.0) * rate }
    val amountIsInvalid = amountText.isNotBlank() && (amount == null || amount <= 0.0)
    val rateIsInvalid = currencyCode != "YER" && exchangeRateText.isNotBlank() && rate <= 0.0

    val dialogTitle = when (voucherCategory) {
        "EXPENSE" -> if (initial == null) "إصدار سند صرف ومصروفات قضائية" else "تعديل سند صرف"
        "CONFIRMATION" -> if (initial == null) "إصدار سند مصادقة رصيد مالي" else "تعديل سند مصادقة"
        else -> if (initial == null) "إصدار سند قبض أتعاب" else "تعديل سند قبض"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = receiptNumber, onValueChange = { receiptNumber = it }, label = { Text("رقم السند *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (cases.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { expandCases = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedCase?.let { "قضية ${it.caseNumber}/${it.year} - ${it.clientName}" } ?: "ربط بقضية (اختياري)")
                        }
                        DropdownMenu(expanded = expandCases, onDismissRequest = { expandCases = false }) {
                            DropdownMenuItem(text = { Text("بدون ربط (قيد مالي عام)") }, onClick = { selectedCase = null; expandCases = false })
                            cases.forEach { c -> DropdownMenuItem(text = { Text("${c.caseNumber}/${c.year} - ${c.clientName}") }, onClick = { selectedCase = c; expandCases = false }) }
                        }
                    }
                }
                Text("العملة:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Triple("YER", "ريال يمني (ر.ي)", "ر.ي"), Triple("SAR", "ريال سعودي (ر.س)", "ر.س"), Triple("USD", "دولار أمريكي ($)", "$")).forEach { (code, label, _) ->
                        FilterChip(selected = currencyCode == code, onClick = { currencyCode = code; if (code == "YER") exchangeRateText = "" }, label = { Text(label, fontSize = 12.sp) })
                    }
                }
                OutlinedTextField(
                    value = amountText, onValueChange = { amountText = it }, label = { Text("المبلغ (${currencySymbol(currencyCode)}) *") },
                    supportingText = { if (amountIsInvalid) Text("أدخل مبلغاً موجباً وصالحاً.") }, isError = amountIsInvalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (currencyCode != "YER") {
                    OutlinedTextField(
                        value = exchangeRateText, onValueChange = { exchangeRateText = it }, label = { Text("سعر الصرف إلى الريال اليمني (ر.ي) *") },
                        supportingText = {
                            if (rateIsInvalid) Text("أدخل سعر صرف صالحاً أكبر من الصفر.")
                            else if ((amount ?: 0.0) > 0.0 && rate > 0.0) Text("المعادل لهذا القيد: ${formatAmount(equivalentYer)} ر.ي (لا يؤثر على القيود القديمة)")
                        },
                        isError = rateIsInvalid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("البيان (دفعة أتعاب، رسوم محكمة، مصادقة...) *") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { val validAmount = amount ?: return@Button; onSave(validAmount, description.trim(), receiptNumber.trim(), selectedCase?.caseId ?: 0L, currencyCode, if (currencyCode == "YER") 1.0 else rate, voucherCategory) },
                enabled = amount != null && amount > 0.0 && amount.isFinite() && (currencyCode == "YER" || rate > 0.0) && receiptNumber.isNotBlank() && description.isNotBlank()
            ) { Text("حفظ السند") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

private fun currencySymbol(code: String): String = when (code) { "SAR" -> "ر.س"; "USD" -> "$"; else -> "ر.ي" }
private fun currencyArabicName(code: String): String = when (code) { "SAR" -> "ريال سعودي (ر.س)"; "USD" -> "دولار أمريكي ($)"; else -> "ريال يمني (ر.ي)" }

private fun parseAmount(input: String): Double? {
    val normalizedDigits = buildString(input.length) {
        input.forEach { char ->
            append(when (char) { in '٠'..'٩' -> ('0'.code + (char.code - '٠'.code)).toChar(); in '۰'..'۹' -> ('0'.code + (char.code - '۰'.code)).toChar(); '٫' -> '.'; else -> char })
        }
    }
    if (normalizedDigits.count { it == '.' } > 1) return null
    return normalizedDigits.toDoubleOrNull()?.takeIf(Double::isFinite)
}

private fun formatAmount(amount: Double): String {
    if (!amount.isFinite()) return "—"
    return NumberFormat.getNumberInstance(Locale.getDefault()).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(amount)
}

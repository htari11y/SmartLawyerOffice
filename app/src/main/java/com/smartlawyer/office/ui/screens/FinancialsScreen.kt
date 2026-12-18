package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
    val dateFormatted: String
)

@Composable
fun FinancialsScreen(
    totalAgreed: Double,
    totalCollected: Double,
    totalExpenses: Double,
    transactions: List<FinancialItemUi>,
    cases: List<CaseUiItem> = emptyList(),
    onAddTransaction: (isReceipt: Boolean, amount: Double, desc: String, receiptNo: String, caseId: Long) -> Unit,
    onToolbarAction: (String) -> Unit,
    dataNotice: String? = null
) {
    var showVoucherDialog by remember { mutableStateOf(false) }
    var isReceiptMode by remember { mutableStateOf(true) }
    val remainingBalance = totalAgreed - totalCollected
    val netProfit = totalCollected - totalExpenses

    if (showVoucherDialog) {
        VoucherDialog(
            isReceipt = isReceiptMode,
            cases = cases,
            onDismiss = { showVoucherDialog = false },
            onSave = { amount, description, receiptNumber, caseId ->
                onAddTransaction(isReceiptMode, amount, description, receiptNumber, caseId)
                showVoucherDialog = false
            }
        )
    }

    Scaffold(
        topBar = {
            SmartLawyerActionToolbar(onActionTriggered = onToolbarAction)
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = "الإدارة المالية وحسابات الأتعاب",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (!dataNotice.isNullOrBlank()) {
                item {
                    Text(
                        text = dataNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FinancialSummaryRow("إجمالي الأتعاب المتفق عليها:", totalAgreed)
                        FinancialSummaryRow(
                            "المبالغ المستلمة:",
                            totalCollected,
                            valueColor = Color(0xFF68D391)
                        )
                        FinancialSummaryRow(
                            "المتبقي عند الموكلين:",
                            remainingBalance,
                            valueColor = Color(0xFFFBD38D)
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.2f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "صافي الأرباح (المصروفات ${formatAmount(totalExpenses)}):",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatAmount(netProfit),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            isReceiptMode = true
                            showVoucherDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2F855A)),
                        modifier = Modifier.weight(1f)
                    ) {
                        androidx.compose.material3.Icon(
                            Icons.Default.ArrowDownward,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("سند قبض أتعاب", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            isReceiptMode = false
                            showVoucherDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC53030)),
                        modifier = Modifier.weight(1f)
                    ) {
                        androidx.compose.material3.Icon(
                            Icons.Default.ArrowUpward,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("سند صرف / رسوم", maxLines = 1)
                    }
                }
            }
            item {
                Text(
                    text = "حركة السندات والقيود المالية",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            items(transactions, key = { it.transId }) { transaction ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(12.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "سند رقم #${transaction.receiptNumber} • ${transaction.clientAndCase}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${transaction.description} (${transaction.dateFormatted})",
                                fontSize = 12.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${if (transaction.isReceipt) "+" else "−"}${formatAmount(transaction.amount)}",
                            color = if (transaction.isReceipt) {
                                Color(0xFF2F855A)
                            } else {
                                Color(0xFFC53030)
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FinancialSummaryRow(
    label: String,
    amount: Double,
    valueColor: Color = Color.White
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = formatAmount(amount),
            color = valueColor,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}

@Composable
private fun VoucherDialog(
    isReceipt: Boolean,
    cases: List<CaseUiItem> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (Double, String, String, Long) -> Unit
) {
    var selectedCase by remember { mutableStateOf<CaseUiItem?>(null) }
    var expandCases by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var receiptNumber by remember { mutableStateOf("") }
    val amount = remember(amountText) { parseAmount(amountText) }
    val amountIsInvalid = amountText.isNotBlank() && (amount == null || amount <= 0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isReceipt) "إصدار سند قبض أتعاب"
                else "إصدار سند صرف ومصروفات قضائية"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = receiptNumber,
                    onValueChange = { receiptNumber = it },
                    label = { Text("رقم السند") }, singleLine = true)
                if (cases.isNotEmpty()) {
                    androidx.compose.foundation.layout.Box {
                        OutlinedButton(onClick = { expandCases = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedCase?.let { "قضية ${it.caseNumber}/${it.year} - ${it.clientName}" } ?: "ربط بقضية (اختياري)")
                        }
                        androidx.compose.material3.DropdownMenu(expanded = expandCases, onDismissRequest = { expandCases = false }) {
                            cases.forEach { c -> androidx.compose.material3.DropdownMenuItem(text = { Text("${c.caseNumber}/${c.year} - ${c.clientName}") }, onClick = { selectedCase = c; expandCases = false }) }
                        }
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("المبلغ") },
                    supportingText = {
                        if (amountIsInvalid) Text("أدخل مبلغاً موجباً وصالحاً.")
                    },
                    isError = amountIsInvalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("البيان (دفعة أتعاب، رسوم محكمة، تنقلات...)") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val validAmount = amount ?: return@Button
                    onSave(validAmount, description.trim(), receiptNumber.trim(), selectedCase?.caseId ?: 0L)
                },
                enabled = amount != null &&
                    amount > 0.0 &&
                    amount.isFinite() &&
                    receiptNumber.isNotBlank() &&
                    description.isNotBlank()
            ) {
                Text("حفظ السند")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

private fun parseAmount(input: String): Double? {
    val normalizedDigits = buildString(input.length) {
        input.forEach { char ->
            append(
                when (char) {
                    in '٠'..'٩' -> ('0'.code + (char.code - '٠'.code)).toChar()
                    in '۰'..'۹' -> ('0'.code + (char.code - '۰'.code)).toChar()
                    '٫' -> '.'
                    else -> char
                }
            )
        }
    }
    if (normalizedDigits.count { it == '.' } > 1) return null
    return normalizedDigits.toDoubleOrNull()?.takeIf(Double::isFinite)
}

private fun formatAmount(amount: Double): String {
    if (!amount.isFinite()) return "—"
    return NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(amount)
}

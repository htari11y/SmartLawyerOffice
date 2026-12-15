package com.smartlawyer.office.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class PrintColumnOption(val key: String, val label: String)
data class PrintRowOption(val id: Long, val label: String)

@Composable
fun PrintOptionsDialog(
    title: String,
    columns: List<PrintColumnOption>,
    rows: List<PrintRowOption>,
    onDismiss: () -> Unit,
    onConfirm: (selectedColumns: Set<String>, selectedRowIds: Set<Long>) -> Unit
) {
    var selectedColumns by remember { mutableStateOf(columns.map { it.key }.toSet()) }
    var selectedRows by remember { mutableStateOf(rows.map { it.id }.toSet()) }
    val allCols = selectedColumns.size == columns.size
    val allRows = selectedRows.size == rows.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("الأعمدة:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = allCols,
                        onCheckedChange = { c ->
                            selectedColumns = if (c) columns.map { it.key }.toSet() else emptySet()
                        }
                    )
                    Text("تحديد الكل", fontSize = 13.sp)
                }
                columns.forEach { col ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = col.key in selectedColumns,
                            onCheckedChange = { c ->
                                selectedColumns = if (c) selectedColumns + col.key else selectedColumns - col.key
                            }
                        )
                        Text(col.label, fontSize = 13.sp)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Text("الصفوف:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = allRows,
                        onCheckedChange = { c ->
                            selectedRows = if (c) rows.map { it.id }.toSet() else emptySet()
                        }
                    )
                    Text("تحديد الكل", fontSize = 13.sp)
                }
                rows.forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = row.id in selectedRows,
                            onCheckedChange = { c ->
                                selectedRows = if (c) selectedRows + row.id else selectedRows - row.id
                            }
                        )
                        Text(row.label, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedColumns, selectedRows) },
                enabled = selectedColumns.isNotEmpty() && selectedRows.isNotEmpty()
            ) { Text("طباعة") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

package com.smartlawyer.office.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

data class PrintColumnOption(val key: String, val label: String)
data class PrintRowOption(val id: Long, val label: String)

@Composable
fun PrintOptionsDialog(
    title: String,
    columns: List<PrintColumnOption>,
    rows: List<PrintRowOption>,
    onDismiss: () -> Unit,
    onConfirm: (orderedColumns: List<String>, selectedRowIds: Set<Long>) -> Unit
) {
    var orderedCols by remember { mutableStateOf(columns) }
    var selectedKeys by remember { mutableStateOf(columns.map { it.key }.toSet()) }
    var selectedRows by remember { mutableStateOf(rows.map { it.id }.toSet()) }
    var draggedKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(LocalDensity.current) { 46.dp.toPx() }
    val allCols = selectedKeys.size == orderedCols.size
    val allRows = selectedRows.size == rows.size

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("الأعمدة (اسحب من ≡ للأعلى أو الأسفل للترتيب):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allCols, onCheckedChange = { c -> selectedKeys = if (c) orderedCols.map { it.key }.toSet() else emptySet() })
                    Text("تحديد الكل", fontSize = 13.sp)
                }
                orderedCols.forEach { col ->
                    val isDragging = draggedKey == col.key
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer { translationY = if (isDragging) dragOffsetY else 0f }
                            .background(if (isDragging) Color(0xFFE2E8F0) else Color.Transparent, RoundedCornerShape(6.dp))
                    ) {
                        Checkbox(checked = col.key in selectedKeys, onCheckedChange = { c -> selectedKeys = if (c) selectedKeys + col.key else selectedKeys - col.key })
                        Text(col.label, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = Icons.Default.DragHandle,
                            contentDescription = "اسحب للترتيب",
                            tint = Color(0xFF475569),
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .size(24.dp)
                                .pointerInput(col.key) {
                                    detectVerticalDragGestures(
                                        onDragStart = { draggedKey = col.key; dragOffsetY = 0f },
                                        onDragEnd = { draggedKey = null; dragOffsetY = 0f },
                                        onDragCancel = { draggedKey = null; dragOffsetY = 0f },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount
                                            val curIdx = orderedCols.indexOfFirst { it.key == col.key }
                                            if (curIdx != -1) {
                                                if (dragOffsetY > rowHeightPx * 0.6f && curIdx < orderedCols.lastIndex) {
                                                    val m = orderedCols.toMutableList()
                                                    val tmp = m[curIdx + 1]; m[curIdx + 1] = m[curIdx]; m[curIdx] = tmp
                                                    orderedCols = m
                                                    dragOffsetY -= rowHeightPx
                                                } else if (dragOffsetY < -rowHeightPx * 0.6f && curIdx > 0) {
                                                    val m = orderedCols.toMutableList()
                                                    val tmp = m[curIdx - 1]; m[curIdx - 1] = m[curIdx]; m[curIdx] = tmp
                                                    orderedCols = m
                                                    dragOffsetY += rowHeightPx
                                                }
                                            }
                                        }
                                    )
                                }
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Text("الصفوف:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allRows, onCheckedChange = { c -> selectedRows = if (c) rows.map { it.id }.toSet() else emptySet() })
                    Text("تحديد الكل", fontSize = 13.sp)
                }
                rows.forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = row.id in selectedRows, onCheckedChange = { c -> selectedRows = if (c) selectedRows + row.id else selectedRows - row.id })
                        Text(row.label, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(orderedCols.map { it.key }.filter { it in selectedKeys }, selectedRows) },
                enabled = selectedKeys.isNotEmpty() && selectedRows.isNotEmpty()
            ) { Text("طباعة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

package com.smartlawyer.office.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class ToolbarActionItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color = Color(0xFF102A43),
    val requiresConfirmation: Boolean = false
)

@Composable
fun SmartLawyerActionToolbar(
    selectedTextForClipboard: String = "",
    onPasteText: (String) -> Unit = {},
    onActionTriggered: (String) -> Unit,
    overdueHearingAlert: String? = null
) {
    val clipboardManager = LocalClipboardManager.current
    var pendingConfirmation by remember { mutableStateOf<ToolbarActionItem?>(null) }
    val actions = remember {
        listOf(
            ToolbarActionItem("SAVE", "حفظ", Icons.Default.Check, Color(0xFF2F855A)),
            ToolbarActionItem("ADD", "إضافة", Icons.Default.Add),
            ToolbarActionItem("EDIT", "تعديل", Icons.Default.Edit),
            ToolbarActionItem(
                "DELETE", "حذف", Icons.Default.Delete,
                Color(0xFFC53030), requiresConfirmation = true
            ),
            ToolbarActionItem("COPY", "نسخ", Icons.Default.ContentCopy),
            ToolbarActionItem("PASTE", "لصق", Icons.Default.ContentPaste),
            ToolbarActionItem("CUT", "قص", Icons.Default.ContentCut),
            ToolbarActionItem("SEARCH", "بحث", Icons.Default.Search),
            ToolbarActionItem("PREVIEW", "معاينة", Icons.Default.Visibility),
            ToolbarActionItem("PRINT", "طباعة", Icons.Default.Print),
            ToolbarActionItem("EXPORT", "تصدير", Icons.Default.FileUpload),
            ToolbarActionItem("IMPORT", "استيراد", Icons.Default.FileDownload),
            ToolbarActionItem("SHARE", "مشاركة", Icons.Default.Share),
            ToolbarActionItem("REFRESH", "تحديث", Icons.Default.Refresh),
            ToolbarActionItem("BACK", "رجوع", Icons.AutoMirrored.Filled.ArrowBack)
        )
    }

    pendingConfirmation?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingConfirmation = null },
            title = { Text("تأكيد ${item.label}", fontWeight = FontWeight.Bold) },
            text = { Text("هل أنت متأكد من رغبتك في ${item.label} هذا السجل؟") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmation = null
                        onActionTriggered(item.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = item.tint)
                ) {
                    Text("تأكيد ${item.label}")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingConfirmation = null }) {
                    Text("إلغاء")
                }
            }
        )
    }

    Surface(shadowElevation = 3.dp, color = Color.White) {
        Column {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(actions, key = { it.id }) { item ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF1F5F9))
                            .clickable(role = Role.Button) {
                                when {
                                    item.requiresConfirmation -> pendingConfirmation = item
                                    item.id == "COPY" || item.id == "CUT" -> {
                                        if (selectedTextForClipboard.isNotEmpty()) clipboardManager.setText(AnnotatedString(selectedTextForClipboard))
                                        onActionTriggered(item.id)
                                    }
                                    item.id == "PASTE" -> {
                                        clipboardManager.getText()?.text?.let { text -> onPasteText(text) }
                                        onActionTriggered(item.id)
                                    }
                                    else -> onActionTriggered(item.id)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .widthIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = item.tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = item.tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (!overdueHearingAlert.isNullOrBlank()) {
                Text(
                    text = overdueHearingAlert,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    color = Color(0xFFC53030),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}


@Composable
fun FloatingSelectionPill(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedCount <= 0) return
    Surface(
        modifier = modifier.padding(top = 8.dp),
        shape = androidx.compose.foundation.shape.CircleShape,
        color = Color(0xFF102A43),
        contentColor = Color.White,
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("✓ $selectedCount", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFFBD38D))
            Text("تحديد الكل", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { onSelectAll() }.padding(horizontal = 4.dp, vertical = 2.dp))
            Text("|", color = Color.White.copy(alpha = 0.35f), fontSize = 12.sp)
            Text("عكس التحديد", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { onInvertSelection() }.padding(horizontal = 4.dp, vertical = 2.dp))
            Text("|", color = Color.White.copy(alpha = 0.35f), fontSize = 12.sp)
            Text("إلغاء التحديد", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFEB2B2), modifier = Modifier.clickable { onClearSelection() }.padding(horizontal = 4.dp, vertical = 2.dp))
        }
    }
}

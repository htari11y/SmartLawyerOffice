package com.smartlawyer.office.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.*
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartlawyer.office.ui.components.SmartLawyerActionToolbar
import kotlinx.coroutines.launch

data class UpcomingHearingUiModel(
    val hearingId: Long,
    val caseNumber: String,
    val clientName: String,
    val clientCapacity: String = "مدعي",
    val courtName: String,
    val dateAndTime: String,
    val isOverdueMinutes: Boolean,
    val caseId: Long = 0L,
    val registrationYear: Int = 0,
    val opponentsInfo: String = "",
    val hearingDateMillis: Long = 0L,
    val hearingTime: String = "",
    val status: String = "",
    val minutes: String = "",
    val courtDecision: String = "",
    val judicialCircuit: String = "",
    val reminderAt: Long? = null,
    val postponementReason: String = "",
    val nextHearingDate: Long? = null,
    val notes: String = "",
    val attachmentCount: Int = 0
)

private data class DashboardMenuItem(
    val route: String,
    val title: String,
    val icon: ImageVector
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SmartLawyerDashboardScreen(
    activeCasesCount: Int,
    todayHearingsCount: Int,
    overdueAlertsCount: Int,
    pendingFeesTotal: String,
    hearingsList: List<UpcomingHearingUiModel>,
    onNavigateToSection: (String) -> Unit,
    onOpenHearingUpdate: (Long) -> Unit,
    onOpenAiAssistant: () -> Unit,
    onToolbarAction: (String) -> Unit,
    onGlobalSearch: (String) -> Unit = {},
    statusMessage: String? = null
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var globalSearchQuery by remember { mutableStateOf("") }
    val menuItems = remember {
        listOf(
            DashboardMenuItem("DASHBOARD", "لوحة التحكم الرئيسية", Icons.Default.Dashboard),
            DashboardMenuItem("CLIENTS", "الموكلون (سجل الموكلين)", Icons.Default.People),
            DashboardMenuItem("CASES", "القضايا (سجل القضايا)", Icons.Default.Gavel),
            DashboardMenuItem("HEARINGS", "الجلسات والتقويم الذكي", Icons.Default.Event),
            DashboardMenuItem("DEADLINES", "حاسبة المدد القانونية", Icons.Default.Event),
            DashboardMenuItem(
                "FINANCIALS", "الإدارة المالية والأتعاب",
                Icons.Default.AccountBalanceWallet
            ),
            DashboardMenuItem("ARCHIVE", "الأرشفة الإلكترونية والملفات", Icons.Default.FolderShared),
            DashboardMenuItem("LIBRARY", "المكتبة القانونية والشرعية", Icons.Default.MenuBook),
            DashboardMenuItem(
                "AI_DRAFTER", "المساعد القانوني وصياغة المذكرات",
                Icons.Default.Psychology
            ),
            DashboardMenuItem(
                "SCANNER", "الماسح الضوئي وOCR والوسائط",
                Icons.Default.DocumentScanner
            ),
            DashboardMenuItem("SETTINGS", "الإعدادات والنسخ الاحتياطي", Icons.Default.Settings)
        )
    }
    val firstOverdueHearing = hearingsList.firstOrNull { it.isOverdueMinutes }
    val overdueMessage = firstOverdueHearing?.let {
        "تنبيه: لم تحدث بيانات الجلسة \"${it.caseNumber}\" و \"${it.clientName}\""
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.widthIn(max = 320.dp)) {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(20.dp)
                    ) {
                        Column {
                            Text(
                                text = "مكتب المحامي الذكي",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Smart Lawyer Office Pro",
                                color = Color(0xFFE2E8F0),
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    menuItems.forEach { item ->
                        NavigationDrawerItem(
                            icon = { Icon(item.icon, contentDescription = item.title) },
                            label = {
                                Text(
                                    text = item.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            selected = item.route == "DASHBOARD",
                            onClick = {
                                scope.launch { drawerState.close() }
                                onNavigateToSection(item.route)
                            },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                    }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        ) {
            Scaffold(
                topBar = {
                    Column {
                        TopAppBar(
                            title = {
                                Text(
                                    text = "مكتب المحامي الذكي",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            navigationIcon = {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(
                                        Icons.Default.Menu,
                                        contentDescription = "القائمة الجانبية",
                                        tint = Color.White
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { onNavigateToSection("NOTIFICATIONS") }
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (overdueAlertsCount > 0) {
                                                Badge { Text("$overdueAlertsCount") }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.Notifications,
                                            contentDescription = "التنبيهات",
                                            tint = Color.White
                                        )
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                titleContentColor = Color.White
                            )
                        )
                        SmartLawyerActionToolbar(
                            onActionTriggered = onToolbarAction,
                            overdueHearingAlert = overdueMessage
                        )
                    }
                },
                floatingActionButton = {
                    ExtendedFloatingActionButton(
                        onClick = onOpenAiAssistant,
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = Color.White,
                        icon = {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = "المساعد الذكي"
                            )
                        },
                        text = {
                            Text("المساعد القانوني الذكي", fontWeight = FontWeight.Bold)
                        }
                    )
                }
            ) { paddingValues ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    if (!statusMessage.isNullOrBlank()) {
                        item {
                            Text(
                                text = statusMessage,
                                color = MaterialTheme.colorScheme.tertiary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = globalSearchQuery,
                            onValueChange = { globalSearchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = {
                                Text(
                                    "ابحث برقم القضية، اسم الموكل، نص مادة، أو محتوى مستند...",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null)
                            },
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { onGlobalSearch(globalSearchQuery.trim()) }
                            )
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            androidx.compose.material3.Button(
                                onClick = { onNavigateToSection("CLIENTS") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("الموكلون", fontWeight = FontWeight.Bold)
                            }
                            androidx.compose.material3.Button(
                                onClick = { onNavigateToSection("CASES") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("القضايا", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatSummaryCard(
                                    title = "القضايا المتداولة",
                                    value = activeCasesCount.toString(),
                                    icon = Icons.Default.Gavel,
                                    accentColor = Color(0xFF102A43),
                                    modifier = Modifier.weight(1f)
                                )
                                StatSummaryCard(
                                    title = "جلسات اليوم",
                                    value = todayHearingsCount.toString(),
                                    icon = Icons.Default.Today,
                                    accentColor = Color(0xFFB4833E),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatSummaryCard(
                                    title = "محاضر غير محدثة",
                                    value = overdueAlertsCount.toString(),
                                    icon = Icons.Default.Warning,
                                    accentColor = Color(0xFFC53030),
                                    modifier = Modifier.weight(1f)
                                )
                                StatSummaryCard(
                                    title = "متبقي الأتعاب",
                                    value = pendingFeesTotal,
                                    icon = Icons.Default.Payments,
                                    accentColor = Color(0xFF2F855A),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    item {
                        Text(
                            text = "جدول الجلسات والتنبيهات الإلزامية",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(hearingsList, key = { it.hearingId }) { hearing ->
                        HearingAlertCard(
                            hearing = hearing,
                            onUpdateClick = { onOpenHearingUpdate(hearing.hearingId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatSummaryCard(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = value,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun HearingAlertCard(
    hearing: UpcomingHearingUiModel,
    onUpdateClick: () -> Unit,
    onAttachClick: () -> Unit = {},
    clientPhone: String = ""
) {
    val cardContext = androidx.compose.ui.platform.LocalContext.current
    val borderColor = if (hearing.isOverdueMinutes) {
        Color(0xFFC53030)
    } else {
        Color(0xFFE2E8F0)
    }
    val cardBackground = if (hearing.isOverdueMinutes) {
        Color(0xFFFFF5F5)
    } else {
        Color.White
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = cardBackground),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        var showMinutesSheet by remember { mutableStateOf(false) }
        if (showMinutesSheet) {
            val attFiles = remember(hearing.caseId, hearing.hearingId) {
                val baseDir = java.io.File(cardContext.getExternalFilesDir(null), "SmartLawyerArchive")
                if (baseDir.exists()) {
                    baseDir.walkTopDown().filter { it.isFile && (it.name.contains("h_${hearing.hearingId}_") || it.parentFile?.name?.contains("${hearing.caseNumber}") == true) }.toList()
                } else emptyList()
            }
            AlertDialog(
                onDismissRequest = { showMinutesSheet = false },
                title = { Text("محضر ومرفقات الجلسة #${hearing.hearingId}", fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("قضية رقم: ${hearing.caseNumber}${if (hearing.registrationYear > 0) "/${hearing.registrationYear}" else ""} — الموكل: ${hearing.clientName}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                        if (hearing.opponentsInfo.isNotBlank()) {
                            Text("الخصم: ${hearing.opponentsInfo}", fontSize = 12.sp, color = Color.DarkGray)
                        }
                        HorizontalDivider()
                        Text("نص محضر الجلسة:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            text = hearing.minutes.ifBlank { "لا يوجد نص محضر مكتوب لهذه الجلسة حتى الآن." },
                            fontSize = 13.sp,
                            color = if (hearing.minutes.isBlank()) Color.Gray else Color.Black
                        )
                        if (hearing.courtDecision.isNotBlank()) {
                            Text("قرار المحكمة: ${hearing.courtDecision}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF2F855A))
                        }
                        HorizontalDivider()
                        Text("المرفقات (${hearing.attachmentCount} ملف):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        if (attFiles.isEmpty()) {
                            Text(if (hearing.attachmentCount > 0) "عدد المرفقات المسجلة: ${hearing.attachmentCount} (محفوظة في أرشيف القضية)." else "لا توجد مرفقات لهذه الجلسة.", fontSize = 12.sp, color = Color.Gray)
                        } else {
                            attFiles.forEach { f ->
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            val uri = androidx.core.content.FileProvider.getUriForFile(cardContext, "${cardContext.packageName}.fileprovider", f)
                                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                                setDataAndType(uri, cardContext.contentResolver.getType(uri) ?: "*/*")
                                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            cardContext.startActivity(intent)
                                        }.onFailure {
                                            android.widget.Toast.makeText(cardContext, "ملف: ${f.name}", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("📄 فتح: ${f.name}", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { showMinutesSheet = false; onUpdateClick() }) { Text("تعديل / تحديث المحضر") }
                },
                dismissButton = {
                    TextButton(onClick = { showMinutesSheet = false }) { Text("إغلاق") }
                }
            )
        }

        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "جلسة #${hearing.hearingId} | قضية: ${hearing.caseNumber}${if (hearing.registrationYear > 0) "/${hearing.registrationYear}" else ""}",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "الموكل: ${hearing.clientName}",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.Black
            )
            if (hearing.opponentsInfo.isNotBlank()) {
                Text(
                    text = "الخصم: ${hearing.opponentsInfo}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF4A5568)
                )
            }
            Text(
                text = "المحكمة: ${hearing.courtName.ifBlank { "غير محددة" }}${if (hearing.judicialCircuit.isNotBlank()) " • القاضي: ${hearing.judicialCircuit}" else ""}",
                fontSize = 12.sp,
                color = Color.DarkGray
            )
            Text(
                text = "تاريخ ووقت الجلسة: ${hearing.dateAndTime}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
            val dateFormatter = remember { java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale("ar")) }
            Text("حالة الجلسة: ${hearing.status.ifBlank { "غير محددة" }}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (hearing.minutes.isNotBlank()) Text("محضر الجلسة: ${hearing.minutes}", fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (hearing.courtDecision.isNotBlank()) Text("قرار المحكمة: ${hearing.courtDecision}", fontSize = 12.sp)
            if (hearing.postponementReason.isNotBlank()) Text("سبب التأجيل: ${hearing.postponementReason}", fontSize = 12.sp)
            hearing.nextHearingDate?.takeIf { it > 0L }?.let { nextDate ->
                Text("الموعد القادم: ${dateFormatter.format(java.util.Date(nextDate))}", fontSize = 12.sp)
            }
            hearing.reminderAt?.takeIf { it > 0L }?.let { reminder ->
                Text("التنبيه القادم: ${dateFormatter.format(java.util.Date(reminder))} • ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(java.util.Date(reminder))}", fontSize = 12.sp)
            }
            if (hearing.notes.isNotBlank()) Text("الملاحظات: ${hearing.notes}", fontSize = 12.sp)
            Text("المرفقات: ${hearing.attachmentCount} ملف", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
            if (hearing.isOverdueMinutes) {
                Text(
                    text = "تنبيه: لم تحدث بيانات الجلسة \"${hearing.caseNumber}\" و \"${hearing.clientName}\"",
                    color = Color(0xFFC53030),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { showMinutesSheet = true },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hearing.isOverdueMinutes) Color(0xFFC53030) else MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (hearing.isOverdueMinutes) "تحديث عاجل" else "المحضر",
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onAttachClick,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("إرفاق", fontSize = 12.sp, maxLines = 1)
                }
                if (clientPhone.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            val intent = android.content.Intent(android.content.Intent.ACTION_DIAL)
                            intent.data = android.net.Uri.parse("tel:${clientPhone.trim()}")
                            cardContext.startActivity(intent)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("📞", fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

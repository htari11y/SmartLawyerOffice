package com.smartlawyer.office.ui

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smartlawyer.office.ui.screens.CasesAndClientsScreen
import com.smartlawyer.office.ui.screens.DraftingScreen
import com.smartlawyer.office.ui.screens.FinancialsScreen
import com.smartlawyer.office.ui.screens.SmartLawyerDashboardScreen
import com.smartlawyer.office.ui.viewmodel.DashboardUiState

@Composable
fun OfficeNavigation(
    dashboardState: DashboardUiState,
    onSearch: (String) -> Unit,
    onToolbarAction: (String) -> Unit
) {
    var currentRoute by remember { mutableStateOf("DASHBOARD") }

    BackHandler(enabled = currentRoute != "DASHBOARD") {
        currentRoute = "DASHBOARD"
    }

    when (currentRoute) {
        "DASHBOARD" -> SmartLawyerDashboardScreen(
            activeCasesCount = dashboardState.activeCasesCount,
            todayHearingsCount = dashboardState.todayHearingsCount,
            overdueAlertsCount = dashboardState.overdueAlertsCount,
            pendingFeesTotal = dashboardState.pendingFeesTotal,
            hearingsList = dashboardState.hearings,
            onNavigateToSection = { route ->
                currentRoute = when (route) {
                    "CASES", "FINANCIALS", "ARCHIVE", "LIBRARY", "SCANNER", "AI_DRAFTER" -> route
                    else -> "DASHBOARD"
                }
            },
            onOpenHearingUpdate = { hearingId ->
                Log.w(TAG, "Hearing editing is not connected yet: $hearingId")
            },
            onOpenAiAssistant = { currentRoute = "AI_DRAFTER" },
            onToolbarAction = onToolbarAction,
            onGlobalSearch = onSearch,
            statusMessage = dashboardState.statusMessage
        )

        "CASES" -> CasesAndClientsScreen(
            cases = emptyList(),
            onAddNewCase = { _, _, _, _, _, _ ->
                Log.w(TAG, "Case creation is not connected to the repository yet.")
            },
            onSelectCase = { caseId ->
                Log.w(TAG, "Case details are not connected yet: $caseId")
            },
            onToolbarAction = { action ->
                if (action == "BACK") currentRoute = "DASHBOARD"
                else onToolbarAction(action)
            },
            dataNotice = "عرض القضايا والحفظ لم يُربطا بقاعدة البيانات بعد."
        )

        "FINANCIALS" -> FinancialsScreen(
            totalAgreed = 0.0,
            totalCollected = 0.0,
            totalExpenses = 0.0,
            transactions = emptyList(),
            onAddTransaction = { _, _, _, _ ->
                Log.w(TAG, "Financial entries are not connected to persistent storage yet.")
            },
            onToolbarAction = { action ->
                if (action == "BACK") currentRoute = "DASHBOARD"
                else onToolbarAction(action)
            },
            dataNotice = "الأرقام المعروضة غير مرتبطة بسجلات مالية؛ لا تُعد أرصدة فعلية."
        )

        "AI_DRAFTER" -> DraftingScreen(
            country = "",
            jurisdiction = "",
            caseFacts = "",
            onCountryChanged = { },
            onJurisdictionChanged = { },
            onFactsChanged = { },
            onRequestDraft = {
                Log.w(TAG, "Legal drafting is unavailable until verified sources and an AI provider are integrated.")
            }
        )

        "ARCHIVE", "LIBRARY", "SCANNER" -> UnavailableSection(
            title = when (currentRoute) {
                "ARCHIVE" -> "الأرشفة الإلكترونية"
                "LIBRARY" -> "المكتبة القانونية"
                else -> "الماسح الضوئي وOCR"
            },
            message = "هذه الوحدة غير متاحة بعد. لم تُفعّل معالجة أو حفظ الملفات من هذه الشاشة.",
            onBack = { currentRoute = "DASHBOARD" }
        )
    }
}

@Composable
private fun UnavailableSection(
    title: String,
    message: String,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(message, style = MaterialTheme.typography.bodyLarge)
        androidx.compose.material3.OutlinedButton(onClick = onBack) {
            Text("رجوع")
        }
    }
}

private const val TAG = "OfficeNavigation"

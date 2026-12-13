package com.smartlawyer.office.ui

import com.smartlawyer.office.ui.screens.UpcomingHearingUiModel

data class DashboardUiState(
    val activeCasesCount: Int = 0,
    val todayHearingsCount: Int = 0,
    val overdueAlertsCount: Int = 0,
    val pendingFeesTotal: String = "—",
    val hearings: List<UpcomingHearingUiModel> = emptyList(),
    val statusMessage: String? = null,
    val isLoading: Boolean = true
)

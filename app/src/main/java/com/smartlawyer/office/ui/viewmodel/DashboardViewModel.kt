package com.smartlawyer.office.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.smartlawyer.office.domain.ai.LibrarySeedImporter
import com.smartlawyer.office.data.repository.SmartLawyerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class DashboardUiState(
    val activeCasesCount: Int = 0,
    val todayHearingsCount: Int = 0,
    val overdueAlertsCount: Int = 0,
    val pendingFeesTotal: String = "—",
    val hearings: List<com.smartlawyer.office.ui.screens.UpcomingHearingUiModel> = emptyList(),
    val statusMessage: String? = null,
    val isLoading: Boolean = true
)

class DashboardViewModel(
    private val repository: SmartLawyerRepository,
    private val librarySeedImporter: LibrarySeedImporter
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = mutableUiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val importedCount = librarySeedImporter.importInitialLawsIfNeeded()
                if (importedCount > 0) {
                    mutableUiState.value = mutableUiState.value.copy(
                        statusMessage = "أُضيفت $importedCount سجلات إلى المكتبة الأولية، وهي غير متحققة قانونياً."
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Failed to import legal-library seed.", error)
                mutableUiState.value = mutableUiState.value.copy(
                    statusMessage = "تعذّر استيراد بيانات المكتبة الأولية."
                )
            }
        }
        viewModelScope.launch {
            repository.observeActiveCaseCount()
                .catch { error ->
                    Log.e(TAG, "Failed to observe active case count.", error)
                    mutableUiState.value = mutableUiState.value.copy(isLoading = false)
                }
                .collect { count ->
                    mutableUiState.value = mutableUiState.value.copy(
                        activeCasesCount = count,
                        isLoading = false
                    )
                }
        }
    }

    fun onSearch(query: String) {
        Log.i(TAG, "Search requested (length=${query.length}); global search is not implemented.")
    }

    fun onToolbarAction(action: String) {
        Log.w(TAG, "Toolbar action is not connected to a feature yet: $action")
    }

    companion object {
        private const val TAG = "DashboardViewModel"
    }
}

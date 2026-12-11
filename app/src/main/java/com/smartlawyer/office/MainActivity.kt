package com.smartlawyer.office

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.smartlawyer.office.data.local.SmartLawyerDatabase
import com.smartlawyer.office.data.repository.SmartLawyerRepository
import com.smartlawyer.office.domain.ai.LibrarySeedImporter
import com.smartlawyer.office.domain.security.SecurityAndBackupManager
import com.smartlawyer.office.ui.OfficeNavigation
import com.smartlawyer.office.ui.theme.SmartLawyerTheme
import com.smartlawyer.office.ui.viewmodel.DashboardViewModel

class MainActivity : ComponentActivity() {
    private val database by lazy {
        SmartLawyerDatabase.create(
            applicationContext,
            SecurityAndBackupManager(applicationContext)
        )
    }

    private val dashboardViewModel by viewModels<DashboardViewModel> {
        DashboardViewModelFactory(
            SmartLawyerRepository(database.lawyerDao()),
            LibrarySeedImporter(applicationContext, database)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by dashboardViewModel.uiState.collectAsState()
            SmartLawyerTheme {
                OfficeNavigation(
                    dashboardState = state,
                    onSearch = dashboardViewModel::onSearch,
                    onToolbarAction = dashboardViewModel::onToolbarAction
                )
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) database.close()
        super.onDestroy()
    }

}

private class DashboardViewModelFactory(
    private val repository: SmartLawyerRepository,
    private val librarySeedImporter: LibrarySeedImporter
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
            return DashboardViewModel(repository, librarySeedImporter) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

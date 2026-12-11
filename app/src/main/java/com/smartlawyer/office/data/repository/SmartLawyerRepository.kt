package com.smartlawyer.office.data.repository

import com.smartlawyer.office.data.local.CaseEntity
import com.smartlawyer.office.data.local.ClientEntity
import com.smartlawyer.office.data.local.SmartLawyerDao
import kotlinx.coroutines.flow.Flow

class SmartLawyerRepository(
    private val dao: SmartLawyerDao
) {
    fun observeCases(): Flow<List<CaseEntity>> = dao.observeCases()

    fun observeActiveCaseCount(): Flow<Int> = dao.observeActiveCaseCount()

    suspend fun addClient(client: ClientEntity): Long = dao.insertClient(client)

    suspend fun addCase(case: CaseEntity): Long {
        require(case.caseNumber.isNotBlank()) { "Case number is required." }
        require(case.year > 0) { "Case year must be positive." }
        return dao.insertCase(case)
    }
}

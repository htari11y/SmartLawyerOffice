package com.smartlawyer.office.data.repository

import android.content.Context
import com.smartlawyer.office.data.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

data class ClientDraftInput(
    val fullName: String,
    val clientType: String,
    val nationality: String? = null,
    val idType: String? = null,
    val nationalId: String? = null,
    val professionOrRole: String? = null,
    val phone: String = "",
    val secondaryPhone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val companyName: String? = null,
    val legalRepresentativeName: String? = null,
    val legalRepresentativeRole: String? = null,
    val legalRepresentativeContact: String? = null,
    val powerOfAttorneyNumber: String? = null,
    val powerOfAttorneyDate: String? = null,
    val powerOfAttorneyIssuer: String? = null,
    val powerOfAttorneyNotes: String? = null
)

class ClientRepositoryOps(private val context: Context) {
    private val dao = SmartLawyerDatabase.getInstance(context).clientDao()
    private val rootDir = File(context.getExternalFilesDir(null), "SmartLawyerArchive").apply { mkdirs() }

    private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    private fun requireMinimumFields(input: ClientDraftInput) {
        require(input.fullName.trim().isNotEmpty()) { "الاسم الكامل مطلوب." }
        require(input.clientType == ClientTypes.NATURAL || input.clientType == ClientTypes.LEGAL_ENTITY) {
            "نوع الموكل يجب أن يكون شخص طبيعي أو شخص اعتباري."
        }
    }

    fun observeClients(query: String, includeArchived: Boolean = false): Flow<List<ClientEntity>> {
        val q = query.trim()
        return if (q.isEmpty()) dao.observeClients(includeArchived) else dao.searchClients(q, includeArchived)
    }

    fun observeClientCases(clientId: Long): Flow<List<CaseEntity>> = dao.observeCasesForClient(clientId)
    fun observeCaseCounts(clientId: Long): Flow<List<ClientCaseStatusCount>> = dao.observeCaseStatusCountsForClient(clientId)
    fun observeAuditLogs(clientId: Long): Flow<List<ClientAuditLogEntity>> = dao.observeAuditLogs(clientId)

    suspend fun registerClient(input: ClientDraftInput): Long = withContext(Dispatchers.IO) {
        requireMinimumFields(input)
        val serial = dao.nextSerialNumber()
        val isLegal = input.clientType == ClientTypes.LEGAL_ENTITY
        val dir = File(rootDir, "Client_$serial").apply { mkdirs() }
        dao.insertClient(
            ClientEntity(
                serialNumber = serial,
                fullName = input.fullName.trim(),
                clientType = input.clientType,
                nationality = input.nationality.clean(),
                idType = input.idType.clean(),
                nationalId = input.nationalId.clean(),
                professionOrRole = input.professionOrRole.clean(),
                phone = input.phone.trim(),
                secondaryPhone = input.secondaryPhone.clean(),
                email = input.email.clean(),
                address = input.address.clean(),
                companyName = if (isLegal) input.companyName.clean() else null,
                legalRepresentativeName = if (isLegal) input.legalRepresentativeName.clean() else null,
                legalRepresentativeRole = if (isLegal) input.legalRepresentativeRole.clean() else null,
                legalRepresentativeContact = if (isLegal) input.legalRepresentativeContact.clean() else null,
                powerOfAttorneyNumber = input.powerOfAttorneyNumber.clean(),
                powerOfAttorneyDate = input.powerOfAttorneyDate.clean(),
                powerOfAttorneyIssuer = input.powerOfAttorneyIssuer.clean(),
                powerOfAttorneyNotes = input.powerOfAttorneyNotes.clean(),
                archiveFolderPath = dir.absolutePath
            )
        )
    }

    suspend fun updateClientWithHistory(clientId: Long, input: ClientDraftInput) = withContext(Dispatchers.IO) {
        requireMinimumFields(input)
        val old = dao.getClientById(clientId) ?: return@withContext
        val isLegal = input.clientType == ClientTypes.LEGAL_ENTITY
        val updated = old.copy(
            fullName = input.fullName.trim(),
            clientType = input.clientType,
            nationality = input.nationality.clean(),
            idType = input.idType.clean(),
            nationalId = input.nationalId.clean(),
            professionOrRole = input.professionOrRole.clean(),
            phone = input.phone.trim(),
            secondaryPhone = input.secondaryPhone.clean(),
            email = input.email.clean(),
            address = input.address.clean(),
            companyName = if (isLegal) input.companyName.clean() else old.companyName,
            legalRepresentativeName = if (isLegal) input.legalRepresentativeName.clean() else old.legalRepresentativeName,
            legalRepresentativeRole = if (isLegal) input.legalRepresentativeRole.clean() else old.legalRepresentativeRole,
            legalRepresentativeContact = if (isLegal) input.legalRepresentativeContact.clean() else old.legalRepresentativeContact,
            powerOfAttorneyNumber = input.powerOfAttorneyNumber.clean(),
            powerOfAttorneyDate = input.powerOfAttorneyDate.clean(),
            powerOfAttorneyIssuer = input.powerOfAttorneyIssuer.clean(),
            powerOfAttorneyNotes = input.powerOfAttorneyNotes.clean()
        )
        dao.updateClient(updated)
        val tracked = listOf(
            Triple("الاسم الكامل", old.fullName, updated.fullName),
            Triple("نوع الموكل", old.clientType, updated.clientType),
            Triple("رقم الهوية", old.nationalId, updated.nationalId),
            Triple("الهاتف الأساسي", old.phone, updated.phone),
            Triple("العنوان", old.address, updated.address),
            Triple("اسم الشركة", old.companyName, updated.companyName),
            Triple("الممثل القانوني", old.legalRepresentativeName, updated.legalRepresentativeName),
            Triple("رقم الوكالة", old.powerOfAttorneyNumber, updated.powerOfAttorneyNumber)
        )
        for ((field, before, after) in tracked) {
            if (before != after) {
                dao.insertAuditLog(ClientAuditLogEntity(clientId = clientId, fieldName = field, oldValue = before, newValue = after))
            }
        }
    }

    suspend fun archiveClient(clientId: Long) = withContext(Dispatchers.IO) {
        val old = dao.getClientById(clientId) ?: return@withContext
        if (!old.isArchived) {
            dao.archiveClientLogically(clientId)
            dao.insertAuditLog(ClientAuditLogEntity(clientId = clientId, fieldName = "حالة السجل", oldValue = "نشط", newValue = "مؤرشف"))
        }
    }
}

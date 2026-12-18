package com.smartlawyer.office.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.smartlawyer.office.data.local.*
import com.smartlawyer.office.domain.alarm.HearingAlarmScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

data class HearingOutcomeInput(
    val hearingId: Long,
    val status: String,
    val decisionAndMinutes: String,
    val nextHearingIsoDate: String,
    val postponementReason: String
)

data class HearingOutcomeResult(
    val savedHearingId: Long,
    val createdNextHearingId: Long?
)

class HearingOutcomeRepository(private val context: Context) {
    private val db = SmartLawyerDatabase.getInstance(context)
    private val hearingDao = db.hearingDao()
    private val alarmScheduler = HearingAlarmScheduler(context)

    fun parseIsoDateOrNull(raw: String): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            LocalDate.parse(trimmed)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    suspend fun saveHearingOutcome(input: HearingOutcomeInput): Result<HearingOutcomeResult> = withContext(Dispatchers.IO) {
        try {
            require(input.status in HearingStatuses.ALL) { "حالة الجلسة غير صالحة." }
            val nextRaw = input.nextHearingIsoDate.trim()
            val parsedNextDate: LocalDate? = if (nextRaw.isNotEmpty()) {
                parseIsoDateOrNull(nextRaw) ?: return@withContext Result.failure(
                    IllegalArgumentException("صيغة الموعد القادم غير صالحة. استخدم YYYY-MM-DD.")
                )
            } else {
                null
            }

            val existing = hearingDao.getHearingWithCaseAndClient(input.hearingId)
                ?: return@withContext Result.failure(IllegalArgumentException("تعذّر العثور على سجل الجلسة."))
            val current = existing.hearing
            val now = System.currentTimeMillis()
            val nextMillis = parsedNextDate?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
            val reasonClean = input.postponementReason.trim().takeIf { it.isNotEmpty() }

            var createdNextId: Long? = null
            db.withTransaction {
                if (current.isMinutesUpdated) {
                    val changes = listOf(
                        Triple("حالة الجلسة", current.decisionCategory, input.status),
                        Triple("المحضر والقرار", current.courtDecision, input.decisionAndMinutes.trim()),
                        Triple("سبب التأجيل", current.postponementReason, reasonClean)
                    )
                    for ((field, oldV, newV) in changes) {
                        if (oldV != newV) {
                            hearingDao.insertHearingAuditLog(
                                HearingAuditLogEntity(hearingId = current.hearingId, fieldName = field, oldValue = oldV, newValue = newV, changedAt = now)
                            )
                        }
                    }
                }

                // حفظ الجلسة الحالية وتاريخها ومحضرها دون استبدالها بموعد مستقبلي
                hearingDao.insertHearing(
                    current.copy(
                        decisionCategory = input.status,
                        courtDecision = input.decisionAndMinutes.trim(),
                        nextHearingDate = nextMillis,
                        postponementReason = reasonClean,
                        resultRecordedAt = now,
                        isMinutesUpdated = true,
                        isAlarmDismissed = true
                    )
                )

                // إنشاء سجل جلسة جديدة مستقل مرتبط بالقضية وبالجلسة السابقة عند وجود موعد قادم
                if (nextMillis != null) {
                    createdNextId = hearingDao.insertHearing(
                        HearingEntity(
                            caseId = current.caseId,
                            hearingDate = nextMillis,
                            hearingTime = current.hearingTime,
                            courtDecision = null,
                            decisionCategory = "قادمة",
                            nextHearingDate = null,
                            attendingLawyer = current.attendingLawyer,
                            notes = reasonClean,
                            isMinutesUpdated = false,
                            isAlarmDismissed = false,
                            previousHearingId = current.hearingId
                        )
                    )
                }
            }

            alarmScheduler.cancelAlert(current.hearingId)
            val newId = createdNextId
            if (newId != null && nextMillis != null) {
                alarmScheduler.scheduleFivePmAlert(newId, nextMillis, existing.caseNumber, existing.clientName)
            }
            Result.success(HearingOutcomeResult(current.hearingId, createdNextId))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

package com.smartlawyer.office.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.smartlawyer.office.data.local.*
import com.smartlawyer.office.domain.alarm.HearingAlarmScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

data class HearingOutcomeInput(
    val hearingId: Long,
    val status: String,
    val minutes: String,
    val courtDecision: String,
    val nextHearingIsoDate: String,
    val postponementReason: String,
    val notes: String = "",
    val reminderIsoDate: String = "",
    val reminderTime: String = "17:00",
    val nextHearingTime: String = "09:00",
    val courtName: String = "",
    val judicialCircuit: String = ""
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
        return try { LocalDate.parse(trimmed) }
        catch (_: DateTimeParseException) { null }
    }

    suspend fun saveHearingOutcome(input: HearingOutcomeInput): Result<HearingOutcomeResult> =
        withContext(Dispatchers.IO) {
            try {
                require(input.status in HearingStatuses.ALL) {
                    "حالة الجلسة غير صالحة."
                }

                val nextRaw = input.nextHearingIsoDate.trim()
                val parsedNextDate = if (nextRaw.isNotEmpty()) {
                    parseIsoDateOrNull(nextRaw) ?: return@withContext Result.failure(
                        IllegalArgumentException("صيغة الموعد القادم غير صالحة. استخدم YYYY-MM-DD.")
                    )
                } else null

                if (input.status == HearingStatuses.POSTPONED && parsedNextDate == null) {
                    return@withContext Result.failure(
                        IllegalArgumentException("يجب تحديد الموعد الجديد عند تأجيل الجلسة.")
                    )
                }
                if (input.status != HearingStatuses.POSTPONED && parsedNextDate != null) {
                    return@withContext Result.failure(
                        IllegalArgumentException("لا يمكن إنشاء موعد جديد إلا عند اختيار حالة تأجلت.")
                    )
                }

                val existing = hearingDao.getHearingWithCaseAndClient(input.hearingId)
                    ?: return@withContext Result.failure(
                        IllegalArgumentException("تعذّر العثور على سجل الجلسة.")
                    )

                val current = existing.hearing
                val now = System.currentTimeMillis()
                val nextMillis = if (input.status == HearingStatuses.POSTPONED) {
                    parsedNextDate?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                } else null

                val reminderTime = try {
                    LocalTime.parse(input.reminderTime.trim())
                } catch (_: Exception) {
                    return@withContext Result.failure(
                        IllegalArgumentException("وقت التنبيه غير صالح. استخدم HH:mm.")
                    )
                }
                val nextHearingTime = try {
                    LocalTime.parse(input.nextHearingTime.trim())
                } catch (_: Exception) {
                    return@withContext Result.failure(
                        IllegalArgumentException("وقت الجلسة القادمة غير صالح. استخدم HH:mm مثل 09:00.")
                    )
                }
                val parsedReminderDate = if (input.reminderIsoDate.trim().isNotEmpty()) {
                    parseIsoDateOrNull(input.reminderIsoDate) ?: return@withContext Result.failure(
                        IllegalArgumentException("تاريخ التنبيه غير صالح. استخدم YYYY-MM-DD.")
                    )
                } else if (input.status == HearingStatuses.POSTPONED) {
                    parsedNextDate
                } else null
                val reminderAtMillis = parsedReminderDate
                    ?.atTime(reminderTime)
                    ?.atZone(ZoneId.systemDefault())
                    ?.toInstant()?.toEpochMilli()

                val reasonClean = input.postponementReason.trim()
                    .takeIf { it.isNotEmpty() }

                var createdNextId: Long? = null

                db.withTransaction {
                    val linkedNext = if (nextMillis != null) {
                        hearingDao.getNextHearingForPrevious(current.hearingId)
                    } else null
                    if (linkedNext != null) {
                        require(linkedNext.decisionCategory in listOf("قادمة", "مجدولة")) {
                            "الجلسة الناتجة عن هذا التأجيل سُجلت نتيجتها بالفعل؛ لا يمكن إنشاء موعد بديل تلقائيًا."
                        }
                    }
                    val changes = listOf(
                        Triple("حالة الجلسة", current.decisionCategory, input.status),
                        Triple("محضر الجلسة", current.minutes, input.minutes.trim()),
                        Triple("قرار المحكمة", current.courtDecision, input.courtDecision.trim()),
                        Triple("ملاحظات الجلسة", current.notes, input.notes.trim()),
                        Triple("سبب التأجيل", current.postponementReason, reasonClean),
                        Triple("الموعد القادم", current.nextHearingDate?.toString(), nextMillis?.toString()),
                        Triple("وقت الجلسة القادمة", linkedNext?.hearingTime, if (nextMillis != null) nextHearingTime.toString() else null),
                        Triple("وقت التنبيه القادم", linkedNext?.reminderAt?.toString(), reminderAtMillis?.toString()),
                        Triple("المحكمة", current.courtName, input.courtName.trim().ifEmpty { current.courtName }),
                        Triple("الدائرة القضائية", current.judicialCircuit, input.judicialCircuit.trim().ifEmpty { current.judicialCircuit })
                    )

                    changes.forEach { (field, oldValue, newValue) ->
                        if (oldValue != newValue) {
                            hearingDao.insertHearingAuditLog(
                                HearingAuditLogEntity(
                                    hearingId = current.hearingId,
                                    fieldName = field,
                                    oldValue = oldValue,
                                    newValue = newValue,
                                    changedAt = now
                                )
                            )
                        }
                    }

                    // تحديث نتيجة الجلسة الحالية مع الاحتفاظ بسجلها التاريخي.
                    hearingDao.insertHearing(
                        current.copy(
                            minutes = input.minutes.trim(),
                            courtDecision = input.courtDecision.trim(),
                            notes = input.notes.trim(),
                            decisionCategory = input.status,
                            nextHearingDate = nextMillis,
                            postponementReason = reasonClean,
                            resultRecordedAt = now,
                            courtName = input.courtName.trim().ifEmpty { current.courtName },
                            judicialCircuit = input.judicialCircuit.trim().ifEmpty { current.judicialCircuit },
                            isMinutesUpdated = true,
                            isAlarmDismissed = true
                        )
                    )

                    // التأجيل ينشئ جلسة جديدة ولا يستبدل الجلسة السابقة.
                    if (nextMillis != null) {
                        if (linkedNext != null) {
                            hearingDao.updateHearing(
                                linkedNext.copy(
                                    hearingDate = nextMillis,
                                    hearingTime = nextHearingTime.toString(),
                                    notes = linkedNext.notes,
                                    courtName = input.courtName.trim().ifEmpty { current.courtName },
                                    judicialCircuit = input.judicialCircuit.trim().ifEmpty { current.judicialCircuit },
                                    reminderAt = reminderAtMillis,
                                    isMinutesUpdated = false,
                                    isAlarmDismissed = false
                                )
                            )
                            createdNextId = linkedNext.hearingId
                        } else {
                            createdNextId = hearingDao.insertHearing(
                                HearingEntity(
                                    caseId = current.caseId,
                                    hearingDate = nextMillis,
                                    hearingTime = nextHearingTime.toString(),
                                    courtDecision = null,
                                    decisionCategory = "قادمة",
                                    nextHearingDate = null,
                                    attendingLawyer = current.attendingLawyer,
                                    notes = null,
                                    isMinutesUpdated = false,
                                    isAlarmDismissed = false,
                                    previousHearingId = current.hearingId,
                                    courtName = input.courtName.trim().ifEmpty { current.courtName },
                                    judicialCircuit = input.judicialCircuit.trim().ifEmpty { current.judicialCircuit },
                                    reminderAt = reminderAtMillis
                                )
                            )
                        }
                    }
                }

                alarmScheduler.cancelAlert(current.hearingId)

                val newId = createdNextId
                if (newId != null && nextMillis != null) {
                    reminderAtMillis?.let { alarmScheduler.scheduleAlert(newId, it) }
                }

                Result.success(HearingOutcomeResult(current.hearingId, createdNextId))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}

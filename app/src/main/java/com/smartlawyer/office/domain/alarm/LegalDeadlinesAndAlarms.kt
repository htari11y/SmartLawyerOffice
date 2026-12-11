package com.smartlawyer.office.domain.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.smartlawyer.office.data.local.SmartLawyerDao
import java.time.Instant
import java.time.ZoneId

class LegalDeadlinesAndAlarms(
    private val context: Context,
    private val dao: SmartLawyerDao
) {
    suspend fun findUnresolvedHearingIds(): List<Long> =
        dao.getUnresolvedHearings().map { it.hearingId }

    fun calculateDeadline(
        startEpochMillis: Long,
        statutoryDays: Int,
        excludedEpochDays: Set<Long> = emptySet()
    ): Long {
        require(statutoryDays > 0) { "statutoryDays must be positive." }
        require(excludedEpochDays.isEmpty()) {
            "Holiday-aware deadline calculation has not been implemented."
        }
        val start = Instant.ofEpochMilli(startEpochMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
        return start.plusDays(statutoryDays.toLong())
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    }

    fun scheduleFivePmReminder(
        hearingId: Long,
        caseNumber: String,
        clientName: String
    ): Nothing = throw UnsupportedOperationException(
        "Exact alarms, notification permissions, and persistence are not wired yet."
    )
}

class HearingAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.w(
            "HearingAlarmReceiver",
            "Alarm delivery is scaffolded only; database validation and notifications are not implemented."
        )
    }
}

class RebootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.w(
            "RebootReceiver",
            "Alarm restoration after reboot is not implemented."
        )
    }
}

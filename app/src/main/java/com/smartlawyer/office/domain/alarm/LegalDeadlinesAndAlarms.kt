package com.smartlawyer.office.domain.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

object LegalDeadlineEngine {
    fun calculateDeadline(startDate: LocalDate, statutoryDays: Int, publicHolidays: Set<LocalDate> = emptySet()): LocalDate {
        var deadline = startDate.plusDays(statutoryDays.toLong())
        while (deadline.dayOfWeek == DayOfWeek.FRIDAY || deadline.dayOfWeek == DayOfWeek.SATURDAY || publicHolidays.contains(deadline)) {
            deadline = deadline.plusDays(1)
        }
        return deadline
    }
}

class HearingAlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleFivePmAlert(hearingId: Long, hearingDateMillis: Long, caseNumber: String, clientName: String) {
        val date = Instant.ofEpochMilli(hearingDateMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val triggerMillis = date.atTime(LocalTime.of(17, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val intent = Intent(context, HearingAlertReceiver::class.java).apply {
            action = "com.smartlawyer.office.ACTION_CHECK_HEARING_MINUTES"
            putExtra("HEARING_ID", hearingId)
        }
        val pi = PendingIntent.getBroadcast(context, hearingId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarmManager.cancel(pi)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
    }

    fun cancelAlert(hearingId: Long) {
        val intent = Intent(context, HearingAlertReceiver::class.java).apply {
            action = "com.smartlawyer.office.ACTION_CHECK_HEARING_MINUTES"
            putExtra("HEARING_ID", hearingId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            hearingId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pi)
        pi.cancel()
    }
}

class HearingAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {}
}

class DismissAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {}
}

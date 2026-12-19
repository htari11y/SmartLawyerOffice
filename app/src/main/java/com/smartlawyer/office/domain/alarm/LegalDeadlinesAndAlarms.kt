package com.smartlawyer.office.domain.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.smartlawyer.office.MainActivity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

object LegalDeadlineEngine {
    fun isExcludedNonWorkingDay(
        date: LocalDate,
        judicialBreakRange: ClosedRange<LocalDate>? = null,
        extraHolidays: Set<LocalDate> = emptySet()
    ): Boolean {
        if (date.dayOfWeek == DayOfWeek.FRIDAY) return true
        if (extraHolidays.contains(date)) return true
        if (judicialBreakRange != null && date in judicialBreakRange) return true
        // العطل الوطنية الرسمية الثابتة
        val md = Pair(date.monthValue, date.dayOfMonth)
        if (md in setOf(Pair(5, 1), Pair(5, 22), Pair(9, 26), Pair(10, 14), Pair(11, 30))) return true
        // الأعياد الدينية الهجرية متعددة الأيام (عيد الفطر 28 رمضان - 5 شوال، عيد الأضحى 8 - 15 ذو الحجة)
        val hijri = java.time.chrono.HijrahDate.from(date)
        val hMonth = hijri.get(java.time.temporal.ChronoField.MONTH_OF_YEAR)
        val hDay = hijri.get(java.time.temporal.ChronoField.DAY_OF_MONTH)
        if ((hMonth == 9 && hDay >= 28) || (hMonth == 10 && hDay <= 5)) return true
        if (hMonth == 12 && hDay in 8..15) return true
        return false
    }

    fun calculateDeadline(
        startDate: LocalDate,
        statutoryDays: Int,
        publicHolidays: Set<LocalDate> = emptySet(),
        judicialBreakRange: ClosedRange<LocalDate>? = null
    ): LocalDate {
        var cur = startDate
        var remaining = statutoryDays.coerceAtLeast(1)
        while (remaining > 0) {
            cur = cur.plusDays(1)
            if (!isExcludedNonWorkingDay(cur, judicialBreakRange, publicHolidays)) {
                remaining--
            }
        }
        while (isExcludedNonWorkingDay(cur, judicialBreakRange, publicHolidays)) {
            cur = cur.plusDays(1)
        }
        return cur
    }
}

class HearingAlarmScheduler(private val context: Context) {
    private val alarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleFivePmAlert(
        hearingId: Long,
        hearingDateMillis: Long,
        caseNumber: String,
        clientName: String
    ) {
        val date = Instant.ofEpochMilli(hearingDateMillis)
            .atZone(ZoneId.systemDefault()).toLocalDate()
        val trigger = date.atTime(LocalTime.of(17, 0))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        scheduleAlert(hearingId, trigger)
    }

    fun scheduleAlert(hearingId: Long, triggerAtMillis: Long) {
        val intent = Intent(context, HearingAlertReceiver::class.java).apply {
            action = ACTION_HEARING_ALERT
            putExtra(EXTRA_HEARING_ID, hearingId)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            hearingId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pending)
        val trigger = maxOf(triggerAtMillis, System.currentTimeMillis() + 1000L)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            trigger,
            pending
        )
    }

    fun cancelAlert(hearingId: Long) {
        val intent = Intent(context, HearingAlertReceiver::class.java).apply {
            action = ACTION_HEARING_ALERT
            putExtra(EXTRA_HEARING_ID, hearingId)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            hearingId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pending)
        pending.cancel()
    }

    companion object {
        const val ACTION_HEARING_ALERT =
            "com.smartlawyer.office.ACTION_CHECK_HEARING_MINUTES"
        const val EXTRA_HEARING_ID = "HEARING_ID"
    }
}

class HearingAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val hearingId = intent.getLongExtra(
            HearingAlarmScheduler.EXTRA_HEARING_ID, -1L
        )
        if (hearingId < 0L) return

        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        val channelId = "hearing_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "تنبيهات الجلسات",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "تذكير بمواعيد الجلسات ومراجعة محاضرها"
            }
            manager.createNotificationChannel(channel)
        }

        if (
            Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            hearingId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, DismissAlertReceiver::class.java).apply {
            action = "com.smartlawyer.office.ACTION_DISMISS_HEARING_ALERT"
            putExtra(HearingAlarmScheduler.EXTRA_HEARING_ID, hearingId)
        }
        val dismissPending = PendingIntent.getBroadcast(
            context,
            hearingId.toInt(),
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("تذكير بموعد جلسة")
            .setContentText("يرجى مراجعة بيانات الجلسة ومحضرها.")
            .setStyle(
                Notification.BigTextStyle().bigText(
                    "حان موعد التذكير بالجلسة رقم $hearingId. " +
                        "افتح التطبيق لمراجعة بيانات الجلسة."
                )
            )
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "إغلاق التنبيه",
                dismissPending
            )
            .build()

        manager.notify(hearingId.toInt(), notification)
    }
}

class DismissAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(
            HearingAlarmScheduler.EXTRA_HEARING_ID, -1L
        )
        if (id >= 0L) {
            val manager = context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as NotificationManager
            manager.cancel(id.toInt())
        }
    }
}

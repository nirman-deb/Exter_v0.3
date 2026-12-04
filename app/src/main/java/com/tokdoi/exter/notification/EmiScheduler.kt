package com.tokdoi.exter.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.tokdoi.exter.data.Loan
import com.tokdoi.exter.data.LoanSchedule
import com.tokdoi.exter.receiver.EmiAlarmReceiver
import java.util.Calendar

object EmiScheduler {

    fun scheduleNextEmiAlarm(context: Context, loan: Loan, nextSchedule: LoanSchedule?) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val intent = Intent(context, EmiAlarmReceiver::class.java).apply {
            putExtra("loanId", loan.id)
            putExtra("lenderName", loan.lenderName)
            putExtra("amount", nextSchedule?.emiAmount ?: 0.0)
            putExtra("installmentNumber", nextSchedule?.installmentNumber ?: 0)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            loan.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // If no schedule remaining or loan is inactive, cancel alarm
        if (nextSchedule == null) {
            alarmManager.cancel(pendingIntent)
            return
        }

        // Set alarm for 9:00 AM on the scheduled due date
        val triggerCal = Calendar.getInstance().apply {
            timeInMillis = nextSchedule.dueDate
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }

        // If 9 AM already passed today, set it for immediate check
        val triggerTime = if (triggerCal.timeInMillis < System.currentTimeMillis()) {
            System.currentTimeMillis() + 5000 // 5 seconds grace period
        } else {
            triggerCal.timeInMillis
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
        } else {
            alarmManager.setExact(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
        }
    }

    fun cancelAlarm(context: Context, loanId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, EmiAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            loanId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }
}
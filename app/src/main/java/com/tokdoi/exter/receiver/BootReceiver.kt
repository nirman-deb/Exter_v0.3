package com.tokdoi.exter.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tokdoi.exter.data.AppDatabase
import com.tokdoi.exter.data.LoanStatus
import com.tokdoi.exter.notification.EmiScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val database = AppDatabase.getDatabase(context)
            val dao = database.appDao()

            CoroutineScope(Dispatchers.IO).launch {
                val activeLoans = dao.getAllLoans().first().filter { it.status == LoanStatus.ACTIVE }

                for (loan in activeLoans) {
                    val schedules = dao.getSchedulesForLoan(loan.id).first()
                    val nextSchedule = schedules.firstOrNull { !it.isPaid }
                    EmiScheduler.scheduleNextEmiAlarm(context, loan, nextSchedule)
                }
            }
        }
    }
}
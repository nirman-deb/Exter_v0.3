package com.tokdoi.exter.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.tokdoi.exter.MainActivity
import com.tokdoi.exter.R

class EmiAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "emi_reminders_channel"
        const val CHANNEL_NAME = "EMI Payment Reminders"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val loanId = intent.getStringExtra("loanId") ?: return
        val lenderName = intent.getStringExtra("lenderName") ?: "Loan"
        val amount = intent.getDoubleExtra("amount", 0.0)
        val installmentNumber = intent.getIntExtra("installmentNumber", 1)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Create Channel for Android 8.0+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies when monthly EMI installments are due"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        // Tap notification to open the app directly
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val tapPendingIntent = PendingIntent.getActivity(
            context,
            loanId.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("EMI Due: $lenderName")
            .setContentText("Installment #$installmentNumber of ₹$amount is due today.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Your monthly EMI installment #$installmentNumber of ₹$amount for $lenderName is due today. Open Exter to mark it as paid.")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)
            .build()

        notificationManager.notify(loanId.hashCode(), notification)
    }
}
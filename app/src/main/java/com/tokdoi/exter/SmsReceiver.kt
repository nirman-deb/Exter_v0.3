package com.tokdoi.exter.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.tokdoi.exter.data.AppDatabase
import com.tokdoi.exter.data.PendingSms
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.regex.Pattern

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                if (messages.isNullOrEmpty()) {
                    pendingResult.finish()
                    return@launch
                }

                val fullBody = messages.joinToString("") { it.messageBody ?: "" }
                val sender = messages[0].originatingAddress ?: ""

                // --- ADVANCED SANDBOX ENGINE ---
                // Detect if the sender ID belongs to a bank/financial institution
                val isBankSender = sender.contains("bank", ignoreCase = true) ||
                        sender.contains("bk", ignoreCase = true) ||
                        sender.contains("upi", ignoreCase = true) ||
                        sender.contains("sbi", ignoreCase = true) ||
                        sender.contains("hdfc", ignoreCase = true) ||
                        sender.contains("icici", ignoreCase = true) ||
                        sender.contains("axis", ignoreCase = true) ||
                        sender.contains("paytm", ignoreCase = true) ||
                        Pattern.compile("^[A-Z]{2}-[A-Z0-9]{3,}$", Pattern.CASE_INSENSITIVE).matcher(sender).find()

                val isDebited = fullBody.contains("debited", ignoreCase = true) ||
                        fullBody.contains("spent", ignoreCase = true) ||
                        fullBody.contains("paid", ignoreCase = true) ||
                        fullBody.contains("txn of", ignoreCase = true) ||
                        fullBody.contains("sent rs", ignoreCase = true)

                val amount = extractAmount(fullBody)

                // If it's a confirmed transaction, OR if it's from a bank but format is unknown (Sandbox trigger)
                if ((isDebited && amount != null && amount > 0) || isBankSender) {

                    val finalAmount = amount ?: 0.0
                    val merchant = if (amount != null && isDebited) extractMerchant(fullBody) else "Review Required"
                    val database = AppDatabase.getDatabase(context)

                    val pendingSms = PendingSms(
                        rawMessage = fullBody,
                        extractedAmount = finalAmount,
                        merchant = merchant,
                        timestamp = System.currentTimeMillis()
                    )
                    database.appDao().insertPendingSms(pendingSms)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun extractAmount(message: String): Double? {
        val regex = "(?:rs\\.?|inr|rs|₹)\\s*([0-9,]+(?:\\.[0-9]{1,2})?)"
        val pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE)
        val matcher = pattern.matcher(message)

        if (matcher.find()) {
            val amountStr = matcher.group(1)?.replace(",", "")
            return amountStr?.toDoubleOrNull()
        }
        return null
    }

    private fun extractMerchant(message: String): String {
        val regex = "(?:to|at|vpa|info)\\s+([a-zA-Z0-9@._\\s]{2,20})(?:\\son|\\sref|\\sbal|\\.)"
        val pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE)
        val matcher = pattern.matcher(message)

        if (matcher.find()) {
            return matcher.group(1)?.trim() ?: "Transaction"
        }
        return "Transaction"
    }
}
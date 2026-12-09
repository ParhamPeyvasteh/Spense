package com.spense.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.spense.app.SpenseApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BankSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (parts.isEmpty()) return
        val sender = parts.first().originatingAddress ?: return
        val body = parts.joinToString("") { it.messageBody.orEmpty() }
        val sentAt = parts.first().timestampMillis
        val receivedAt = System.currentTimeMillis()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                (context.applicationContext as SpenseApplication).repository.receive(sender, body, sentAt, receivedAt)
            } catch (_: Exception) {
                // Never put financial message content in device logs.
                Log.e("Spense", "Could not save incoming bank SMS; import history to recover it.")
            } finally {
                pending.finish()
            }
        }
    }
}

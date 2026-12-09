package com.spense.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.RemoteInput
import com.spense.app.SpenseApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReasonReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(TransactionNotifications.ENTRY_ID, -1)
        val reason = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(TransactionNotifications.REASON_KEY)?.toString()
        if (id < 0 || reason.isNullOrBlank()) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                (context.applicationContext as SpenseApplication).repository.saveReason(id, reason)
            } catch (_: Exception) {
                Log.e("Spense", "Could not save reason; open Spense to try again.")
            } finally {
                pending.finish()
            }
        }
    }
}

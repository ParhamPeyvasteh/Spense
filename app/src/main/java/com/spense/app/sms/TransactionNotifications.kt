package com.spense.app.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.spense.app.MainActivity
import com.spense.app.R
import com.spense.app.data.BankEntry
import com.spense.app.data.EntryKind
import java.text.NumberFormat

object TransactionNotifications {
    const val ENTRY_ID = "entry_id"
    const val REASON_KEY = "transaction_reason"
    private const val CHANNEL = "bank_transactions"

    fun enabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    fun settingsIntent(context: Context): Intent {
        val action = if (NotificationManagerCompat.from(context).areNotificationsEnabled())
            Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS
        return Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL)
    }

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Bank activity & reasons", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Add a reason for each bank income or expense."
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
        )
    }

    fun show(context: Context, entry: BankEntry) {
        if (!entry.needsAttention) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        if (!enabled(context)) return
        val contentIntent = PendingIntent.getActivity(
            context, entry.id.toInt(), Intent(context, MainActivity::class.java)
                .putExtra(ENTRY_ID, entry.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = when (entry.kind) {
            EntryKind.INCOME -> "Income received"
            EntryKind.EXPENSE -> "Expense recorded"
            else -> "Bank message needs a look"
        }
        val money = entry.amount?.let { amount ->
            val formatted = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 8 }.format(amount)
            "${entry.currency} $formatted"
        }
        val text = money?.let { "$it - What was it for?" } ?: "Open Spense to check this message."
        val publicVersion = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle("Spense")
            .setContentText("New bank activity. Unlock to add details.").build()
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        if (entry.isTransaction) {
            val replyIntent = PendingIntent.getBroadcast(
                context, entry.id.toInt(), Intent(context, ReasonReceiver::class.java).putExtra(ENTRY_ID, entry.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            builder.addAction(NotificationCompat.Action.Builder(
                R.drawable.ic_notification, "Add reason", replyIntent,
            ).addRemoteInput(RemoteInput.Builder(REASON_KEY).setLabel("What was this for?").build())
                .setAllowGeneratedReplies(false).build())
        }
        try {
            NotificationManagerCompat.from(context).notify(entry.id.toInt(), builder.build())
        } catch (_: SecurityException) {
            // Permission can change between the check and posting. The entry stays in the review queue.
        }
    }

    fun cancel(context: Context, id: Long) = NotificationManagerCompat.from(context).cancel(id.toInt())
}

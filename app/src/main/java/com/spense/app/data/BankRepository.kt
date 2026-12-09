package com.spense.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.spense.app.sms.TransactionNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.BigDecimal
import java.util.Locale

class BankRepository(private val context: Context) {
    private val preferences = context.getSharedPreferences("bank", Context.MODE_PRIVATE)
    private val database = LedgerDatabase(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(LedgerState(settings = readSettings()))
    val state = mutableState.asStateFlow()

    init { refresh() }

    fun refresh() {
        scope.launch { mutex.withLock { reload() } }
    }

    fun dismissNotice() { mutableState.update { it.copy(notice = null) } }

    suspend fun findEntry(id: Long): BankEntry? = mutex.withLock { database.entry(id) }

    fun saveSettings(settings: BankSettings) {
        scope.launch {
            mutex.withLock {
                preferences.edit()
                    .putString("sender", settings.sender.trim())
                    .putString("currency", settings.currency.trim().uppercase(Locale.ROOT))
                    .putString("income", settings.rules.incomeWords)
                    .putString("expense", settings.rules.expenseWords)
                    .putString("amount_pattern", settings.rules.amountPattern)
                    .putString("balance_pattern", settings.rules.balancePattern)
                    .putString("decimal_mode", settings.rules.decimalMode.name)
                    .commit()
                reload()
            }
        }
    }

    suspend fun receive(sender: String, body: String, sentAt: Long, receivedAt: Long) {
        mutex.withLock {
            val settings = readSettings()
            if (!settings.configured || normalizeSender(sender) != settings.senderKey) return@withLock
            val parsed = SmsParser.parse(body, settings.rules)
            if (parsed.kind == EntryKind.IGNORED) return@withLock
            val smsId = findInboxId(sender, body, sentAt, receivedAt)
            val id = database.insert(settings, sender, body, receivedAt, sentAt, parsed, smsId)
            reload()
            if (id != -1L) database.entry(id)?.let { TransactionNotifications.show(context, it) }
        }
    }

    fun importHistory(days: Int) {
        if (state.value.importing) return
        mutableState.update { it.copy(importing = true) }
        scope.launch {
            try {
                val settings = mutex.withLock { readSettings() }
                check(settings.configured) { "Choose a bank sender first." }
                check(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
                    "Allow SMS access before importing your bank messages."
                }
                val since = if (days == 0) 0 else System.currentTimeMillis() - days * 86_400_000L
                var added = 0
                var matched = 0
                context.contentResolver.query(
                    Telephony.Sms.Inbox.CONTENT_URI,
                    arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT, Telephony.Sms._ID),
                    "${Telephony.Sms.DATE} >= ?", arrayOf(since.toString()), "${Telephony.Sms.DATE} ASC",
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val sender = cursor.getString(0) ?: continue
                        if (normalizeSender(sender) != settings.senderKey) continue
                        val body = cursor.getString(1) ?: continue
                        matched++
                        val parsed = SmsParser.parse(body, settings.rules)
                        if (parsed.kind == EntryKind.IGNORED) continue
                        val received = cursor.getLong(2)
                        val sent = cursor.getLong(3)
                        val smsId = cursor.getLong(4)
                        // Release the lock between messages so a live SMS is not blocked by a long import.
                        val id = mutex.withLock { database.insert(settings, sender, body, received, sent, parsed, smsId) }
                        if (id != -1L) added++
                    }
                }
                mutex.withLock { reload() }
                mutableState.update { it.copy(notice = if (matched == 0)
                    "No SMS found for ${settings.sender}. Check the sender number or code. RCS chats are not SMS."
                else "$added new messages added for ${settings.sender}. Existing entries and reasons were kept.") }
            } catch (error: Exception) {
                mutableState.update { it.copy(notice = error.message ?: "Could not import SMS. Try again from settings.") }
            } finally {
                mutableState.update { it.copy(importing = false) }
            }
        }
    }

    suspend fun recentSenders(): List<String> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return emptyList()
        return context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS), null, null, "${Telephony.Sms.DATE} DESC",
        )?.use { cursor ->
            val senders = linkedMapOf<String, String>()
            while (cursor.moveToNext() && senders.size < 150) {
                val sender = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                senders.putIfAbsent(normalizeSender(sender), sender)
            }
            senders.values.toList()
        } ?: emptyList()
    }

    private fun findInboxId(sender: String, body: String, sentAt: Long, receivedAt: Long): Long? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.DATE_SENT),
                "${Telephony.Sms.BODY} = ? AND ${Telephony.Sms.DATE} BETWEEN ? AND ?",
                arrayOf(body, (receivedAt - 2000).toString(), (receivedAt + 2000).toString()), null,
            )?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val address = cursor.getString(1) ?: continue
                        val dateSent = cursor.getLong(2)
                        if (normalizeSender(address) == normalizeSender(sender) && (dateSent <= 0 || dateSent / 1000 == sentAt / 1000)) add(cursor.getLong(0))
                    }
                }.singleOrNull()
            }
        } catch (_: Exception) { null }
    }

    fun updateEntry(id: Long, kind: EntryKind, amount: BigDecimal?, balance: BigDecimal?, reason: String) {
        scope.launch {
            mutex.withLock {
                database.saveEntry(id, kind, amount, balance, reason)
                TransactionNotifications.cancel(context, id)
                reload()
            }
        }
    }

    suspend fun saveReason(id: Long, reason: String) {
        if (reason.isBlank()) return
        mutex.withLock {
            database.saveReason(id, reason.take(1000))
            TransactionNotifications.cancel(context, id)
            reload()
        }
    }

    fun reparseReviews() {
        scope.launch {
            mutex.withLock {
                val settings = readSettings()
                var updated = 0
                database.entries(settings).filter { it.kind == EntryKind.REVIEW }.forEach { entry ->
                    val parsed = SmsParser.parse(entry.body, settings.rules)
                    if (parsed.kind != EntryKind.REVIEW) {
                        database.saveEntry(entry.id, parsed.kind, parsed.amount, parsed.balance, entry.reason)
                        updated++
                    }
                }
                reload()
                mutableState.update { it.copy(notice = "$updated messages recognized with your current rules.") }
            }
        }
    }

    private fun reload() {
        val settings = readSettings()
        val entries = database.entries(settings)
        mutableState.update { it.copy(settings = settings, entries = entries, loading = false) }
    }

    private fun readSettings(): BankSettings {
        val defaults = ParserRules()
        return BankSettings(
            sender = preferences.getString("sender", "") ?: "",
            currency = preferences.getString("currency", "USD") ?: "USD",
            rules = ParserRules(
                incomeWords = preferences.getString("income", defaults.incomeWords) ?: defaults.incomeWords,
                expenseWords = preferences.getString("expense", defaults.expenseWords) ?: defaults.expenseWords,
                amountPattern = preferences.getString("amount_pattern", "") ?: "",
                balancePattern = preferences.getString("balance_pattern", "") ?: "",
                decimalMode = runCatching { DecimalMode.valueOf(preferences.getString("decimal_mode", "AUTO") ?: "AUTO") }
                    .getOrDefault(DecimalMode.AUTO),
            ),
        )
    }
}

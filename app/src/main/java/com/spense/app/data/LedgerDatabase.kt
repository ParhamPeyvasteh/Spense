package com.spense.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.math.BigDecimal
import java.security.MessageDigest

class LedgerDatabase(context: Context, name: String = "spense.db") : SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE entries (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                fingerprint TEXT NOT NULL UNIQUE,
                sender TEXT NOT NULL,
                sender_key TEXT NOT NULL,
                currency TEXT NOT NULL,
                sms_id INTEGER,
                body TEXT NOT NULL,
                received_at INTEGER NOT NULL,
                kind TEXT NOT NULL,
                amount TEXT,
                balance TEXT,
                reason TEXT NOT NULL DEFAULT '',
                issue TEXT
            )""".trimIndent(),
        )
        db.execSQL("CREATE INDEX entries_bank_date ON entries(sender_key, currency, received_at DESC)")
        db.execSQL("CREATE UNIQUE INDEX entries_sms_source ON entries(sender_key, currency, sms_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun insert(
        settings: BankSettings,
        sender: String,
        body: String,
        receivedAt: Long,
        sentAt: Long,
        parsed: ParsedSms,
        smsId: Long? = null,
    ): Long {
        if (smsId != null) {
            val sourceExists = readableDatabase.query("entries", arrayOf("id"),
                "sender_key = ? AND currency = ? AND sms_id = ?",
                arrayOf(settings.senderKey, settings.currency, smsId.toString()), null, null, null)
                .use { it.moveToFirst() }
            if (sourceExists) return -1L
            if (sentAt <= 0) {
                // Some inbox providers omit DATE_SENT. Bind their row to an unbound live receipt.
                val candidates = readableDatabase.query("entries", arrayOf("id"),
                    "sender_key = ? AND currency = ? AND body = ? AND sms_id IS NULL AND received_at BETWEEN ? AND ?",
                    arrayOf(settings.senderKey, settings.currency, body, (receivedAt - 2000).toString(), (receivedAt + 2000).toString()),
                    null, null, null).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getLong(0)) } }
                if (candidates.size == 1) {
                    writableDatabase.update("entries", ContentValues().apply { put("sms_id", smsId) },
                        "id = ?", arrayOf(candidates.single().toString()))
                    return -1L
                }
            }
        }
        // SMS PDUs have second precision. DATE_SENT preserves that identity during inbox imports.
        val identityTime = sentAt.takeIf { it > 0 } ?: receivedAt
        val identity = "${normalizeSender(sender)}\n${settings.currency}\n${identityTime / 1000}\n${body.trim()}"
        var fingerprint = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray())
            .joinToString("") { "%02x".format(it) }
        if (smsId != null) {
            val previousSource = readableDatabase.query("entries", arrayOf("sms_id"), "fingerprint = ?",
                arrayOf(fingerprint), null, null, null).use {
                if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
            }
            if (previousSource != null && previousSource != smsId) {
                // Distinct inbox rows remain separate even with identical text in the same second.
                fingerprint += ":$smsId"
            }
        }
        val values = ContentValues().apply {
            put("fingerprint", fingerprint)
            put("sender", sender)
            put("sender_key", normalizeSender(sender))
            put("currency", settings.currency)
            if (smsId != null) put("sms_id", smsId)
            put("body", body)
            put("received_at", receivedAt)
            put("kind", parsed.kind.name)
            put("amount", parsed.amount?.toPlainString())
            put("balance", parsed.balance?.toPlainString())
            put("issue", parsed.issue)
        }
        val id = writableDatabase.insertWithOnConflict("entries", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        if (id == -1L && smsId != null) {
            writableDatabase.update("entries", ContentValues().apply { put("sms_id", smsId) },
                "fingerprint = ? AND sms_id IS NULL", arrayOf(fingerprint))
        }
        return id
    }

    fun entries(settings: BankSettings): List<BankEntry> = readableDatabase.query(
        "entries", null, "sender_key = ? AND currency = ? AND kind != ?",
        arrayOf(settings.senderKey, settings.currency, EntryKind.IGNORED.name),
        null, null, "received_at DESC, id DESC",
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.entry()) } }

    fun entry(id: Long): BankEntry? = readableDatabase.query(
        "entries", null, "id = ?", arrayOf(id.toString()), null, null, null,
    ).use { if (it.moveToFirst()) it.entry() else null }

    fun saveEntry(id: Long, kind: EntryKind, amount: BigDecimal?, balance: BigDecimal?, reason: String) {
        writableDatabase.update("entries", ContentValues().apply {
            put("kind", kind.name)
            put("amount", amount?.toPlainString())
            put("balance", balance?.toPlainString())
            put("reason", reason.trim())
            putNull("issue")
        }, "id = ?", arrayOf(id.toString()))
    }

    fun saveReason(id: Long, reason: String) {
        writableDatabase.update("entries", ContentValues().apply { put("reason", reason.trim()) },
            "id = ? AND kind IN (?, ?)",
            arrayOf(id.toString(), EntryKind.INCOME.name, EntryKind.EXPENSE.name))
    }

    private fun Cursor.entry() = BankEntry(
        id = getLong(getColumnIndexOrThrow("id")),
        sender = getString(getColumnIndexOrThrow("sender")),
        currency = getString(getColumnIndexOrThrow("currency")),
        body = getString(getColumnIndexOrThrow("body")),
        receivedAt = getLong(getColumnIndexOrThrow("received_at")),
        kind = EntryKind.valueOf(getString(getColumnIndexOrThrow("kind"))),
        amount = getString(getColumnIndexOrThrow("amount"))?.toBigDecimalOrNull(),
        balance = getString(getColumnIndexOrThrow("balance"))?.toBigDecimalOrNull(),
        reason = getString(getColumnIndexOrThrow("reason")),
        issue = getString(getColumnIndexOrThrow("issue")),
    )
}

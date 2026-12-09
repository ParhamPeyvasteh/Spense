package com.spense.app.data

import java.math.BigDecimal
import java.util.Locale

data class BankSettings(
    val sender: String = "",
    val currency: String = "USD",
    val rules: ParserRules = ParserRules(),
) {
    val configured: Boolean get() = sender.isNotBlank()
    val senderKey: String get() = normalizeSender(sender)
}

data class BankEntry(
    val id: Long,
    val sender: String,
    val currency: String,
    val body: String,
    val receivedAt: Long,
    val kind: EntryKind,
    val amount: BigDecimal?,
    val balance: BigDecimal?,
    val reason: String,
    val issue: String?,
) {
    val isTransaction: Boolean get() = kind == EntryKind.INCOME || kind == EntryKind.EXPENSE
    val needsAttention: Boolean get() = kind == EntryKind.REVIEW || (isTransaction && reason.isBlank())
}

data class LedgerState(
    val settings: BankSettings = BankSettings(),
    val entries: List<BankEntry> = emptyList(),
    val loading: Boolean = true,
    val importing: Boolean = false,
    val notice: String? = null,
)

fun normalizeSender(sender: String): String {
    val normalized = SmsParser.normalizeDigits(sender).trim()
    return if (normalized.any { it.isLetter() }) {
        normalized.filterNot { it.isWhitespace() }.uppercase(Locale.ROOT)
    } else {
        normalized.filter { it.isDigit() }.removePrefix("00")
    }
}

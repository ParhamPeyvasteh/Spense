package com.spense.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

@RunWith(AndroidJUnit4::class)
class LedgerDatabaseTest {
    private lateinit var context: Context
    private lateinit var database: LedgerDatabase
    private val settings = BankSettings("BANK", "USD")
    private val databaseName = "spense-test.db"

    @Before fun prepare() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(databaseName)
        database = LedgerDatabase(context, databaseName)
    }

    @After fun cleanUp() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test fun reimportDoesNotDuplicateOrOverwriteReason() {
        val sent = 1_790_000_000_000L
        val parsed = ParsedSms(EntryKind.EXPENSE, BigDecimal("12.50"), BigDecimal("987.50"))
        val id = database.insert(settings, "BANK", "Debited 12.50. Balance 987.50", sent + 500, sent, parsed)
        database.saveReason(id, "Lunch")
        val duplicate = database.insert(settings, "BANK", "Debited 12.50. Balance 987.50", sent + 1500, sent, parsed)
        assertEquals(-1L, duplicate)
        val entries = database.entries(settings)
        assertEquals(1, entries.size)
        assertEquals("Lunch", entries.single().reason)
        assertEquals(BigDecimal("12.50"), entries.single().amount)
        assertFalse(entries.single().needsAttention)
    }

    @Test fun identicalAmountsAtDifferentTimesAreSeparateTransactions() {
        val parsed = ParsedSms(EntryKind.EXPENSE, BigDecimal("10"))
        val first = database.insert(settings, "BANK", "Debited 10", 10000, 10000, parsed)
        val second = database.insert(settings, "BANK", "Debited 10", 11000, 11000, parsed)
        assertNotEquals(first, second)
        assertEquals(2, database.entries(settings).size)
    }

    @Test fun missingProviderSendDateKeepsLiveReasonAndTotal() {
        val parsed = ParsedSms(EntryKind.EXPENSE, BigDecimal("10"))
        val id = database.insert(settings, "BANK", "Debited 10", 12010, 10000, parsed)
        database.saveReason(id, "Coffee")
        val imported = database.insert(settings, "BANK", "Debited 10", 12000, 0, parsed, smsId = 42)
        assertEquals(-1L, imported)
        assertEquals(1, database.entries(settings).size)
        assertEquals("Coffee", database.entries(settings).single().reason)
        assertEquals(-1L, database.insert(settings, "BANK", "Debited 10", 12000, 0, parsed, smsId = 42))
    }

    @Test fun distinctInboxRowsWithIdenticalTextAndTimeAreKept() {
        val parsed = ParsedSms(EntryKind.EXPENSE, BigDecimal("10"))
        val first = database.insert(settings, "BANK", "Debited 10", 10000, 10000, parsed, smsId = 1)
        val second = database.insert(settings, "BANK", "Debited 10", 10000, 10000, parsed, smsId = 2)
        assertNotEquals(-1L, first)
        assertNotEquals(-1L, second)
        assertEquals(2, database.entries(settings).size)
    }

    @Test fun senderAndCurrencyKeepIndependentLogs() {
        val parsed = ParsedSms(EntryKind.INCOME, BigDecimal("1000"))
        database.insert(settings, "BANK", "Credited 1000", 10000, 10000, parsed)
        val otherSender = BankSettings("OTHERBANK", "USD")
        database.insert(otherSender, "OTHERBANK", "Credited 1000", 10000, 10000, parsed)
        assertEquals(1, database.entries(settings).size)
        assertEquals(1, database.entries(otherSender).size)
        assertEquals(0, database.entries(settings.copy(currency = "EUR")).size)
        val euros = settings.copy(currency = "EUR")
        database.insert(euros, "BANK", "Credited 1000", 10000, 10000, parsed)
        assertEquals(1, database.entries(euros).size)
        assertEquals(1, database.entries(settings).size)
    }

    @Test fun correctedReviewPersistsAndIgnoredMessagesStayHidden() {
        val id = database.insert(settings, "BANK", "Unknown bank format", 10000, 10000, ParsedSms(EntryKind.REVIEW))
        database.saveEntry(id, EntryKind.INCOME, BigDecimal("50.01"), null, "Refund")
        assertEquals(EntryKind.INCOME, database.entry(id)?.kind)
        assertEquals("Refund", database.entry(id)?.reason)
        database.saveEntry(id, EntryKind.IGNORED, null, null, "")
        assertEquals(0, database.entries(settings).size)
        assertEquals(EntryKind.IGNORED, database.entry(id)?.kind)
    }
}

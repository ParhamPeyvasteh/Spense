package com.spense.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ModelsTest {
    @Test fun senderMatchingNormalizesFormattingWithoutMatchingUnrelatedSuffixes() {
        assertEquals(normalizeSender("+44 (20) 1234-5678"), normalizeSender("0044 20 1234 5678"))
        assertEquals(normalizeSender("MyBank"), normalizeSender("MYBANK"))
        assertNotEquals(normalizeSender("+44 20 1234 5678"), normalizeSender("020 1234 5678"))
        assertNotEquals(normalizeSender("BANK"), normalizeSender("OTHERBANK"))
    }

    @Test fun onlyUnexplainedTransactionsAndUnrecognizedMessagesNeedAttention() {
        val unexplained = BankEntry(1, "BANK", "USD", "Debited 5", 1000, EntryKind.EXPENSE,
            BigDecimal("5"), null, "", null)
        assertTrue(unexplained.needsAttention)
        assertFalse(unexplained.copy(reason = "Coffee").needsAttention)
        assertTrue(unexplained.copy(kind = EntryKind.INCOME).needsAttention)
        assertTrue(unexplained.copy(kind = EntryKind.REVIEW, amount = null).needsAttention)
        assertFalse(unexplained.copy(kind = EntryKind.BALANCE, amount = null).needsAttention)
        assertFalse(unexplained.copy(kind = EntryKind.IGNORED, amount = null).needsAttention)
    }
}

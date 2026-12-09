package com.spense.app.data

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsParserTest {
    @Test
    fun typicalCreditKeepsAccountDateAndBalanceOutOfAmount() {
        val result = SmsParser.parse(
            "Your account XX1234 was credited with USD 2,500.00 on 06/12/2026. Available balance USD 7,800.50",
        )

        assertEquals(EntryKind.INCOME, result.kind)
        assertMoney("2500.00", result.amount)
        assertMoney("7800.50", result.balance)
        assertNull(result.issue)
    }

    @Test
    fun typicalDebitAcceptsSentencePunctuationWithoutTruncatingDecimals() {
        val result = SmsParser.parse("Card XX1234 debited by 42.50. Balance: 957.50")

        assertEquals(EntryKind.EXPENSE, result.kind)
        assertMoney("42.50", result.amount)
        assertMoney("957.50", result.balance)
    }

    @Test
    fun labelsMayTouchNumbersAndCurrencyMayUseNonbreakingWhitespace() {
        val compact = SmsParser.parse("Debited:42.50; Balance:957.50")
        val spaced = SmsParser.parse("Debited USD\u00a042.50. Balance:\u202f957.50")

        listOf(compact, spaced).forEach {
            assertEquals(EntryKind.EXPENSE, it.kind)
            assertMoney("42.50", it.amount)
            assertMoney("957.50", it.balance)
        }
    }

    @Test
    fun separateAmountFieldCanFollowTransactionAndCardFields() {
        val result = SmsParser.parse("Purchase\nCard: 1234\nAmount: USD 42.50\nTime: 12:45\nBalance: 957.50")

        assertEquals(EntryKind.EXPENSE, result.kind)
        assertMoney("42.50", result.amount)
        assertMoney("957.50", result.balance)
    }

    @Test
    fun currencyMayTouchTheNumberOrFollowIt() {
        val prefix = SmsParser.parse("Credited USD2500.00")
        val suffix = SmsParser.parse("42.50USD debited")

        assertEquals(EntryKind.INCOME, prefix.kind)
        assertMoney("2500.00", prefix.amount)
        assertEquals(EntryKind.EXPENSE, suffix.kind)
        assertMoney("42.50", suffix.amount)
    }

    @Test
    fun balanceOnlyPopulatesBalanceRatherThanTransactionAmount() {
        val result = SmsParser.parse("Account ending 1234. Available balance: USD 957.50 on 06/12/2026 at 12:45")

        assertEquals(EntryKind.BALANCE, result.kind)
        assertNull(result.amount)
        assertMoney("957.50", result.balance)
        assertNull(result.issue)
    }

    @Test
    fun creditCardIsNotAnIncomeDirection() {
        val result = SmsParser.parse("Credit card XX1234. Balance: 100.00")

        assertEquals(EntryKind.BALANCE, result.kind)
        assertMoney("100.00", result.balance)
    }

    @Test
    fun persianCreditSupportsDigitsGroupingAndBidirectionalMarks() {
        val result = SmsParser.parse("\u200fواریز به مبلغ ۱٬۲۵۰٬۰۰۰ ریال\nکارت: ۶۰۳۷۹۹۱۲۳۴۵۶۷۸۹۰\nموجودی: ۲٬۵۰۰٬۰۰۰ ریال")

        assertEquals(EntryKind.INCOME, result.kind)
        assertMoney("1250000", result.amount)
        assertMoney("2500000", result.balance)
    }

    @Test
    fun persianDebitSupportsArabicLetterVariants() {
        val result = SmsParser.parse("خريد به مبلغ ۴۲۵٬۰۰۰ ريال\nموجودي: ۹۰۰٬۰۰۰ ريال")

        assertEquals(EntryKind.EXPENSE, result.kind)
        assertMoney("425000", result.amount)
        assertMoney("900000", result.balance)
    }

    @Test
    fun arabicDebitSupportsDecimalAndBalanceLabels() {
        val result = SmsParser.parse("تم خصم مبلغ ١٢٣٫٤٥ ريال. الرصيد المتاح: ٩٠٠٫٥٥ ريال")

        assertEquals(EntryKind.EXPENSE, result.kind)
        assertMoney("123.45", result.amount)
        assertMoney("900.55", result.balance)
    }

    @Test
    fun normalizeDigitsChangesOnlyPersianAndArabicIndicDigits() {
        assertEquals("0123456789 0123456789 USD٫٬", SmsParser.normalizeDigits("۰۱۲۳۴۵۶۷۸۹ ٠١٢٣٤٥٦٧٨٩ USD٫٬"))
    }

    @Test
    fun unfamiliarAndUnlabeledMessagesRequireReview() {
        listOf("", "Hello from your bank", "Transfer update 1234", "USD 42.50", "Amount: 42.50").forEach {
            assertReview(SmsParser.parse(it))
        }
    }

    @Test
    fun balanceCannotBecomeTheMissingTransactionAmount() {
        val result = SmsParser.parse("Card XX1234 debited. Available balance USD 957.50")

        assertReview(result)
        assertMoney("957.50", result.balance)
    }

    @Test
    fun conflictingDirectionsRequireReviewEvenWithOneAmount() {
        assertReview(SmsParser.parse("Credited then debited USD 42.50"))
    }

    @Test
    fun multipleTransactionsRequireReviewEvenWhenTheirAmountsAreEqual() {
        assertReview(SmsParser.parse("Debited USD 42.50; debited USD 42.50"))
        assertReview(SmsParser.parse("Debited USD 42.50; debited USD 20.00"))
        assertReview(SmsParser.parse("Credited USD 42.50. Another deposit."))
    }

    @Test
    fun additionalUnexplainedNumbersPreventChoosingTheFirstAmount() {
        assertReview(SmsParser.parse("Debited USD 42.50. Additional charge 5.00"))
        assertReview(SmsParser.parse("Debited USD 42.50. Fee100"))
        assertReview(SmsParser.parse("Balance USD 100.00. Transfer 50.00"))
    }

    @Test
    fun maskedCardNumbersCanBeIgnoredButCannotSupplyAnAmount() {
        val result = SmsParser.parse("Debited USD 42.50. ****1234")

        assertEquals(EntryKind.EXPENSE, result.kind)
        assertMoney("42.50", result.amount)
        assertReview(SmsParser.parse("Credited USD 1234****"))
    }

    @Test
    fun multipleBalanceFiguresRequireReview() {
        assertReview(SmsParser.parse("Available balance USD 100.00. Current balance USD 120.00"))
        assertReview(SmsParser.parse("Balance USD 100.00; Balance USD 100.00"))
    }

    @Test
    fun accountCardDateAndTimeNumbersCannotSupplyAnAmount() {
        listOf(
            "Account 1234 credited on 06/12/2026 at 12:45",
            "Purchase card 1234-5678-9012-3456. Balance 100.00",
            "Credited on 2026. Balance 100.00",
            "Credited in 2026",
            "Credited Amount: 06.12.2026",
            "Debited Amount: 1234567890123456",
        ).forEach { assertReview(SmsParser.parse(it)) }
    }

    @Test
    fun referenceNumberNearDirectionIsExcluded() {
        val result = SmsParser.parse("Reference 123456 debited Amount: 42.50. Balance: 957.50")

        assertEquals(EntryKind.EXPENSE, result.kind)
        assertMoney("42.50", result.amount)
    }

    @Test
    fun otpMessagesAreIgnoredEvenWhenTheyContainPaymentAndBalanceAmounts() {
        listOf(
            "OTP 123456 for purchase USD 42.50. Balance USD 957.50",
            "Your one-time password is 123456 to pay USD 42.50",
            "Verification code 123456. Amount USD 42.50",
            "Your code for payment is 123456",
            "رمز پویا: ۱۲۳۴۵۶ خرید به مبلغ ۴۲۵٬۰۰۰ ریال",
            "رمز یک‌بار مصرف ۱۲۳۴۵۶ برای پرداخت",
            "رمز التحقق ١٢٣٤٥٦ لعملية خصم ١٢٣٫٤٥ ريال",
        ).forEach { assertIgnored(SmsParser.parse(it)) }
    }

    @Test
    fun failedOrDeclinedTransactionsAreIgnored() {
        listOf(
            "Payment USD 42.50 declined. Balance: 957.50",
            "Withdrawal failed: insufficient funds. Amount USD 42.50",
            "Account was not debited USD 42.50",
            "Account wasn't debited USD 42.50",
            "Account has not been credited USD 42.50",
            "Payment USD 42.50 not yet completed",
            "Transaction could not be processed. Purchase USD 42.50",
            "برداشت ۴۲۵٬۰۰۰ ریال ناموفق بود",
            "خرید انجام نشد. موجودی ناکافی",
            "عملية خصم مرفوضة بمبلغ ١٢٣٫٤٥ ريال",
        ).forEach { assertIgnored(SmsParser.parse(it)) }
    }

    @Test
    fun pendingScheduledDueAndReversedAmountsRequireReview() {
        listOf(
            "Payment USD 42.50 pending",
            "Payment USD 42.50 scheduled for tomorrow",
            "Payment due USD 42.50",
            "Authorization hold for purchase USD 42.50",
            "Debited USD 42.50 reversed",
            "Make a deposit of USD 42.50",
            "USD 42.50 will be credited tomorrow",
            "Please make payment USD 42.50",
            "No payment USD 42.50",
            "Available credit USD 42.50",
            "Received 100 reward points",
        ).forEach { assertReview(SmsParser.parse(it)) }
    }

    @Test
    fun keywordMatchesRespectWordBoundaries() {
        assertReview(SmsParser.parse("Uncredited amount USD 42.50"))
        assertReview(SmsParser.parse("Unpaid amount USD 42.50"))
        val result = SmsParser.parse("CREDITED USD 42.50")
        assertEquals(EntryKind.INCOME, result.kind)
    }

    @Test
    fun customWordsAreLiteralAndCanBePhrases() {
        val rules = ParserRules(incomeWords = "salary received,a+b", expenseWords = "spent")

        assertEquals(EntryKind.INCOME, SmsParser.parse("Salary received USD 42.50", rules).kind)
        assertEquals(EntryKind.INCOME, SmsParser.parse("a+b USD 42.50", rules).kind)
        assertReview(SmsParser.parse("aaab USD 42.50", rules))
    }

    @Test
    fun customRegexCanRecognizeAnUnfamiliarAmountAndBalanceField() {
        val rules = ParserRules(
            incomeWords = "salary",
            amountPattern = "TXVALUE=([0-9.]+)",
            balancePattern = "FUNDS=([0-9.]+)",
        )
        val result = SmsParser.parse("Salary TXVALUE=42.50 FUNDS=957.50", rules)

        assertNull(SmsParser.validateRules(rules))
        assertEquals(EntryKind.INCOME, result.kind)
        assertMoney("42.50", result.amount)
        assertMoney("957.50", result.balance)
    }

    @Test
    fun customBalanceRegexCanRecognizeABalanceOnlyMessage() {
        val result = SmsParser.parse("FUNDS=957.50", ParserRules(balancePattern = "FUNDS=([0-9.]+)"))

        assertEquals(EntryKind.BALANCE, result.kind)
        assertNull(result.amount)
        assertMoney("957.50", result.balance)
    }

    @Test
    fun customBalanceRegexCanSupportExtraWordsAfterAKnownBalanceLabel() {
        val result = SmsParser.parse(
            "Debited USD 42.50. Balance after transaction = 957.50",
            ParserRules(balancePattern = "Balance after transaction = ([0-9.]+)"),
        )

        assertEquals(EntryKind.EXPENSE, result.kind)
        assertMoney("42.50", result.amount)
        assertMoney("957.50", result.balance)
    }

    @Test
    fun customRegexUsesTheFirstCapturingGroup() {
        val rules = ParserRules(amountPattern = "Amount: ([0-9.]+) (USD)")
        val result = SmsParser.parse("Debited. Amount: 42.50 USD", rules)

        assertEquals(EntryKind.EXPENSE, result.kind)
        assertMoney("42.50", result.amount)
    }

    @Test
    fun customRegexCannotTruncateDecimalsOrCaptureIdentifiers() {
        assertReview(SmsParser.parse("Debited Amount: 42.50", ParserRules(amountPattern = "Amount: ([0-9]+)")))
        assertReview(SmsParser.parse("Card 1234 debited", ParserRules(amountPattern = "Card ([0-9]+)")))
        assertReview(SmsParser.parse("Credited on 06/12/2026", ParserRules(amountPattern = "on ([0-9]+)")))
    }

    @Test
    fun customAmountRegexCannotReuseTheBalance() {
        val result = SmsParser.parse("Debited. Balance: 957.50", ParserRules(amountPattern = "Balance: ([0-9.]+)"))

        assertReview(result)
    }

    @Test
    fun nonnumericEmptyAndUnmatchedOptionalCapturesRequireReview() {
        assertReview(SmsParser.parse("Credited Value: unknown", ParserRules(amountPattern = "Value: (\\w+)")))
        assertReview(SmsParser.parse("Credited Value:", ParserRules(amountPattern = "Value: ([0-9.]*)")))
        assertReview(SmsParser.parse("Credited Value: unknown", ParserRules(amountPattern = "Value: (?:(nope)|unknown)")))
        assertReview(SmsParser.parse("Credited 42.50", ParserRules(amountPattern = "(?:(999))?42\\.50")))
    }

    @Test
    fun multipleCustomMatchesAreNotSilentlyReducedToTheFirst() {
        val rules = ParserRules(amountPattern = "TXVALUE=([0-9.]+)")

        assertReview(SmsParser.parse("Credited TXVALUE=42.50 TXVALUE=20.00", rules))
    }

    @Test
    fun aConfiguredFieldPatternMustMatchRatherThanSilentlyFallingBack() {
        assertReview(SmsParser.parse("Debited USD 42.50", ParserRules(amountPattern = "Total=([0-9.]+)")))
        assertReview(SmsParser.parse("Balance USD 957.50", ParserRules(balancePattern = "FUNDS=([0-9.]+)")))
        val balanceOnly = SmsParser.parse("Balance USD 957.50", ParserRules(amountPattern = "Total=([0-9.]+)"))
        assertEquals(EntryKind.BALANCE, balanceOnly.kind)
        val withoutBalance = SmsParser.parse("Debited USD 42.50", ParserRules(balancePattern = "FUNDS=([0-9.]+)"))
        assertEquals(EntryKind.EXPENSE, withoutBalance.kind)
    }

    @Test
    fun invalidRegexHasAFriendlyValidationErrorAndDoesNotCrashParsing() {
        val rules = ParserRules(amountPattern = "(")
        val issue = SmsParser.validateRules(rules)

        assertNotNull(issue)
        assertTrue(issue!!.contains("Amount"))
        assertTrue(issue.contains("invalid"))
        assertReview(SmsParser.parse("Credited USD 42.50", rules))
        assertTrue(SmsParser.validateRules(ParserRules(balancePattern = "["))!!.contains("Balance"))
    }

    @Test
    fun bothPatternsRequireACapturingGroupNotJustANoncapturingGroup() {
        assertTrue(SmsParser.validateRules(ParserRules(amountPattern = "(?:[0-9]+)"))!!.contains("capturing group"))
        assertTrue(SmsParser.validateRules(ParserRules(balancePattern = "[0-9]+"))!!.contains("Balance"))
        assertNull(SmsParser.validateRules(ParserRules(amountPattern = "([0-9]+)", balancePattern = "([0-9]+)")))
        assertNull(SmsParser.validateRules(ParserRules()))
    }

    @Test
    fun autoParsesUnambiguousDecimalAndThousandsStylesExactly() {
        mapOf(
            "2,500.00" to "2500.00",
            "2.500,00" to "2500.00",
            "1,234,567" to "1234567",
            "1.234.567" to "1234567",
            "12 345,67" to "12345.67",
            "12\u202f345.67" to "12345.67",
            "42.50" to "42.50",
            "42,50" to "42.50",
            "0.123" to "0.123",
            "۱۲٬۳۴۵٫۶۷" to "12345.67",
            "١٢٣٤٫٥٦" to "1234.56",
            "9007199254740993.01" to "9007199254740993.01",
        ).forEach { (input, expected) -> assertMoney(expected, SmsParser.parseNumber(input)) }
    }

    @Test
    fun autoRejectsAmbiguousThreeDigitSuffixAndParserRequestsReview() {
        listOf("1,234", "1.234", "123,456", "123.456").forEach {
            assertNull(SmsParser.parseNumber(it))
            assertReview(SmsParser.parse("Debited USD $it"))
        }
    }

    @Test
    fun explicitDotModeDistinguishesThousandsFromDecimal() {
        assertMoney("1234", SmsParser.parseNumber("1,234", DecimalMode.DOT))
        assertMoney("1.234", SmsParser.parseNumber("1.234", DecimalMode.DOT))
        assertMoney("1234.56", SmsParser.parseNumber("1,234.56", DecimalMode.DOT))
        val result = SmsParser.parse("Debited USD 1,234", ParserRules(decimalMode = DecimalMode.DOT))
        assertEquals(EntryKind.EXPENSE, result.kind)
        assertMoney("1234", result.amount)
    }

    @Test
    fun explicitCommaModeDistinguishesThousandsFromDecimal() {
        assertMoney("1234", SmsParser.parseNumber("1.234", DecimalMode.COMMA))
        assertMoney("1.234", SmsParser.parseNumber("1,234", DecimalMode.COMMA))
        assertMoney("1234.56", SmsParser.parseNumber("1.234,56", DecimalMode.COMMA))
        val result = SmsParser.parse("Debited EUR 1.234,56", ParserRules(decimalMode = DecimalMode.COMMA))
        assertEquals(EntryKind.EXPENSE, result.kind)
        assertMoney("1234.56", result.amount)
    }

    @Test
    fun malformedGroupingMixedConventionsAndNonNumbersAreRejected() {
        listOf("", " ", "USD 42.50", "1e3", "1_000", "12,34,567", "1,,234", "1..234", "1 23", "1,234 567", "42.50.00", "--42.50", "42.50-", "12/06/2026", "12:45").forEach {
            assertNull("Should reject $it", SmsParser.parseNumber(it))
        }
        assertNull(SmsParser.parseNumber("1.234,56", DecimalMode.DOT))
        assertNull(SmsParser.parseNumber("1,234.56", DecimalMode.COMMA))
        assertReview(SmsParser.parse("Debited USD 1,,234.00. Balance 957.50"))
    }

    @Test
    fun aPercentageCannotBecomeATransactionOrBalanceAmount() {
        assertReview(SmsParser.parse("Credit 5% interest"))
        assertReview(SmsParser.parse("Credit 5 % interest"))
        assertReview(SmsParser.parse("Balance: 100%"))
        assertReview(SmsParser.parse("واریز ۵٪"))
        assertNull(SmsParser.parseNumber("5%"))
    }

    @Test
    fun unrecognizedSignedAmountConventionsRequireReview() {
        assertReview(SmsParser.parse("Credited USD 42.50-"))
        assertReview(SmsParser.parse("Credited USD (42.50)"))
    }

    @Test
    fun zeroAndNegativeTransactionsAreReviewedWhileBalancesMayBeZeroOrNegative() {
        assertReview(SmsParser.parse("Debited USD 0.00"))
        assertReview(SmsParser.parse("Credited USD -42.50"))
        assertMoney("-42.50", SmsParser.parseNumber("−۴۲٫۵۰"))
        val negative = SmsParser.parse("Balance: -42.50")
        val zero = SmsParser.parse("Balance: 0.00")
        assertEquals(EntryKind.BALANCE, negative.kind)
        assertMoney("-42.50", negative.balance)
        assertEquals(EntryKind.BALANCE, zero.kind)
        assertMoney("0.00", zero.balance)
    }

    @Test
    fun missingOrMalformedBalancePreventsAutomaticLogging() {
        assertReview(SmsParser.parse("Debited USD 42.50. Balance unavailable"))
        assertReview(SmsParser.parse("Debited USD 42.50. Balance: 1,,234.00"))
    }

    @Test
    fun leadingDecimalCannotBeSilentlyInflatedToAWholeAmount() {
        listOf("Paid .50 USD", "Paid ,50 EUR", "پرداخت ٫۵۰ ریال", "Balance: .50 USD").forEach {
            assertReview(SmsParser.parse(it))
        }
    }

    @Test
    fun feeDescriptionsCannotReverseTheDirectionToIncome() {
        assertReview(SmsParser.parse("USD 2.00 deducted as a cash deposit fee. Balance: USD 998.00"))
        assertReview(SmsParser.parse("Cash deposit fee USD 2.00. Balance USD 998.00"))
        val actualDeduction = SmsParser.parse("Deducted USD 2.00. Balance USD 998.00")
        assertEquals(EntryKind.EXPENSE, actualDeduction.kind)
        assertMoney("2.00", actualDeduction.amount)
    }

    @Test
    fun futureMoneyMovementsAreNotRecordedAsCompletedTransactions() {
        listOf(
            "Your account will be charged USD 42.50 tomorrow.",
            "Your account shall be debited USD 42.50.",
            "A deposit of USD 100.00 will arrive tomorrow.",
        ).forEach { assertReview(SmsParser.parse(it)) }
    }

    @Test
    fun persianAndArabicFutureNoticesRequireReview() {
        listOf(
            "برداشت به مبلغ ۴۲۵٬۰۰۰ ریال انجام خواهد شد",
            "سوف يتم خصم مبلغ ١٢٣٫٤٥ ريال",
            "سيتم خصم مبلغ ١٢٣٫٤٥ ريال",
        ).forEach { assertReview(SmsParser.parse(it)) }
    }

    private fun assertMoney(expected: String, actual: BigDecimal?) {
        assertNotNull("Expected $expected", actual)
        assertEquals("Expected $expected but was $actual", 0, BigDecimal(expected).compareTo(actual!!))
    }

    private fun assertReview(result: ParsedSms) {
        assertEquals(EntryKind.REVIEW, result.kind)
        assertNull(result.amount)
        assertFalse(result.issue.isNullOrBlank())
    }

    private fun assertIgnored(result: ParsedSms) {
        assertEquals(EntryKind.IGNORED, result.kind)
        assertNull(result.amount)
        assertNull(result.balance)
    }
}

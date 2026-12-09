package com.spense.app.data

import java.math.BigDecimal
import java.util.regex.PatternSyntaxException

enum class EntryKind { INCOME, EXPENSE, BALANCE, REVIEW, IGNORED }

enum class DecimalMode { AUTO, DOT, COMMA }

data class ParserRules(
    val incomeWords: String = "credited,credit,received,deposit,deposited,income,واریز,دریافت,إيداع,ايداع",
    val expenseWords: String = "debited,debit,deducted,deduction,withdrawal,withdrawn,purchase,purchased,payment,paid,spent,charged,expense,برداشت,خرید,پرداخت,کسر,خصم,سحب",
    val amountPattern: String = "",
    val balancePattern: String = "",
    val decimalMode: DecimalMode = DecimalMode.AUTO,
)

data class ParsedSms(
    val kind: EntryKind,
    val amount: BigDecimal? = null,
    val balance: BigDecimal? = null,
    val issue: String? = null,
)

object SmsParser {
    private data class NumberToken(val text: String, val range: IntRange, val excluded: Boolean, val embedded: Boolean)
    private data class AmountMatch(val range: IntRange, val value: BigDecimal?, val source: IntRange = range)

    private const val currency = "(?:USD|EUR|GBP|CAD|AUD|NZD|CHF|JPY|CNY|INR|PKR|AED|SAR|IRR|IRT|KWD|QAR|BHD|OMR|BDT|LKR|Rs|ریال|تومان|درهم|دینار|جنیه|[\$€£¥₹﷼])"
    private val currencies = Regex("(?<![\\p{L}_])$currency(?![\\p{L}_])", RegexOption.IGNORE_CASE)
    private val balances = bounded(
        "(?:available\\s+balance|current\\s+balance|closing\\s+balance|remaining\\s+balance|account\\s+balance|balance|bal|موجودی(?:\\s*(?:حساب|قابل\\s*برداشت))?|مانده(?:\\s*حساب)?|(?:الرصید|رصید)(?:\\s*(?:المتاح|الحالی|الحساب))?)",
    )
    private val amounts = bounded("(?:transaction\\s+amount|amount|مبلغ(?:\\s*العملیة)?|مقدار|قیمة(?:\\s*العملیة)?)")
    private val bridge = Regex(
        "(?:[\\s:=：،,]|(?<![\\p{L}\\p{N}_])(?:with|by|of|for|is|was|in|به|مبلغ|بمبلغ|بقیمة|قیمة)(?![\\p{L}\\p{N}_])|$currency)*",
        RegexOption.IGNORE_CASE,
    )
    private val numbers = Regex("\\(?[+\\-−]?[0-9](?:[0-9.,٫٬]|[ \\t\u00a0\u2007\u2009\u202f]+(?=[0-9.,٫٬]))*(?:[ \\t]*[%٪％])?[+\\-−]?\\)?")
    private val datesAndTimes = Regex(
        "(?<![0-9])[0-9]{1,4}[-/.][0-9]{1,2}[-/.][0-9]{1,4}(?![0-9])|(?<![0-9])[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?(?![0-9])",
    )
    private val identifierPrefix = Regex(
        "(?:account|acct|a/c|card|iban|reference|ref|transaction\\s*(?:id|no)|txn\\s*(?:id|no)|trace|phone|mobile|pin|شماره(?:\\s*(?:حساب|کارت|پیگیری|تراکنش))?|حساب|کارت|شناسه|کد\\s*پیگیری|رقم\\s*(?:الحساب|البطاقة)|بطاقة)\\s*(?:no\\.?|number|ending(?:\\s+in)?|ends(?:\\s+in)?)?\\s*[:#=\\-]*\\s*[Xx*]*\\s*$",
        RegexOption.IGNORE_CASE,
    )
    private val datePrefix = Regex("(?:\\b(?:on|in|date|at|time)|تاریخ|ساعت|بتاریخ|الساعة)\\s*[:=]*\\s*$", RegexOption.IGNORE_CASE)
    private val otp = bounded(
        "(?:otp|passcode|one[ -]?time[ -]?(?:password|passcode|code|pin)|(?:verification|authentication|security|payment|transaction)[ -]+(?:code|pin)|(?:your|use|enter)\\s+(?:the\\s+)?(?:code|pin)|(?:code|pin)\\s+(?:for|to)|رمز\\s*(?:یک\\s*بار\\s*مصرف|یکبار\\s*مصرف|پویا|دوم|التحقق|التأکید|التاکید)|کد\\s*(?:تایید|تأیید|احراز)|کلمة\\s*المرور\\s*لمرة\\s*واحدة)",
    )
    private val failure = bounded(
        "(?:declined|failed|failure|unsuccessful|rejected|denied|cancelled|canceled|not\\s+(?:(?:been|be|yet)\\s+)*(?:successful|completed|processed|approved|debited|credited)|(?:was|is|has|did)n't\\s+(?:been\\s+)?(?:debited|credited|processed|completed|approved)|could\\s+not\\s+(?:be\\s+)?(?:processed|completed)|insufficient\\s+(?:available\\s+)?(?:funds|balance)|ناموفق|رد\\s*شد(?:ه)?|انجام\\s*نشد(?:ه)?|موفق\\s*نبود|موجودی\\s*ناکافی|موجودی\\s*کافی\\s*نیست|عدم\\s*کفایت\\s*موجودی|(?:کسر|برداشت|واریز)\\s*نشد|فشلت|فشل|مرفوض(?:ة)?|غیر\\s*ناجح(?:ة)?|لم\\s*تتم|رصید\\s*غیر\\s*کاف)",
    )
    private val uncertain = bounded(
        "(?:pending|scheduled|processing|requested|request|due|upcoming|reminder|authorization|authorisation|authorize|authorise|hold|held|limit|offer|reversed|reversal|refund|refunded|invoice|minimum|will|shall|would|fees?|please|kindly|not|never|reward|points|available\\s+credit|credit\\s+(?:available|balance|facility|line)|no\\s+(?:payment|debit|credit|withdrawal|deposit|purchase)|make\\s+(?:a\\s+)?deposit|pay\\s+now|to\\s+(?:pay|purchase|deposit|withdraw|send)|در\\s*انتظار|خواهد|خواهند|سوف|سیتم|مسدود|رزرو|قید\\s*الانتظار|معلق|مستحق)",
    )

    fun parse(body: String, rules: ParserRules = ParserRules()): ParsedSms {
        val text = normalizeText(body)
        if (text.isBlank()) return review("The message is empty.")
        if (otp.containsMatchIn(text)) return ParsedSms(EntryKind.IGNORED, issue = "One-time password or verification message.")
        if (failure.containsMatchIn(text)) return ParsedSms(EntryKind.IGNORED, issue = "Failed, declined, or cancelled transaction.")
        validateRules(rules)?.let { return review(it) }

        val income = directionMatches(text, rules.incomeWords)
        val expense = directionMatches(text, rules.expenseWords)
        val currencyRanges = currencies.findAll(text).map { it.range }.toList()
        val tokens = numberTokens(text, currencyRanges)
        val balanceLabels = balances.findAll(text).map { it.range }.toList()
        val amountLabels = amounts.findAll(text).map { it.range }.toList()
        val automaticBalances = tokens.filter { token ->
            !token.excluded && !token.embedded && balanceLabels.any { followsLabel(text, token.range, it) }
        }.map { AmountMatch(it.range, parseNumber(it.text, rules.decimalMode)) }
        val configuredBalances = patternMatches(text, rules.balancePattern, tokens, rules.decimalMode)
        val balanceMatches = (automaticBalances + configuredBalances)
            .distinctBy { it.range to it.value }

        if (balanceMatches.any { it.value == null }) return review("A balance amount could not be read safely.")
        if (balanceMatches.size > 1) return review("More than one balance amount was found.")
        val balance = balanceMatches.singleOrNull()?.value
        if (rules.balancePattern.isNotBlank() && configuredBalances.isEmpty() && balanceLabels.isNotEmpty()) {
            return review("The configured balance pattern did not match the balance field.", balance)
        }
        if (balanceLabels.any { label -> balanceMatches.none { followsLabel(text, it.range, label) || it.source.overlaps(label) } }) {
            return review("A balance label has no unambiguous amount.", balance)
        }

        // A balance can carry a currency too; exclude its entire number before looking for a transaction.
        val automaticAmounts = tokens.filter { token ->
            !token.excluded && !token.embedded && balanceMatches.none { it.range.overlaps(token.range) } && (
                amountLabels.any { followsLabel(text, token.range, it) } ||
                    (income + expense).any { adjacent(text, token.range, it) } ||
                    currencyRanges.any { adjacent(text, token.range, it) }
                )
        }.map { AmountMatch(it.range, parseNumber(it.text, rules.decimalMode)) }
        val configuredAmounts = patternMatches(text, rules.amountPattern, tokens, rules.decimalMode)
        val amountMatches = (automaticAmounts + configuredAmounts)
            .distinctBy { it.range to it.value }

        if (income.isNotEmpty() && expense.isNotEmpty()) return review("Both income and expense labels were found.", balance)
        if (income.size + expense.size > 1) return review("More than one transaction label was found.", balance)
        if (uncertain.containsMatchIn(text)) return review("The message may describe a pending, reversed, or informational transaction.", balance)
        if (rules.amountPattern.isNotBlank() && configuredAmounts.isEmpty() && (income.isNotEmpty() || expense.isNotEmpty())) {
            return review("The configured amount pattern did not match a transaction amount.", balance)
        }
        if (amountMatches.any { it.value == null }) return review("A transaction amount could not be read safely.", balance)
        if (amountMatches.any { amount -> balanceMatches.any { it.range.overlaps(amount.range) } }) {
            return review("The transaction amount overlaps a balance amount.", balance)
        }
        if (amountMatches.size > 1) return review("More than one possible transaction amount was found.", balance)

        // Do not silently choose one labeled amount while leaving another unexplained number behind.
        if (tokens.any { token ->
                !token.excluded && (amountMatches + balanceMatches).none { it.range.overlaps(token.range) }
            }) {
            return review("The message contains another number that could not be identified safely.", balance)
        }
        if (income.isEmpty() && expense.isEmpty()) {
            return if (balance != null && amountMatches.isEmpty()) {
                ParsedSms(EntryKind.BALANCE, balance = balance)
            } else {
                review("No clear income or expense label was found.", balance)
            }
        }
        val amount = amountMatches.singleOrNull()?.value
            ?: return review("No unambiguous transaction amount was found next to an amount, currency, or transaction label.", balance)
        if (amount.signum() <= 0) return review("A transaction amount must be positive; check the direction and amount.", balance)
        return ParsedSms(if (income.isNotEmpty()) EntryKind.INCOME else EntryKind.EXPENSE, amount, balance)
    }

    fun parseNumber(value: String, mode: DecimalMode = DecimalMode.AUTO): BigDecimal? {
        var number = normalizeDigits(value)
            .replace('−', '-')
            .replace(Regex("[\u00a0\u2007\u2009\u202f]"), " ")
            .trim()
        if (number.isEmpty()) return null
        val sign = if (number.first() == '+' || number.first() == '-') number.take(1) else ""
        if (sign.isNotEmpty()) number = number.drop(1)
        if (number.isEmpty() || number.any { it !in '0'..'9' && it !in ".,٫٬ " }) return null

        val decimal: Char? = when {
            '٫' in number -> '٫'
            mode == DecimalMode.DOT -> '.'
            mode == DecimalMode.COMMA -> ','
            '.' in number && ',' in number -> if (number.lastIndexOf('.') > number.lastIndexOf(',')) '.' else ','
            '.' in number || ',' in number -> {
                val separator = if ('.' in number) '.' else ','
                if (number.count { it == separator } > 1) {
                    null
                } else {
                    val integer = number.substringBefore(separator)
                    val fraction = number.substringAfter(separator)
                    // With no other grouping clue, 1,234 could also mean 1.234.
                    if (integer.length in 1..3 && integer != "0" && integer.all { it.isDigit() } && fraction.length == 3) return null
                    separator
                }
            }
            else -> null
        }
        if (decimal != null && number.count { it == decimal } > 1) return null
        val hasDecimal = decimal != null && decimal in number
        val integer = if (hasDecimal) number.substringBefore(decimal!!) else number
        val fraction = if (hasDecimal) number.substringAfter(decimal!!) else ""
        if (hasDecimal && (fraction.isEmpty() || fraction.any { it !in '0'..'9' })) return null
        if (integer.isEmpty()) return null
        val grouping = integer.filter { it !in '0'..'9' }.toSet()
        if (grouping.size > 1 || grouping.any { it !in ".,٬ " || it == decimal }) return null
        val digits = if (grouping.isEmpty()) {
            integer
        } else {
            val groups = integer.split(grouping.single())
            if (groups.first().length !in 1..3 || groups.drop(1).any { it.length != 3 }) return null
            groups.joinToString("")
        }
        if (digits.any { it !in '0'..'9' }) return null
        return try {
            BigDecimal(sign + digits + if (hasDecimal) ".$fraction" else "")
        } catch (_: NumberFormatException) {
            null
        }
    }

    fun normalizeDigits(value: String): String = buildString(value.length) {
        value.forEach { character ->
            append(
                when (character) {
                    in '۰'..'۹' -> '0' + (character - '۰')
                    in '٠'..'٩' -> '0' + (character - '٠')
                    else -> character
                },
            )
        }
    }

    fun validateRules(rules: ParserRules): String? {
        for ((name, pattern) in listOf("Amount" to rules.amountPattern, "Balance" to rules.balancePattern)) {
            if (pattern.isBlank()) continue
            val regex = try {
                Regex(pattern, RegexOption.IGNORE_CASE)
            } catch (error: PatternSyntaxException) {
                return "$name pattern is invalid: ${error.description}."
            } catch (_: IllegalArgumentException) {
                return "$name pattern is not a valid regular expression."
            }
            if (regex.toPattern().matcher("").groupCount() == 0) {
                return "$name pattern must include a capturing group for the amount, for example ([0-9.,]+)."
            }
        }
        return null
    }

    private fun normalizeText(value: String): String = normalizeDigits(value)
        .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
        .replace('\u200c', ' ')
        .replace(Regex("[\u00a0\u2007\u2009\u202f]"), " ")
        .replace(Regex("[\u061c\u200e\u200f\u202a-\u202e\u2066-\u2069]"), "")

    private fun bounded(pattern: String) = Regex("(?<![\\p{L}\\p{N}_])$pattern(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE)

    private fun directionMatches(text: String, words: String): List<IntRange> {
        val alternatives = words.split(',', '،').map { normalizeText(it).trim() }.filter { it.isNotEmpty() }
        if (alternatives.isEmpty()) return emptyList()
        val pattern = alternatives.sortedByDescending { it.length }.joinToString("|") { word ->
            word.split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
        }
        return bounded("(?:$pattern)").findAll(text).filterNot { match ->
            (match.value.equals("credit", true) || match.value.equals("debit", true)) &&
                Regex("^\\s+(?:card|limit)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text.substring(match.range.last + 1))
        }.map { it.range }.toList()
    }

    private fun followsLabel(text: String, number: IntRange, label: IntRange): Boolean =
        label.last < number.first && number.first - label.last <= 64 &&
            bridge.matches(text.substring(label.last + 1, number.first))

    private fun adjacent(text: String, number: IntRange, label: IntRange): Boolean =
        followsLabel(text, number, label) || (
            number.last < label.first && label.first - number.last <= 64 &&
                bridge.matches(text.substring(number.last + 1, label.first))
            )

    private fun numberTokens(text: String, currencyRanges: List<IntRange>): List<NumberToken> {
        val protectedRanges = datesAndTimes.findAll(text).map { it.range }.toList()
        return numbers.findAll(text).map { match ->
            val raw = match.value
            val value = if (raw.last() == '.' || raw.last() == ',') raw.dropLast(1) else raw
            val range = match.range.first until (match.range.first + value.length)
            val before = text.getOrNull(range.first - 1)
            val after = text.getOrNull(range.last + 1)
            val prefix = text.substring(0, range.first).takeLast(120)
            val embedded = (before != null && (before.isLetterOrDigit() || before == '_') &&
                currencyRanges.none { it.last + 1 == range.first }) ||
                (after != null && (after.isLetterOrDigit() || after == '_') &&
                    currencyRanges.none { it.first == range.last + 1 })
            val joinedNumber = ((before == '/' || before == ':') && text.getOrNull(range.first - 2)?.isDigit() == true) ||
                ((after == '/' || after == ':') && text.getOrNull(range.last + 2)?.isDigit() == true) ||
                (after == '-' && text.getOrNull(range.last + 2)?.isDigit() == true)
            val cardLike = value.all { it in '0'..'9' } && value.length in 13..19
            val masked = prefix.endsWith("XX", ignoreCase = true) || before == '*' || before == '•' ||
                text.startsWith("XX", range.last + 1, ignoreCase = true) || after == '*' || after == '•'
            val partialFraction = before == '.' || before == ',' || before == '٫'
            NumberToken(
                value,
                range,
                partialFraction || masked || joinedNumber || cardLike || protectedRanges.any { it.overlaps(range) } ||
                    identifierPrefix.containsMatchIn(prefix) || datePrefix.containsMatchIn(prefix),
                embedded,
            )
        }.toList()
    }

    private fun patternMatches(text: String, pattern: String, tokens: List<NumberToken>, mode: DecimalMode): List<AmountMatch> {
        if (pattern.isBlank()) return emptyList()
        return Regex(pattern, RegexOption.IGNORE_CASE).findAll(text).map { match ->
            val group = match.groups[1]
            if (group == null || group.value.isBlank()) {
                AmountMatch(match.range, null, match.range)
            } else {
                val left = group.value.indexOfFirst { !it.isWhitespace() }
                val right = group.value.indexOfLast { !it.isWhitespace() }
                val range = (group.range.first + left)..(group.range.first + right)
                // A configured regex must capture the whole number, not just the integer of 42.50.
                val token = tokens.firstOrNull { it.range == range && !it.excluded && !it.embedded }
                AmountMatch(range, token?.let { parseNumber(it.text, mode) }, match.range)
            }
        }.toList()
    }

    private fun IntRange.overlaps(other: IntRange): Boolean = first <= other.last && other.first <= last

    private fun review(issue: String, balance: BigDecimal? = null) = ParsedSms(EntryKind.REVIEW, balance = balance, issue = issue)
}

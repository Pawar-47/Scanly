package com.pawar47.scanly.domain.tools

/**
 * The fields an invoice usually carries, read from recognised text.
 *
 * Missing fields are null rather than guessed: an invoice without a readable total reports no
 * total, which is what a user must see when the scan or the OCR was poor.
 */
data class InvoiceFields(
    val number: String? = null,
    val date: String? = null,
    val total: String? = null,
    val currency: String? = null,
) {
    val isEmpty: Boolean
        get() = number == null && date == null && total == null
}

/**
 * Reads invoice number, date, total and currency from recognised text.
 *
 * Deliberately conservative: the total comes from the last line that mentions a total (the grand
 * total is printed last on almost every invoice), the number from an "invoice"-labelled token, and
 * the date from a labelled line first, then from any date-shaped token. Everything is pure and
 * unit-tested, so the rules can be checked against real invoices without a device.
 */
object InvoiceParser {

    private val totalKeywords = listOf(
        "grand total",
        "amount due",
        "total due",
        "balance due",
        "total",
    )
    private val numberKeywords = listOf("invoice no", "invoice number", "invoice #", "invoice")
    private val dateKeywords = listOf("invoice date", "date", "dated")

    private val currencySymbols = listOf("\$", "€", "£", "¥", "₹")
    private val currencyCodes = listOf(
        "usd", "eur", "gbp", "pkr", "inr", "aed", "sar", "cad", "aud", "jpy",
    )

    private val amountPattern = Regex("\\d{1,3}(?:[ ,.]\\d{3})*(?:[.,]\\d{2})?|\\d+(?:[.,]\\d{2})?")
    private val datePattern = Regex("\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}")
    private val tokenPattern = Regex("[A-Z0-9][A-Z0-9/\\-]{2,}")

    fun parse(raw: String): InvoiceFields {
        if (raw.isBlank()) return InvoiceFields()
        val lines = raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return InvoiceFields()

        val totalLine = lines.lastOrNull { line ->
            totalKeywords.any { keyword -> line.contains(keyword, ignoreCase = true) }
        }
        val total = totalLine?.let(::lastAmount)
        val currency = totalLine?.let(::currencyIn)

        val date = labelledValue(lines, dateKeywords, datePattern)
            ?: lines.firstNotNullOfOrNull { line -> datePattern.find(line)?.value }

        val number = lines.firstNotNullOfOrNull(::invoiceNumberIn)

        return InvoiceFields(
            number = number,
            date = date,
            total = total,
            currency = currency,
        )
    }

    private fun labelledValue(
        lines: List<String>,
        keywords: List<String>,
        pattern: Regex,
    ): String? {
        val line = lines.firstOrNull { candidate ->
            keywords.any { keyword -> candidate.contains(keyword, ignoreCase = true) }
        } ?: return null
        return pattern.find(line)?.value
    }

    private fun lastAmount(line: String): String? = amountPattern.findAll(line)
        .map { match -> match.value.trim() }
        .filter { amount -> amount.any { it.isDigit() } }
        .lastOrNull()

    private fun currencyIn(line: String): String? {
        currencySymbols.firstOrNull { symbol -> line.contains(symbol) }?.let { return it }
        val lower = line.lowercase()
        return currencyCodes.firstOrNull { code -> lower.contains(code) }?.uppercase()
    }

    private fun invoiceNumberIn(line: String): String? {
        val keyword = numberKeywords.firstOrNull { line.contains(it, ignoreCase = true) } ?: return null
        // indexOf(ignoreCase) rather than substringAfter, which is case-sensitive and would
        // silently fall through to a later line that happens to contain a date.
        val start = line.indexOf(keyword, ignoreCase = true)
        if (start < 0) return null
        val after = line.substring(start + keyword.length).trim().trimStart(':', '-', '#', ' ')
        val token = tokenPattern.find(after)?.value ?: return null
        return if (token.any { it.isDigit() }) token else null
    }
}

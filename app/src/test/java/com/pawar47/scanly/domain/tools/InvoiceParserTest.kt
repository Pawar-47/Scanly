package com.pawar47.scanly.domain.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InvoiceParserTest {

    @Test
    fun `a typical invoice yields its number, date and total`() {
        val text = """
            ACME Supplies
            Invoice No: INV-2026-114
            Invoice Date: 2026-05-04
            Subtotal: 1,250.00
            Tax: 162.50
            Total: 1,412.50 USD
        """.trimIndent()

        val fields = InvoiceParser.parse(text)
        assertEquals("INV-2026-114", fields.number)
        assertEquals("2026-05-04", fields.date)
        assertEquals("1,412.50", fields.total)
        assertEquals("USD", fields.currency)
    }

    @Test
    fun `the grand total wins over the subtotal`() {
        val text = """
            Subtotal 90.00
            Total due: 99.00
        """.trimIndent()
        assertEquals("99.00", InvoiceParser.parse(text).total)
    }

    @Test
    fun `a currency symbol next to the total is reported`() {
        val fields = InvoiceParser.parse("Invoice 7\nGrand Total: \$1,412.50")
        assertEquals("\$", fields.currency)
        assertEquals("1,412.50", fields.total)
    }

    @Test
    fun `a date without a label is still found`() {
        val fields = InvoiceParser.parse("Receipt\n04/05/2026\nCash 20.00")
        assertEquals("04/05/2026", fields.date)
    }

    @Test
    fun `missing fields stay null rather than guessed`() {
        val fields = InvoiceParser.parse("Just a shopping list\nMilk\nEggs")
        assertNull(fields.total)
        assertNull(fields.number)
        assertTrue(fields.isEmpty)
    }

    @Test
    fun `empty text is empty, not an error`() {
        assertTrue(InvoiceParser.parse("").isEmpty)
        assertTrue(InvoiceParser.parse("   \n  ").isEmpty)
    }

    @Test
    fun `an invoice number needs a digit and a label`() {
        val fields = InvoiceParser.parse("Invoice abc\nTotal: 10.00")
        assertNull(fields.number)
        assertEquals("10.00", fields.total)
    }

    @Test
    fun `a lower-case label still yields the number`() {
        // substringAfter is case-sensitive, so a lower-case label used to fall through to a
        // later line and return its date as the invoice number.
        val fields = InvoiceParser.parse("invoice no: AB-12-7\nDate: 2026-05-04")
        assertEquals("AB-12-7", fields.number)
        assertEquals("2026-05-04", fields.date)
    }
}

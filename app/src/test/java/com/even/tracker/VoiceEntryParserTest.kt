package com.even.tracker

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.domain.parser.VoiceEntryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceEntryParserTest {

    @Test
    fun itemThenAmount_parsesDebitAndCategory() {
        val chai = VoiceEntryParser.parse("chai 20")
        assertNotNull(chai)
        assertEquals(TransactionDirection.DEBIT, chai!!.direction)
        assertEquals(2_000L, chai.amountPaise)
        assertEquals("Chai", chai.label)
        assertEquals("Food", chai.suggestedCategoryName)

        val khana = VoiceEntryParser.parse("khana 120.50")
        assertNotNull(khana)
        assertEquals(12_050L, khana!!.amountPaise)
        assertEquals("Food", khana.suggestedCategoryName)
    }

    @Test
    fun amountThenItem_parsesDebitAndCategory() {
        val auto = VoiceEntryParser.parse("40 auto")
        assertNotNull(auto)
        assertEquals(TransactionDirection.DEBIT, auto!!.direction)
        assertEquals(4_000L, auto.amountPaise)
        assertEquals("Auto", auto.label)
        assertEquals("Travel", auto.suggestedCategoryName)
    }

    @Test
    fun englishAndHinglishCredit_parseAsIncome() {
        val got = VoiceEntryParser.parse("got 500 from rahul")
        assertNotNull(got)
        assertEquals(TransactionDirection.CREDIT, got!!.direction)
        assertEquals(50_000L, got.amountPaise)
        assertEquals("Rahul", got.label)
        assertEquals("Income", got.suggestedCategoryName)

        val mila = VoiceEntryParser.parse("rahul se 250 mila")
        assertNotNull(mila)
        assertEquals(TransactionDirection.CREDIT, mila!!.direction)
        assertEquals(25_000L, mila.amountPaise)
        assertEquals("Rahul", mila.label)
    }

    @Test
    fun amountOnly_fallsBackToGenericLabel() {
        val entry = VoiceEntryParser.parse("50")
        assertNotNull(entry)
        assertEquals(TransactionDirection.DEBIT, entry!!.direction)
        assertEquals(5_000L, entry.amountPaise)
        assertEquals("Cash spend", entry.label)
    }

    @Test
    fun invalidOrZeroTranscript_returnsNull() {
        assertNull(VoiceEntryParser.parse(""))
        assertNull(VoiceEntryParser.parse("hello"))
        assertNull(VoiceEntryParser.parse("chai 0"))
    }

    @Test
    fun multiNumberAndDevanagari_parseCorrectly() {
        val coffees = VoiceEntryParser.parse("2 coffees for 200")
        assertNotNull(coffees)
        assertEquals(20_000L, coffees!!.amountPaise)
        assertEquals(TransactionDirection.DEBIT, coffees.direction)

        val currencyPreferred = VoiceEntryParser.parse("paid ₹150 for 3 samosas")
        assertNotNull(currencyPreferred)
        assertEquals(15_000L, currencyPreferred!!.amountPaise)

        val hindiCredit = VoiceEntryParser.parse("राहुल से 300 मिला")
        assertNotNull(hindiCredit)
        assertEquals(TransactionDirection.CREDIT, hindiCredit!!.direction)
        assertEquals(30_000L, hindiCredit.amountPaise)
        assertEquals("राहुल", hindiCredit.label)
    }
}

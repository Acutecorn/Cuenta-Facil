package com.cuentafacil

import org.junit.Assert.*
import org.junit.Test

class QuickEntryTest {
    @Test fun numericVoice() {
        assertEquals(VoiceDraft("pan", 250000L), VoiceExpense.parse("Compré pan por 2.500 pesos"))
        assertEquals(VoiceDraft("leche", 150050L), VoiceExpense.parse("leche 1500,50"))
    }
    @Test fun spokenWords() {
        assertEquals(VoiceDraft("pan", 250000L), VoiceExpense.parse("Compré pan por dos mil quinientos pesos"))
        assertNull(VoiceExpense.parse("compré pan").cents)
    }
    @Test fun frequency() {
        val history = listOf(Expense(1,"Pan",100,"Comida",1), Expense(2,"PAN",200,"Comida",2), Expense(3,"Leche",300,"Comida",3))
        assertEquals(listOf("PAN","Leche"), frequentItems(history,"").map { it.description })
        assertEquals(listOf("PAN"), frequentItems(history,"pa").map { it.description })
    }
}

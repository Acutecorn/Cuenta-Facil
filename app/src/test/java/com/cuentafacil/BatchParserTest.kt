package com.cuentafacil
import org.junit.Assert.*
import org.junit.Test
class BatchParserTest {
    @Test fun multiple() {
        assertEquals(listOf(VoiceDraft("pan",200000L), VoiceDraft("leche",150050L), VoiceDraft("carne",1250000L)), BatchParser.parse("Compré pan por dos mil pesos, leche por 1500,50 y carne por doce mil quinientos"))
    }
    @Test fun missingPrice() { assertNull(BatchParser.parse("pan 2000, leche")[1].cents) }
    @Test fun noPunctuation() {
        assertEquals(listOf(VoiceDraft("pan",200000L),VoiceDraft("leche",150000L),VoiceDraft("carne",1250000L)),BatchParser.parse("pan 2000 leche 1500 carne 12500"))
    }
    @Test fun slangAndCorrection() {
        assertEquals(listOf(VoiceDraft("nafta",500000L),VoiceDraft("carne",1200000L)),BatchParser.parse("gasté cinco lucas en nafta y carne por diez mil, no, doce mil"))
    }
    @Test fun quantity() {
        assertEquals(listOf(VoiceDraft("dos paquetes de fideos",200000L)),BatchParser.parse("dos paquetes de fideos mil cada uno"))
    }
    @Test fun numbers() {
        assertEquals(VoiceDraft("pan",235000L),VoiceExpense.parse("pan dos mil trescientos cincuenta"))
        assertEquals(VoiceDraft("leche",150050L),VoiceExpense.parse("leche mil quinientos pesos con cincuenta centavos"))
        assertEquals(VoiceDraft("carne",230000L),VoiceExpense.parse("carne por 2 mil trescientos"))
        assertEquals(VoiceDraft("pan",3100L),VoiceExpense.parse("pan treinta y uno"))
    }
    @Test fun reportedCorrection() {
        for (text in listOf("Carne por diez mil, no, doce mil", "Carne por diez mil no doce mil", "Carne por 10000. No, 12000", "Carne por diez mil, no, fueron doce mil")) {
            assertEquals(text, listOf(VoiceDraft("Carne",1200000L)), BatchParser.parse(text))
        }
    }
    @Test fun reportedShoppingList() {
        val expected = listOf(VoiceDraft("pan",200000L),VoiceDraft("leche",150000L),VoiceDraft("dos paquetes de fideos",200000L),VoiceDraft("nafta",500000L))
        assertEquals(expected,BatchParser.parse("Compré pan por dos mil, leche mil quinientos, dos paquetes de fideos mil cada uno y gasté cinco lucas en nafta."))
        assertEquals(expected,BatchParser.parse("Compré pan por 2000 leche 1500 dos paquetes de fideos 1000 cada uno y gasté 5000 en nafta"))
    }
}

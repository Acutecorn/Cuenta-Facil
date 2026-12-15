package com.cuentafacil
import org.junit.Assert.*
import org.junit.Test
class BatchParserTest {
    @Test fun multiple() {
        assertEquals(listOf(VoiceDraft("pan",200000L), VoiceDraft("leche",150050L), VoiceDraft("carne",1250000L)), BatchParser.parse("Compré pan por dos mil pesos, leche por 1500,50 y carne por doce mil quinientos"))
    }
    @Test fun missingPrice() {
        assertNull(BatchParser.parse("pan 2000, leche")[1].cents)
    }
}

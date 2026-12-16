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
    @Test fun reportedSpeechAliases() {
        assertEquals(VoiceDraft("milanesa",null),VoiceExpense.parse("vilan ves"))
        assertEquals(VoiceDraft("milanesa",250000L),VoiceExpense.parse("vilan ves 2500"))
        assertEquals(VoiceDraft("huevo",null),VoiceExpense.parse("wow"))
        assertEquals(VoiceDraft("6 huevos",null),VoiceExpense.parse("huevo media docena"))
        assertEquals(VoiceDraft("6 huevos",150000L),VoiceExpense.parse("wow media docena 1500"))
        assertEquals(VoiceDraft("½ kg de milanesa",null),VoiceExpense.parse("milanese medio kilo"))
        assertEquals(VoiceDraft("½ kg de milanesa",500000L),VoiceExpense.parse("milanesa medio kilo 5000"))
    }
    @Test fun reportedSplitThousands() {
        assertEquals(listOf(VoiceDraft("6 cervezas",1200000L)),BatchParser.parse("6 cervezas 12000"))
        assertEquals(listOf(VoiceDraft("seis cervezas",1200000L)),BatchParser.parse("seis cervezas 12 000"))
        assertEquals(listOf(VoiceDraft("seis cervezas",1200000L)),BatchParser.parse("\"seis\"cervezas 12\n000"))
        assertEquals(listOf(VoiceDraft("pan",200000L),VoiceDraft("6 cervezas",1200000L)),BatchParser.parse("pan 2000 y 6 cervezas 12 000"))
    }
    @Test fun halfKiloNotation() {
        assertEquals(VoiceDraft("pan ½ kg",250000L),VoiceExpense.parse("pan medio kilo 2500"))
        assertEquals(VoiceDraft("½ kg de queso",null),VoiceExpense.parse("medio kilo de queso"))
    }
    @Test fun twelveThousandRecognitionVariants() {
        for (price in listOf("12000","12.000","12,000","12 000","12. 000","12, 000","12\n000","12 . 000","12\u00a0000","doce mil","docemil","12 mil")) {
            assertEquals(price,listOf(VoiceDraft("6 cervezas",1200000L)),BatchParser.parse("6 cervezas $price"))
            assertEquals(price,VoiceDraft("carne",1200000L),VoiceExpense.parse("carne $price"))
        }
        assertEquals(VoiceDraft("pan",125050L),VoiceExpense.parse("pan 1.250,50"))
        assertEquals(VoiceDraft("pan",1250L),VoiceExpense.parse("pan 12,50"))
    }
    @Test fun explicitPesoPrices() {
        for (s in listOf("6 cervezas doce mil pesos","6 cervezas 12000 pesos","6 cervezas 12.000 pesos"))
            assertEquals(s,VoiceDraft("6 cervezas",1200000L),VoiceExpense.parse(s))
        assertEquals(VoiceDraft("",1200000L),VoiceExpense.parse("doce mil pesos"))
        assertEquals(VoiceDraft("pan",50000L),VoiceExpense.parse("500 pesos pan"))
        assertEquals(VoiceDraft("carne",1200000L),VoiceExpense.parse("12000 pesos en carne"))
        assertEquals(VoiceDraft("cerveza",1200000L),VoiceExpense.parse("doce mil pesos de cerveza"))
    }
    @Test fun argentineMoneySlang() {
        for ((phrase,value) in listOf("cien mangos" to 100L,"quinientos sopes" to 500L,"cinco gambas" to 500L,"media luca" to 500L,"una luca y media" to 1500L,"dos lucas quinientos" to 2500L,"cinco luquitas" to 5000L,"medio palo" to 500000L,"un palo y medio" to 1500000L,"dos palitos" to 2000000L))
            assertEquals(phrase,VoiceDraft("compra",value*100),VoiceExpense.parse("compra $phrase"))
    }
}

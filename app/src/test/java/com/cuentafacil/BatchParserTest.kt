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
    @Test fun generalThousandsRecognition() {
        val spoken = mapOf(10 to "diez",11 to "once",12 to "doce",13 to "trece",14 to "catorce",15 to "quince",16 to "dieciséis",17 to "diecisiete",18 to "dieciocho",19 to "diecinueve",20 to "veinte",21 to "veintiún",22 to "veintidós",23 to "veintitrés",24 to "veinticuatro",25 to "veinticinco",26 to "veintiséis",27 to "veintisiete",28 to "veintiocho",29 to "veintinueve",30 to "treinta",35 to "treinta y cinco",40 to "cuarenta",50 to "cincuenta",60 to "sesenta",70 to "setenta",80 to "ochenta",90 to "noventa",99 to "noventa y nueve",100 to "cien",150 to "ciento cincuenta",200 to "doscientos",999 to "novecientos noventa y nueve")
        for ((n,word) in spoken) {
            val expected = VoiceDraft("6 cervezas",n*100000L)
            val variants = listOf("$word mil","$word. mil",word+"mil","$n mil",n.toString()+"mil","$n.000","$n,000","$n 000","$n. 000","$n\n000",n.toString()+"000")
            for (variant in variants) for (suffix in listOf(""," pesos")) {
                assertEquals(variant+suffix,listOf(expected),BatchParser.parse("6 cervezas $variant$suffix"))
            }
        }
        assertEquals(VoiceDraft("carne",2500000L),VoiceExpense.parse("carne veinti cinco mil"))
        assertEquals(VoiceDraft("carne",2500000L),VoiceExpense.parse("carne veinte y cinco mil"))
        assertEquals(VoiceDraft("carne",2550000L),VoiceExpense.parse("carne veinticinco mil quinientos"))
        assertEquals(VoiceDraft("carne",3050000L),VoiceExpense.parse("carne 30 mil 500"))
        assertEquals(VoiceDraft("pan",125050L),VoiceExpense.parse("pan 1.250,50"))
    }
}

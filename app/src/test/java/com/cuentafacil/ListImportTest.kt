package com.cuentafacil

import org.junit.Assert.*
import org.junit.Test

class ListImportTest {
    @Test fun pricesAndQuantities() {
        assertEquals(listOf(VoiceDraft("½ kg de milanesa",450000L),VoiceDraft("Pan",100000L),VoiceDraft("6 cervezas",1200000L)),ListImport.decode("CUENTA FACIL\n½ kg de milanesa | 4500\nPan | 1000\n6 cervezas | 12000"))
    }
    @Test fun missingAndDecimal() {
        assertEquals(listOf(VoiceDraft("Pan",null),VoiceDraft("Leche",125050L)),ListImport.decode("Pan | ?\nLeche | 1250,50"))
    }
    @Test fun malformed() {
        assertNull(ListImport.decode("Pan | 1.000"))
        assertNull(ListImport.decode("Pan | -100"))
        assertNull(ListImport.decode("Pan | 0"))
        assertNull(ListImport.decode("Pan | 1000\nTotal: 1000"))
        assertTrue(ListImport.isLinkOnly("https://g.co/gemini/share/example"))
    }
}

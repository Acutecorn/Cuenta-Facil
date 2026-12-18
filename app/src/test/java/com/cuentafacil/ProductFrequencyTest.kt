package com.cuentafacil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductFrequencyTest {
    private fun expense(name: String, cents: Long = 100, paid: Boolean = false, category: String = "Otros") =
        Expense(description = name, cents = cents, category = category, timestamp = 0L, paid = paid)

    @Test fun groupsCaseAccentsPunctuationAndPackageSizes() {
        val groups = productFrequencies(listOf(
            expense("Café molido 250 g", 200),
            expense("CAFE MOLIDO (500g)", 400),
            expense("Café-molido 1 kg", 700),
            expense("Café instantáneo", 150)
        ))
        assertEquals(2, groups.size)
        assertEquals("cafe molido", groups.first().key)
        assertEquals(3, groups.first().count)
        assertEquals(1300L, groups.first().totalCents)
    }

    @Test fun groupsSpanishPluralsAndPreservesDifferentProducts() {
        val groups = productFrequencies(listOf(
            expense("Tomate"), expense("Tomates"), expense("Pan"), expense("Panes"),
            expense("Lápiz"), expense("Lápices"),
            expense("Leche entera"), expense("Leche descremada"),
            expense("Caña"), expense("Cana"), expense("Producto 1"), expense("Producto 2")
        ))
        assertEquals(9, groups.size)
        for (key in listOf("tomate", "pan", "lapiz")) {
            assertEquals(2, groups.single { it.key == key }.count)
        }
        assertTrue(groups.any { it.key == "caña" })
        assertTrue(groups.any { it.key == "cana" })
    }

    @Test fun correctsConservativeTyposAndKeepsDifferentQualifiers() {
        val groups = productFrequencies(listOf(
            expense("Chocolate"), expense("Chocolate"), expense("Choclate"),
            expense("Galletitas"), expense("Galletitas"), expense("Galeltitas"),
            expense("Chocolate blanco"), expense("Chocolate negro"),
            expense("Harina"), expense("Harina integral")
        ))
        assertEquals(6, groups.size)
        assertEquals(3, groups.single { it.key == "chocolate" }.count)
        assertEquals(3, groups.single { it.key == "galletitas" }.count)
    }

    @Test fun countsEachRecordedItemRegardlessOfPaidStatusOrCategory() {
        val rows = listOf(
            expense("Pan", 100, true, "Comida").copy(batchId = "a"),
            expense("pan", 200, false, "Otros").copy(batchId = "a"),
            expense("Pan", 300)
        )
        val result = productFrequencies(rows).single()
        assertEquals(3, result.count)
        assertEquals(600L, result.totalCents)
        assertEquals(result, productFrequencies(rows.reversed()).single())
    }

    @Test fun preservesAllRecordsAndSortsByCountThenTotal() {
        val rows = listOf(expense("Pan", 10), expense("Pan", 20),
            expense("Carne", 900), expense("Arroz", 500))
        val groups = productFrequencies(rows)
        assertEquals(listOf("pan", "carne", "arroz"), groups.map { it.key })
        assertEquals(rows.size, groups.sumOf { it.count })
        assertEquals(rows.sumOf { it.cents }, groups.sumOf { it.totalCents })
        assertTrue(productFrequencies(emptyList()).isEmpty())
    }
}

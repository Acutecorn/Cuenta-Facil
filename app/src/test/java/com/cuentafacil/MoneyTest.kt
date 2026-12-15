package com.cuentafacil
import org.junit.Assert.*
import org.junit.Test
class MoneyTest {
    @Test fun valid() { assertEquals(1250050L, Money.parse("12.500,50")); assertEquals(1250000L, Money.parse("12500")); assertEquals(1250L, Money.parse("12.50")); assertEquals(250L, Money.parse("2,5")) }
    @Test fun invalid() { listOf("", "0", "-2", "1,234", "abc", "999999999999999999999").forEach { assertNull(Money.parse(it)) } }
    @Test fun roundTrip() { assertEquals(12345L, Money.parse(Money.edit(12345))) }
}

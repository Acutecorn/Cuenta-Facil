package com.cuentafacil

import org.junit.Assert.*
import org.junit.Test

class ExpenseGroupsTest {
    private fun expense(id: Long,cents: Long,batch: String? = null,paid: Boolean = false) =
        Expense(id,"Producto",cents,"Otros",1000L,paid,batch)
    @Test fun noDoubleCounting() {
        val rows = listOf(expense(1,450000,"a"),expense(2,100000,"a"),expense(3,1200000,"a"),expense(4,500000,"b"),expense(5,180000,"b"),expense(6,150000))
        val groups = groupExpenses(rows)
        assertEquals(3,groups.size)
        assertEquals(1750000L,groups[0].total)
        assertEquals(680000L,groups[1].total)
        assertEquals(2580000L,groups.sumOf { it.total })
        assertEquals(rows.map { it.id }.sorted(),groups.flatMap { it.entries }.map { it.id }.sorted())
    }
    @Test fun editDeleteAndPaymentRecalculate() {
        val rows = listOf(expense(1,450000,"a",true),expense(2,200000,"a"),expense(3,150000))
        val group = groupExpenses(rows).first()
        assertEquals(650000L,group.total)
        assertEquals(200000L,group.pending)
        assertEquals(450000L,group.paid)
        assertEquals(200000L,groupExpenses(rows.drop(1)).first().total)
        assertEquals(0L,groupExpenses(rows.map { it.copy(paid = true) }).sumOf { it.pending })
    }
    @Test fun olderExpensesAreNotGroupedByTime() {
        assertEquals(2,groupExpenses(listOf(expense(1,100),expense(2,100))).size)
    }
}

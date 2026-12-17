package com.cuentafacil

/** Presentation groups only: every persisted expense belongs to exactly one group. */
internal data class ExpenseGroup(val key: String, val batchId: String?, val entries: List<Expense>) {
    val total get() = entries.sumOf { it.cents }
    val pending get() = entries.filterNot { it.paid }.sumOf { it.cents }
    val paid get() = entries.filter { it.paid }.sumOf { it.cents }
}
internal fun groupExpenses(entries: List<Expense>): List<ExpenseGroup> =
    entries.groupBy { it.batchId?.let { id -> "batch-" + id } ?: "expense-" + it.id }
        .map { (key, members) -> ExpenseGroup(key,members.first().batchId,members) }

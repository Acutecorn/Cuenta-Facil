package com.cuentafacil

/** Presentation groups only: every persisted expense belongs to exactly one group. */
internal data class ExpenseGroup(val key: String, val batchId: String?, val entries: List<Expense>) {
    val total = entries.sumOf { it.cents }
    val pending = entries.sumOf { if(it.paid) 0L else it.cents }
    val paid = total - pending
}
internal fun groupExpenses(entries: List<Expense>): List<ExpenseGroup> =
    entries.groupBy { it.batchId?.let { id -> "batch-" + id } ?: "expense-" + it.id }
        .map { (key, members) -> ExpenseGroup(key,members.first().batchId,members) }

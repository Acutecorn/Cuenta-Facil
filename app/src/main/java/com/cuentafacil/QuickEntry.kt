package com.cuentafacil

import java.util.Locale

fun frequentItems(history: List<Expense>, query: String): List<Expense> {
    fun key(s: String) = s.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
    val q = key(query)
    return history.filter { key(it.description).contains(q) && key(it.description) != q }
        .groupBy { key(it.description) }.values
        .sortedWith(compareByDescending<List<Expense>> { it.size }.thenByDescending { group -> group.maxOf { it.timestamp } })
        .take(4).map { group -> group.maxByOrNull { it.timestamp }!! }
}

data class VoiceDraft(val description: String, val cents: Long?)

object VoiceExpense {
    fun parse(raw: String): VoiceDraft {
        val list = BatchParser.parse(raw)
        return list.singleOrNull() ?: VoiceDraft(raw.trim(), null)
    }
}

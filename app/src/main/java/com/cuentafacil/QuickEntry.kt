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
    private val prefix = Regex("^(?:compr[eé]|gast[eé]|pagu[eé])\\s+", RegexOption.IGNORE_CASE)
    private val ending = Regex("\\s*(?:pesos|ars)\\s*$", RegexOption.IGNORE_CASE)
    private val number = Regex("(?:^|\\s)(?:\\$\\s*)?([0-9]+(?:[.,][0-9]+)*)$")
    private val connector = Regex("\\s+(?:por|a|cost[oó]|me sali[oó])\\s*$", RegexOption.IGNORE_CASE)
    private val units = mapOf("un" to 1, "uno" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12, "trece" to 13, "catorce" to 14, "quince" to 15, "dieciséis" to 16, "dieciseis" to 16, "diecisiete" to 17, "dieciocho" to 18, "diecinueve" to 19, "veinte" to 20, "treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60, "setenta" to 70, "ochenta" to 80, "noventa" to 90, "cien" to 100, "ciento" to 100, "doscientos" to 200, "trescientos" to 300, "cuatrocientos" to 400, "quinientos" to 500, "seiscientos" to 600, "setecientos" to 700, "ochocientos" to 800, "novecientos" to 900)
    private fun words(s: String): Long? {
        var total = 0L
        var group = 0L
        var seen = false
        for (word in s.lowercase(Locale.ROOT).split(Regex("\\s+"))) {
            when {
                word == "y" -> continue
                word == "mil" -> { total += (if (group == 0L) 1L else group) * 1000; group = 0; seen = true }
                word in units -> { group += units.getValue(word); seen = true }
                else -> return null
            }
        }
        return (total + group).takeIf { seen && it > 0 }
    }
    fun parse(raw: String): VoiceDraft {
        val clean = raw.trim().trimEnd('.', '!', '?').replace(prefix, "").replace(ending, "").trim()
        val explicit = Regex("\\s+(?:por|a|cost[oó]|me sali[oó])\\s+", RegexOption.IGNORE_CASE).findAll(clean).lastOrNull()
        if (explicit != null) {
            val desc = clean.substring(0, explicit.range.first).trim()
            val price = clean.substring(explicit.range.last + 1).trim().removePrefix("$").trim()
            val cents = Money.parse(price) ?: words(price)?.let { Money.parse(it.toString()) }
            if (desc.isNotBlank() && cents != null) return VoiceDraft(desc, cents)
        }
        val match = number.find(clean)
        if (match != null) {
            val desc = clean.substring(0, match.range.first).replace(connector, "").trim()
            val cents = Money.parse(match.groupValues[1])
            if (desc.isNotBlank() && cents != null) return VoiceDraft(desc, cents)
        }
        return VoiceDraft(raw.trim(), null)
    }
}

package com.cuentafacil

import java.text.Normalizer
import java.util.Locale

internal data class ProductFrequency(
    val key: String,
    val name: String,
    val count: Int,
    val totalCents: Long
)

// Strip only explicit trailing package sizes, never bare numbers or product qualifiers.
private val packageSize = Regex(
    """(?:[\s(]+)?\d+(?:[.,]\d+)?\s*(?:kg|kgs|g|gr|grs|mg|ml|cc|l|lt|lts|litros?|kilos?|gramos?)\.?\s*\)?$""",
    RegexOption.IGNORE_CASE
)
private val marks = Regex("""\p{M}+""")
private val separators = Regex("""[^\p{L}\p{N}]+""")
private val spaces = Regex("""\s+""")

private fun productLabel(value: String): String {
    val trimmed = value.trim()
    val match = packageSize.find(trimmed)
    // A unit without a preceding separator is allowed only after a space/punctuation,
    // so model names such as "A12L" are not shortened.
    if (match != null && match.range.first > 0 &&
        (!trimmed[match.range.first].isDigit() ||
            !trimmed[match.range.first - 1].isLetterOrDigit())) {
        return trimmed.substring(0, match.range.first).trimEnd(' ', '-', '(', ',', '.')
            .ifBlank { trimmed }
    }
    return trimmed
}

private fun productWords(value: String): List<String> {
    val lower = value.lowercase(Locale.ROOT)
    // Keep ñ distinct from n while ignoring accent marks on vowels.
    val normalized = Normalizer.normalize(lower, Normalizer.Form.NFD)
        .replace("n\u0303", "ñ").replace(marks, "")
    return normalized.replace(separators, " ").trim().split(spaces).filter { it.isNotEmpty() }
}

// Only resolve singular/plural when the singular is actually present in the data.
private fun singular(word: String, vocabulary: Set<String>): String {
    if (word.length < 4 || !word.endsWith("s")) return word
    if (word.endsWith("ces")) {
        val z = word.dropLast(3) + "z"
        if (z in vocabulary && z.length >= 3) return z
    }
    val s = word.dropLast(1)
    if (s.length >= 3 && s.last() in "aeiou" && s in vocabulary) return s
    if (word.endsWith("es")) {
        val es = word.dropLast(2)
        if (es.length >= 3 && es.last().isLetter() && es in vocabulary) return es
    }
    return word
}

private data class NamedPurchase(val expense: Expense, val label: String, val words: List<String>)

/**
 * Match adjacent letter swaps and repeated letters in longer words, plus a single
 * missing letter in words of at least seven letters. Avoid substitutions and
 * preserve numeric identifiers and distinct descriptive words.
 */
private fun spellingKeys(key: String): Set<String> {
    val result = mutableSetOf<String>()
    for (i in key.indices) {
        if (!key[i].isLetter()) continue
        val start = key.lastIndexOf(' ', i).let { it + 1 }
        val end = key.indexOf(' ', i).let { if (it == -1) key.length else it }
        if (end - start < 6) continue
        if (end - start >= 7 || (i > start && key[i] == key[i - 1])) {
            result += key.removeRange(i, i + 1)
        }
        if (i + 1 < end && key[i + 1].isLetter() && key[i] != key[i + 1]) {
            result += key.substring(0, i) + key[i + 1] + key[i] + key.substring(i + 2)
        }
    }
    return result
}

internal fun productFrequencies(expenses: List<Expense>): List<ProductFrequency> {
    val named = expenses.map { expense ->
        val label = productLabel(expense.description)
        NamedPurchase(expense, label, productWords(label))
    }
    val vocabulary = named.flatMap { it.words }.toHashSet()
    val exact = named.groupBy { item ->
        item.words.joinToString(" ") { singular(it, vocabulary) }
            .ifBlank { item.label.lowercase(Locale.ROOT) }
    }
    // Resolve only unique spelling variants against the exact keys, with the most
    // frequently used spellings as anchors. No transitive fuzzy chains.
    val ranked = exact.keys.sortedWith(compareByDescending<String> { exact.getValue(it).size }.thenBy { it })
    val rank = ranked.withIndex().associate { it.value to it.index }
    val candidates = mutableMapOf<String, MutableSet<String>>()
    for (key in ranked) {
        for (variant in spellingKeys(key)) {
            if (variant !in exact) continue
            candidates.getOrPut(key) { mutableSetOf() }.add(variant)
            candidates.getOrPut(variant) { mutableSetOf() }.add(key)
        }
    }
    val groups = linkedMapOf<String, MutableList<NamedPurchase>>()
    for (key in ranked) {
        val preferred = candidates[key]?.singleOrNull()
        val anchor = if (preferred != null &&
            candidates[preferred]?.size == 1 &&
            rank.getValue(preferred) < rank.getValue(key) &&
            groups.containsKey(preferred)) preferred else key
        groups.getOrPut(anchor) { mutableListOf() }.addAll(exact.getValue(key))
    }
    return groups.map { (key, records) ->
        val representative = exact.getValue(key).groupBy { it.label.lowercase(Locale.ROOT) }
            .values.sortedWith(compareByDescending<List<NamedPurchase>> { it.size }
                .thenBy { it.first().label.length }.thenBy { it.first().label.lowercase(Locale.ROOT) })
            .first().map { it.label }.sorted().first()
        ProductFrequency(key, representative.replaceFirstChar { it.titlecase(Locale.forLanguageTag("es-AR")) },
            records.size, records.sumOf { it.expense.cents })
    }.sortedWith(compareByDescending<ProductFrequency> { it.count }.thenByDescending { it.totalCents }.thenBy { it.key })
}

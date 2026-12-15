package com.cuentafacil

object BatchParser {
    private val numberWords = "un|uno|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|trece|catorce|quince|dieci\\p{L}+|veinte|veinti\\p{L}+|treinta|cuarenta|cincuenta|sesenta|setenta|ochenta|noventa|cien|ciento|\\p{L}*cientos|quinientos|mil|mill[oó]n|millones|pesos|centavos"
    private val split = Regex("[;\\n]+|,(?!\\d)|\\.(?=\\s+\\p{L})|\\s+y\\s+(?!(?:$numberWords)\\b|\\d)", RegexOption.IGNORE_CASE)
    fun parse(text: String): List<VoiceDraft> = text.split(split)
        .map { it.trim().replace(Regex("^(?:y|tambi[eé]n)\\s+", RegexOption.IGNORE_CASE), "") }
        .filter { it.isNotBlank() }
        .map { VoiceExpense.parse(it) }
}

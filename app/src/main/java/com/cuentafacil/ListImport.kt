package com.cuentafacil

/** Explicit interchange format. Never writes to the database. */
internal object ListImport {
    const val MAX_TEXT = 24000
    const val MAX_ROWS = 200
    fun decode(text: String): List<VoiceDraft>? {
        if(text.length > MAX_TEXT) return null
        val lines = text.trim().removePrefix("\uFEFF").lines().map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("```") }
        val body = if(lines.firstOrNull()?.equals("CUENTA FACIL",true) == true || lines.firstOrNull()?.equals("CUENTA FÁCIL",true) == true) lines.drop(1) else lines
        if(body.isEmpty() || body.size > MAX_ROWS) return null
        return body.map { line ->
            val parts = line.split('|')
            if(parts.size != 2) return null
            val name = parts[0].trim()
            val amount = parts[1].trim()
            if(name.isBlank() || name.length > 120) return null
            val cents = if(amount.isEmpty() || amount == "?") null else {
                if(!amount.matches(Regex("[0-9]{1,10}(,[0-9]{1,2})?"))) return null
                Money.parse(amount) ?: return null
            }
            VoiceDraft(name,cents)
        }
    }
    fun isLinkOnly(text: String): Boolean = text.trim().matches(Regex("https?://\\S+",RegexOption.IGNORE_CASE))
    fun looksStructured(text: String): Boolean = text.contains('|') || text.lineSequence().any { it.trim().equals("CUENTA FACIL",true) || it.trim().equals("CUENTA FÁCIL",true) }
}
